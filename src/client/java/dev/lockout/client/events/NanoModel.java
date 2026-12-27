package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.Lockout;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/**
 * One robot: two tapered six-sided capsules of dark metal that hang together by a ball in the middle. Written out corner
 * by corner, because there are hundreds of them in every picture.
 */
final class NanoModel {
	static final Identifier SKIN = Lockout.id("textures/entity/nanobot.png");
	/** From the ball to the tip, and the thickest part. */
	static final float HALF = 0.115F;
	static final float THICK = 0.034F;
	static final int CYAN = 0xFF35E6FF;
	private static final float[] COS = new float[7];
	private static final float[] SIN = new float[7];
	/** Along one capsule: where, how thick, and where that is on the picture. */
	private static final float[][] FINE = {{0.13F, 0.42F, 0}, {0.27F, 0.94F, 0.2F}, {0.52F, 1, 0.55F}, {1, 0.5F, 1}};
	private static final float[][] MID = {{0.13F, 0.6F, 0}, {0.45F, 1, 0.45F}, {1, 0.5F, 1}};
	private static final float[][] ROUGH = {{0.05F, 1, 0}, {1, 0.55F, 1}};

	static {
		for (int i = 0; i < 7; i++) {
			COS[i] = Mth.cos(i * Mth.PI / 3);
			SIN[i] = Mth.sin(i * Mth.PI / 3);
		}
	}

	private final VertexConsumer to;
	private int light;

	NanoModel(VertexConsumer to) {
		this.to = to;
	}

	/**
	 * @param dx   where the first capsule points to, one long
	 * @param ex   where the second one points to
	 * @param roll turn around the own length
	 * @param size 1 for a normal one
	 * @param fine 2 with every detail, 1 from a few steps away, 0 for the crowd in the distance
	 * @param glow how bright the slits are
	 */
	void bot(float x, float y, float z, float dx, float dy, float dz, float ex, float ey, float ez, float roll, float size, int light, int fine, float glow) {
		this.light = light;
		capsule(x, y, z, dx, dy, dz, roll, size, fine, glow);
		capsule(x, y, z, ex, ey, ez, roll + 0.5F, size, fine, glow);
		if (fine < 2) return;
		// The ball between them, bright from use.
		float r = THICK * 0.62F * size;
		int c = 0xFFFFFFFF;
		quad(x - r, y, z, x, y + r, z, x + r, y, z, x, y - r, z, 0, 0, 1, c, light, 0.62F, 0.1F, 0.1F);
		quad(x, y - r, z, x + r, y, z, x, y + r, z, x - r, y, z, 0, 0, -1, c, light, 0.62F, 0.1F, 0.1F);
		quad(x, y, z - r, x, y + r, z, x, y, z + r, x, y - r, z, 1, 0, 0, c, light, 0.62F, 0.1F, 0.1F);
		quad(x, y - r, z, x, y, z + r, x, y + r, z, x, y, z - r, -1, 0, 0, c, light, 0.62F, 0.1F, 0.1F);
	}

	private void capsule(float x, float y, float z, float ax, float ay, float az, float roll, float size, int fine, float glow) {
		// Two directions across.
		float bx, by, bz;
		if (Math.abs(ay) < 0.9F) {
			float l = Mth.invSqrt(ax * ax + az * az);
			bx = az * l;
			by = 0;
			bz = -ax * l;
		} else {
			float l = Mth.invSqrt(ay * ay + az * az);
			bx = 0;
			by = -az * l;
			bz = ay * l;
		}
		float cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
		float s = Mth.sin(roll), c = Mth.cos(roll);
		float ux = bx * c + cx * s, uy = by * c + cy * s, uz = bz * c + cz * s, vx = cx * c - bx * s, vy = cy * c - by * s, vz = cz * c - bz * s;
		float length = HALF * size, thick = THICK * size;
		float[][] rings = fine == 2 ? FINE : fine == 1 ? MID : ROUGH;
		int sides = fine == 0 ? 3 : 6, step = 6 / sides;
		for (int k = 0; k + 1 < rings.length; k++) {
			float l0 = rings[k][0] * length, l1 = rings[k + 1][0] * length, r0 = rings[k][1] * thick, r1 = rings[k + 1][1] * thick;
			float v0 = rings[k][2] * 0.5F, v1 = rings[k + 1][2] * 0.5F, lean = (r0 - r1) / (l1 - l0);
			for (int i = 0; i < 6; i += step) {
				int j = i + step;
				float mx = COS[i] + COS[j], my = SIN[i] + SIN[j], ml = Mth.invSqrt(mx * mx + my * my);
				mx *= ml;
				my *= ml;
				float nx = ux * mx + vx * my + ax * lean, ny = uy * mx + vy * my + ay * lean, nz = uz * mx + vz * my + az * lean, nl = Mth.invSqrt(nx * nx + ny * ny + nz * nz);
				nx *= nl;
				ny *= nl;
				nz *= nl;
				float p0 = COS[i], q0 = SIN[i], p1 = COS[j], q1 = SIN[j], u0 = (i % 3) / 6F, u1 = u0 + step / 6F;
				corner(x + ax * l0 + (ux * p0 + vx * q0) * r0, y + ay * l0 + (uy * p0 + vy * q0) * r0, z + az * l0 + (uz * p0 + vz * q0) * r0, u0, v0, nx, ny, nz, 0xFFFFFFFF, light);
				corner(x + ax * l0 + (ux * p1 + vx * q1) * r0, y + ay * l0 + (uy * p1 + vy * q1) * r0, z + az * l0 + (uz * p1 + vz * q1) * r0, u1, v0, nx, ny, nz, 0xFFFFFFFF, light);
				corner(x + ax * l1 + (ux * p1 + vx * q1) * r1, y + ay * l1 + (uy * p1 + vy * q1) * r1, z + az * l1 + (uz * p1 + vz * q1) * r1, u1, v1, nx, ny, nz, 0xFFFFFFFF, light);
				corner(x + ax * l1 + (ux * p0 + vx * q0) * r1, y + ay * l1 + (uy * p0 + vy * q0) * r1, z + az * l1 + (uz * p0 + vz * q0) * r1, u0, v1, nx, ny, nz, 0xFFFFFFFF, light);
			}
		}
		if (fine > 0) {
			// The flat tip, as two halves of a hexagon.
			float[] last = rings[rings.length - 1];
			float r = last[1] * thick, l = length;
			for (int h = 0; h < 6; h += 3) for (int n = 0; n < 4; n++) {
				int i = (h + n) % 6;
				corner(x + ax * l + (ux * COS[i] + vx * SIN[i]) * r, y + ay * l + (uy * COS[i] + vy * SIN[i]) * r, z + az * l + (uz * COS[i] + vz * SIN[i]) * r, 0.62F + 0.08F * COS[i], 0.1F + 0.08F * SIN[i], ax, ay, az, 0xFFFFFFFF, light);
			}
		}
		if (glow <= 0.02F) return;
		// One slit on two sides, a little above the metal.
		int color = 0xFF000000 | (int) (0x35 * glow) << 16 | (int) (0xE6 * glow) << 8 | (int) (0xFF * glow);
		float out = thick * (fine == 0 ? 0.62F : 0.91F), wide = thick * (fine == 0 ? 0.42F : 0.17F), from = length * 0.36F, till = length * (fine == 0 ? 0.6F : 0.72F);
		for (int k = 0; k < (fine == 2 ? 2 : 1); k++) {
			float p = k == 0 ? 0.866F : -0.866F, q = k == 0 ? 0.5F : -0.5F;
			float nx = ux * p + vx * q, ny = uy * p + vy * q, nz = uz * p + vz * q, tx = -ux * q + vx * p, ty = -uy * q + vy * p, tz = -uz * q + vz * p;
			float in = out * 0.86F;
			// Light shines upwards, whatever the shading of the game thinks of this side.
			corner(x + ax * from + nx * out - tx * wide, y + ay * from + ny * out - ty * wide, z + az * from + nz * out - tz * wide, 0.8F, 0.1F, 0, 1, 0, color, LightCoordsUtil.FULL_BRIGHT);
			corner(x + ax * from + nx * out + tx * wide, y + ay * from + ny * out + ty * wide, z + az * from + nz * out + tz * wide, 0.9F, 0.1F, 0, 1, 0, color, LightCoordsUtil.FULL_BRIGHT);
			corner(x + ax * till + nx * in + tx * wide, y + ay * till + ny * in + ty * wide, z + az * till + nz * in + tz * wide, 0.9F, 0.2F, 0, 1, 0, color, LightCoordsUtil.FULL_BRIGHT);
			corner(x + ax * till + nx * in - tx * wide, y + ay * till + ny * in - ty * wide, z + az * till + nz * in - tz * wide, 0.8F, 0.2F, 0, 1, 0, color, LightCoordsUtil.FULL_BRIGHT);
		}
	}

	private void quad(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float nx, float ny, float nz, int color, int light, float u, float v, float s) {
		corner(x0, y0, z0, u, v, nx, ny, nz, color, light);
		corner(x1, y1, z1, u + s, v, nx, ny, nz, color, light);
		corner(x2, y2, z2, u + s, v + s, nx, ny, nz, color, light);
		corner(x3, y3, z3, u, v + s, nx, ny, nz, color, light);
	}

	private void corner(float x, float y, float z, float u, float v, float nx, float ny, float nz, int color, int light) {
		to.addVertex(x, y, z, color, u, v, OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
	}
}
