package dev.lockout.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.events.Breaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The water of the tsunami: one large skin over the front, the crest that breaks and the flood behind it, with the shader
 * core/tsunami, and clouds of spray along it. It reaches as far to both sides as one can see. Shader packs and improved
 * transparency get the same shape with a painted skin.
 */
public final class Billow {
	private static final Identifier NOISE = Lockout.id("textures/event/storm_noise.png"), SKIN = Lockout.id("textures/event/storm_water.png"), PUFF = Lockout.id("textures/event/storm_puff.png");
	private static final RenderPipeline WATER = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withLocation(Lockout.id("pipeline/tsunami"))
			.withVertexShader(Lockout.id("core/tsunami"))
			.withFragmentShader(Lockout.id("core/tsunami"))
			.withVertexBinding(0, DefaultVertexFormat.ENTITY)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withCull(false)
			.build();
	private static final RenderType WATER_TYPE = RenderType.create("lockout_tsunami", RenderSetup.nonOitBuilder(WATER).withTexture("Sampler0", NOISE, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)).createRenderSetup());

	/**
	 * The front from its foot to the crest, once where it only stands up and once where it breaks. Always: blocks behind the
	 * foot, height as a part of the crest, foam.
	 */
	private static final double[][] STANDING = {{-3.5, -0.03, 1}, {-0.5, 0.035, 0.95}, {1.6, 0.12, 0.6}, {3, 0.25, 0.3}, {4, 0.41, 0.12}, {4.8, 0.57, 0.06}, {5.4, 0.72, 0.06}, {5.9, 0.84, 0.1}, {6.3, 0.92, 0.2}, {6.6, 0.965, 0.35}, {6.9, 0.99, 0.5}, {7.3, 1, 0.55}, {8, 1.005, 0.5}, {9.2, 0.99, 0.45}};
	private static final double[][] BREAKING = {{-4.5, -0.03, 1}, {-1.2, 0.04, 1}, {2.6, 0.11, 0.75}, {5.6, 0.24, 0.35}, {7.6, 0.41, 0.12}, {8.3, 0.58, 0.05}, {7.6, 0.74, 0.05}, {5.4, 0.87, 0.12}, {2.4, 0.93, 0.35}, {-0.6, 0.905, 0.9}, {-1.9, 0.85, 1}, {-1.2, 0.95, 1}, {2.2, 1.02, 0.85}, {7, 1.015, 0.6}};
	/** Behind it. */
	private static final double[] BACK = {11.5, 14, 17, 20.5, 24.5, 29, 34, 41, 50, 62, 78, 98, 124, 156, 196, 245, 300, 350, 410};
	private static final int SMOOTH = 3, FRONT = (STANDING.length - 1) * SMOOTH + 1, ROWS = 1 + FRONT + BACK.length, SIDE = 44, COLUMNS = SIDE * 2 + 1;

	/**
	 * @param time  in ticks, the same as on the server
	 * @param grow  0 nothing, 1 as high as it gets
	 * @param sunk  how far the water has gone down after the end
	 * @param flash 1 in the moment of a lightning
	 * @param light how bright the day is
	 */
	public record Look(Breaker wave, double time, float grow, float sunk, float flash, float light) {
	}

	private Billow() {
	}

	/** How much the crest breaks here. It runs along the wave. */
	private static double curl(double across, double time) {
		return Math.clamp(0.62 + 0.55 * Math.sin(across * 0.047 + time * 0.013) + 0.2 * Math.sin(across * 0.13 - time * 0.02), 0, 1);
	}

	private static double lumps(double a, double b) {
		return 0.5 * Math.sin(a * 0.9 + 1.7 * Math.sin(b * 0.7 + a * 0.23)) + 0.35 * Math.sin(a * 2.1 - b * 1.3) + 0.25 * Math.sin(a * 3.7 + b * 2.2 + 1);
	}

	private static double spline(double[][] line, int row, int what) {
		int i = Math.min(row / SMOOTH, line.length - 2);
		double t = (row - i * SMOOTH) / (double) SMOOTH, a = line[Math.max(0, i - 1)][what], b = line[i][what], c = line[i + 1][what], d = line[Math.min(line.length - 1, i + 2)][what];
		return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
	}

	public static void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Look look) {
		if (look.grow < 0.01F) return;
		boolean own = Storm.works();
		out.order(21).submitCustomGeometry(pose, own ? WATER_TYPE : RenderTypes.entityTranslucent(SKIN), (p, buffer) -> water(p, buffer, camera, look, own));
		double behind = look.wave.behind(camera, look.time);
		if (Math.abs(behind) < 330) out.order(22).submitCustomGeometry(pose, RenderTypes.entityTranslucent(PUFF), (p, buffer) -> spray(p, buffer, camera, look));
	}

	private static void water(PoseStack.Pose p, VertexConsumer out, Vec3 camera, Look look, boolean own) {
		Breaker wave = look.wave;
		double here = wave.across(camera), front = Breaker.front(look.time), t = look.time;
		Vec3 ahead = wave.ahead(), side = wave.side(), from = wave.origin().subtract(camera);
		float[] x = new float[ROWS * COLUMNS], y = new float[ROWS * COLUMNS], z = new float[ROWS * COLUMNS], foam = new float[ROWS * COLUMNS], behind = new float[ROWS * COLUMNS], high = new float[ROWS * COLUMNS];
		double[] along = new double[COLUMNS], skin = new double[ROWS];
		for (int c = 0; c < COLUMNS; c++) {
			int k = c - SIDE;
			// Close together next to the eye, far apart where it ends in haze.
			double w = along[c] = here + Math.signum(k) * Math.pow(Math.abs(k) / (double) SIDE, 2.1) * 340;
			double curl = curl(w, t), crest = Breaker.crest(w, t) * look.grow, bulge = Breaker.bulge(w, t);
			for (int r = 0; r < ROWS; r++) {
				double s, h, f;
				if (r <= FRONT) {
					int row = Math.max(0, r - 1);
					s = Mth.lerp(curl, spline(STANDING, row, 0), spline(BREAKING, row, 0));
					h = Mth.lerp(curl, spline(STANDING, row, 1), spline(BREAKING, row, 1)) * crest;
					f = Mth.lerp(curl, spline(STANDING, row, 2), spline(BREAKING, row, 2));
					// Down into every valley
					if (r == 0) h -= 40;
				} else {
					s = BACK[r - FRONT - 1];
					h = Breaker.height(s, w, t) * look.grow;
					f = 0.18 + 0.32 * Math.exp(-(s - 9) / 26);
				}
				if (r > 0 && r <= FRONT && f > 0.3) {
					// White water is never smooth. It boils, and the lip hangs down in rags.
					double rough = (f - 0.3) * (h > crest * 0.5 ? 0.85 : 1.1) * look.grow;
					h += rough * lumps(w, r * 0.9 - t * 0.12);
					s += rough * lumps(w + 40, r * 0.8 + t * 0.1);
				}
				int i = r * COLUMNS + c;
				double run = front + bulge - s;
				x[i] = (float) (from.x + ahead.x * run + side.x * w);
				y[i] = (float) (from.y + h - look.sunk);
				z[i] = (float) (from.z + ahead.z * run + side.z * w);
				foam[i] = (float) Math.clamp(f, 0, 1);
				behind[i] = (float) s;
				high[i] = (float) h;
				if (k == 0) skin[r] = r == 0 ? 0 : skin[r - 1] + Math.hypot(s - behind[i - COLUMNS], h - high[i - COLUMNS]);
			}
		}
		float[] nx = new float[x.length], ny = new float[x.length], nz = new float[x.length];
		Vector3f a = new Vector3f(), b = new Vector3f();
		for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLUMNS; c++) {
			int i = r * COLUMNS + c, up = Math.min(ROWS - 1, r + 1) * COLUMNS + c, down = Math.max(1, r - 1) * COLUMNS + c, left = c == 0 ? i : i - 1, right = c == COLUMNS - 1 ? i : i + 1;
			a.set(x[up] - x[down], y[up] - y[down], z[up] - z[down]);
			b.set(x[right] - x[left], y[right] - y[left], z[right] - z[left]);
			b.cross(a, a);
			if (a.lengthSquared() < 1e-9F) a.set(0, 1, 0);
			a.normalize();
			nx[i] = a.x;
			ny[i] = a.y;
			nz[i] = a.z;
		}
		double angle = Math.atan2(ahead.x, ahead.z);
		for (int r = ROWS - 2; r >= 0; r--) for (int c = 0; c < COLUMNS - 1; c++) for (int k = 0; k < 4; k++) {
			int row = k < 2 ? r : r + 1, column = k == 0 || k == 3 ? c : c + 1, i = row * COLUMNS + column;
			// The water itself hardly moves, the wave runs through it. So all that floats on it goes up the front and over the top.
			double flow = skin[row] - front;
			if (own) {
				int day = Math.round(Math.clamp(look.light, 0, 1) * 255), bright = Math.round(Math.clamp(look.flash, 0, 1) * 255);
				out.addVertex(p, x[i], y[i], z[i]).setColor(255 << 24 | day << 16 | bright << 8 | Math.round(foam[i] * 255)).setUv((float) along[column], (float) flow)
						.setUv1(Math.clamp(Math.round(high[i] * 64), -32000, 32000), Math.clamp(Math.round(behind[i] * 64), -32000, 32000))
						.setUv2(Math.floorMod(Math.round(look.time * 6.4), 32000), (int) Math.round(angle * 5000)).setNormal(nx[i], ny[i], nz[i]);
				continue;
			}
			float shade = (float) Math.clamp(0.42 + 0.5 * high[i] / Breaker.HEIGHT * (behind[i] < 10 ? 1 : 0.7) + 0.2 * ny[i], 0, 1);
			int color = Style.mix(Style.mix(0xFF1F4A50, 0xFF6FB3AE, shade), 0xFFFFFFFF, foam[i] * 0.95F);
			out.addVertex(p, x[i], y[i], z[i]).setColor(color).setUv((float) (along[column] / 26), (float) (flow / 40)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_SKY).setNormal(p, 0, 1, 0);
		}
	}

	// ---- spray

	private static double chance(long a, int b) {
		long h = (a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL) * 0xD6E8FEB86659FD93L;
		return ((h ^ h >>> 32) & 0xFFFFFF) / (double) 0x1000000;
	}

	/** Out of the clock alone, so it needs no memory: every place along the wave throws up one cloud after the other. */
	private static void spray(PoseStack.Pose p, VertexConsumer out, Vec3 camera, Look look) {
		Breaker wave = look.wave;
		Quaternionf turned = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		Vector3f right = turned.transform(new Vector3f(1, 0, 0)), up = turned.transform(new Vector3f(0, 1, 0));
		Vec3 ahead = wave.ahead(), side = wave.side(), from = wave.origin().subtract(camera);
		long here = Math.round(wave.across(camera) / 5);
		double front = Breaker.front(look.time);
		for (int n = -26; n <= 26; n++) for (int kind = 0; kind < 7; kind++) {
			// Farther apart to the sides
			long place = here + n + (long) (Math.signum(n) * (n * n / 12));
			double life = kind < 2 ? 38 : 26, clock = look.time / life + chance(place, kind);
			long turn = (long) Math.floor(clock);
			double t = clock - turn, one = chance(place * 31 + turn, kind + 10), two = chance(place * 31 + turn, kind + 20), three = chance(place * 31 + turn, kind + 30);
			double w = place * 5 + (one - 0.5) * 7, curl = curl(w, look.time), crest = Breaker.crest(w, look.time) * look.grow, s, h, size, strong;
			if (kind < 2) {
				// The wind tears it off the crest and it stays behind.
				s = Mth.lerp(curl, 6, -1) + t * (10 + 9 * two);
				h = crest * 0.97 + (7 * t - 3.5 * t * t) * (0.4 + three);
				size = 1.4 + 6.5 * t + 1.5 * two;
				strong = 0.75;
			} else if (kind > 4) {
				// Falls down from the lip in front of the wave.
				strong = 0.85 * Math.max(0, curl - 0.3) / 0.7;
				s = Mth.lerp(curl, 6, -1.4) + t * 1.5;
				h = crest * 0.93 - 9 * t * t + two - 0.5;
				size = 1.1 + 2.6 * t + one;
			} else {
				// Boils at the foot, where it falls on the land.
				s = -3.5 + two * 5 + t * 3.5;
				h = (1 + 6.5 * three * (1 - (1 - t) * (1 - t))) * look.grow;
				size = 2.4 + 3.4 * t + 2 * one;
				strong = 0.8;
			}
			double run = front + Breaker.bulge(w, look.time) - s;
			float x = (float) (from.x + ahead.x * run + side.x * w), y = (float) (from.y + h - look.sunk), z = (float) (from.z + ahead.z * run + side.z * w);
			double far = Math.sqrt(x * x + y * y + z * z);
			// Not as a wall in front of the eyes
			strong *= Math.sin(Math.PI * Math.pow(t, 0.6)) * look.grow * Math.clamp((far - 1.5) / 7, 0, 1) * Math.clamp((300 - far) / 120, 0, 1);
			if (strong < 0.02) continue;
			double spin = one * 6.28 + (two - 0.5) * t * 1.6, cos = Math.cos(spin) * size, sin = Math.sin(spin) * size;
			int color = Style.alpha(Style.mix(0xFFC9D3D8, 0xFFFFFFFF, (float) three), (float) strong);
			for (int k = 0; k < 4; k++) {
				double u = k == 0 || k == 3 ? -1 : 1, v = k < 2 ? -1 : 1;
				float a = (float) (u * cos - v * sin), b = (float) (u * sin + v * cos);
				out.addVertex(p, x + right.x * a + up.x * b, y + right.y * a + up.y * b, z + right.z * a + up.z * b).setColor(color).setUv((float) (u + 1) / 2, (float) (v + 1) / 2)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_SKY).setNormal(p, 0, 1, 0);
			}
		}
	}
}
