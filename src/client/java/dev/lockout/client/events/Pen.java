package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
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
