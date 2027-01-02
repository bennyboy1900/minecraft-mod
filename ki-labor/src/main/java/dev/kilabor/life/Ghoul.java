package dev.kilabor.life;

import dev.kilabor.sim.Body;

/** A zombie: walks straight at the bot and hits what it can reach. */
public final class Ghoul extends Body implements Place.Foe {
	public float health, full, fist;
	public int hurt, dying;
	private int wait;

	public Ghoul born(double x, double y, double z, float health, float pace, float fist) {
		place(x, y, z, 0);
		height = 1.95F;
		speed = 0.054F * pace;
		full = this.health = health;
		this.fist = fist;
		return this;
	}

	public void tick(Patch w, Life b) {
		if (hurt > 0) hurt--;
		if (wait > 0) wait--;
		if (dead()) {
			dying++;
			return;
		}
		double dx = b.x - x, dz = b.z - z, d = Math.hypot(dx, dz);
		yaw = (float) (Math.atan2(-dx, dz) / DEG);
		forward = b.dead || d < 0.5 || d > 24 ? 0 : 1;
		jump = forward > 0 && bumped || water;
		physics(w);
		if (landed > 3) health -= (float) Math.ceil(landed - 3);
		if (!b.dead && wait == 0 && d < 1.45 && Math.abs(b.y - y) < 1.6) {
			wait = 20;
			b.struck(fist, x, z);
		}
	}

	@Override
	public double x() {
		return x;
	}

	@Override
	public double y() {
		return y;
	}

	@Override
	public double z() {
		return z;
	}

	@Override
	public float wide() {
		return width;
	}

	@Override
	public float high() {
		return height;
	}

	@Override
	public boolean dead() {
		return health <= 0;
	}

	@Override
	public boolean hit(Life by, float damage) {
		if (hurt > 0) return false;
		hurt = 10;
		health -= damage;
		double dx = x - by.x, dz = z - by.z, l = Math.max(0.01, Math.hypot(dx, dz)), k = by.sprint ? 0.8 : 0.4;
		vx = vx / 2 + dx / l * k;
		vz = vz / 2 + dz / l * k;
		if (ground) vy = Math.min(0.4, vy / 2 + 0.4);
		return true;
	}
}
