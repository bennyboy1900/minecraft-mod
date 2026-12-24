package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/** Many coloured faces in one go. Every face knows which way it looks, so round things look round. */
public final class Mesh {
	private static final Vec3 SUN = new Vec3(0.45, 0.8, 0.35).normalize();

	private final Vec3 camera;
	private final float light;
	private float[] spots = new float[4096 * 3];
	private int[] colors = new int[4096];
	private int size;

	/** @param light 1 in the sun, less at night */
	public Mesh(Vec3 camera, float light) {
		this.camera = camera;
		this.light = light;
	}

	private void corner(Vec3 p, int color) {
		if (size == colors.length) {
			colors = java.util.Arrays.copyOf(colors, size * 2);
			spots = java.util.Arrays.copyOf(spots, size * 6);
		}
		spots[size * 3] = (float) (p.x - camera.x);
		spots[size * 3 + 1] = (float) (p.y - camera.y);
		spots[size * 3 + 2] = (float) (p.z - camera.z);
		colors[size++] = color;
	}

	/** Shines by itself. */
	public void bright(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ab, int cd) {
		corner(a, ab);
		corner(b, ab);
		corner(c, cd);
		corner(d, cd);
	}

	public void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
		double shade = Math.abs(b.subtract(a).cross(d.subtract(a)).normalize().dot(SUN));
		int lit = shade(color, (float) (0.5 + 0.5 * shade) * light);
		bright(a, b, c, d, lit, lit);
	}

	private static int shade(int color, float f) {
		return color & 0xFF000000 | Math.min(255, (int) ((color >> 16 & 255) * f)) << 16 | Math.min(255, (int) ((color >> 8 & 255) * f)) << 8 | Math.min(255, (int) ((color & 255) * f));
	}

	/** A beam between two crosscuts, each with its own directions. */
	public void beam(Vec3 a, Vec3 rightA, Vec3 upA, Vec3 b, Vec3 rightB, Vec3 upB, double w, double h, int color) {
		Vec3[] p = new Vec3[8];
		for (int i = 0; i < 4; i++) {
			double x = i == 0 || i == 3 ? -w : w, y = i < 2 ? -h : h;
			p[i] = a.add(rightA.scale(x)).add(upA.scale(y));
			p[i + 4] = b.add(rightB.scale(x)).add(upB.scale(y));
		}
		for (int i = 0; i < 4; i++) face(p[i], p[(i + 1) % 4], p[(i + 1) % 4 + 4], p[i + 4], color);
	}

	/** Box in the directions of something that moves. The numbers are from and to along right, up and forward. */
	public void box(Vec3 o, Vec3 right, Vec3 up, Vec3 way, double x0, double y0, double z0, double x1, double y1, double z1, int color) {
		Vec3[] p = new Vec3[8];
		for (int i = 0; i < 8; i++) p[i] = o.add(right.scale((i & 1) == 0 ? x0 : x1)).add(up.scale((i & 2) == 0 ? y0 : y1)).add(way.scale((i & 4) == 0 ? z0 : z1));
		face(p[0], p[1], p[3], p[2], color);
		face(p[4], p[5], p[7], p[6], color);
		face(p[0], p[1], p[5], p[4], color);
		face(p[2], p[3], p[7], p[6], color);
		face(p[0], p[2], p[6], p[4], color);
		face(p[1], p[3], p[7], p[5], color);
	}

	public void submit(PoseStack pose, SubmitNodeCollector out, boolean glow) {
		if (size == 0) return;
		var type = glow ? Glow.TYPE : RenderTypes.debugQuads();
		(glow ? out.order(30) : out).submitCustomGeometry(pose, type, (p, buffer) -> {
			for (int i = 0; i < size; i += 4) for (int k = 0; k < (glow ? 8 : 4); k++) {
				int n = i + (k < 4 ? k : 7 - k);
				buffer.addVertex(p, spots[n * 3], spots[n * 3 + 1], spots[n * 3 + 2]).setColor(colors[n]);
			}
		});
	}
}
