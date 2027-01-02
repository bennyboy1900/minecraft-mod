package dev.kilabor.life;

import dev.kilabor.sim.Body;

import java.util.Arrays;

/**
 * The eyes. Rays go out from the head like looks, and each ends at the first thing in its way, so nobody ever knows what
 * is behind a wall. Besides that a bot only feels its own body and knows what is in its pockets.
 */
public final class Sight {
	public static final float[] SIDE = {-55, -38, -24, -13, -5, 0, 5, 13, 24, 38, 55}, UP = {-42, -22, -9, 0, 9, 22, 42};
	public static final int RAYS = SIDE.length * UP.length, FAR = 32;
	private static final int KINDS = Stuff.COUNT - 1, FEEL = 8 * 3, SELF = 20, AIM = Stuff.COUNT + 3, GOAL = 4;
	private static final int AT_FEEL = RAYS * KINDS, AT_SELF = AT_FEEL + FEEL, AT_AIM = AT_SELF + SELF, AT_BAG = AT_AIM + AIM, AT_HAND = AT_BAG + Thing.COUNT * 2, AT_TASK = AT_HAND + Thing.HELD.length + 1, AT_GOAL = AT_TASK + Task.COUNT, AT_LAST = AT_GOAL + GOAL;
	public static final int SIZE = AT_LAST + Arrays.stream(Life.KEYS).limit(5).sum();

	private Sight() {
	}

	/** Distance to that body along a look, or -1. */
	static double box(double ex, double ey, double ez, double dx, double dy, double dz, Place.Foe f) {
		double r = f.wide() / 2, from = 0, to = 1e9;
		for (int i = 0; i < 3; i++) {
			double e = i == 0 ? ex : i == 1 ? ey : ez, d = i == 0 ? dx : i == 1 ? dy : dz, lo = i == 0 ? f.x() - r : i == 1 ? f.y() : f.z() - r, hi = i == 0 ? f.x() + r : i == 1 ? f.y() + f.high() : f.z() + r;
			if (Math.abs(d) < 1e-9) {
				if (e < lo || e > hi) return -1;
				continue;
			}
			double a = (lo - e) / d, b = (hi - e) / d;
			from = Math.max(from, Math.min(a, b));
			to = Math.min(to, Math.max(a, b));
		}
		return from <= to ? from : -1;
	}

	/** @param gx where the task wants him to go, NaN if he has to find out himself */
	public static void see(Life b, Place w, Task task, double gx, double gy, double gz, float[] o, int at) {
		Arrays.fill(o, at, at + SIZE, 0);
		double ex = b.x, ey = b.eyeY(), ez = b.z;
		var foes = w.foes(b);
		int ray = at;
		for (float up : UP) {
			float p = Math.clamp(b.pitch + up, -90, 90) * Body.DEG;
			double cp = Math.cos(p), dy = -Math.sin(p);
			for (float side : SIDE) {
				float a = (b.yaw + side) * Body.DEG;
				double dx = -Math.sin(a) * cp, dz = Math.cos(a) * cp;
				int px = Body.floor(ex), py = Body.floor(ey), pz = Body.floor(ez), sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
				double ix = Math.abs(dx) < 1e-9 ? 1e9 : Math.abs(1 / dx), iy = Math.abs(dy) < 1e-9 ? 1e9 : Math.abs(1 / dy), iz = Math.abs(dz) < 1e-9 ? 1e9 : Math.abs(1 / dz);
				double tx = (dx > 0 ? px + 1 - ex : ex - px) * ix, ty = (dy > 0 ? py + 1 - ey : ey - py) * iy, tz = (dz > 0 ? pz + 1 - ez : ez - pz) * iz, t = 0;
				byte hit = 0;
				while (t <= FAR) {
					if (tx < ty && tx < tz) {
						px += sx;
						t = tx;
						tx += ix;
					} else if (ty < tz) {
						py += sy;
						t = ty;
						ty += iy;
					} else {
						pz += sz;
						t = tz;
						tz += iz;
					}
					byte c = w.seen(px, py, pz);
					if (c != 0) {
						hit = c;
						break;
					}
				}
				for (Place.Foe f : foes) {
					if (f.dead()) continue;
					double d = box(ex, ey, ez, dx, dy, dz, f);
					if (d >= 0 && d < t) {
						t = d;
						hit = Stuff.MONSTER;
					}
				}
				if (hit != 0 && t <= FAR) o[ray + hit - 1] = 0.15F + (float) (1.35 / (1 + t / 3));
				ray += KINDS;
			}
		}
		int k = at + AT_FEEL, by = Body.floor(b.y + 0.01);
		for (int i = 0; i < 8; i++) {
			float a = (b.yaw + i * 45) * Body.DEG;
			int fx = Body.floor(b.x - Math.sin(a) * 0.9), fz = Body.floor(b.z + Math.cos(a) * 0.9);
			if (Stuff.solid(w.get(fx, by, fz))) o[k] = 1;
			if (Stuff.solid(w.get(fx, by + 1, fz))) o[k + 1] = 1;
			if (!Stuff.solid(w.get(fx, by - 1, fz))) o[k + 2] = Stuff.solid(w.get(fx, by - 2, fz)) ? 0.5F : 1;
			k += 3;
		}
		k = at + AT_SELF;
		double sin = Math.sin(b.yaw * Body.DEG), cos = Math.cos(b.yaw * Body.DEG);
		o[k++] = b.pitch / 45;
		o[k++] = (float) Math.cos(b.pitch * Body.DEG) * 2 - 1;
		o[k++] = (float) (-sin * b.vx + cos * b.vz) * 5;
		o[k++] = (float) (cos * b.vx + sin * b.vz) * 5;
		o[k++] = (float) b.vy * 1.5F;
		o[k++] = b.ground ? 1 : 0;
		o[k++] = b.water ? 1 : 0;
		o[k++] = b.lava ? 1 : 0;
		o[k++] = b.bumped ? 1 : 0;
		o[k++] = b.health / 20;
		o[k++] = 1 - b.air();
		o[k++] = (float) Math.min(2, b.fallen / 8);
		o[k++] = b.charge();
		o[k++] = b.sprint ? 1 : 0;
		o[k++] = b.cooks() ? 1 : 0;
		o[k++] = b.near(w, Stuff.TABLE) ? 1 : 0;
		o[k++] = b.near(w, Stuff.FURNACE) ? 1 : 0;
		o[k++] = (float) sin;
		o[k++] = (float) cos;
		o[k] = 1;
		k = at + AT_AIM;
		o[k + b.aim] = 1;
		o[k + Stuff.COUNT] = b.aim == 0 ? 0 : 1 - (float) (b.far / Life.REACH);
		o[k + Stuff.COUNT + 1] = b.crack;
		o[k + Stuff.COUNT + 2] = b.aim != 0 && b.yields() ? 1 : 0;
		k = at + AT_BAG;
		for (int i = 0; i < Thing.COUNT; i++) {
			int n = b.bag[i];
			if (n <= 0) continue;
			o[k + 2 * i] = 1;
			o[k + 2 * i + 1] = Math.min(2, n / 8F);
		}
		k = at + AT_HAND;
		if (b.hand == null) o[k] = 1;
		else for (int i = 0; i < Thing.HELD.length; i++) if (Thing.HELD[i] == b.hand) o[k + 1 + i] = 1;
		o[at + AT_TASK + task.ordinal()] = 1;
		if (!Double.isNaN(gx)) {
			k = at + AT_GOAL;
			double dx = gx - b.x, dz = gz - b.z, d = Math.max(0.01, Math.hypot(dx, dz));
			o[k] = (float) ((-sin * dx + cos * dz) / d);
			o[k + 1] = (float) ((cos * dx + sin * dz) / d);
			o[k + 2] = (float) Math.min(2, d / 10);
			o[k + 3] = (float) Math.clamp((gy - b.y) / 4, -2, 2);
		}
		k = at + AT_LAST;
		for (int h = 0; h < 5; h++) {
			o[k + b.keys[h]] = 1;
			k += Life.KEYS[h];
		}
	}
}
