package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;


/**
 * Events that listen to the players. First everybody is asked for their microphone, then the computer of each player sends
 * what it has understood. What to listen for stands on the client in VoiceView. Whoever has answered once is not asked
 * again, see {@link Microphones}.
 */
abstract class VoiceEvent extends Parlour {
	private static final int SECONDS = 150, SHOW = 50;
	/** Nobody gets into trouble for what they were still saying when it began. */
	protected static final int GRACE = 50;

	/** Whether this player has a microphone that works, and not only watches. */
	protected final boolean hears(ServerPlayer player) {
		return Microphones.works(player.getUUID());
	}

	/** Everybody has answered before, and somebody can be heard. Otherwise all of them are asked. */
	private boolean known() {
		return players().stream().allMatch(p -> Microphones.known(p.getUUID())) && players().stream().anyMatch(this::hears);
	}

	@Override
	protected void warn(int ticksLeft) {
		// Nothing to hide behind a menu that does not come.
		if (data.contains("variant") && known()) {
			data.remove("variant");
			match.markDirty();
		}
	}

	@Override
	protected void start() {
		if (known()) closed();
		else open(SECONDS);
	}

	@Override
	protected int decide() {
		return SHOW;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		CompoundTag menu = menu();
		if (menu == null) {
			if (Microphones.silent(viewer.getUUID())) tag.putBoolean("mute", true);
			return;
		}
		if (isDone(viewer)) menu.putBoolean("done", true);
		tag.put("menu", menu);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		// Without a microphone one only sits and watches what the others say.
		if (what.equals("mic_ready") || what.equals("mic_pass")) {
			if (!asking() || !player.isAlive()) return;
			Microphones.answer(player.getUUID(), what.equals("mic_ready"));
			done(player, true);
		} else if (what.startsWith("say ") && !halts() && time >= GRACE && left() > 0 && player.isAlive()) said(player, what.substring(4));
	}

	/** A living player has said something. @param what as the client has packed it, which may be anything */
	protected abstract void said(ServerPlayer player, String what);
}
