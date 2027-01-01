package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A present: wrapped in paper with a pattern, a lid, a ribbon all around and a big bow on top. */
final class PresentView {
	private static final int[][] PAPER = {{0xFFD8342F, 0xFFF3D9C6, 0xFFF2C14E}, {0xFF2F9E57, 0xFFE8F4D9, 0xFFE0413A}, {0xFF3B7FD9, 0xFFDDEBFA, 0xFFF4F6FA}, {0xFF8A4FC7, 0xFFF3C6E8, 0xFFF2C14E}};
	/** One pixel of the paper. */
	private static final double PIXEL = 1 / 16.0;

	private PresentView() {
	}

	/** @param jump blocks above the ground, one of them cannot wait */
	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float jump, float tilt) {
		int look = Math.floorMod(Mth.floor(at.x) * 7 + Mth.floor(at.z) * 3, 4), shape = Math.floorMod(Mth.floor(at.x) * 5 + Mth.floor(at.z) * 11, 3);
		double wide = (shape == 0 ? 12 : shape == 1 ? 14 : 10) * PIXEL, high = (shape == 0 ? 9 : shape == 1 ? 6 : 12) * PIXEL;
		World3D.shadow(pose, out, camera, at.add(0, 0.03, 0), wide * 0.95, 0.5F);
		float day = (World3D.tone(at.add(0, 0.6, 0), 0xFFFFFFFF) & 255) / 255F;
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y + jump, at.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(look * 23 + shape * 40));
		pose.rotate(Axis.ZP.rotationDegrees(tilt));
		out.submitCustomGeometry(pose, World3D.solid(), (p, buffer) -> {
			Box b = new Box(p, buffer, day);
			int[] c = PAPER[look];
			double lid = 3 * PIXEL, r = wide / 2, band = 1.5 * PIXEL, off = 0.25 * PIXEL;
			b.box(0, high / 2, 0, r, high / 2, r, c[0]);
			b.pattern(r, high, look, c[1]);
			b.box(0, high + lid / 2, 0, r + 0.5 * PIXEL, lid / 2, r + 0.5 * PIXEL, Style.mix(c[0], 0xFFFFFFFF, 0.08F));
			double top = high + lid;
			b.box(0, high / 2, 0, r + off, high / 2, band, c[2]);
			b.box(0, high / 2, 0, band, high / 2, r + off, c[2]);
			b.box(0, high + lid / 2, 0, r + 0.5 * PIXEL + off, lid / 2 + off, band, c[2]);
			b.box(0, high + lid / 2, 0, band, lid / 2 + off, r + 0.5 * PIXEL + off, c[2]);
			for (int i = 0; i < 4; i++) b.loop(top + off, Math.PI / 4 + i * Math.PI / 2, 5.2 * PIXEL, 3.4 * PIXEL, 1.4 * PIXEL, c[2]);
			for (int i = 0; i < 2; i++) b.tail(top + off, i * Math.PI + 0.35, 6 * PIXEL, 1.1 * PIXEL, c[2]);
			b.box(0, top + 1.2 * PIXEL, 0, 1.3 * PIXEL, 1.1 * PIXEL, 1.3 * PIXEL, Style.mix(c[2], 0xFFFFFFFF, 0.18F));
		});
		pose.popPose();
	}

	private record Box(PoseStack.Pose p, VertexConsumer buffer, float day) {
		private void quad(Vec3 middle, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float light) {
			World3D.outside(p, buffer, middle, a, b, c, d, Style.mix(0xFF000000, color, light * day));
		}

		/** @param rx half of its size */
		void box(double x, double y, double z, double rx, double ry, double rz, int color) {
			Vec3 m = new Vec3(x, y, z);
			Vec3[] v = new Vec3[8];
			for (int i = 0; i < 8; i++) v[i] = m.add((i & 1) == 0 ? -rx : rx, (i & 2) == 0 ? -ry : ry, (i & 4) == 0 ? -rz : rz);
			quad(m, v[2], v[3], v[7], v[6], color, 1);
			quad(m, v[0], v[1], v[3], v[2], color, 0.82F);
			quad(m, v[4], v[5], v[7], v[6], color, 0.82F);
			quad(m, v[0], v[2], v[6], v[4], color, 0.66F);
			quad(m, v[1], v[3], v[7], v[5], color, 0.66F);
		}

		/** Dots, stripes, little stars or checks, in whole pixels on all four sides. */
		void pattern(double r, double high, int kind, int color) {
			int across = (int) Math.round(r * 2 / PIXEL), up = (int) Math.round(high / PIXEL);
			for (int i = 0; i < across; i++) for (int j = 0; j < up; j++) {
				int k = Math.min(i, across - 1 - i);
				boolean on = switch (kind) {
					case 0 -> k % 4 == 1 && (j + k / 4 * 2) % 4 == 1;
					case 1 -> (i + j) % 5 == 0;
					case 2 -> k % 5 == 2 && j % 5 == 2 || k % 5 == 1 && j % 5 == 2 || k % 5 == 3 && j % 5 == 2 || k % 5 == 2 && (j % 5 == 1 || j % 5 == 3);
					default -> k % 3 == 0;
				};
				if (!on) continue;
				double a = -r + i * PIXEL, b = a + PIXEL, lo = j * PIXEL, hi = lo + PIXEL, o = r + 0.004;
				for (int side = 0; side < 4; side++) {
					Vec3 n = side < 2 ? new Vec3(0, 0, side == 0 ? 1 : -1) : new Vec3(side == 2 ? 1 : -1, 0, 0), t = new Vec3(n.z, 0, n.x);
					Vec3 m = n.scale(o);
					quad(Vec3.ZERO.add(0, lo, 0), m.add(t.scale(a)).add(0, lo, 0), m.add(t.scale(b)).add(0, lo, 0), m.add(t.scale(b)).add(0, hi, 0), m.add(t.scale(a)).add(0, hi, 0), color, side < 2 ? 0.86F : 0.7F);
				}
			}
		}

		/** A band bent into a loop that stands up from the middle. */
		void loop(double y, double turn, double length, double high, double half, int color) {
			Vec3 way = new Vec3(Math.cos(turn), 0, Math.sin(turn)), side = new Vec3(-way.z, 0, way.x);
			int parts = 10;
			for (int i = 0; i < parts; i++) {
				Vec3 a = bow(way, i / (double) parts, length, high).add(0, y, 0), b = bow(way, (i + 1) / (double) parts, length, high).add(0, y, 0);
				double wa = half * (0.5 + 0.5 * Math.sin(Math.PI * i / parts)), wb = half * (0.5 + 0.5 * Math.sin(Math.PI * (i + 1) / parts));
				both(a.add(side.scale(wa)), a.subtract(side.scale(wa)), b.subtract(side.scale(wb)), b.add(side.scale(wb)), way.scale(length * 0.55).add(0, y + high * 0.45, 0), color);
			}
		}

		private static Vec3 bow(Vec3 way, double t, double length, double high) {
			double a = Math.PI * 2 * t, out = (1 - Math.cos(a)) / 2, up = Math.max(0, Math.sin(a) * 0.55 + 0.45 * out);
			return way.scale(length * out).add(0, high * up, 0);
		}

		/** The end of the ribbon, falls over the lid. */
		void tail(double y, double turn, double length, double half, int color) {
			Vec3 way = new Vec3(Math.cos(turn), 0, Math.sin(turn)), side = new Vec3(-way.z, 0, way.x).scale(half);
			int parts = 5;
			for (int i = 0; i < parts; i++) {
				double s = i / (double) parts, e = (i + 1) / (double) parts;
				Vec3 a = way.scale(length * s).add(0, y + 0.07 * Math.sin(s * Math.PI * 1.6) + 0.012, 0), b = way.scale(length * e).add(0, y + 0.07 * Math.sin(e * Math.PI * 1.6) + 0.012, 0);
				both(a.add(side), a.subtract(side), b.subtract(side), b.add(side), a.add(0, -1, 0), color);
			}
		}

		/** Thin things are seen from both sides, the inside is darker. */
		private void both(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 inside, int color) {
			Vec3 middle = a.add(c).scale(0.5), n = middle.subtract(inside).normalize();
			float light = (float) Math.clamp(0.78 + 0.24 * n.y, 0.55, 1);
			quad(inside, a, b, c, d, color, light);
			Vec3 away = middle.add(middle.subtract(inside)), in = inside.subtract(middle).normalize().scale(0.003);
			quad(away, a.add(in), b.add(in), c.add(in), d.add(in), color, light * 0.62F);
		}
	}
}
