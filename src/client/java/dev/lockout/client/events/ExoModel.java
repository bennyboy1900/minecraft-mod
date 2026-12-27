package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import dev.lockout.core.Tendril;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The shape of the exoskeleton: backpack, hoses with their armour, claws and drills. Everything out of boxes, like the rest of the world. */
final class ExoModel {
	/** The tiles of the texture, see tools/make_exo.py. */
	private static final int STEEL = 0, ARMOUR = 1, HOSE = 2, RING = 3, DRILL = 4, CYAN = 5, HAZARD = 6, VENT = 7, CLAW = 8, STRAP = 9, GEAR = 10, AMBER = 11, COPPER = 12, WHITE = 13, SOOT = 14, BIT = 15;
	private static final int BRIGHT = LightCoordsUtil.FULL_BRIGHT;
	private static final float PX = 1 / 16F;
	/** One armour shell every this many blocks. */
	private static final double SHELL = 0.36;

	private ExoModel() {
	}

	static RenderType type() {
		return RenderTypes.entityCutout(Lockout.id("textures/entity/exo.png"));
	}

	/** Puts boxes into place on the processor, because a single arm has dozens of them and all point somewhere else. */
	static final class Mesh {
		final PoseStack.Pose p;
		final VertexConsumer to;
		Matrix4f m = new Matrix4f();
		int light = BRIGHT;
		private final Vector3f v = new Vector3f(), n = new Vector3f();

		Mesh(PoseStack.Pose p, VertexConsumer to) {
			this.p = p;
			this.to = to;
		}

		void box(double x0, double y0, double z0, double x1, double y1, double z1, int tile) {
			box((float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, tile, tile == CYAN || tile == AMBER ? BRIGHT : light, 0xFFFFFFFF);
		}

		void lamp(double x0, double y0, double z0, double x1, double y1, double z1, int tile, float shine) {
			int c = (int) (255 * Math.clamp(0.25F + shine * 0.75F, 0, 1));
			box((float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, tile, BRIGHT, 0xFF000000 | c << 16 | c << 8 | c);
		}

		private void box(float x0, float y0, float z0, float x1, float y1, float z1, int tile, int light, int color) {
			side(tile, light, color, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
			side(tile, light, color, 0, 1, 0, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
			side(tile, light, color, 0, 0, -1, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0);
			side(tile, light, color, 0, 0, 1, x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1);
			side(tile, light, color, -1, 0, 0, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1);
			side(tile, light, color, 1, 0, 0, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0);
		}

		private void side(int tile, int light, int color, float nx, float ny, float nz, float... c) {
			m.transformDirection(n.set(nx, ny, nz)).normalize();
			float u = (tile % 8) / 8F, w = (tile / 8) / 4F, e = 0.001F;
			for (int i = 0; i < 4; i++) {
				m.transformPosition(v.set(c[i * 3] * PX, c[i * 3 + 1] * PX, c[i * 3 + 2] * PX));
				boolean right = i == 1 || i == 2, low = i < 2;
				corner(v.x, v.y, v.z, u + (right ? 1 / 8F - e : e), w + (low ? 1 / 4F - e : e), light, color);
			}
		}

		private void corner(float x, float y, float z, float u, float w, int light, int color) {
			to.addVertex(p, x, y, z).setColor(color).setUv(u, w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n.x, n.y, n.z);
		}
	}

	// ------------------------------------------------------------------ backpack

	/** Where an arm leaves the backpack and the way it goes there, in the pixels of the body. */
	static Vector3f port(int arm) {
		return new Vector3f(arm % 2 == 0 ? -4.9F : 4.9F, 0.9F + arm / 2 * 2.75F, 4.7F);
	}

	static Vector3f way(int arm) {
		int row = arm / 2;
		return new Vector3f(arm % 2 == 0 ? -0.75F : 0.75F, new float[]{-0.7F, -0.25F, 0.15F, 0.5F}[row], 0.5F).normalize();
	}

	/**
	 * On the back of a player, in the pixels of their body: y goes down, z to the back.
	 *
	 * @param open  0 for arms and hatches shut, 1 for ready
	 * @param work  how much there is to do, which makes the reactor faster
	 * @param alarm 0 for cyan light, 1 for the amber one of a fight
	 * @param thick how much armour is between the straps and the body
	 */
	static void pack(Mesh g, float time, float open, float turn, float work, boolean alarm, float thick) {
		int lamp = alarm ? AMBER : CYAN;
		float pulse = 0.65F + 0.35F * Mth.sin(time * 0.16F);
		// What holds it: two straps over the shoulders, a belt, and a buckle on the chest.
		float t = thick;
		for (int s = -1; s <= 1; s += 2) {
			double a = s < 0 ? -3.5 : 2.1;
			g.box(a, -0.35 - t, -2.45 - t, a + 1.4, 9.8, -2.05 - t, STRAP);
			g.box(a, -0.4 - t, -2.45 - t, a + 1.4, 0, 3, STRAP);
			g.box(a - 0.15, 1.2, -2.7 - t, a + 1.55, 2.6, -2.3 - t, COPPER);
		}
		g.box(-4.2 - t, 9.3, -2.4 - t, 4.2 + t, 10.7, 2.8, STRAP);
		g.box(-1.3, 9, -2.85 - t, 1.3, 11, -2.3 - t, STEEL);
		g.box(-2.2, 3.4, -2.55 - t, 2.2, 4.3, -2.1 - t, STEEL);
		g.box(-1.15, 2.7, -2.95 - t, 1.15, 5, -2.35 - t, COPPER);
		g.lamp(-0.55, 3.3, -3.1 - t, 0.55, 4.4, -2.9 - t, lamp, pulse);
		// Frame and hull.
		g.box(-3.7, 0.2, 2, 3.7, 11.2, 2.9, STEEL);
		g.box(-2.9, -0.2, 2.9, 2.9, 10.4, 6.1, ARMOUR);
		g.box(-3.3, -1.3, 2.6, 3.3, 0.7, 6.5, WHITE);
		g.box(-2.3, -1.9, 3.1, 2.3, -1.3, 5.9, STEEL);
		g.box(-1.7, -2, 3.7, 1.7, -1.85, 5.3, VENT);
		g.box(-2.1, 8.7, 6.05, 2.1, 10.2, 6.35, VENT);
		g.box(-2.9, 7.7, 6.05, 2.9, 8.2, 6.3, COPPER);
		// Two columns with a hatch for every arm.
		for (int s = -1; s <= 1; s += 2) {
			g.box(s < 0 ? -4.6 : 2.9, -0.5, 3.1, s < 0 ? -2.9 : 4.6, 10.4, 6.3, STEEL);
			g.box(s < 0 ? -4.2 : 3.2, 10.4, 3.6, s < 0 ? -3.2 : 4.2, 11.4, 5.6, HAZARD);
			g.box(s < 0 ? -2.6 : 1.1, 10.4, 3.5, s < 0 ? -1.1 : 2.6, 12, 5.4, COPPER);
			g.lamp(s < 0 ? -2.3 : 1.4, 11.9, 3.8, s < 0 ? -1.4 : 2.3, 12.15, 5.1, AMBER, 0.3F + work * 0.7F);
			// Cooling fins.
			for (int i = 0; i < 3; i++) g.box(s < 0 ? -2.5 : 1.6, 0.2 + i * 0.75, 6.05, s < 0 ? -1.6 : 2.5, 0.6 + i * 0.75, 6.75, RING);
		}
		Matrix4f all = g.m;
		for (int i = 0; i < 8; i++) {
			Vector3f at = port(i);
			float s = Math.signum(at.x);
			g.m = new Matrix4f(all).translate(at.x * PX, at.y * PX, at.z * PX);
			g.box(-0.55, -1.15, -1.15, 0.55, 1.15, 1.15, COPPER);
			g.box(s * 0.5 - 0.2, -0.85, -0.85, s * 0.5 + 0.2, 0.85, 0.85, SOOT);
			g.lamp(-0.6, -1.3, 1.1, 0.6, -0.95, 1.35, lamp, open > 0.5F ? pulse : 0);
			// The lid folds up on its hinge.
			g.m.translate(s * 0.6F * PX, -1.1F * PX, 0).rotateZ(-s * open * 2.1F);
			g.box(s < 0 ? -0.35 : 0, 0, -1.1, s < 0 ? 0 : 0.35, 2.2, 1.1, ARMOUR);
		}
		// The reactor: a bright core between two rings that turn against each other.
		g.m = new Matrix4f(all).translate(0, 4.7F * PX, 6.1F * PX);
		g.box(-2, -2, -0.1, 2, 2, 0.35, STEEL);
		Matrix4f core = g.m;
		for (int k = 0; k < 2; k++) {
			double r = k == 0 ? 1.75 : 1.2, w = 0.42, z = 0.35 + k * 0.25;
			g.m = new Matrix4f(core).rotateZ((k == 0 ? turn : -turn * 1.6F) + k * 0.6F);
			for (int q = 0; q < 4; q++) {
				g.box(-r + 0.15, r - w, z - 0.1, r - 0.45, r, z + 0.35, k == 0 ? COPPER : RING);
				g.m.rotateZ((float) Math.PI / 2);
			}
		}
		g.m = new Matrix4f(core).rotateZ(turn * 0.5F);
		float r = 0.62F + 0.14F * pulse + work * 0.12F;
		g.lamp(-r, -r, 0.2, r, r, 0.85, lamp, 0.8F + 0.2F * pulse);
		g.m = all;
		// Light runs up the spine.
		for (int i = 0; i < 4; i++) g.lamp(-0.3, 1.8 - i * 0.62, 6.05, 0.3, 2.2 - i * 0.62, 6.4, lamp, (float) Math.pow(0.5 + 0.5 * Math.sin(time * 0.22 - i * 1.1), 3));
		// Two short aerials.
		g.box(-2.9, -3.6, 5.4, -2.6, -1.3, 5.7, STEEL);
		g.lamp(-3, -3.9, 5.3, -2.5, -3.5, 5.8, AMBER, (int) (time / 9) % 3 == 0 ? 1 : 0);
		g.box(2.6, -2.7, 5.4, 2.9, -1.3, 5.7, STEEL);
	}

	// ------------------------------------------------------------------ arms

	/** A clean line through the joints of an arm, with a direction and an upper side at every place. */
	static final class Line {
		private static final int N = (Tendril.JOINTS - 1) * 3 + 1;
		final Vec3[] at = new Vec3[N], ahead = new Vec3[N], up = new Vec3[N];
		final double[] far = new double[N];

		Line(Tendril t, Vec3 from) {
			Vec3[] j = new Vec3[Tendril.JOINTS];
			for (int i = 0; i < j.length; i++) j[i] = new Vec3(t.x(i) - from.x, t.y(i) - from.y, t.z(i) - from.z);
			for (int i = 0; i < N; i++) {
				int a = Math.min(i / 3, j.length - 2);
				double u = i / 3.0 - a;
				Vec3 p1 = j[a], p2 = j[a + 1], p0 = a == 0 ? p1.scale(2).subtract(p2) : j[a - 1], p3 = a + 2 < j.length ? j[a + 2] : p2.scale(2).subtract(p1);
				at[i] = p1.scale(2).add(p2.subtract(p0).scale(u)).add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(u * u)).add(p1.scale(3).subtract(p0).subtract(p2.scale(3)).add(p3).scale(u * u * u)).scale(0.5);
				far[i] = i == 0 ? 0 : far[i - 1] + at[i].distanceTo(at[i - 1]);
			}
			Vec3 last = new Vec3(0, 1, 0);
			for (int i = 0; i < N; i++) {
				Vec3 d = at[Math.min(N - 1, i + 1)].subtract(at[Math.max(0, i - 1)]);
				ahead[i] = d.lengthSqr() < 1e-10 ? i == 0 ? new Vec3(0, 1, 0) : ahead[i - 1] : d.normalize();
				Vec3 u = last.subtract(ahead[i].scale(last.dot(ahead[i])));
				if (u.lengthSqr() < 1e-4) u = ahead[i].cross(Math.abs(ahead[i].x) < 0.7 ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1));
				up[i] = last = u.normalize();
			}
		}

		double length() {
			return far[N - 1];
		}

		/** The place this far from the shoulder: x to the side, y along the arm, z up. */
		Matrix4f frame(double way) {
			int i = 1;
			while (i < N - 1 && far[i] < way) i++;
			double u = Math.clamp((way - far[i - 1]) / Math.max(1e-6, far[i] - far[i - 1]), 0, 1);
			return basis(at[i - 1].lerp(at[i], u), ahead[i - 1].lerp(ahead[i], u).normalize(), up[i - 1].lerp(up[i], u));
		}
	}

	/** A place that points along y, with z as close to the given side as possible. */
	static Matrix4f basis(Vec3 at, Vec3 y, Vec3 z) {
		Vec3 x = y.cross(z);
		if (x.lengthSqr() < 1e-6) x = y.cross(Math.abs(y.x) < 0.7 ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1));
		x = x.normalize();
		z = x.cross(y);
		return new Matrix4f((float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0, (float) z.x, (float) z.y, (float) z.z, 0, (float) at.x, (float) at.y, (float) at.z, 1);
	}

	/**
	 * @param lights at the shoulder, in the middle and at the hand
	 * @param size   0 for an arm that is not there
	 * @param effort 0 to 1, makes the pulses of light brighter
	 */
	static void hose(Mesh g, Line line, int[] lights, float size, float time, float effort, boolean alarm) {
		double whole = line.length();
		if (whole < 0.05 || size <= 0.01F) return;
		// The hose itself. The corners of one piece are those of the next, so there is never a gap.
		Vector3f[] old = null;
		Vector3f n = new Vector3f();
		for (int i = 0; i < Line.N; i++) {
			float t = (float) (line.far[i] / whole), r = (1.05F - 0.3F * t) * PX * size;
			Matrix4f m = basis(line.at[i], line.ahead[i], line.up[i]);
			Vector3f[] now = new Vector3f[4];
			for (int k = 0; k < 4; k++) now[k] = m.transformPosition(new Vector3f(k == 0 || k == 3 ? -r : r, 0, k < 2 ? -r : r));
			if (old != null) {
				int light = light(lights, t);
				float u = HOSE / 8F, w0 = (float) (line.far[i - 1] * 1.6 % 1), w1 = w0 + (float) Math.min(1 - w0, (line.far[i] - line.far[i - 1]) * 1.6);
				for (int k = 0; k < 4; k++) {
					int l = (k + 1) % 4;
					m.transformDirection(n.set(k == 1 ? 1 : k == 3 ? -1 : 0, 0, k == 0 ? -1 : k == 2 ? 1 : 0));
					g.n.set(n);
					g.corner(old[k].x, old[k].y, old[k].z, u + 0.002F, w0 / 4, light, 0xFFFFFFFF);
					g.corner(old[l].x, old[l].y, old[l].z, u + 0.123F, w0 / 4, light, 0xFFFFFFFF);
					g.corner(now[l].x, now[l].y, now[l].z, u + 0.123F, w1 / 4 - 0.001F, light, 0xFFFFFFFF);
					g.corner(now[k].x, now[k].y, now[k].z, u + 0.002F, w1 / 4 - 0.001F, light, 0xFFFFFFFF);
				}
			}
			old = now;
		}
		// Shells sit at a fixed distance from the hand. An arm that gets longer pushes new ones out of the backpack.
		int count = 0;
		for (double back = 0.2; back < whole - 0.02; back += SHELL, count++) {
			double at = whole - back;
			float t = (float) (at / whole), s = size * (1.12F - 0.27F * t) * (float) Math.min(1, at / 0.25);
			g.m = line.frame(at).scale(s);
			g.light = light(lights, t);
			boolean big = count % 4 == 3;
			double l = big ? 1.5 : 1.95;
			g.box(-1.35, -l, -1.35, 1.35, l, 1.35, big ? COPPER : STEEL);
			g.box(-1.05, -l + 0.35, 1.2, 1.05, l - 0.35, 1.85, big ? WHITE : ARMOUR);
			if (!big) {
				g.box(-1.6, l - 0.5, -1.6, 1.6, l + 0.15, 1.6, RING);
				continue;
			}
			float run = (float) Math.pow(0.5 + 0.5 * Math.sin(time * 0.3 - at * 1.7), 4);
			g.lamp(-1.5, -0.35, -0.7, 1.5, 0.35, 0.7, alarm ? AMBER : CYAN, 0.15F + run * (0.5F + effort * 0.5F));
		}
	}

	private static int light(int[] lights, float t) {
		int a = t < 0.5F ? lights[0] : lights[1], b = t < 0.5F ? lights[1] : lights[2];
		float u = t < 0.5F ? t * 2 : t * 2 - 1;
		return LightCoordsUtil.pack(Math.round(Mth.lerp(u, LightCoordsUtil.block(a), LightCoordsUtil.block(b))), Math.round(Mth.lerp(u, LightCoordsUtil.sky(a), LightCoordsUtil.sky(b))));
	}

	/** The joint every tool sits on. */
	private static void wrist(Mesh g, boolean alarm) {
		g.box(-1.25, -1.5, -1.25, 1.25, 0.6, 1.25, STEEL);
		g.box(-1.6, -0.6, -1.6, 1.6, 0, 1.6, COPPER);
		g.lamp(-1.35, -1, -1.35, 1.35, -0.75, 1.35, alarm ? AMBER : CYAN, 0.8F);
	}

	/** @param open 0 for a fist, 1 for fingers wide apart */
	static void claw(Mesh g, Matrix4f hand, float size, float open, float turn, boolean alarm) {
		if (size <= 0.01F) return;
		Matrix4f all = g.m = new Matrix4f(hand).scale(size * 1.15F);
		wrist(g, alarm);
		all.rotateY(turn);
		g.box(-1.55, 0.5, -1.55, 1.55, 1.7, 1.55, ARMOUR);
		g.lamp(-0.6, 1.6, -0.6, 0.6, 1.95, 0.6, alarm ? AMBER : CYAN, 0.5F + 0.5F * open);
		for (int i = 0; i < 3; i++) {
			g.m = new Matrix4f(all).rotateY(i * Mth.TWO_PI / 3).translate(0, 1.2F * PX, 1.35F * PX).rotateX(0.12F + open * 0.95F);
			g.box(-0.75, -0.55, -0.55, 0.75, 0.55, 0.55, RING);
			g.box(-0.55, 0.2, -0.35, 0.55, 2.9, 0.45, CLAW);
			g.box(-0.2, 0.4, 0.4, 0.2, 2.5, 0.75, STEEL);
			g.m.translate(0, 2.8F * PX, 0).rotateX(-0.75F - open * 0.45F);
			g.box(-0.65, -0.4, -0.45, 0.65, 0.4, 0.5, RING);
			g.box(-0.5, 0.1, -0.3, 0.5, 1.7, 0.35, CLAW);
			g.m.translate(0, 1.6F * PX, 0).rotateX(-0.4F);
			g.box(-0.32, 0, -0.2, 0.32, 1.3, 0.25, STEEL);
		}
	}

	/** A cone of plates, each a little further round than the one before, so that it winds itself into the stone. */
	static void drill(Mesh g, Matrix4f hand, float size, float turn, boolean alarm) {
		if (size <= 0.01F) return;
		Matrix4f all = g.m = new Matrix4f(hand).scale(size * 1.25F);
		wrist(g, alarm);
		g.box(-1.75, 0.1, -1.75, 1.75, 1.1, 1.75, HAZARD);
		all.rotateY(turn);
		for (int i = 0; i < 7; i++) {
			double r = 3.3 - i * 0.45, y = 1.1 + i * 0.85;
			g.m = new Matrix4f(all).rotateY(i * 0.42F);
			g.box(-r, y, -r, r, y + 0.55, r, i % 2 == 0 ? DRILL : RING);
			g.box(-r * 0.75, y + 0.55, -r * 0.75, r * 0.75, y + 0.85, r * 0.75, SOOT);
		}
		g.m = new Matrix4f(all).rotateY(3);
		g.box(-0.42, 7.05, -0.42, 0.42, 8.1, 0.42, BIT);
		g.m.rotateY(0.8F);
		g.lamp(-0.2, 8, -0.2, 0.2, 8.7, 0.2, CYAN, 1);
	}
}
