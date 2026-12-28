package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

/** Draws solid shapes with a fine grain in any colour. Everything is measured in pixels, sixteen to a block. */
public final class Pen {
	private static final Identifier GRAIN = Lockout.id("textures/entity/gene_grain.png");
	private static final Identifier BODY = Lockout.id("textures/entity/gene_body.png");
	private static final int[][] FACES = {{0, 1, 3, 2}, {5, 4, 6, 7}, {4, 0, 2, 6}, {1, 5, 7, 3}, {4, 5, 1, 0}, {2, 3, 7, 6}};

	private final PoseStack.Pose pose;
	private final VertexConsumer out;
	private final int light;
	private final Matrix4fStack at = new Matrix4fStack(24);
	private boolean glows;

	public Pen(PoseStack.Pose pose, VertexConsumer out, int light) {
		this.pose = pose;
		this.out = out;
		this.light = light;
	}

	/** What something that grows is made of. One square each of the picture that tools/make_genes.py paints. */
	enum Skin {
		HAIR, CAT, WRINKLES, HORN, SHELL, SHARK, FEATHER, CHITIN, BRAIN, OWL_EYE, FROG_EYE, GILL, PATCHES, SOFT, FUR, MORE_FUR, EYE, CRYSTAL, LEAF, FLOWER, WING, SCALES, SUCKERS, METAL, BONE;

		float u(float u) {
			return (ordinal() % 4 + 0.01F + 0.98F * u) / 4;
		}

		float v(float v) {
			return (ordinal() / 4 + 0.01F + 0.98F * v) / 8;
		}

		long at(float u, float v) {
			return Flesh.at(u(u), v(v));
		}
	}

	/** A place for two numbers between 0 and 1. */
	interface Shape {
		Vector3f at(float u, float v);
	}

	/** A colour for two numbers between 0 and 1. */
	interface Shade {
		int at(float u, float v);
	}

	interface Curve {
		float at(float t);
	}

	/** For everything that is made of a {@link Skin}. */
	static RenderType hide() {
		return RenderTypes.entityCutout(BODY);
	}

	public static RenderType ink() {
		return RenderTypes.entityCutout(GRAIN);
	}

	public Pen push() {
		at.pushMatrix();
		return this;
	}

	public Pen pop() {
		at.popMatrix();
		return this;
	}

	public Pen move(float x, float y, float z) {
		at.translate(x, y, z);
		return this;
	}

	public Pen turn(float x, float y, float z) {
		at.rotateZYX(z, y, x);
		return this;
	}

	public Pen size(float s) {
		at.scale(s);
		return this;
	}

	public Pen size(float x, float y, float z) {
		at.scale(x, y, z);
		return this;
	}

	Pen also(java.util.function.Consumer<Pen> more) {
		more.accept(this);
		return this;
	}

	/** From here on everything shines by itself, or no longer does. */
	public Pen glow(boolean on) {
		glows = on;
		return this;
	}

	public Pen box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
		Vector3f[] c = new Vector3f[8];
		for (int i = 0; i < 8; i++) c[i] = at.transformPosition(new Vector3f((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1));
		float w = Math.abs(x1 - x0), h = Math.abs(y1 - y0), d = Math.abs(z1 - z0);
		for (int i = 0; i < 6; i++) {
			int[] f = FACES[i];
			quad(c[f[0]], c[f[1]], c[f[2]], c[f[3]], i == 2 || i == 3 ? d : w, i > 3 ? d : h, color);
		}
		return this;
	}

	/** Around a middle. */
	public Pen cube(float x, float y, float z, float w, float h, float d, int color) {
		return box(x - w / 2, y - h / 2, z - d / 2, x + w / 2, y + h / 2, z + d / 2, color);
	}

	/** A round one, as far as twelve edges are round. */
	public Pen ball(float x, float y, float z, float r, int color) {
		int around = 10, up = 6;
		Vector3f[][] p = new Vector3f[up + 1][around + 1];
		for (int j = 0; j <= up; j++) {
			float b = Mth.PI * j / up, ring = Mth.sin(b) * r;
			for (int i = 0; i <= around; i++) {
				float a = Mth.TWO_PI * i / around;
				p[j][i] = at.transformPosition(new Vector3f(x + Mth.cos(a) * ring, y - Mth.cos(b) * r, z + Mth.sin(a) * ring));
			}
		}
		Vector3f middle = at.transformPosition(new Vector3f(x, y, z));
		for (int j = 0; j < up; j++) for (int i = 0; i < around; i++) smooth(middle, p[j][i], p[j][i + 1], p[j + 1][i + 1], p[j + 1][i], color);
		return this;
	}

	/** A round stick from one place to another. */
	public Pen rod(Vector3f from, Vector3f to, float r, int color) {
		Vector3f way = new Vector3f(to).sub(from).normalize(), side = Math.abs(way.y) < 0.9F ? new Vector3f(0, 1, 0).cross(way).normalize() : new Vector3f(1, 0, 0).cross(way).normalize(), up = new Vector3f(way).cross(side);
		int around = 8;
		Vector3f before = null;
		for (int i = 0; i <= around; i++) {
			float a = Mth.TWO_PI * i / around;
			Vector3f off = new Vector3f(side).mul(Mth.cos(a) * r).add(new Vector3f(up).mul(Mth.sin(a) * r));
			if (before != null) {
				Vector3f a0 = at.transformPosition(new Vector3f(from).add(before)), a1 = at.transformPosition(new Vector3f(to).add(before)), b0 = at.transformPosition(new Vector3f(from).add(off)), b1 = at.transformPosition(new Vector3f(to).add(off));
				Vector3f m0 = at.transformPosition(new Vector3f(from)), m1 = at.transformPosition(new Vector3f(to));
				vertex(a0, 0, 0, new Vector3f(a0).sub(m0).normalize(), color);
				vertex(a1, 1, 0, new Vector3f(a1).sub(m1).normalize(), color);
				vertex(b1, 1, 0.2F, new Vector3f(b1).sub(m1).normalize(), color);
				vertex(b0, 0, 0.2F, new Vector3f(b0).sub(m0).normalize(), color);
			}
			before = off;
		}
		return this;
	}

	/** Something turned on a lathe around the y axis: from row to row {radius, height}, each with its own colour. */
	Pen lathe(float[][] rows, int[] colors, int around) {
		for (int j = 0; j + 1 < rows.length; j++) {
			float r0 = rows[j][0], y0 = rows[j][1], r1 = rows[j + 1][0], y1 = rows[j + 1][1];
			float slope = (float) Math.atan2(r0 - r1, y1 - y0), flat = Mth.cos(slope), up = Mth.sin(slope);
			for (int i = 0; i < around; i++) {
				float a = Mth.TWO_PI * i / around, b = Mth.TWO_PI * (i + 1) / around;
				Vector3f na = at.transformDirection(new Vector3f(Mth.cos(a) * flat, up, Mth.sin(a) * flat)).normalize(), nb = at.transformDirection(new Vector3f(Mth.cos(b) * flat, up, Mth.sin(b) * flat)).normalize();
				vertex(at.transformPosition(new Vector3f(Mth.cos(a) * r0, y0, Mth.sin(a) * r0)), 0, 0, na, colors[j]);
				vertex(at.transformPosition(new Vector3f(Mth.cos(a) * r1, y1, Mth.sin(a) * r1)), 0, 0.06F, na, colors[j]);
				vertex(at.transformPosition(new Vector3f(Mth.cos(b) * r1, y1, Mth.sin(b) * r1)), 0.06F, 0.06F, nb, colors[j]);
				vertex(at.transformPosition(new Vector3f(Mth.cos(b) * r0, y0, Mth.sin(b) * r0)), 0.06F, 0, nb, colors[j]);
			}
		}
		return this;
	}

	/** A ring that lies flat around the pen. The colour depends on the place along it and around the tube. */
	Pen ring(float radius, float thick, int parts, Shade shade) {
		int around = 7;
		for (int i = 0; i < parts; i++) for (int j = 0; j < around; j++) {
			int color = shade.at((float) i / parts, (float) j / around);
			for (int[] c : new int[][]{{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
				float a = Mth.TWO_PI * (i + c[0]) / parts, b = Mth.TWO_PI * (j + c[1]) / around, out = Mth.cos(b);
				Vector3f n = at.transformDirection(new Vector3f(Mth.cos(a) * out, Mth.sin(b), Mth.sin(a) * out)).normalize();
				vertex(at.transformPosition(new Vector3f(Mth.cos(a) * (radius + out * thick), Mth.sin(b) * thick, Mth.sin(a) * (radius + out * thick))), c[0] * 0.05F, c[1] * 0.05F, n, color);
			}
		}
		return this;
	}

	/** The part of a square that is used: from, to, from, to. */
	private static final float[] ALL = {0, 1, 0, 1};

	private void surface(Skin skin, int wide, int high, boolean both, float[] cut, boolean disc, Shape shape, Shade shade) {
		Vector3f[][] p = new Vector3f[high + 1][wide + 1], n = new Vector3f[high + 1][wide + 1];
		float e = 0.004F;
		for (int j = 0; j <= high; j++) for (int i = 0; i <= wide; i++) {
			float u = (float) i / wide, v = (float) j / high, a = Math.clamp(v, 0.02F, 0.98F);
			p[j][i] = at.transformPosition(shape.at(u, v));
			Vector3f du = at.transformPosition(shape.at(u + e, a)).sub(at.transformPosition(shape.at(u - e, a))), dv = at.transformPosition(shape.at(u, a + e)).sub(at.transformPosition(shape.at(u, a - e)));
			Vector3f across = dv.cross(du);
			n[j][i] = across.lengthSquared() < 1e-14F ? new Vector3f(0, -1, 0) : across.normalize();
		}
		for (int j = 0; j < high; j++) for (int i = 0; i < wide; i++) {
			int[][] corners = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
			for (int side = 0; side < (both ? 2 : 1); side++) for (int k = 0; k < 4; k++) {
				int[] c = corners[side == 0 ? k : 3 - k];
				float u = (float) c[0] / wide, v = (float) c[1] / high;
				Vector3f normal = new Vector3f(n[c[1]][c[0]]);
				if (side == 1) normal.negate();
				float s = disc ? 0.5F + 0.5F * v * Mth.cos(u * Mth.TWO_PI) : Mth.lerp(u, cut[0], cut[1]), t = disc ? 0.5F + 0.5F * v * Mth.sin(u * Mth.TWO_PI) : Mth.lerp(v, cut[2], cut[3]);
				Vector3f place = both ? new Vector3f(normal).mul(0.02F).add(p[c[1]][c[0]]) : p[c[1]][c[0]];
				vertex(place, skin.u(s), skin.v(t), normal, shade.at(u, v));
			}
		}
	}

	/** Something thin that is seen from both sides. */
	Pen sheet(Skin skin, int wide, int high, Shape shape, Shade shade) {
		surface(skin, wide, high, true, ALL, false, shape, shade);
		return this;
	}

	/** Round, along a line, with a round end. The picture goes around it twice, mirrored, so there is no seam. @param flat 1 for as deep as wide */
	Pen tube(Skin skin, Vector3f[] line, Curve radius, float flat, Shade shade) {
		int n = line.length, around = 12, caps = 3;
		Vector3f[] middle = new Vector3f[n + caps], side = new Vector3f[n + caps], up = new Vector3f[n + caps];
		float[] r = new float[n + caps];
		Vector3f before = new Vector3f(1, 0, 0);
		for (int i = 0; i < n + caps; i++) {
			int k = Math.min(i, n - 1);
			Vector3f way = new Vector3f(line[Math.min(n - 1, k + 1)]).sub(line[Math.max(0, k - 1)]).normalize();
			if (Math.abs(before.dot(way)) > 0.98F) before = new Vector3f(0, 0, 1);
			side[i] = new Vector3f(before).sub(new Vector3f(way).mul(before.dot(way))).normalize();
			up[i] = new Vector3f(way).cross(side[i]);
			before = side[i];
			float bend = i < n ? 0 : (i - n + 1) / (float) caps * Mth.HALF_PI, full = radius.at((float) k / (n - 1));
			r[i] = full * Mth.cos(bend);
			middle[i] = new Vector3f(line[k]).add(new Vector3f(way).mul(full * Mth.sin(bend) * Math.min(1, flat)));
		}
		int last = n + caps - 1;
		Vector3f[][] p = new Vector3f[last + 1][around + 1], normals = new Vector3f[last + 1][around + 1];
		for (int i = 0; i <= last; i++) for (int j = 0; j <= around; j++) {
			float a = Mth.TWO_PI * j / around, c = Mth.cos(a), s = Mth.sin(a);
			p[i][j] = at.transformPosition(new Vector3f(side[i]).mul(c * r[i]).add(new Vector3f(up[i]).mul(s * r[i] * flat)).add(middle[i]));
			Vector3f way = new Vector3f(side[i]).cross(up[i]);
			int a0 = Math.max(0, i - 1), a1 = Math.min(last, i + 1);
			float slope = (r[a0] - r[a1]) / Math.max(0.05F, middle[a0].distance(middle[a1]));
			normals[i][j] = at.transformDirection(new Vector3f(side[i]).mul(c * flat).add(new Vector3f(up[i]).mul(s)).normalize().add(way.mul(Math.clamp(slope, -3, 3)))).normalize();
		}
		for (int i = 0; i < last; i++) for (int j = 0; j < around; j++) {
			int[][] corners = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
			for (int[] c : corners) {
				float u = 1 - Math.abs(c[1] / (float) around * 2 - 1), v = Math.min(1, c[0] / (float) (n - 1) * 0.97F + Math.max(0, c[0] - n + 1) * 0.01F);
				vertex(p[c[0]][c[1]], skin.u(u), skin.v(v), normals[c[0]][c[1]], shade.at(c[1] / (float) around, v));
			}
		}
		return this;
	}

	/** Part of an egg. The picture lies on it like a round cloth. @param towards where the middle of the picture is: 0 front, 1 back, 2 top  @param reach how far around it goes, in radians */
	Pen orb(Skin skin, float x, float y, float z, float rx, float ry, float rz, int towards, float reach, Shade shade) {
		surface(skin, 20, 9, false, ALL, true, (u, v) -> {
			float a = u * Mth.TWO_PI, b = v * reach, s = Mth.sin(b), c = Mth.cos(b), p = Mth.cos(a) * s, q = Mth.sin(a) * s;
			return switch (towards) {
				case 0 -> new Vector3f(x - p * rx, y + q * ry, z - c * rz);
				case 1 -> new Vector3f(x + p * rx, y + q * ry, z + c * rz);
				default -> new Vector3f(x - p * rx, y - c * ry, z - q * rz);
			};
		}, shade);
		return this;
	}

	/** Real fur around a limb: many thin layers, and in each one fewer hairs are left. @param droop how far the tips hang down */
	Pen fur(float x0, float y0, float z0, float x1, float y1, float z1, float length, float droop, int root, int tip) {
		int layers = 16;
		for (int k = 0; k < layers; k++) {
			float f = (k + 0.5F) / layers, out = 0.28F + length * f, sink = droop * f * f;
			int tile = k / 2, color = mix(root, tip, f);
			float y2 = y0 + sink * 0.6F + 0.25F * f, y3 = y1 + sink;
			Vector3f[] c = {new Vector3f(x0 - out, 0, z0 - out), new Vector3f(x1 + out, 0, z0 - out), new Vector3f(x1 + out, 0, z1 + out), new Vector3f(x0 - out, 0, z1 + out)};
			for (int s = 0; s < 4; s++) {
				Vector3f a = c[s], b = c[(s + 1) % 4];
				float wide = Math.min(1, (s % 2 == 0 ? x1 - x0 : z1 - z0) / 8), high = Math.min(1, (y1 - y0) / 8), shift = (1 - wide) * (s % 3) / 2;
				Vector3f normal = at.transformDirection(new Vector3f(s == 1 ? 1 : s == 3 ? -1 : 0, 0, s == 0 ? -1 : s == 2 ? 1 : 0)).normalize();
				float[][] corner = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
				for (float[] q : corner) {
					Vector3f v = at.transformPosition(new Vector3f(Mth.lerp(q[0], a.x, b.x), q[1] == 0 ? y2 : y3, Mth.lerp(q[0], a.z, b.z)));
					float u = (tile % 4 + 0.02F + 0.96F * (shift + q[0] * wide)) / 8, t = (tile / 4 + 0.02F + 0.96F * q[1] * high) / 16;
					vertex(v, 0.5F + u, 0.375F + t, normal, color);
				}
			}
		}
		return this;
	}

	/** A crystal with six sides that grows upwards from where the pen is. Every side has an edge and its own light. */
	Pen crystal(float r, float high, int root, int tip) {
		Vector3f top = at.transformPosition(new Vector3f(r * 0.15F, -high, 0));
		for (int i = 0; i < 6; i++) {
			float a = Mth.TWO_PI * i / 6, b = Mth.TWO_PI * (i + 1) / 6, belly = 1.15F, shoulder = high * (0.66F + 0.07F * (i % 3));
			float next = high * (0.66F + 0.07F * ((i + 1) % 3));
			Vector3f a0 = at.transformPosition(new Vector3f(Mth.cos(a) * r * 0.8F, 0.4F, Mth.sin(a) * r * 0.8F)), b0 = at.transformPosition(new Vector3f(Mth.cos(b) * r * 0.8F, 0.4F, Mth.sin(b) * r * 0.8F));
			Vector3f a1 = at.transformPosition(new Vector3f(Mth.cos(a) * r * belly, -shoulder, Mth.sin(a) * r * belly)), b1 = at.transformPosition(new Vector3f(Mth.cos(b) * r * belly, -next, Mth.sin(b) * r * belly));
			float light = 0.72F + 0.28F * Mth.cos(a - 1);
			Vector3f n = new Vector3f(b0).sub(a0).cross(new Vector3f(a1).sub(a0)).normalize(), m = new Vector3f(b1).sub(a1).cross(new Vector3f(top).sub(a1)).normalize();
			int low = mix(0, root, light), mid = mix(0, mix(root, tip, 0.85F), light), high_ = mix(0, tip, Math.min(1, light + 0.15F));
			vertex(a0, Skin.CRYSTAL.u(0), Skin.CRYSTAL.v(1), n, low);
			vertex(b0, Skin.CRYSTAL.u(1), Skin.CRYSTAL.v(1), n, low);
			vertex(b1, Skin.CRYSTAL.u(1), Skin.CRYSTAL.v(0.3F), n, mid);
			vertex(a1, Skin.CRYSTAL.u(0), Skin.CRYSTAL.v(0.3F), n, mid);
			vertex(a1, Skin.CRYSTAL.u(0), Skin.CRYSTAL.v(0.3F), m, mid);
			vertex(b1, Skin.CRYSTAL.u(1), Skin.CRYSTAL.v(0.3F), m, mid);
			vertex(top, Skin.CRYSTAL.u(0.5F), Skin.CRYSTAL.v(0), m, high_);
			vertex(top, Skin.CRYSTAL.u(0.5F), Skin.CRYSTAL.v(0), m, high_);
		}
		return this;
	}

	static int mix(int a, int b, float f) {
		return Style.mix(0xFF000000 | a, 0xFF000000 | b, Math.clamp(f, 0, 1));
	}

	private void smooth(Vector3f middle, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
		float u = 0;
		for (Vector3f v : new Vector3f[]{a, b, c, d}) vertex(v, u += 0.07F, u * 0.5F, new Vector3f(v).sub(middle).normalize(), color);
	}

	private void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float w, float h, int color) {
		Vector3f n = new Vector3f(d).sub(b).cross(new Vector3f(c).sub(a));
		if (n.lengthSquared() < 1e-9F) return;
		n.normalize();
		float u = w / 32, v = h / 32;
		vertex(a, 0, 0, n, color);
		vertex(d, 0, v, n, color);
		vertex(c, u, v, n, color);
		vertex(b, u, 0, n, color);
	}

	private void vertex(Vector3f v, float s, float t, Vector3f n, int color) {
		out.addVertex(pose, v.x / 16, v.y / 16, v.z / 16).setColor(color | 0xFF000000).setUv(s, t).setOverlay(OverlayTexture.NO_OVERLAY).setLight(glows ? LightCoordsUtil.FULL_BRIGHT : light);
		if (glows) out.setNormal(0, 1, 0);
		else out.setNormal(pose, n.x, n.y, n.z);
	}

	/** For whoever has to know where something ends up. */
	public Matrix4f place() {
		return new Matrix4f(at);
	}
}
