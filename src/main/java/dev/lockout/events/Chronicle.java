package dev.lockout.events;

import dev.lockout.core.Titles;
import dev.lockout.game.Match;
import dev.lockout.game.PlayerData;
import dev.lockout.game.Report;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Remembers what the end of a run tells: who died of what, during which event, and who earned which title. */
final class Chronicle {
	private static final int MOST = 300;
	/** Staying below one heart for a while is one narrow escape, not many. */
	private static final int BREATHER = 20 * 10;
	private static final List<String> STATS = List.of("passed", "mined", "kills", "deaths", "distance", "close", "hurt", "falls", "eaten", "jumps");

	/** What is known the moment before somebody dies. Afterwards the game has forgotten how it came about. */
	private record Dying(int time, Tag message, String event) {
	}

	private final Match match;
	private final List<CompoundTag> deaths = new ArrayList<>();
	private final Map<UUID, Dying> dying = new HashMap<>();
	private final Map<UUID, Integer> escaped = new HashMap<>();

	Chronicle(Match match) {
		this.match = match;
	}

	/** @param event the event that did it or was going on, empty if there was none */
	void dying(ServerPlayer player, String event) {
		Component message = plain(player.getCombatTracker().getDeathMessage());
		Tag tag = ComponentSerialization.CODEC.encodeStart(match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), message).result().orElse(null);
		dying.put(player.getUUID(), new Dying(match.runningTicks(), tag, event));
	}

	/** Without what happens on pointing and clicking, which nobody needs here and which makes up most of the size. */
	private static Component plain(Component text) {
		ComponentContents contents = text.getContents();
		if (contents instanceof TranslatableContents t) {
			Object[] args = java.util.Arrays.stream(t.getArgs()).map(a -> a instanceof Component c ? plain(c) : a).toArray();
			contents = new TranslatableContents(t.getKey(), t.getFallback(), args);
		}
		MutableComponent copy = MutableComponent.create(contents);
		text.getSiblings().forEach(s -> copy.append(plain(s)));
		return copy;
	}

	void died(ServerPlayer player) {
		Dying last = dying.remove(player.getUUID());
		escaped.remove(player.getUUID());
		if (last == null || deaths.size() >= MOST) return;
		CompoundTag tag = new CompoundTag();
		tag.putInt("time", last.time);
		tag.putString("id", player.getUUID().toString());
		tag.putString("event", last.event);
		if (last.message != null) tag.put("message", last.message);
		deaths.add(tag);
	}

	void hurt(ServerPlayer player, DamageSource source, float amount) {
		PlayerData data = match.data(player);
		// In tenths of a health point. Some events hit with far more than anybody has.
		data.count("hurt", Math.round(Math.min(amount, 40) * 10));
		if (amount > 0 && source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) data.count("falls", 1);
		int now = match.runningTicks();
		if (player.isAlive() && player.getHealth() <= 2 && now - escaped.getOrDefault(player.getUUID(), -BREATHER) >= BREATHER) {
			escaped.put(player.getUUID(), now);
			data.count("close", 1);
		}
	}

	CompoundTag result() {
		List<PlayerData> players = match.players().stream().filter(p -> p.team != PlayerData.SPECTATOR)
				.sorted(java.util.Comparator.comparingInt((PlayerData p) -> -p.stat("passed")).thenComparingInt(p -> p.stat("deaths"))).toList();
		CompoundTag result = new CompoundTag();
		ListTag people = new ListTag();
		for (PlayerData p : players) {
			CompoundTag t = new CompoundTag();
			t.putString("id", p.id.toString());
			t.putString("name", p.name);
			t.putInt("team", p.team);
			for (String stat : STATS) t.putInt(stat, p.stat(stat));
			people.add(t);
		}
		result.put("players", people);
		ListTag awards = new ListTag();
		for (Titles.Pick pick : Titles.award(players, PlayerData::stat)) {
			PlayerData winner = players.get(pick.player());
			Report.award(awards, pick.title().id(), winner, winner.stat(pick.title().stat()) / pick.title().divisor());
		}
		result.put("awards", awards);
		result.put("deaths", save());
		return result;
	}

	ListTag save() {
		ListTag list = new ListTag();
		deaths.forEach(d -> list.add(d.copy()));
		return list;
	}

	void load(ListTag list) {
		list.forEach(t -> deaths.add((CompoundTag) t));
	}
}
