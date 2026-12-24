package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What an arrow that hunts leaves behind: a band of light, stars along the way and a flash in everybody it goes through. */
final class HomingView {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final int LASTS = 16, FLASH = 7;
	private static final List<Piece> PIECES = new ArrayList<>();
	private static final List<Flash> FLASHES = new ArrayList<>();

	/** Head and tail have their own age, so that the band fades smoothly. */
	private record Piece(Vec3 from, Vec3 to, float start, float end) {
	}

	private record Flash(Vec3 at, float since) {
	}

	private HomingView() {
	}

	static void clear() {
		PIECES.clear();
		FLASHES.clear();
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (what.equals("homing_hit")) {
			FLASHES.add(new Flash(at, now));
			return true;
		}
		if (!what.equals("homing_trail")) return false;
		var list = tag.getListOrEmpty("path");
		List<Vec3> path = new ArrayList<>();
		for (int i = 0; i + 2 < list.size(); i += 3) path.add(new Vec3(list.getDoubleOr(i, 0), list.getDoubleOr(i + 1, 0), list.getDoubleOr(i + 2, 0)));
		for (int i = 1; i < path.size(); i++) {
			Vec3 a = path.get(i - 1), b = path.get(i);
			if (a.distanceToSqr(b) < 1.0E-6) continue;
			PIECES.add(new Piece(a, b, now - 1 + (i - 1F) / (path.size() - 1), now - 1 + (float) i / (path.size() - 1)));
			stars(a, b);
		}
		return true;
	}

	private static void stars(Vec3 a, Vec3 b) {
		double far = a.distanceTo(b);
		Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
		int count = Math.max(1, (int) Math.round(far / 0.28));
		for (int i = 0; i < count; i++) {
			Vec3 p = a.lerp(b, (i + RANDOM.nextDouble() * 0.5) / count);
			// Right in front of the eyes a star would be as big as a house.
			if (p.distanceToSqr(eye) < 25) continue;
			var star = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, RANDOM.nextGaussian() * 0.006, RANDOM.nextGaussian() * 0.006, RANDOM.nextGaussian() * 0.006);
			if (star != null) star.setLifetime(16 + RANDOM.nextInt(14));
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		PIECES.removeIf(p -> now - p.end > LASTS || now < p.start - 5);
		FLASHES.removeIf(f -> now - f.since > FLASH || now < f.since - 5);
		for (Piece p : PIECES) {
			float a = Math.clamp(1 - (now - p.start) / LASTS, 0, 1) * near(p.from, camera), b = Math.clamp(1 - (now - p.end) / LASTS, 0, 1) * near(p.to, camera);
			band(pose, out, camera, p, 0.34, colour(0.42F * a * a, 0xC86BFF), colour(0.42F * b * b, 0xC86BFF));
			band(pose, out, camera, p, 0.09, colour(0.95F * a, 0xFFE9FF), colour(0.95F * b, 0xFFE9FF));
		}
		for (Flash f : FLASHES) {
			float t = Math.clamp((now - f.since) / FLASH, 0, 1), left = (1 - t) * (1 - t);
			World3D.flare(pose, out, camera, f.at, 0.5F + 1.3F * (1 - left), colour(0.9F * left, 0xFFF2FF), colour(0, 0xC86BFF));
		}
	}

	private static float near(Vec3 at, Vec3 camera) {
		return Math.clamp((float) (at.distanceTo(camera) - 1) / 4, 0, 1);
	}

	/** Turned towards the eye, from wherever one looks. */
	private static void band(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Piece p, double width, int from, int to) {
		Vec3 side = p.to.subtract(p.from).cross(p.from.subtract(camera));
		if (side.lengthSqr() < 1.0E-8) return;
		side = side.normalize().scale(width / 2);
		int fromEdge = from & 0xFFFFFF, toEdge = to & 0xFFFFFF;
		// Bright in the middle, nothing at the edges.
		for (int s = -1; s <= 1; s += 2) half(pose, out, camera, p, side.scale(s), from, to, fromEdge, toEdge);
	}

	private static void half(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Piece p, Vec3 side, int from, int to, int fromEdge, int toEdge) {
		World3D.light(pose, out, camera, p.from, p.from.add(side), p.to.add(side), p.to, from, fromEdge, toEdge, to);
	}

	private static int colour(float alpha, int rgb) {
		return (int) (Math.clamp(alpha, 0, 1) * 255) << 24 | rgb;
	}
}
