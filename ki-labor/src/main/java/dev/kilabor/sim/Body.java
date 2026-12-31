package dev.kilabor.sim;

/**
 * Moves exactly like a player: same gravity, friction, jump height, sprinting and swimming as in the real game. The
 * simulation and the bots in a real world use this one class, so what was learned in one place works in the other.
 */
public class Body {
	public static final float DEG = (float) (Math.PI / 180);

	public double x, y, z, vx, vy, vz;
	public float yaw, pitch;
	public float width = 0.6F, height = 1.8F, eye = 1.62F;
	/** Blocks per tick as the game counts them, 0.1 for a player. */
	public float speed = 0.1F;
	/** Setting of the laboratory, 1 is like a player. */
	public float pace = 1;
	public boolean ground, bumped, water, lava, sprint, sneak;
	public double fallen;
	/** How far it fell when it landed in this tick, otherwise 0. */
	public double landed;
	/** Where the last gust of wind or blow of a mace threw it up. A fall back to there does not hurt. NaN if there was none. */
	public double lifted = Double.NaN;
	/** How far it really got in the last tick. */
	public double mx, my, mz;
	private int jumpWait;

	// What the keys say.
	public int forward, strafe;
	public boolean jump, wantSprint, wantSneak;
	/** Drawing a bow, eating or holding up a shield makes slow. */
	public boolean slowed;

	public void place(double x, double y, double z, float yaw) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.yaw = yaw;
		pitch = 0;
		vx = vy = vz = 0;
		fallen = landed = 0;
		lifted = Double.NaN;
		mx = my = mz = 0;
		ground = bumped = water = lava = sprint = sneak = false;
		jumpWait = 0;
		forward = strafe = 0;
		jump = wantSprint = wantSneak = slowed = false;
	}

	public double eyeY() {
		return y + (sneak ? eye - 0.35F : eye);
	}

	public void turn(float dy, float dp) {
		yaw = wrap(yaw + dy);
		pitch = Math.clamp(pitch + dp, -90, 90);
	}

	public static float wrap(float a) {
		a %= 360;
		return a >= 180 ? a - 360 : a < -180 ? a + 360 : a;
	}

	public void physics(Grid g) {
		landed = 0;
		int bx = floor(x), by = floor(y + 0.1), bz = floor(z);
		byte feet = g.get(bx, by, bz), belly = g.get(bx, floor(y + 0.7), bz);
		water = feet == Grid.WATER || belly == Grid.WATER;
		lava = feet == Grid.LAVA || belly == Grid.LAVA;
		sneak = wantSneak && !water;
		if (forward <= 0 || sneak || slowed || bumped) sprint = false;
		else if (wantSprint) sprint = true;
		float f = forward * 0.98F, s = strafe * 0.98F;
		if (sneak) {
			f *= 0.3F;
			s *= 0.3F;
		}
		if (slowed) {
			f *= 0.2F;
			s *= 0.2F;
		}
		if (jumpWait > 0) jumpWait--;
		if (jump && (water || lava)) vy += 0.04;
		else if (jump && ground && jumpWait == 0) {
			vy = 0.42;
			jumpWait = 10;
			if (sprint) {
				vx -= Math.sin(yaw * DEG) * 0.2;
				vz += Math.cos(yaw * DEG) * 0.2;
			}
		}
		if (!jump) jumpWait = 0;
		float push = (water || lava ? 0.02F : ground ? speed * (sprint ? 1.3F : 1) : sprint ? 0.026F : 0.02F) * pace;
		double len = f * f + s * s;
		if (len > 1e-6) {
			double k = push / Math.max(1, Math.sqrt(len)), sin = Math.sin(yaw * DEG), cos = Math.cos(yaw * DEG);
			vx += (s * cos - f * sin) * k;
			vz += (f * cos + s * sin) * k;
		}
		boolean stood = ground;
		double ox = x, oy = y, oz = z;
		move(g);
		mx = x - ox;
		my = y - oy;
		mz = z - oz;
		if (water) {
			vx *= sprint ? 0.9 : 0.8;
			vz *= sprint ? 0.9 : 0.8;
			vy = vy * 0.8 - 0.005;
			if (bumped && jump) vy = 0.3;
			fallen = 0;
		} else if (lava) {
			vx *= 0.5;
			vz *= 0.5;
			vy = vy * 0.5 - 0.02;
			if (bumped && jump) vy = 0.3;
			fallen *= 0.5;
		} else {
			vy = (vy - 0.08) * 0.98;
			double drag = stood ? 0.546 : 0.91;
			vx *= drag;
			vz *= drag;
		}
		if (Math.abs(vx) < 0.003) vx = 0;
		if (Math.abs(vz) < 0.003) vz = 0;
	}

	private void move(Grid g) {
		double dx = vx, dy = vy, dz = vz;
		if (sneak && ground && dy <= 0) {
			// Nobody who sneaks falls off an edge.
			while (dx != 0 && free(g, x + dx, y - 0.6, z)) dx = Math.abs(dx) < 0.05 ? 0 : dx - Math.signum(dx) * 0.05;
			while (dz != 0 && free(g, x, y - 0.6, z + dz)) dz = Math.abs(dz) < 0.05 ? 0 : dz - Math.signum(dz) * 0.05;
			while (dx != 0 && dz != 0 && free(g, x + dx, y - 0.6, z + dz)) {
				dx = Math.abs(dx) < 0.05 ? 0 : dx - Math.signum(dx) * 0.05;
				dz = Math.abs(dz) < 0.05 ? 0 : dz - Math.signum(dz) * 0.05;
			}
			vx = dx;
			vz = dz;
		}
		double before = y, my = sweepY(g, x, y, z, dy);
		y += my;
		boolean down = dy < 0 && my != dy;
		double ox = x, oy = y, oz = z;
		double mx = sweepX(g, x, y, z, dx);
		x += mx;
		double mz = sweepZ(g, x, y, z, dz);
		z += mz;
		boolean hx = mx != dx, hz = mz != dz;
		if ((hx || hz) && (ground || down)) {
			// Slabs and stairs are simply walked up.
			double up = sweepY(g, ox, oy, oz, 0.6), sx = sweepX(g, ox, oy + up, oz, dx), sz = sweepZ(g, ox + sx, oy + up, oz, dz);
			if (sx * sx + sz * sz > mx * mx + mz * mz + 1e-9) {
				x = ox + sx;
				z = oz + sz;
				y = oy + up + sweepY(g, x, oy + up, z, -up);
				hx = sx != dx;
				hz = sz != dz;
				down = true;
			}
		}
		bumped = hx || hz;
		if (hx) vx = 0;
		if (hz) vz = 0;
		if (my != dy) vy = 0;
		double fell = before - y;
		if (fell > 0) fallen += fell;
		if (down) {
			// Water at the feet catches every fall, even if it was reached in this very tick.
			landed = g.get(floor(x), floor(y + 0.1), floor(z)) == Grid.WATER ? 0 : fallen;
			if (landed > 0 && !Double.isNaN(lifted)) {
				landed = Math.clamp(lifted - y, 0, landed);
				lifted = Double.NaN;
			}
			fallen = 0;
		}
		ground = down;
	}

	/** Whether the body would have room there. */
	public boolean free(Grid g, double px, double py, double pz) {
		double r = width / 2 - 1e-7;
		int x0 = floor(px - r), x1 = floor(px + r), z0 = floor(pz - r), z1 = floor(pz + r), y0 = floor(py - 1), y1 = floor(py + height - 1e-7);
		for (int by = y0; by <= y1; by++) for (int bz = z0; bz <= z1; bz++) for (int bx = x0; bx <= x1; bx++) {
			float t = g.top(bx, by, bz);
			if (t > 0 && by + t > py + 1e-7 && by < py + height - 1e-7) return false;
		}
		return true;
	}

	private double sweepY(Grid g, double px, double py, double pz, double dy) {
		if (dy == 0) return 0;
		double r = width / 2 - 1e-7;
		int x0 = floor(px - r), x1 = floor(px + r), z0 = floor(pz - r), z1 = floor(pz + r);
		int y0 = floor(Math.min(py, py + dy)) - 1, y1 = floor(Math.max(py, py + dy) + height);
		for (int by = y0; by <= y1; by++) for (int bz = z0; bz <= z1; bz++) for (int bx = x0; bx <= x1; bx++) {
			float t = g.top(bx, by, bz);
			if (t <= 0) continue;
			if (dy < 0 && by + t <= py + 1e-6) dy = Math.max(dy, Math.min(0, by + t - py));
			else if (dy > 0 && by >= py + height - 1e-6) dy = Math.min(dy, Math.max(0, by - py - height));
		}
		return dy;
	}

	private double sweepX(Grid g, double px, double py, double pz, double dx) {
		if (dx == 0) return 0;
		double r = width / 2;
		int z0 = floor(pz - r + 1e-7), z1 = floor(pz + r - 1e-7), y0 = floor(py) - 1, y1 = floor(py + height - 1e-6);
		int x0 = floor(Math.min(px, px + dx) - r), x1 = floor(Math.max(px, px + dx) + r);
		for (int by = y0; by <= y1; by++) for (int bz = z0; bz <= z1; bz++) for (int bx = x0; bx <= x1; bx++) {
			float t = g.top(bx, by, bz);
			if (t <= 0 || by + t <= py + 1e-6) continue;
			if (dx > 0 && bx >= px + r - 1e-6) dx = Math.min(dx, Math.max(0, bx - px - r));
			else if (dx < 0 && bx + 1 <= px - r + 1e-6) dx = Math.max(dx, Math.min(0, bx + 1 - px + r));
		}
		return dx;
	}

	private double sweepZ(Grid g, double px, double py, double pz, double dz) {
		if (dz == 0) return 0;
		double r = width / 2;
		int x0 = floor(px - r + 1e-7), x1 = floor(px + r - 1e-7), y0 = floor(py) - 1, y1 = floor(py + height - 1e-6);
		int z0 = floor(Math.min(pz, pz + dz) - r), z1 = floor(Math.max(pz, pz + dz) + r);
		for (int by = y0; by <= y1; by++) for (int bz = z0; bz <= z1; bz++) for (int bx = x0; bx <= x1; bx++) {
			float t = g.top(bx, by, bz);
			if (t <= 0 || by + t <= py + 1e-6) continue;
			if (dz > 0 && bz >= pz + r - 1e-6) dz = Math.min(dz, Math.max(0, bz - pz - r));
			else if (dz < 0 && bz + 1 <= pz - r + 1e-6) dz = Math.max(dz, Math.min(0, bz + 1 - pz + r));
		}
		return dz;
	}

	public static int floor(double v) {
		int i = (int) v;
		return v < i ? i - 1 : i;
	}
}
