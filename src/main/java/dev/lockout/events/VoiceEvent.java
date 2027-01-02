package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Events that listen to the players. First everybody is asked for their microphone, then the computer of each player sends
 * what it has understood. What to listen for stands on the client in VoiceView.
 */
abstract class VoiceEvent extends Parlour {
	private static final int SECONDS = 150, SHOW = 50;
	/** Nobody gets into trouble for what they were still saying when it began. */
	protected static final int GRACE = 50;

	private final Set<UUID> ready = new HashSet<>();

	/** Whether this player has a microphone that works, and not only watches. */
	protected final boolean hears(ServerPlayer player) {
		return ready.contains(player.getUUID());
	}

	@Override
	protected void start() {
		open(SECONDS);
	}

	@Override
	protected int decide() {
		return SHOW;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		CompoundTag menu = menu();
		if (menu == null) return;
		if (isDone(viewer)) menu.putBoolean("done", true);
		tag.put("menu", menu);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		// Without a microphone one only sits and watches what the others say.
		if (what.equals("mic_ready") || what.equals("mic_pass")) {
			if (!asking() || !player.isAlive()) return;
			if (what.equals("mic_ready")) ready.add(player.getUUID());
			else ready.remove(player.getUUID());
			done(player, true);
		} else if (what.startsWith("say ") && !halts() && time >= GRACE && left() > 0 && player.isAlive()) said(player, what.substring(4));
	}

	/** A living player has said something. @param what as the client has packed it, which may be anything */
	protected abstract void said(ServerPlayer player, String what);
}
