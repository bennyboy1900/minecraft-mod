package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The tunnel one walks through a mountain in, and the whirl that sucks everything in. */
final class Wonders {
	private record Suck(int entity, float since, float at, int held) {
	}

	private record Spit(Vec3 from, Vec3 dir, float at) {
	}

	private static final Map<Integer, Suck> SUCKS = new HashMap<>();
	private static final List<Spit> SPITS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static boolean tunnel;

	private Wonders() {
	}

	static void clear() {
		SUCKS.clear();
		SPITS.clear();
		tunnel = false;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		switch (what) {
			case "tunnel" -> tunnel = tag.getBooleanOr("on", false);
			case "suck" -> {
				int id = tag.getIntOr("entity", -1);
				Suck before = SUCKS.get(id);
				SUCKS.put(id, new Suck(id, before == null ? now : before.since, now, tag.getIntOr("held", 0)));
				if (id == Minecraft.getInstance().player.getId()) EventCamera.shake(Math.min(0.35F, tag.getIntOr("held", 0) * 0.003F));
			}
			case "spit" -> {
				SUCKS.remove(tag.getIntOr("entity", -1));
				SPITS.add(new Spit(at, new Vec3(tag.getDoubleOr("dx", 0), tag.getDoubleOr("dy", 0), tag.getDoubleOr("dz", 1)), now));
				if (Minecraft.getInstance().player.position().distanceTo(at) < 24) EventCamera.shake(0.9F);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Inside the mountain one also goes up and down, simply where one looks. */
	static void move(LocalPlayer player) {
		if (!tunnel || !EventView.active("mountain_walk") || player.isPassenger() || player.getAbilities().flying) return;
		var keys = player.input.keyPresses;
		if (!keys.forward() || Math.abs(player.getXRot()) < 24) return;
		Vec3 goal = player.getLookAngle().scale(keys.sprint() || player.isSprinting() ? 0.3 : 0.23);
		player.setDeltaMovement(player.getDeltaMovement().add(0, 0.0784, 0).lerp(goal, 0.4));
		player.fallDistance = 0;
	}

	static void tick(ClientLevel level, float now) {
		SUCKS.values().removeIf(s -> now > s.at + 12);
		SPITS.removeIf(s -> now > s.at + 18);
		for (Suck s : SUCKS.values()) {
			Entity e = level.getEntity(s.entity);
			if (e == null) continue;
			Vec3 middle = e.position().add(0, 1.1, 0);
			for (int i = 0; i < 4; i++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, r = 4 + RANDOM.nextDouble() * 5;
				Vec3 at = middle.add(Math.cos(a) * r, RANDOM.nextDouble() * 3 - 0.6, Math.sin(a) * r), v = middle.subtract(at).scale(0.07).add(-Math.sin(a) * 0.25, 0, Math.cos(a) * 0.25);
				level.addParticle(i == 0 ? ParticleTypes.CLOUD : ParticleTypes.WHITE_ASH, at.x, at.y, at.z, v.x, v.y, v.z);
			}
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		for (Suck s : SUCKS.values()) {
			Entity e = Minecraft.getInstance().level.getEntity(s.entity);
			if (e == null) continue;
			float strong = Math.min(1, (now - s.since) / 14) * Math.max(0, 1 - (now - s.at) / 12);
			whirl(pose, out, camera, e.getPosition(partial).add(0, 0.1, 0), strong, now * (0.32F + Math.min(0.5F, s.held * 0.002F)), 5.2F, 4.2F, 0xFFE8F4FF);
		}
		for (Spit s : SPITS) {
			float t = (now - s.at) / 18;
			Vec3 side = s.dir.cross(new Vec3(0, 1, 0)), up = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
			Vec3 other = up.cross(s.dir);
			for (int ring = 0; ring < 4; ring++) {
				double r = (0.7 + ring * 0.6) * (0.5 + t * 2.2), far = Style.easeOut(t) * (3 + ring * 4.5);
				cone(pose, out, camera, s.from.add(s.dir.scale(far)), up, other, s.dir, r, Style.alpha(0xFFFFFFFF, 0.55F * (1 - t)));
			}
		}
	}

	private static void cone(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 x, Vec3 y, Vec3 dir, double r, int color) {
		int parts = 22;
		for (int i = 0; i < parts; i++) {
			double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
			Vec3 pa = x.scale(Math.cos(a)).add(y.scale(Math.sin(a))), pb = x.scale(Math.cos(b)).add(y.scale(Math.sin(b)));
			World3D.glow(pose, out, camera, at.add(pa.scale(r)), at.add(pb.scale(r)), at.add(pb.scale(r * 0.75)).subtract(dir.scale(0.8)), at.add(pa.scale(r * 0.75)).subtract(dir.scale(0.8)), color, Style.alpha(color, 0));
		}
	}

	/** Bands of wind that wind their way up around a middle, wider at the top. */
	static void whirl(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 foot, float strong, float turn, float wide, float high, int color) {
		if (strong <= 0.01F) return;
		for (int band = 0; band < 7; band++) {
			double start = turn * (1 + band % 3 * 0.25) + band * 0.9, base = high * (band + 0.4) / 7;
			Vec3 before = null, beforeUp = null;
			for (int i = 0; i <= 14; i++) {
				double a = start - i * 0.21, y = base + Math.sin(a * 0.7 + band) * 0.16 + i * 0.03, r = wide * (0.42 + 0.58 * y / high) * strong;
				Vec3 at = foot.add(Math.cos(a) * r, y, Math.sin(a) * r), up = at.add(0, 0.13 + 0.12 * Math.sin(Math.PI * i / 14), 0);
				float fade = strong * (float) Math.sin(Math.PI * Math.min(1, (14 - i) / 10F) / 2) * Math.min(1, i / 2F) * 0.6F;
				if (before != null) World3D.glow(pose, out, camera, before, at, up, beforeUp, Style.alpha(color, fade * 0.35F), Style.alpha(color, fade));
				before = at;
				beforeUp = up;
			}
		}
	}
}
