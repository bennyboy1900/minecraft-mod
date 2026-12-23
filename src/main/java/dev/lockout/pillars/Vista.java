package dev.lockout.pillars;

import java.util.Random;

/**
 * Large scenery on one side of an arena, far enough away that nobody ever gets there. Seen from the middle, u runs to
 * the right, v away from the players and y up. Nothing is ever placed closer than {@link Arena#outside}.
 */
final class Vista {
	static final int TOP = Arena.TOP;
	private final Arena a;
	private final int side;
	private final double near;

	/** @param side one of four directions, @param away blocks between the edge of the arena and v = 0 */
	Vista(Arena a, int side, double away) {
		this.a = a;
		this.side = side & 3;
		this.near = a.outside() + away;
	}

	Random random() {
		return a.random;
	}

	private int x(int u, int v) {
		int far = (int) near + v;
		return side == 0 ? u : side == 1 ? far : side == 2 ? -u : -far;
	}

	private int z(int u, int v) {
		int far = (int) near + v;
		return side == 0 ? -far : side == 1 ? u : side == 2 ? far : -u;
	}

	/** Direction of a horizontal property, seen like everything else from the middle. */
	String facing(String way) {
		String[] all = {"north", "east", "south", "west"};
		return all[(java.util.List.of(all).indexOf(way) + side) & 3];
	}

	void set(int u, int y, int v, String palette) {
		int x = x(u, v), z = z(u, v);
		if (Math.hypot(x, z) >= a.outside()) a.mix(x, y, z, palette);
	}

	private void add(int u, int y, int v, String palette) {
		int x = x(u, v), z = z(u, v);
		if (Math.hypot(x, z) >= a.outside()) a.add(x, y, z, a.pick(palette, x, y, z));
	}

	double noise(double u, double y, double v) {
		return a.noise(u + side * 91, y, v);
	}

	void step(Runnable step) {
		a.step(step);
	}

	// ------------------------------------------------------------------ shapes

	void box(int u0, int y0, int v0, int u1, int y1, int v1, String palette) {
		step(() -> {
			for (int u = u0; u <= u1; u++) for (int y = y0; y <= y1; y++) for (int v = v0; v <= v1; v++) set(u, y, v, palette);
		});
	}

	/** Only the outside of an ellipsoid, because nobody sees the rest. */
	void ball(double cu, double cy, double cv, double ru, double ry, double rv, String palette) {
		for (int from = (int) Math.floor(-ry); from <= ry; from += 4) {
			int start = from;
			step(() -> {
				for (int y = start; y < start + 4 && y <= ry; y++) for (int u = (int) -Math.ceil(ru); u <= ru; u++) for (int v = (int) -Math.ceil(rv); v <= rv; v++) {
					double d = u * u / (ru * ru) + y * y / (ry * ry) + v * v / (rv * rv);
					double in = Math.min(ru, Math.min(ry, rv));
					if (d <= 1 && (in < 3 || d > (1 - 1.9 / in) * (1 - 1.9 / in))) set((int) Math.round(cu) + u, (int) Math.round(cy) + y, (int) Math.round(cv) + v, palette);
				}
			});
		}
	}

	/** A round beam from one place to another, which may get thinner. */
	void tube(double u0, double y0, double v0, double u1, double y1, double v1, double r0, double r1, String palette) {
		step(() -> {
			double length = Math.sqrt((u1 - u0) * (u1 - u0) + (y1 - y0) * (y1 - y0) + (v1 - v0) * (v1 - v0));
			int parts = (int) Math.ceil(length * 1.5);
			for (int i = 0; i <= parts; i++) {
				double t = i / (double) parts, r = r0 + (r1 - r0) * t;
				double cu = u0 + (u1 - u0) * t, cy = y0 + (y1 - y0) * t, cv = v0 + (v1 - v0) * t;
				int reach = (int) Math.ceil(r);
				for (int u = -reach; u <= reach; u++) for (int y = -reach; y <= reach; y++) for (int v = -reach; v <= reach; v++) {
					if (u * u + y * y + v * v <= r * r + 0.3) set((int) Math.round(cu) + u, (int) Math.round(cy) + y, (int) Math.round(cv) + v, palette);
				}
			}
		});
	}

	/** An upright tower, hollow, with another radius at the top than at the foot. */
	void tower(int cu, int y0, int cv, double r0, double r1, int height, String palette) {
		for (int from = 0; from <= height; from += 8) {
			int start = from;
			step(() -> {
				for (int k = start; k < start + 8 && k <= height; k++) {
					double r = r0 + (r1 - r0) * k / Math.max(1, height);
					int reach = (int) Math.ceil(r);
					for (int u = -reach; u <= reach; u++) for (int v = -reach; v <= reach; v++) {
						double d = Math.hypot(u, v);
						if (d <= r + 0.2 && (d > r - 1.7 || k == height || k == 0)) set(cu + u, y0 + k, cv + v, palette);
					}
				}
			});
		}
	}

	/** A wheel that faces the players. */
	void wheel(int cu, int cy, int v, double inner, double outer, int depth, String palette) {
		step(() -> {
			int r = (int) Math.ceil(outer);
			for (int u = -r; u <= r; u++) for (int y = -r; y <= r; y++) {
				double d = Math.hypot(u, y);
				if (d <= outer && d >= inner) for (int k = 0; k < depth; k++) set(cu + u, cy + y, v + k, palette);
			}
		});
	}

	/** The same with teeth and spokes. */
	void gear(int cu, int cy, int v, int radius, String metal) {
		step(() -> {
			for (int u = -radius - 2; u <= radius + 2; u++) for (int y = -radius - 2; y <= radius + 2; y++) {
				double d = Math.hypot(u, y), angle = Math.atan2(u, y);
				boolean tooth = d <= radius + 1.8 && d > radius - 0.5 && Math.sin(angle * Math.round(radius * 0.9)) > 0;
				boolean rim = d <= radius && d > radius * 0.76;
				boolean spoke = d <= radius && Math.abs(Math.sin(angle * 3)) * d < 1.6;
				if (tooth || rim || spoke || d < radius * 0.28) for (int k = 0; k < 3; k++) set(cu + u, cy + y, v + k, d < radius * 0.14 ? "iron_block" : metal);
			}
		});
	}

	/** Where a mountain stands, how large it is and how much its ridges stick out, from 0 to 1. */
	record Mountain(int u, int v, double radius, int y0, int height, double rough) {
	}

	/** Blocks above its foot, or -1 beside it. */
	private int height(Mountain m, int du, int dv) {
		double t = 1 - Math.hypot(du, dv) / m.radius;
		if (t <= 0) return -1;
		double ridge = (1 - Math.abs(noise((m.u + du) * 0.055, 4, (m.v + dv) * 0.055)) * 1.6) * m.rough;
		double crag = noise((m.u + du) * 0.16, 8, (m.v + dv) * 0.16) * 0.16 * m.rough;
		return (int) (m.height * (0.55 * t + 0.45 * t * t * (3 - 2 * t)) * (1 - m.rough * 0.5 + ridge * 0.5 + crag));
	}

	/** @param snow height from which the second palette takes over */
	Mountain mountain(int cu, int cv, double radius, int y0, int height, double rough, String rock, String cap, int snow) {
		Mountain m = new Mountain(cu, cv, radius, y0, height, rough);
		int r = (int) Math.ceil(radius);
		for (int from = -r; from <= r; from += 6) {
			int start = from;
			step(() -> {
				for (int u = start; u < start + 6 && u <= r; u++) for (int v = -r; v <= r; v++) {
					int h = height(m, u, v), skin = 6 + (int) (height / radius * 3);
					for (int k = Math.max(0, h - skin); k <= h; k++) set(cu + u, y0 + k, cv + v, y0 + k > snow + noise((cu + u) * 0.15, 1, (cv + v) * 0.15) * 14 && k > h - 4 ? cap : rock);
				}
			});
		}
		return m;
	}

	/** Runs down the front of a mountain. @param lean blocks to the side on the way down */
	void stream(Mountain m, int width, int from, double lean, String liquid) {
		step(() -> {
			int last = -1;
			for (int d = from; d <= m.radius; d++) {
				int side = (int) Math.round(from * 0.4 * Math.signum(lean) + lean * d / m.radius + noise(d * 0.13, 3, lean) * 2.5);
				int h = height(m, side, -d);
				if (h < 0) break;
				for (int w = 0; w < width; w++) for (int k = Math.min(h, last < 0 ? h : last); k <= Math.max(h, last); k++) set(m.u + side + w, m.y0 + k + 1, m.v - d, liquid);
				last = h;
			}
		});
	}

	/** A floating island large enough for hills. */
	void island(int cu, int y, int cv, double radius, double depth, double hills, String grass, String body) {
		int r = (int) Math.ceil(radius * 1.3);
		for (int from = -r; from <= r; from += 6) {
			int start = from;
			step(() -> {
				for (int u = start; u < start + 6 && u <= r; u++) for (int v = -r; v <= r; v++) {
					double d = Math.hypot(u, v) / (radius * (1 + 0.32 * noise((cu + u) * 0.09, y * 0.1, (cv + v) * 0.09)));
					if (d >= 1) continue;
					int up = hill(cu + u, cv + v, d, hills);
					int hang = (int) (Math.pow(1 - d, 0.7) * depth * (0.7 + 0.55 * noise((cu + u) * 0.2, 7, (cv + v) * 0.2))) + 1;
					for (int k = -hang; k <= up; k++) {
						if (k > -hang + 4 && k < up - 4) continue;
						set(cu + u, y + k, cv + v, k == up ? grass : body);
					}
				}
			});
		}
	}

	private int hill(int u, int v, double d, double hills) {
		return (int) Math.max(0, hills * Math.pow(1 - d, 0.8) * (0.75 + 0.75 * noise(u * 0.08, 3, v * 0.08)));
	}

	/** Falls straight down and gets a little frayed at its lower end. */
	void fall(int u0, int u1, int y0, int y1, int v, String liquid) {
		step(() -> {
			for (int u = u0; u <= u1; u++) for (int y = y0 + (int) (6 + noise(u * 0.9, 2, v) * 6); y <= y1; y++) set(u, y, v, liquid);
		});
	}

	/** Round crown on a trunk that stands on whatever is there. Over nothing none grows. */
	void tree(int u, int y, int v, int height, double crown, String log, String leaves) {
		step(() -> {
			int foot = y + 24;
			while (foot > y - 20 && a.air(x(u, v), foot - 1, z(u, v))) foot--;
			if (foot == y - 20) return;
			for (int k = 0; k < height; k++) set(u, foot + k, v, log);
			int r = (int) Math.ceil(crown);
			for (int du = -r; du <= r; du++) for (int dy = -r; dy <= r; dy++) for (int dv = -r; dv <= r; dv++) {
				double d = Math.sqrt(du * du + dy * dy * 1.7 + dv * dv);
				if (d <= crown + noise((u + du) * 0.5, dy * 0.5, (v + dv) * 0.5) * 1.3) add(u + du, foot + height + dy, v + dv, leaves);
			}
		});
	}

	/** Flat below, billowing above. */
	void cloud(int cu, int y, int cv, double size, String white) {
		step(() -> {
			int r = (int) (size * 1.6);
			for (int u = -r; u <= r; u++) for (int v = -r / 2; v <= r / 2; v++) {
				double d = Math.hypot(u / 1.6, v / 0.75) / size;
				if (d >= 1) continue;
				int up = (int) ((1 - d) * size * (0.45 + 0.5 * noise((cu + u) * 0.17, 6, (cv + v) * 0.17)));
				for (int k = 0; k <= up; k++) if (k == 0 || k > up - 2) set(cu + u, y + k, cv + v, white);
			}
		});
	}

	/** Half a circle of stone with this much room below it. */
	void arch(int cu, int y0, int v, int radius, int thick, int depth, String palette) {
		step(() -> {
			for (int u = -radius - thick; u <= radius + thick; u++) for (int y = 0; y <= radius + thick; y++) {
				double d = Math.hypot(u, y);
				if (d >= radius && d <= radius + thick) for (int k = 0; k < depth; k++) set(cu + u, y0 + y, v + k, palette);
			}
		});
	}

	/** Bars of a picture from rows of characters, the first row on top. A space stays empty. */
	void picture(int u0, int y0, int v, int depth, int scale, java.util.function.Function<Character, String> colors, String... rows) {
		step(() -> {
			for (int row = 0; row < rows.length; row++) for (int i = 0; i < rows[row].length(); i++) {
				char c = rows[row].charAt(i);
				if (c == ' ') continue;
				for (int du = 0; du < scale; du++) for (int dy = 0; dy < scale; dy++) for (int k = 0; k < depth; k++) set(u0 + i * scale + du, y0 + (rows.length - 1 - row) * scale + dy, v + k, colors.apply(c));
			}
		});
	}

	/** One of the clouds, islands or whatever stands between the large pieces. */
	int pick(int least, int most) {
		return least + a.random.nextInt(most - least + 1);
	}
}
