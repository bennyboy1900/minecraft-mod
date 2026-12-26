package dev.lockout.test;

import dev.lockout.core.Course;
import dev.lockout.world.Stage;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Plays the parkour with nothing but keys and mouse, to see whether every jump can really be done in the game. */
final class Climber {
	private final ClientGameTestContext context;
	private boolean running;
	private int still;
	/** Nobody begins every jump at exactly the same spot. */
	private double start;

	Climber(ClientGameTestContext context) {
		this.context = context;
	}

	/** Starts standing on the first step. */
	String climb(int first, int last) {
		StringBuilder log = new StringBuilder();
		for (int i = first + 1; i <= last; i++) {
			int step = i;
			running = false;
			still = 0;
			start = 0.04 + Math.random() * 0.16;
			int ticks = 0;
			while (!context.computeOnClient(client -> steer(client, Course.STEPS.get(step - 1), Course.STEPS.get(step)))) {
				context.waitTick();
				double y = context.computeOnClient(client -> client.player.getY() - Stage.LOBBY.getY());
				if (y < Math.min(Course.STEPS.get(step - 1).top(), Course.STEPS.get(step).top()) - 0.6 || ++ticks > 200) {
					context.runOnClient(this::release);
					return log + "missed step " + step + " " + Course.STEPS.get(step) + " after " + ticks + " ticks";
				}
			}
			if (Course.STEPS.get(step).shape() == Course.Shape.PAD) log.append("pad ").append(Course.STEPS.get(step).stage()).append(", ");
		}
		context.runOnClient(this::release);
		return log + "reached step " + last;
	}

	private void keys(Minecraft client, boolean forward, boolean sprint, boolean jump, boolean sneak) {
		client.options.keyUp.setDown(forward);
		client.options.keyDown.setDown(false);
		client.options.keySprint.setDown(sprint);
		client.options.keyJump.setDown(jump);
		client.options.keyShift.setDown(sneak);
	}

	private void release(Minecraft client) {
		keys(client, false, false, false, false);
	}

	/** One tick. @return true as soon as the player stands on the goal */
	private boolean steer(Minecraft client, Course.Step from, Course.Step to) {
		var player = client.player;
		Vec3 at = player.position().subtract(Vec3.atLowerCornerOf(Stage.LOBBY));
		if (player.onGround() && to.carries(at.x, at.y, at.z)) {
			keys(client, false, false, false, true);
			return true;
		}
		double dx = to.cx() - from.cx(), dz = to.cz() - from.cz(), length = Math.hypot(dx, dz);
		dx /= length;
		dz /= length;
		double reach = Math.min((from.shape().half + 0.3) / Math.max(Math.abs(dx), Math.abs(dz)), length);
		double along = (at.x - from.cx()) * dx + (at.z - from.cz()) * dz;
		if (!running) {
			// Sneaks to the far edge, as one does before a long jump.
			double back = -(reach - start);
			double gx = from.cx() + dx * back - at.x, gz = from.cz() + dz * back - at.z;
			double off = Math.hypot(gx, gz);
			if (off < 0.08 || ++still > 90) {
				if (player.getDeltaMovement().horizontalDistance() > 0.01) {
					keys(client, false, false, false, true);
					return false;
				}
				running = true;
			} else {
				look(client, gx, gz);
				keys(client, off > 0.05, false, false, true);
				return false;
			}
		}
		double gx = to.cx() - at.x, gz = to.cz() - at.z;
		double ahead = gx * dx + gz * dz;
		look(client, gx, gz);
		double speed = player.getDeltaMovement().horizontalDistance();
		if (player.onGround()) keys(client, true, true, along + speed + 0.13 + (speed + 0.13) * 0.546 + 0.13 > reach, false);
		else {
			// Where the feet would come down without another key.
			double high = at.y, up = player.getDeltaMovement().y, far = 0, drift = speed;
			while (up > 0 || high + up > to.top()) {
				high += up;
				up = (up - 0.08) * 0.98;
				far += drift;
				drift *= 0.91;
			}
			keys(client, far < ahead - 0.05, true, false, false);
			client.options.keyDown.setDown(far > ahead + 0.1);
		}
		return false;
	}

	private static void look(Minecraft client, double x, double z) {
		client.player.setYRot((float) Math.toDegrees(Math.atan2(-x, z)));
		client.player.setXRot(15);
	}
}
