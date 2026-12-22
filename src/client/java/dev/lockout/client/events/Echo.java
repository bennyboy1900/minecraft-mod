package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Remembers the last fifteen seconds of the own way, for the event that plays them backwards. */
final class Echo {
	private record Step(Vec3 pos, float yaw, float pitch) {
	}

	private static final Step[] STEPS = new Step[300];
	private static int count;
	private static ClientLevel level;

	private Echo() {
	}

	static void clear() {
		count = 0;
		level = null;
	}

	/** After the player has moved, so that the picture glides from the old place to the new one. */
	static void tick(LocalPlayer player) {
		if (level != Minecraft.getInstance().level || !player.isAlive()) {
			count = 0;
			level = Minecraft.getInstance().level;
		}
		if (EventView.active("time_rewind")) {
			int ago = ClientMatch.running - EventView.get("time_rewind").begin();
			Step step = ago <= 0 || ago >= Math.min(count, STEPS.length) ? null : STEPS[(count - 1 - ago) % STEPS.length];
			player.setDeltaMovement(Vec3.ZERO);
			player.fallDistance = 0;
			if (step == null) return;
			player.setPos(step.pos);
			player.setYRot(step.yaw);
			player.setXRot(step.pitch);
			return;
		}
		Step last = count == 0 ? null : STEPS[(count - 1) % STEPS.length];
		// A jump through space cannot be walked back.
		if (last != null && last.pos.distanceTo(player.position()) > 8) count = 0;
		STEPS[count++ % STEPS.length] = new Step(player.position(), player.getYRot(), player.getXRot());
	}
}
