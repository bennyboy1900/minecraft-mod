package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Events that sit everybody down at a menu. Meanwhile the whole world stands still: creatures, players, all other events
 * and the countdown to the next one. It goes on once everybody has decided or the time to think is over.
 */
abstract class Parlour extends Run {
	private boolean open;
	/** Everybody is through, and the menu shows what came of it. */
	private boolean showing;
	private int left;
	private final Set<UUID> done = new HashSet<>();

	static List<EventDef> multiplayer() {
		Catalog.Group g = new Catalog.Group("multiplayer");
		// Three minutes to bet on, and a moment for the result.
		g.add("betting", "gold_nugget", "mixed", 3, 190, 1.4, "betting belongings", Scene::group, Betting::new);
		return g.list;
	}

	static List<EventDef> rules() {
		Catalog.Group g = new Catalog.Group("rules");
		g.add("rule_vote", "writable_book", "mixed", 3, 120, 1.3, "card health mobs gravity speed", s -> true, RuleVote::new);
		g.add("voice_over", "note_block", "mixed", 3, 60, 1.3, "sound", s -> true, VoiceOver::new);
		g.add("bans", "barrier", "bad", 3, 120, 1.3, "card input sneak swing mining", Scene::group, Bans::new);
		return g.list;
	}

	protected final void open(int seconds) {
		open = true;
		showing = false;
		left = seconds * 20;
		done.clear();
		each(p -> {
			p.closeContainer();
			p.inventoryMenu.broadcastChanges();
			sound(p, SoundEvents.BELL_BLOCK, 1, 0.9F);
			sound(p, SoundEvents.BEACON_DEACTIVATE, 0.8F, 0.8F);
		});
		match.markDirty();
	}

	@Override
	protected final boolean halts() {
		return open;
	}

	/** Whether answers are still welcome. */
	protected final boolean asking() {
		return open && !showing;
	}

	protected final void done(ServerPlayer player, boolean on) {
		if (on ? done.add(player.getUUID()) : done.remove(player.getUUID())) match.markDirty();
	}

	protected final boolean isDone(ServerPlayer player) {
		return done.contains(player.getUUID());
	}

	/** All answers are in. @return ticks for which the menu stays to show the outcome */
	protected abstract int decide();

	/** The world goes on. */
	protected void closed() {
	}

	@Override
	protected final void ponder() {
		left--;
		if (showing) {
			if (left > 0) return;
			open = false;
			closed();
			each(p -> sound(p, SoundEvents.BEACON_ACTIVATE, 0.8F, 1.5F));
			match.markDirty();
			return;
		}
		List<ServerPlayer> all = players();
		if (left > 0 && (all.isEmpty() || !all.stream().allMatch(this::isDone))) return;
		left = Math.max(1, decide());
		showing = true;
		match.markDirty();
	}

	/** What the menu needs to know, null while it is closed. */
	protected final CompoundTag menu() {
		if (!open) return null;
		CompoundTag tag = new CompoundTag();
		tag.putInt("left", left);
		tag.putBoolean("show", showing);
		ListTag seats = new ListTag();
		for (ServerPlayer p : players()) {
			CompoundTag t = person(p);
			t.putBoolean("done", isDone(p));
			seats.add(t);
		}
		tag.put("seats", seats);
		return tag;
	}

	protected static CompoundTag person(ServerPlayer player) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", player.getUUID().toString());
		tag.putString("name", player.getGameProfile().name());
		return tag;
	}
}
