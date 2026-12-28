package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The snail, portals and doomed chunks. */
final class EventProps {
	private static Vec3 snail;
	private static Vec3 snailGoal;
	private static float snailYaw;
	private static float snailGoalYaw;
	private static boolean climbing;
	private static String snailLevel = "";

	private EventProps() {
	}

	static void clear() {
		snail = null;
		snailGoal = null;
	}

	static void moved(CompoundTag tag) {
		snailGoal = EventView.point(tag);
		snailGoalYaw = tag.getFloatOr("yaw", 0);
		climbing = tag.getBooleanOr("climb", false);
		snailLevel = tag.getStringOr("level", "");
		if (snail == null || snail.distanceTo(snailGoal) > 6) snail = snailGoal;
	}

	private static CompoundTag hunter;

	static void hunted(CompoundTag tag) {
		hunter = tag;
	}

	private static CompoundTag hunter() {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		if (!events.contains("hunter")) hunter = null;
		return !events.contains("hunter") ? null : hunter == null ? events.getCompoundOrEmpty("hunter") : hunter;
	}

	/** In blocks, -1 without a hunter, -2 while he is in another world and -3 while he is still on his way. */
	static int hunterDistance() {
		CompoundTag tag = hunter();
		if (tag == null) return -1;
		if (tag.getBooleanOr("away", false)) return -3;
		return here(tag.getStringOr("level", "")) ? (int) EventView.point(tag).distanceTo(Minecraft.getInstance().player.position()) : -2;
	}

	static float hunterHealth() {
		CompoundTag tag = hunter();
		return tag == null ? 0 : tag.getFloatOr("health", 20);
	}

	/** -1 if there is none, -2 if it is in another world. */
	static int snailDistance() {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		if (!events.contains("snail")) {
			clear();
			return -1;
		}
		if (snailGoal == null) moved(events.getCompoundOrEmpty("snail"));
		return here(snailLevel) ? (int) snailGoal.distanceTo(Minecraft.getInstance().player.position()) : -2;
	}

	private static boolean here(String level) {
		return Minecraft.getInstance().level.dimension().identifier().toString().equals(level);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds, float now) {
		if (!ClientMatch.isEvents() || !ClientMatch.state.isPlaying()) return;
		if (snailDistance() >= 0) {
			snail = snail.lerp(snailGoal, 1 - Math.exp(-seconds * 6));
			snailYaw += Mth.wrapDegrees(snailGoalYaw - snailYaw) * (float) (1 - Math.exp(-seconds * 4));
			if (snail.distanceTo(camera) < 140) snail(pose, out, camera, now);
		}
		EventView.Live gun = EventView.get("portal_gun");
		if (gun != null) gun.data().getListOrEmpty("portals").forEach(t -> portal(pose, out, camera, (CompoundTag) t, now));
		EventView.Live delete = EventView.get("chunk_delete");
		if (delete != null && !delete.started()) delete.data().getListOrEmpty("chunks").forEach(t -> walls(pose, out, camera, (CompoundTag) t, delete.begin() - now));
	}

	/** Small, slow, polite. */
	private static void snail(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		double yaw = Math.toRadians(-snailYaw);
		Vec3 ahead = new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 side = new Vec3(ahead.z, 0, -ahead.x);
		// The body stretches and gathers with every step.
		float wave = Mth.sin(now * 0.25F);
		float length = 0.86F + 0.1F * wave;
		float tilt = climbing ? -70 : 0;
		Vec3 up = climbing ? new Vec3(0, 0.34, 0).subtract(ahead.scale(0.2)) : new Vec3(0, 1, 0);
		Vec3 front = climbing ? new Vec3(0, 1, 0) : ahead;
		Vec3 back = climbing ? ahead.scale(-1) : new Vec3(0, 1, 0);
		if (climbing) up = back;
		Vec3 base = snail.add(up.scale(0.02));
		World3D.block(pose, out, camera, base.add(up.scale(0.09)), "yellow_terracotta", 0.34F, 0.17F, length, 180 - snailYaw, tilt);
		World3D.block(pose, out, camera, base.add(up.scale(0.06)).add(front.scale(-length * 0.52)), "yellow_terracotta", 0.2F, 0.1F, 0.24F, 180 - snailYaw, tilt);
		World3D.block(pose, out, camera, base.add(up.scale(0.2)).add(front.scale(length * 0.42)), "yellow_terracotta", 0.26F, 0.24F, 0.24F, 180 - snailYaw, tilt);
		// Three discs, each smaller and turned a bit further, make the shell.
		Vec3 shell = base.add(up.scale(0.4)).add(front.scale(-0.08));
		float roll = 6 * wave;
		World3D.block(pose, out, camera, shell, "brown_terracotta", 0.32F, 0.5F, 0.52F, 180 - snailYaw, tilt + roll);
		World3D.block(pose, out, camera, shell, "orange_terracotta", 0.36F, 0.36F, 0.38F, 180 - snailYaw, tilt + roll + 22);
		World3D.block(pose, out, camera, shell, "brown_terracotta", 0.4F, 0.22F, 0.22F, 180 - snailYaw, tilt + roll + 45);
		World3D.block(pose, out, camera, shell, "orange_terracotta", 0.43F, 0.1F, 0.1F, 180 - snailYaw, tilt + roll);
		boolean near = snail.distanceTo(Minecraft.getInstance().player.position()) < 9;
		for (int i = -1; i <= 1; i += 2) {
			Vec3 stalk = base.add(front.scale(length * 0.46)).add(side.scale(i * 0.08)).add(up.scale(0.42 + 0.02 * Mth.sin(now * 0.3F + i)));
			World3D.block(pose, out, camera, stalk, "yellow_terracotta", 0.045F, 0.24F, 0.045F, 180 - snailYaw, tilt);
			World3D.block(pose, out, camera, stalk.add(up.scale(0.14)), near ? "redstone_block" : "white_concrete", 0.1F, 0.1F, 0.1F, 180 - snailYaw, tilt);
			World3D.block(pose, out, camera, stalk.add(up.scale(0.14)).add(front.scale(0.045)), "black_concrete", 0.055F, 0.055F, 0.03F, 180 - snailYaw, tilt);
		}
		if (!climbing) World3D.shadow(pose, out, camera, snail.add(0, 0.015, 0), 0.6, 0.5F);
		World3D.ring(pose, out, camera, snail.add(0, 0.03, 0), 0.5, 0.75, near ? 0x90FF3030 : 0x5078E070, 0);
	}

	/** An oval of light with a slow whirl inside. */
	private static void portal(PoseStack pose, SubmitNodeCollector out, Vec3 camera, CompoundTag tag, float now) {
		if (!here(tag.getStringOr("level", ""))) return;
		Vec3 n = EventView.point(tag.getCompoundOrEmpty("n")), u = EventView.point(tag.getCompoundOrEmpty("u"));
		Vec3 r = u.cross(n);
		Vec3 at = EventView.point(tag).add(n.scale(0.025));
		int color = tag.getIntOr("color", 0) == 0 ? 0xFF35A7FF : 0xFFFF8A1E;
		boolean open = tag.getBooleanOr("open", false);
		int parts = 32;
		float breath = 1 + 0.015F * Mth.sin(now * 0.2F);
		for (int i = 0; i < parts; i++) {
			double a = i * Math.PI * 2 / parts, b = (i + 1) * Math.PI * 2 / parts;
			Vec3 da = r.scale(Math.cos(a) * 0.46).add(u.scale(Math.sin(a) * 0.95)), db = r.scale(Math.cos(b) * 0.46).add(u.scale(Math.sin(b) * 0.95));
			int dark = Style.mix(color, 0xFF05060C, open ? 0.82F : 0.55F);
			World3D.quad(pose, out, camera, at.add(da), at.add(db), at, at, dark, open ? 0xFF020308 : dark);
			Vec3 front = at.add(n.scale(0.01));
			World3D.glow(pose, out, camera, front.add(da.scale(0.9)), front.add(db.scale(0.9)), front.add(db.scale(1.04 * breath)), front.add(da.scale(1.04 * breath)), Style.alpha(color, 0.25F), color);
			World3D.glow(pose, out, camera, front.add(da.scale(1.04 * breath)), front.add(db.scale(1.04 * breath)), front.add(db.scale(1.22)), front.add(da.scale(1.22)), Style.alpha(color, 0.8F), Style.alpha(color, 0));
		}
		if (open) for (int arm = 0; arm < 3; arm++) for (int i = 0; i < 12; i++) {
			double a = arm * Math.PI * 2 / 3 + i * 0.32 + now * 0.07, s = 0.1 + i * 0.065;
			double b = a + 0.32, t = s + 0.065;
			Vec3 front = at.add(n.scale(0.012));
			Vec3 pa = r.scale(Math.cos(a) * 0.46).add(u.scale(Math.sin(a) * 0.95)), pb = r.scale(Math.cos(b) * 0.46).add(u.scale(Math.sin(b) * 0.95));
			World3D.glow(pose, out, camera, front.add(pa.scale(s)), front.add(pb.scale(t)), front.add(pb.scale(t + 0.08)), front.add(pa.scale(s + 0.08)), Style.alpha(color, 0.5F), Style.alpha(color, 0));
		}
	}

	/** Four walls of warning light, higher and brighter the closer it gets. */
	private static void walls(PoseStack pose, SubmitNodeCollector out, Vec3 camera, CompoundTag tag, float left) {
		double x = tag.getIntOr("x", 0) * 16, z = tag.getIntOr("z", 0) * 16;
		float beat = 0.5F + 0.5F * Mth.sin(left * (left < 100 ? 0.6F : 0.25F));
		int color = Style.alpha(0xFFFF2A2A, 0.22F + 0.3F * beat);
		double bottom = camera.y - 40, top = camera.y + 40;
		Vec3[] corners = {new Vec3(x, 0, z), new Vec3(x + 16, 0, z), new Vec3(x + 16, 0, z + 16), new Vec3(x, 0, z + 16)};
		for (int i = 0; i < 4; i++) {
			Vec3 a = corners[i], b = corners[(i + 1) % 4];
			World3D.glow(pose, out, camera, a.add(0, bottom, 0), b.add(0, bottom, 0), b.add(0, top, 0), a.add(0, top, 0), color, Style.alpha(0xFFFF2A2A, 0.05F));
			// Lines that sink into the ground.
			for (int k = 0; k < 10; k++) {
				double y = camera.y + 20 - (k * 4 + (400 - left) * 0.12) % 40;
				World3D.glow(pose, out, camera, a.add(0, y, 0), b.add(0, y, 0), b.add(0, y + 0.18, 0), a.add(0, y + 0.18, 0), 0xD0FF5040, 0xD0FF5040);
			}
			for (int k = 0; k < 2; k++) {
				Vec3 w = k == 0 ? new Vec3(0.12, 0, 0) : new Vec3(0, 0, 0.12);
				World3D.glow(pose, out, camera, a.add(w).add(0, bottom, 0), a.subtract(w).add(0, bottom, 0), a.subtract(w).add(0, top, 0), a.add(w).add(0, top, 0), 0xFFFF7060, 0xFFFF7060);
			}
		}
	}
}
