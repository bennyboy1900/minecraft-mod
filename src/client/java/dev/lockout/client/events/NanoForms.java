package dev.lockout.client.events;

import dev.lockout.events.Nanobots.Form;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * Where every single bot sits when a group turns into a tool. Handles stand along y, whatever cuts or strikes looks along z.
 * The first bots hold the handle, the last ones make the edge.
 */
public final class NanoForms {
	/** Numbers per bot: place, direction, whether it glows more than the others. */
	public static final int STRIDE = 7;
	private static final Map<Long, float[]> KNOWN = new HashMap<>();

	private final float[] out;
	private int n;

	private NanoForms(int count) {
		out = new float[count * STRIDE];
	}

	public static float[] of(Form form, int count) {
		return KNOWN.computeIfAbsent((long) form.ordinal() << 32 | count, k -> {
			if (KNOWN.size() > 300) KNOWN.clear();
			NanoForms f = new NanoForms(count);
			if (count > 0) f.build(form, count);
			return f.out;
		});
	}

	private void put(float x, float y, float z, float dx, float dy, float dz, float glow) {
		if ((n + 1) * STRIDE > out.length) return;
		float l = Mth.invSqrt(Math.max(1e-6F, dx * dx + dy * dy + dz * dz));
		int i = n++ * STRIDE;
		out[i] = x;
		out[i + 1] = y;
		out[i + 2] = z;
		out[i + 3] = dx * l;
		out[i + 4] = dy * l;
		out[i + 5] = dz * l;
		out[i + 6] = glow;
	}

	/** Even, but not in rows. */
	private static float spread(int i, double step) {
		return (float) ((i + 0.5) * step % 1);
	}

	private static final double A = 0.7548776662466927;
	private static final double B = 0.5698402909980532;
	private static final float GOLDEN = 2.3999632F;

	private int rest(int count) {
		return count - n;
	}

	private void rod(int count, float from, float to, float r0, float r1) {
		for (int i = 0; i < count; i++) {
			float t = (i + 0.5F) / count, a = i * GOLDEN, r = Mth.lerp(t, r0, r1);
			put(Mth.cos(a) * r, Mth.lerp(t, from, to), Mth.sin(a) * r, Mth.sin(a) * -0.35F, 1, Mth.cos(a) * 0.35F, i % 9 == 0 ? 1 : 0);
		}
	}

	private void build(Form form, int count) {
		switch (form) {
			case AXE -> {
				rod(count / 4, 0, 1.72F, 0.075F, 0.06F);
				int edge = count / 7, blade = rest(count) - edge;
				for (int i = 0; i < blade; i++) {
					float u = (float) Math.sqrt(spread(i, A)), v = spread(i, B) * 2 - 1;
					// The last few make the short side at the back.
					boolean back = i % 7 == 0;
					float z = back ? -0.1F - 0.26F * u : 0.05F + 0.72F * u, high = back ? 0.17F : 0.17F + 0.42F * (float) Math.pow(u, 1.7);
					float thick = back ? 0.1F : 0.1F * (1 - u) + 0.022F;
					put((i % 2 == 0 ? 1 : -1) * thick, 1.42F + v * high - (back ? 0 : 0.07F * u), z, 0, v * 0.9F + 0.15F, 1 - 0.4F * u, i % 11 == 0 ? 1 : 0);
				}
				for (int i = 0; i < edge; i++) {
					float v = (i + 0.5F) / edge * 2 - 1;
					put(0, 1.35F + v * 0.62F, 0.88F - 0.14F * v * v, 0, 1, -0.28F * v, 1);
				}
			}
			case PICK -> {
				rod(count * 3 / 10, 0, 1.5F, 0.07F, 0.06F);
				int all = rest(count);
				for (int i = 0; i < all; i++) {
					float s = (i % 2 == 0 ? 1 : -1), t = (float) Math.pow((i + 0.5F) / all, 0.85), a = i * GOLDEN, r = 0.125F * (1 - t) + 0.018F;
					float z = s * (0.04F + 0.86F * t), y = 1.44F - 0.4F * t * t;
					put(Mth.cos(a) * r, y + Mth.sin(a) * r, z, 0, -0.85F * t, s, t > 0.9F || i % 13 == 0 ? 1 : 0);
				}
			}
			case HAMMER -> {
				rod(count / 4, 0, 1.45F, 0.075F, 0.075F);
				int all = rest(count);
				for (int i = 0; i < all; i++) {
					float u = spread(i, A), v = spread(i, B) * 4;
					int side = (int) v;
					float w = (v - side) * 2 - 1, z = u * 1.3F - 0.65F, r = 0.29F + (Math.abs(z) > 0.45F ? 0.05F : 0);
					// Every fifth one closes the two faces that strike.
					if (i % 5 == 0) put(w * 0.3F, 1.55F + (spread(i, 0.3141) * 2 - 1) * 0.3F, (i % 2 == 0 ? 1 : -1) * 0.66F, 1, 0.3F, 0, i % 10 == 0 ? 1 : 0);
					else if (side < 2) put(w * r, 1.55F + (side == 0 ? r : -r), z, 0.2F, 0, 1, Math.abs(Math.abs(z) - 0.45F) < 0.05F ? 1 : 0);
					else put(side == 2 ? r : -r, 1.55F + w * r, z, 0, 0.2F, 1, Math.abs(Math.abs(z) - 0.45F) < 0.05F ? 1 : 0);
				}
			}
			case SWORD -> {
				rod(count / 8, 0, 0.36F, 0.055F, 0.055F);
				int guard = count / 9;
				for (int i = 0; i < guard; i++) {
					float v = (i + 0.5F) / guard * 2 - 1, a = i * GOLDEN;
					put(Mth.cos(a) * 0.05F, 0.38F + 0.1F * v * v + Mth.sin(a) * 0.05F, v * 0.36F, 0, 0.2F * v, 1, Math.abs(v) > 0.85F ? 1 : 0);
				}
				int all = rest(count);
				for (int i = 0; i < all; i++) {
					float t = (i + 0.5F) / all, wide = 0.135F * (t > 0.82F ? (1 - t) / 0.18F : 1), v = (i % 5) / 2F - 1;
					put((i / 5 % 2 == 0 ? 1 : -1) * 0.04F * (1 - Math.abs(v)), 0.45F + 1.6F * t, v * wide, 0, 1, 0, Math.abs(v) > 0.9F ? 1 : 0);
				}
			}
			case SPEAR -> {
				rod(count / 2, 0, 1.7F, 0.05F, 0.045F);
				int all = rest(count);
				for (int i = 0; i < all; i++) {
					float t = (i + 0.5F) / all, r = 0.17F * (t < 0.25F ? 0.4F + t * 2.4F : (1 - t) / 0.75F) + 0.012F, a = (i % 4) * Mth.HALF_PI + t * 1.2F;
					put(Mth.cos(a) * r, 1.68F + 0.72F * t, Mth.sin(a) * r, Mth.cos(a) * -0.25F, 1, Mth.sin(a) * -0.25F, i % 4 == 0 ? 1 : 0);
				}
			}
			case SICKLE -> {
				rod(count / 4, 0, 0.75F, 0.06F, 0.06F);
				int all = rest(count);
				for (int i = 0; i < all; i++) {
					float t = (i + 0.5F) / all, a = -0.5F + t * 3.3F, wide = 0.12F * (1 - t) + 0.015F, w = (i % 4) / 1.5F - 1, r = 0.55F + w * wide;
					put((i % 2 == 0 ? 1 : -1) * 0.02F, 0.98F - Mth.cos(a) * r + 0.35F, Mth.sin(a) * r, 0, Mth.sin(a), Mth.cos(a), w < -0.9F ? 1 : 0);
				}
			}
			case DRILL -> {
				int shaft = count / 9, collar = count / 7, ridge = count * 3 / 10;
				for (int i = 0; i < shaft; i++) {
					float t = (i + 0.5F) / shaft, a = i * GOLDEN;
					put(Mth.cos(a) * 0.17F, Mth.sin(a) * 0.17F, -0.65F + 0.6F * t, 0, 0.2F, 1, 0);
				}
				for (int i = 0; i < collar; i++) {
					float a = i * Mth.TWO_PI / collar * 3, r = 0.72F - (i % 3) * 0.05F;
					put(Mth.cos(a) * r, Mth.sin(a) * r, -0.06F + (i % 3) * 0.06F, -Mth.sin(a), Mth.cos(a), 0, i % 3 == 1 ? 1 : 0);
				}
				int cone = rest(count) - ridge;
				for (int i = 0; i < cone; i++) {
					float t = 1 - (float) Math.sqrt(1 - (i + 0.5F) / cone), a = i * GOLDEN, r = 0.6F * (1 - t);
					put(Mth.cos(a) * r, Mth.sin(a) * r, 0.05F + 1.5F * t, -Mth.sin(a), Mth.cos(a), 0.5F, 0);
				}
				for (int i = 0; i < ridge; i++) {
					float t = 1 - (float) Math.sqrt(1 - (i + 0.5F) / ridge * 0.985F), a = t * Mth.TWO_PI * 4 + (i % 2) * Mth.PI, r = 0.67F * (1 - t) + 0.015F;
					put(Mth.cos(a) * r, Mth.sin(a) * r, 0.05F + 1.52F * t, -Mth.sin(a), Mth.cos(a), 0.25F, 1);
				}
			}
			case CLAW -> {
				int hub = count / 5;
				for (int i = 0; i < hub; i++) {
					float y = 1 - 2 * (i + 0.5F) / hub, a = i * GOLDEN, r = Mth.sqrt(1 - y * y) * 0.2F;
					put(Mth.cos(a) * r, 1.05F + y * 0.16F, Mth.sin(a) * r, -Mth.sin(a), 0.2F, Mth.cos(a), i % 6 == 0 ? 1 : 0);
				}
				int all = rest(count);
				for (int i = 0; i < all; i++) {
					float t = (i + 0.5F) / all, a = (i % 4) * Mth.HALF_PI + Mth.PI / 4, b = (i / 4) * GOLDEN, thick = 0.065F * (1 - t) + 0.012F;
					float r = 0.12F + 0.42F * Mth.sin(Math.min(1, t * 1.15F) * Mth.PI * 0.94F), y = 1.0F - 1.0F * t;
					put(Mth.cos(a) * r + Mth.cos(b) * thick, y, Mth.sin(a) * r + Mth.sin(b) * thick, Mth.cos(a) * (0.55F - t), -0.8F, Mth.sin(a) * (0.55F - t), t > 0.93F || i % 17 == 0 ? 1 : 0);
				}
			}
			case SHIELD -> {
				int plates = count > 260 ? 4 : 3;
				for (int i = 0; i < count; i++) {
					int plate = i % plates, k = i / plates, all = count / plates + 1;
					boolean rim = k % 4 == 0;
					float a = (k + 0.5F) * GOLDEN, r = rim ? 0.56F : (float) Math.sqrt((k + 0.5F) / all) * 0.5F;
					// Six corners instead of a circle.
					float six = Mth.cos(Mth.PI / 6) / Mth.cos((((a % (Mth.PI / 3)) + Mth.PI / 3) % (Mth.PI / 3)) - Mth.PI / 6);
					float x = Mth.cos(a) * r * six, y = Mth.sin(a) * r * six * 1.35F, turn = plate * Mth.TWO_PI / plates + x / 1.35F;
					put(Mth.sin(turn) * 1.35F, 0.98F + y, Mth.cos(turn) * 1.35F, Mth.cos(turn) * -Mth.sin(a), Mth.cos(a), -Mth.sin(turn) * -Mth.sin(a), rim ? 1 : 0);
				}
			}
			case WHEEL -> {
				// It rolls along z. A tread of crossed bots, five bent spokes and a hub that glows.
				int rim = count * 3 / 5, hub = count / 9, spokes = rest(count) - rim - hub;
				for (int i = 0; i < rim; i++) {
					int row = i % 5;
					float a = (i / 5 + (row % 2) * 0.5F) / (rim / 5F) * Mth.TWO_PI, r = row == 0 || row == 4 ? 0.93F : row == 2 ? 0.86F : 1, x = (row - 2) * 0.085F;
					put(x, Mth.cos(a) * r, Mth.sin(a) * r, row % 2 == 0 ? 0.5F * (row - 2) / 2 : 0, -Mth.sin(a), Mth.cos(a), row == 2 || i % 23 == 0 ? 1 : 0);
				}
				for (int i = 0; i < spokes; i++) {
					float t = (i / 5 + 0.5F) / (spokes / 5F + 1), a = i % 5 * Mth.TWO_PI / 5 + 0.75F * t * t, r = 0.2F + 0.66F * t, b = i * GOLDEN, thick = 0.075F - 0.03F * t;
					put(Mth.cos(b) * thick, Mth.cos(a) * r + Mth.sin(b) * thick * 0.7F, Mth.sin(a) * r + Mth.sin(b) * thick * 0.7F, 0, Mth.cos(a + 0.5F * t), Mth.sin(a + 0.5F * t), 0);
				}
				for (int i = 0; i < hub; i++) {
					float a = i * GOLDEN, r = 0.12F + 0.08F * spread(i, A), side = i % 2 == 0 ? 1 : -1;
					put(side * 0.13F, Mth.cos(a) * r, Mth.sin(a) * r, 0, -Mth.sin(a), Mth.cos(a), i % 3 == 0 ? 1 : 0);
				}
			}
			case ARMOR -> {
				for (int i = 0; i < count; i++) {
					float t = (i + 0.5F) / count, a = i * GOLDEN, y = t * 1.85F;
					int side = i % 2 == 0 ? 1 : -1;
					float cx, r;
					if (y < 0.72F) {
						cx = side * 0.125F;
						r = 0.17F;
					} else if (y < 1.42F) {
						cx = i % 3 == 0 ? side * 0.37F : 0;
						r = i % 3 == 0 ? 0.15F : 0.25F;
					} else {
						cx = 0;
						r = 0.31F;
					}
					put(cx + Mth.cos(a) * r, y, Mth.sin(a) * r * 0.85F, -Mth.sin(a), 0.7F, Mth.cos(a), 0);
				}
			}
			default -> {
				for (int i = 0; i < count; i++) {
					float y = 1 - 2 * (i + 0.5F) / count, a = i * GOLDEN, r = Mth.sqrt(1 - y * y), deep = i % 3 == 0 ? 0.52F : 0.68F;
					put(Mth.cos(a) * r * deep, y * deep, Mth.sin(a) * r * deep, -Mth.sin(a), 0.35F * r, Mth.cos(a), i % 12 == 0 ? 1 : 0);
				}
			}
		}
		// Rounding leaves a few without a place. They double up on somebody.
		for (int i = n; i < count && n > 0; i++) System.arraycopy(out, (i % n) * STRIDE, out, i * STRIDE, STRIDE);
	}

	static void forget() {
		KNOWN.clear();
	}

	/** The outermost point of a form, so that a picture of it fits. */
	public static float reach(float[] form) {
		float far = 0;
		for (int i = 0; i < form.length; i += STRIDE) far = Math.max(far, Math.max(Math.abs(form[i]), Math.max(Math.abs(form[i + 1]), Math.abs(form[i + 2]))));
		return far;
	}
}
