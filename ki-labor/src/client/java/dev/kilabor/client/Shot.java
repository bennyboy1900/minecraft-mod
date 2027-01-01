package dev.kilabor.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A calm camera behind a bot. It does not hang on the head of the bot, which turns quickly, but floats along on its own.
 * The mouse moves it around the bot, and after a while without the mouse it goes back behind it.
 */
final class Shot {
	/** How far away, the mouse wheel changes it. */
	static float zoom = 5;
	/** Through his own eyes instead of from behind. */
	static boolean eyes;
	private final Entity eye;
	private Vec3 middle, seen;
	private float yaw, pitch = 18, way, far = zoom, lastYaw, lastPitch;
	private int idle = 100;

	Shot(Minecraft client, Entity bot) {
		eye = EntityTypes.MARKER.create(client.level, EntitySpawnReason.EVENT);
		middle = point(bot);
		yaw = way = bot.getYRot();
		seen = client.player.position();
		lastYaw = client.player.getYRot();
		lastPitch = client.player.getXRot();
		place(client);
		eye.setOldPosAndRot();
	}

	/** Where he looks himself. */
	private float seat, tilt;
	private Vec3 spot;

	private static Vec3 point(Entity bot) {
		return bot.position().add(0, 1.4, 0);
	}

	/** Whether the game still looks through this camera. */
	boolean on(Minecraft client) {
		return eye.level() == client.level && client.getCameraEntity() == eye;
	}

	void take(Minecraft client) {
		client.setCameraEntity(eye);
	}

	void tick(Minecraft client, Entity bot) {
		LocalPlayer p = client.player;
		float dy = net.minecraft.util.Mth.wrapDegrees(p.getYRot() - lastYaw), dp = p.getXRot() - lastPitch;
		// The world moves the player along from time to time, that turns the head but is not the mouse.
		boolean moved = p.position().distanceToSqr(seen) > 1;
		seen = p.position();
		lastYaw = p.getYRot();
		lastPitch = p.getXRot();
		if (!moved && (dy != 0 || dp != 0)) {
			yaw += dy;
			pitch = Math.clamp(pitch + dp, -60, 85);
			idle = 0;
		} else idle++;
		// A head turns in little jerks, a camera must not.
		seat += net.minecraft.util.Mth.wrapDegrees(bot.getYHeadRot() - seat) * (eyes ? 0.45F : 1);
		tilt += (bot.getXRot() - tilt) * (eyes ? 0.45F : 1);
		Vec3 to = point(bot), step = to.subtract(middle);
		if (eyes && step.lengthSqr() < 9) {
			eye.setOldPosAndRot();
			middle = to;
			peer();
			way = bot.getYRot();
			yaw = way;
			return;
		}
		boolean jump = step.lengthSqr() > 12 * 12;
		spot = to;
		middle = jump ? to : middle.add(step.scale(0.35));
		if (step.horizontalDistanceSqr() > 0.04) way = turn(way, (float) Math.toDegrees(Math.atan2(-step.x, step.z)), 0.08F, 6);
		if (idle > 60) {
			yaw = turn(yaw, way, 0.04F, 2.5F);
			pitch += (18 - pitch) * 0.03F;
		}
		eye.setOldPosAndRot();
		place(client);
		if (jump) eye.setOldPosAndRot();
	}

	private static float turn(float from, float to, float part, float most) {
		return from + Math.clamp(net.minecraft.util.Mth.wrapDegrees(to - from) * part, -most, most);
	}

	/** How far back the camera can go before it hits a wall. */
	private float free(Minecraft client, float pitch, float yaw) {
		Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-1);
		var hit = client.level.clip(new ClipContext(middle, middle.add(back.scale(zoom + 0.4)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
		return hit.getType() == HitResult.Type.MISS ? zoom : (float) Math.max(0.6, hit.getLocation().distanceTo(middle) - 0.4);
	}

	boolean inside;

	private void peer() {
		// Exactly where his eyes are: a little further on there may be rock already.
		inside = true;
		eye.setPos(middle.x, middle.y + 0.22, middle.z);
		eye.setYRot(eye.getYRot() + net.minecraft.util.Mth.wrapDegrees(seat - eye.getYRot()));
		eye.setXRot(tilt);
	}

	private void place(Minecraft client) {
		inside = false;
		float free = free(client, pitch, yaw);
		if (free < 1.7F && idle > 10) {
			// In a narrow tunnel: from wherever there is any room, or all one sees is the back of his head.
			float best = free, y = yaw, p = pitch;
			for (int i = 0; i < 48; i++) {
				float ty = yaw + (i / 4) * 30, tp = new float[]{15, 40, 65, -20}[i % 4], room = free(client, tp, ty);
				if (room < best + 0.4F) continue;
				best = room;
				y = ty;
				p = tp;
			}
			yaw = y;
			pitch = p;
			free = best;
		}
		far = free < far || free < 1.7F ? free : Math.min(free, far + 0.15F);
		if (free < 1.1F) {
			// No room at all. Then through his own eyes.
			if (spot != null) middle = spot;
			peer();
			return;
		}
		Vec3 at = middle.add(Vec3.directionFromRotation(pitch, yaw).scale(-far));
		eye.setPos(at.x, at.y, at.z);
		eye.setYRot(yaw);
		eye.setXRot(pitch);
	}
}
