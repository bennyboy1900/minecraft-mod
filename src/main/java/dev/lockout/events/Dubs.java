package dev.lockout.events;

import dev.lockout.core.Clip;
import dev.lockout.game.Match;
import dev.lockout.net.DubPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** The sounds that players have dubbed with their own voice. They stay for the rest of the run, for everybody. */
final class Dubs {
	private final Match match;
	/** Only ever grows. A later one for the same sound takes the place of the earlier one. */
	private final List<DubPayload> all = new ArrayList<>();
	/** How many of them each connection already has. */
	private final Map<Object, Integer> sent = new WeakHashMap<>();

	Dubs(Match match) {
		this.match = match;
	}

	void add(String sound, String name, byte[] clip) {
		all.add(new DubPayload(sound, name, clip));
	}

	Set<String> sounds() {
		Set<String> set = new HashSet<>();
		all.forEach(d -> set.add(d.sound()));
		return set;
	}

	private boolean replaced(int index) {
		for (int i = index + 1; i < all.size(); i++) if (all.get(i).sound().equals(all.get(index).sound())) return true;
		return false;
	}

	/** One recording per player and tick, so that somebody who joins late does not get all of them in one go. */
	void tick() {
		for (ServerPlayer player : match.online()) {
			if (!ServerPlayNetworking.canSend(player, DubPayload.TYPE)) continue;
			Integer known = sent.get(player.connection);
			if (known == null) DubPayload.send(player, new DubPayload("", "", new byte[0]));
			int next = known == null ? 0 : known;
			while (next < all.size() && replaced(next)) next++;
			if (next < all.size()) DubPayload.send(player, all.get(next++));
			if (known == null || next != known) sent.put(player.connection, next);
		}
	}

	ListTag save() {
		ListTag list = new ListTag();
		for (int i = 0; i < all.size(); i++) {
			if (replaced(i)) continue;
			CompoundTag t = new CompoundTag();
			t.putString("sound", all.get(i).sound());
			t.putString("name", all.get(i).name());
			t.putByteArray("clip", all.get(i).clip());
			list.add(t);
		}
		return list;
	}

	void load(ListTag list) {
		for (var entry : list) {
			CompoundTag t = (CompoundTag) entry;
			t.getByteArray("clip").filter(Clip::valid).ifPresent(clip -> add(t.getStringOr("sound", ""), t.getStringOr("name", ""), clip));
		}
	}
}
