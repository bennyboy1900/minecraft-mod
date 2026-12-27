package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.Style;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Two swept wings with an engine each, folded on the back until they are needed. In pixels of the body: x to the side,
 * y towards the head, z out of the back.
 */
public final class JetWings {
	private static final int WHITE = 0xE9EDF2, PALE = 0xD3DAE3, GREY = 0x8C96A3, DARK = 0x353B45, BLACK = 0x15181D;
	/** Where the engines sit. */
	private static final float SIDE = 5.4F, BACK = 4.3F, NOZZLE = 9.4F;

	/** One cut through a wing: how far out, where it begins and ends, how thick it is, and how far it is lifted. */
	private record Cut(float x, float front, float back, float thick, float lift) {
		Cut to(Cut o, float t) {
			return new Cut(Mth.lerp(t, x, o.x), Mth.lerp(t, front, o.front), Mth.lerp(t, back, o.back), Mth.lerp(t, thick, o.thick), Mth.lerp(t, lift, o.lift));
		}
	}

	private static final Cut ROOT = new Cut(0, 20.6F, 11.2F, 1.15F, 0), KINK = new Cut(6.2F, 16.6F, 9.8F, 0.75F, 0.25F), TIP = new Cut(15.5F, 9.4F, 5.6F, 0.28F, 1.5F);

	private final PoseStack.Pose pose;
	private final VertexConsumer to;
	private final int light;
	private Matrix4f at = new Matrix4f();

	private JetWings(PoseStack.Pose pose, VertexConsumer to, int light) {
		this.pose = pose;
		this.to = to;
		this.light = light;
	}

	/** Middle of the nozzle, for the fire. */
	public static Vector3f nozzle(int side, float open) {
		return new Vector3f(side * Mth.lerp(slide(open), 2.4F, SIDE), NOZZLE, BACK);
	}

	/** End of a wing, for the vapour that hangs on it. */
	public static Vector3f tip(int side) {
		return new Vector3f(side * (SIDE + 1.6F + TIP.x), TIP.back, BACK + TIP.lift);
	}

	private static float slide(float open) {
		return Style.easeInOut(Math.min(1, open * 2.6F));
	}

	/**
	 * @param open 0 folded on the back, 1 ready
	 * @param bank -1 to 1, moves the flaps
	 * @param heat how much the engines glow
	 */
	public static void draw(PoseStack.Pose pose, VertexConsumer to, float open, float bank, float heat, int color, int light) {
		JetWings w = new JetWings(pose, to, light);
		w.pack(color);
		for (int s = -1; s <= 1; s += 2) w.half(s, open, bank, heat, color);
	}

	private void pack(int color) {
		at = new Matrix4f();
		// A slim spine, higher at the shoulders.
		prism(new float[][]{{-2.1F, 23, 2}, {2.1F, 23, 2}, {1.5F, 22.4F, 4.3F}, {-1.5F, 22.4F, 4.3F}}, new float[][]{{-1.4F, 12.4F, 2}, {1.4F, 12.4F, 2}, {0.9F, 13, 3.1F}, {-0.9F, 13, 3.1F}}, DARK, light);
		prism(new float[][]{{-0.35F, 22, 4.2F}, {0.35F, 22, 4.2F}, {0.3F, 21.9F, 4.5F}, {-0.3F, 21.9F, 4.5F}}, new float[][]{{-0.3F, 13.6F, 3.1F}, {0.3F, 13.6F, 3.1F}, {0.25F, 13.7F, 3.4F}, {-0.25F, 13.7F, 3.4F}}, color, LightCoordsUtil.FULL_BRIGHT);
	}

	private void half(int s, float open, float bank, float heat, int color) {
		float out = slide(open), first = Style.easeBack(Math.clamp(open * 2.2F - 0.5F, 0, 1)), second = Style.easeBack(Math.clamp(open * 2.2F - 1.1F, 0, 1));
		float x = Mth.lerp(out, 2.4F, SIDE);
		// The arm between the spine and the engine.
		at = new Matrix4f();
		prism(new float[][]{{s * 1.2F, 20.5F, 2.7F}, {s * 1.2F, 20.5F, 3.9F}, {s * x, 19.4F, BACK + 0.6F}, {s * x, 19.4F, BACK - 0.6F}}, new float[][]{{s * 1.1F, 15.5F, 2.7F}, {s * 1.1F, 15.5F, 3.7F}, {s * x, 14.8F, BACK + 0.6F}, {s * x, 14.8F, BACK - 0.6F}}, GREY, light);
		engine(s * x, heat, color);
		// The wing turns out of the back first, then its outer half swings open.
		at = new Matrix4f().translate(s * (x + 1.3F), 0, BACK).rotateY((float) Math.toRadians(-s * 82 * (1 - first)));
		if (s < 0) at.scale(-1, 1, 1);
		if (first > 0.02F || open > 0.2F) {
			panel(ROOT, KINK, 4, color, -bank * s * 0.6F);
			at.translate(KINK.x, 0, KINK.lift).rotateY((float) Math.toRadians(-158 * (1 - second))).translate(-KINK.x, 0, -KINK.lift);
			panel(KINK, TIP, 5, color, -bank * s);
			fin(color);
		}
	}

	/** A piece of the wing out of several plates with thin gaps, a dark front edge and a flap that moves. */
	private void panel(Cut from, Cut end, int plates, int color, float flap) {
		for (int i = 0; i < plates; i++) {
			Cut a = from.to(end, (i + 0.02F) / plates), b = from.to(end, (i + 0.98F) / plates);
			int top = i % 2 == 0 ? WHITE : PALE;
			float[][] p = ring(a), q = ring(b);
			// front edge, top and bottom in two halves each
			strip(p[0], p[1], q[0], q[1], DARK, light);
			strip(p[1], p[2], q[1], q[2], top, light);
			strip(p[2], p[3], q[2], q[3], i % 3 == 1 ? PALE : top, light);
			strip(p[3], p[4], q[3], q[4], GREY, light);
			strip(p[4], p[5], q[4], q[5], GREY, light);
			strip(p[5], p[0], q[5], q[0], DARK, light);
			// A line of the own colour along the hinge of the flap.
			float[] a0 = {a.x, spine(a, 0.735F), a.lift + a.thick * 0.36F}, a1 = {a.x, spine(a, 0.77F), a.lift + a.thick * 0.35F}, b0 = {b.x, spine(b, 0.735F), b.lift + b.thick * 0.36F}, b1 = {b.x, spine(b, 0.77F), b.lift + b.thick * 0.35F};
			strip(a0, a1, b0, b1, color, LightCoordsUtil.FULL_BRIGHT);
			float drop = flap * 0.9F;
			float[] ha = {a.x, spine(a, 0.8F), a.lift + a.thick * 0.24F}, ia = {a.x, spine(a, 0.8F), a.lift - a.thick * 0.24F}, ta = {a.x, a.back, a.lift + drop}, hb = {b.x, spine(b, 0.8F), b.lift + b.thick * 0.24F}, ib = {b.x, spine(b, 0.8F), b.lift - b.thick * 0.24F}, tb = {b.x, b.back, b.lift + drop};
			strip(ha, ta, hb, tb, GREY, light);
			strip(ia, ta, ib, tb, DARK, light);
		}
		cap(ring(from));
		cap(ring(end));
	}

	private static float spine(Cut c, float t) {
		return Mth.lerp(t, c.front, c.back);
	}

	private static float[][] ring(Cut c) {
		float h = c.thick / 2;
		return new float[][]{{c.x, c.front, c.lift}, {c.x, spine(c, 0.1F), c.lift + h * 0.8F}, {c.x, spine(c, 0.38F), c.lift + h}, {c.x, spine(c, 0.79F), c.lift + h * 0.5F}, {c.x, spine(c, 0.79F), c.lift - h * 0.5F}, {c.x, spine(c, 0.3F), c.lift - h}};
	}

	private void cap(float[][] r) {
		face(r[0], r[1], r[4], r[5], DARK, light, 1, 0, 0);
		face(r[1], r[2], r[3], r[4], DARK, light, 1, 0, 0);
	}

	/** The end of the wing bends up into a small fin. */
	private void fin(int color) {
		float[] a = {TIP.x, TIP.front, TIP.lift}, b = {TIP.x, TIP.back, TIP.lift}, c = {TIP.x + 1.1F, TIP.back - 1.6F, TIP.lift + 3.4F}, d = {TIP.x + 1.1F, TIP.back - 0.1F, TIP.lift + 3.4F};
		strip(a, b, d, c, WHITE, light);
		float[] a2 = {TIP.x + 0.25F, TIP.front, TIP.lift}, b2 = {TIP.x + 0.25F, TIP.back, TIP.lift}, c2 = {TIP.x + 1.25F, TIP.back - 1.6F, TIP.lift + 3.4F}, d2 = {TIP.x + 1.25F, TIP.back - 0.1F, TIP.lift + 3.4F};
		strip(a2, b2, d2, c2, color, LightCoordsUtil.FULL_BRIGHT);
		strip(a, a2, d, d2, DARK, light);
		strip(d, d2, c, c2, DARK, light);
		strip(b, b2, c, c2, DARK, light);
	}

	private void engine(float x, float heat, int color) {
		at = new Matrix4f().translate(x, 0, BACK);
		// From the front to the back: height, radius.
		lathe(new float[][]{{22.6F, 1.15F}, {22.9F, 1.45F}, {22.3F, 1.72F}}, DARK, light);
		lathe(new float[][]{{22.3F, 1.72F}, {19.6F, 1.95F}, {17.2F, 1.95F}}, WHITE, light);
		lathe(new float[][]{{17.2F, 1.98F}, {16.8F, 1.98F}}, color, LightCoordsUtil.FULL_BRIGHT);
		lathe(new float[][]{{16.8F, 1.95F}, {13.6F, 1.8F}}, PALE, light);
		lathe(new float[][]{{13.6F, 1.72F}, {11.4F, 1.5F}}, GREY, light);
		lathe(new float[][]{{11.4F, 1.55F}, {NOZZLE, 1.22F}}, DARK, light);
		// Inside the nozzle it is hot.
		int glow = Style.mix(color, 0xFFFFFFFF, 0.35F + 0.5F * heat);
		lathe(new float[][]{{NOZZLE, 1.12F}, {NOZZLE + 1.4F, 0.9F}}, glow, LightCoordsUtil.FULL_BRIGHT);
		disc(NOZZLE + 1.4F, 0.9F, -1, 0xFFFFFFFF, LightCoordsUtil.FULL_BRIGHT);
		lathe(new float[][]{{22.6F, 1.15F}, {21.4F, 1.1F}}, BLACK, light);
		disc(21.6F, 1.12F, 1, BLACK, light);
		// The cone in the intake.
		lathe(new float[][]{{23.3F, 0.02F}, {22.4F, 0.38F}, {21.6F, 0.5F}}, GREY, light);
	}

	// ---- faces

	private void lathe(float[][] line, int color, int light) {
		int parts = 14;
		for (int k = 0; k + 1 < line.length; k++) {
			float y0 = line[k][0], r0 = line[k][1], y1 = line[k + 1][0], r1 = line[k + 1][1];
			float slope = (r1 - r0) / Math.max(0.01F, Math.abs(y0 - y1));
			for (int i = 0; i < parts; i++) {
				float[] n = new float[4];
				for (int e = 0; e < 2; e++) {
					double a = Math.PI * 2 * (i + e) / parts;
					n[e * 2] = (float) Math.cos(a);
					n[e * 2 + 1] = (float) Math.sin(a);
				}
				corner(n[0] * r0, y0, n[1] * r0, n[0], slope, n[1], color, light);
				corner(n[2] * r0, y0, n[3] * r0, n[2], slope, n[3], color, light);
				corner(n[2] * r1, y1, n[3] * r1, n[2], slope, n[3], color, light);
				corner(n[0] * r1, y1, n[1] * r1, n[0], slope, n[1], color, light);
			}
		}
	}

	private void disc(float y, float r, int up, int color, int light) {
		for (int i = 0; i < 14; i += 2) {
			corner(0, y, 0, 0, up, 0, color, light);
			for (int k = 0; k < 3; k++) {
				double a = Math.PI * 2 * (i + k) / 14;
				corner((float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0, up, 0, color, light);
			}
		}
	}

	/** Between two lines of four corners each. */
	private void prism(float[][] a, float[][] b, int color, int light) {
		float[] middle = new float[3];
		for (float[][] r : new float[][][]{a, b}) for (float[] v : r) for (int k = 0; k < 3; k++) middle[k] += v[k] / 8;
		for (int i = 0; i < 4; i++) away(a[i], a[(i + 1) % 4], b[(i + 1) % 4], b[i], middle, color, light);
		away(a[0], a[1], a[2], a[3], middle, color, light);
		away(b[0], b[1], b[2], b[3], middle, color, light);
	}

	private void away(float[] a, float[] b, float[] c, float[] d, float[] middle, int color, int light) {
		Vector3f n = normal(a, b, c, d);
		float out = n.x * (a[0] + c[0] - 2 * middle[0]) + n.y * (a[1] + c[1] - 2 * middle[1]) + n.z * (a[2] + c[2] - 2 * middle[2]);
		if (out < 0) n.negate();
		face(a, b, c, d, color, light, n.x, n.y, n.z);
	}

	/** From the line a0-a1 to the line b0-b1, on wings, where up is out of the back unless the face looks down. */
	private void strip(float[] a0, float[] a1, float[] b0, float[] b1, int color, int light) {
		Vector3f n = normal(a0, a1, b1, b0).negate();
		face(a0, a1, b1, b0, color, light, n.x, n.y, n.z);
	}

	private static Vector3f normal(float[] a, float[] b, float[] c, float[] d) {
		Vector3f n = new Vector3f(c[0] - a[0], c[1] - a[1], c[2] - a[2]).cross(d[0] - b[0], d[1] - b[1], d[2] - b[2]);
		return n.lengthSquared() < 1e-9F ? new Vector3f(0, 0, 1) : n.normalize();
	}

	private void face(float[] a, float[] b, float[] c, float[] d, int color, int light, float nx, float ny, float nz) {
		for (float[] v : new float[][]{a, b, c, d}) corner(v[0], v[1], v[2], nx, ny, nz, color, light);
	}

	private void corner(float x, float y, float z, float nx, float ny, float nz, int color, int light) {
		Vector3f v = at.transformPosition(new Vector3f(x, y, z)), n = at.transformDirection(new Vector3f(nx, ny, nz)).normalize();
		to.addVertex(pose, v.x, v.y, v.z).setColor(0xFF000000 | color).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
	}
}
