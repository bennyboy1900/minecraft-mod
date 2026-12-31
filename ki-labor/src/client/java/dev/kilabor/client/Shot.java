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
	private static final float FAR = 5;
	private final Entity eye;
	private Vec3 middle, seen;
	private float yaw, pitch = 18, way, far = FAR, lastYaw, lastPitch;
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
		Vec3 to = point(bot), step = to.subtract(middle);
		boolean jump = step.lengthSqr() > 12 * 12;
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

	private void place(Minecraft client) {
		Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-1);
		var hit = client.level.clip(new ClipContext(middle, middle.add(back.scale(FAR + 0.4)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
		float free = hit.getType() == HitResult.Type.MISS ? FAR : (float) Math.max(0.6, hit.getLocation().distanceTo(middle) - 0.4);
		far = free < far ? free : Math.min(free, far + 0.15F);
		Vec3 at = middle.add(back.scale(far));
		eye.setPos(at.x, at.y, at.z);
		eye.setYRot(yaw);
		eye.setXRot(pitch);
	}
}
