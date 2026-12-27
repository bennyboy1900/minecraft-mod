package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.SkyLight;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Soft clouds for those who fly. They are only a picture, always at the same places, so that everybody passes the same ones. */
final class SkyClouds {
	private static final int CELL = 46, REACH = 5, LOW = 150, HIGH = 420;
	private static final double FAR = CELL * (REACH - 0.6);

	private record Puff(Vec3 at, double far, double wide, int picture, float alpha, float bright) {
	}

	private static float inside;

	private SkyClouds() {
	}

	/** 0 to 1: how deep the camera is in a cloud. */
	static float inside() {
		return inside;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float shown, ClientLevel level) {
		inside = 0;
		if (shown < 0.02F || level.dimension() != Level.OVERWORLD) return;
		List<Puff> puffs = new ArrayList<>();
		int cx = Mth.floor(camera.x / CELL), cy = Mth.floor(camera.y / CELL), cz = Mth.floor(camera.z / CELL);
		for (int x = cx - REACH; x <= cx + REACH; x++) for (int y = Math.max(LOW / CELL, cy - 3); y <= Math.min(HIGH / CELL, cy + 3); y++) for (int z = cz - REACH; z <= cz + REACH; z++) {
			RandomSource r = RandomSource.create(x * 341873128712L + y * 9871236541L + z * 132897987541L);
			r.nextInt();
			// Whole fields of them and wide gaps in between.
			double field = Math.sin(x * 0.55 + y) + Math.cos(z * 0.47 - y * 0.6) + Math.sin((x + z) * 0.21);
			if (r.nextDouble() > 0.15 + field * 0.1) continue;
			Vec3 middle = new Vec3((x + r.nextDouble()) * CELL, (y + r.nextDouble()) * CELL, (z + r.nextDouble()) * CELL);
			int count = 2 + r.nextInt(3);
			for (int i = 0; i < count; i++) {
				Vec3 at = middle.add(r.nextGaussian() * 13, r.nextGaussian() * 3.5, r.nextGaussian() * 13);
				double wide = 13 + r.nextDouble() * 19, far = at.distanceTo(camera);
				int picture = r.nextInt(16);
				inside = Math.max(inside, (float) Math.min(1, 1.3 - far / (wide * 0.75)));
				// They come out of the distance, and right in front of the lens they are thin.
				float alpha = shown * (float) (Math.clamp((FAR - far) / 60, 0, 1) * Math.clamp((far - 4) / (wide * 1.1), 0, 1));
				if (alpha > 0.01F) puffs.add(new Puff(at, far, wide, picture, alpha * 0.9F, 0.9F + 0.1F * r.nextFloat()));
			}
		}
		puffs.sort(Comparator.comparingDouble(p -> -p.far));
		float day = Math.clamp((15 - level.getSkyDarken()) / 15F, 0.12F, 1) * (1 - 0.35F * level.getRainLevel(1));
		SkyLight.CLOUD.draw(pose, out, camera, 9, to -> {
			for (Puff p : puffs) {
				Vec3 look = p.at.subtract(camera).normalize(), right = look.cross(new Vec3(0, 1, 0));
				right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
				Vec3 up = right.cross(look).scale(p.wide * 0.8);
				right = right.scale(p.wide);
				float u = (p.picture & 3) / 4F, v = (p.picture >> 2 & 1) / 2F, edge = 0.002F, left = u + edge, end = u + 0.25F - edge;
				// Half of them the other way round.
				if (p.picture > 7) {
					float swap = left;
					left = end;
					end = swap;
				}
				int grey = Math.clamp((int) (255 * day * p.bright), 0, 255), c = Style.alpha(0xFF000000 | grey << 16 | grey << 8 | Math.min(255, grey + 4), p.alpha);
				to.quad(p.at.subtract(right).subtract(up), p.at.subtract(right).add(up), p.at.add(right).add(up), p.at.add(right).subtract(up), left, v + 0.5F - edge, end, v + edge, c, c);
			}
		});
	}
}
