package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

/** Monsters of the fast simulation. They follow simple rules, like the real ones. */
public final class Mob extends Fighter {
	public static final int ZOMBIE = 1, SKELETON = 2, SPIDER = 3, CREEPER = 4, ENDERMAN = 5, BLAZE = 6, RAVAGER = 7, DRAGON = 8;
	public static final String[] IDS = {"player", "zombie", "skeleton", "spider", "creeper", "enderman", "blaze", "ravager", "ender_dragon"};
	public static final String[] NAMES = {"Spieler", "Zombie", "Skelett", "Spinne", "Creeper", "Enderman", "Lohe", "Verwüster", "Drache"};
	private static final float[] HEALTH = {20, 20, 20, 16, 20, 40, 20, 100, 200}, DAMAGE = {1, 3, 3, 2, 22, 7, 5, 12, 10}, SPEED = {0.1F, 0.075F, 0.08F, 0.1F, 0.08F, 0.1F, 0.07F, 0.09F, 0.3F};

	private int wait, fuse, side = 1, phase;
	private double goalX, goalY, goalZ;

	public Mob(int kind) {
		this.kind = kind;
		team = 100;
		maxHealth = HEALTH[kind];
		speed = SPEED[kind];
		if (kind == SPIDER) {
			width = 1.4F;
			height = 0.9F;
			eye = 0.65F;
		} else if (kind == ENDERMAN) {
			height = 2.9F;
			eye = 2.55F;
		} else if (kind == RAVAGER) {
			width = 1.95F;
			height = 2.2F;
			eye = 1.8F;
		} else if (kind == DRAGON) {
			width = 5;
			height = 3;
			eye = 1.5F;
		} else if (kind == CREEPER) {
			height = 1.7F;
			eye = 1.45F;
		}
		equip(Kit.BARE);
	}

	/** For showing the fuse. */
	public boolean swelling() {
		return fuse > 0;
	}

	public void think(Arena a) {
		Rng rng = a.rng;
		sinceHit++;
		sinceHurt++;
		if (invulnerable > 0) invulnerable--;
		if (wait > 0) wait--;
		Fighter t = null;
		double near = 1e9;
		for (Fighter f : a.fighters) if (!f.dead && f.team != team) {
			double q = (f.x - x) * (f.x - x) + (f.z - z) * (f.z - z);
			if (q < near) {
				near = q;
				t = f;
			}
		}
		forward = strafe = 0;
		jump = false;
		if (t == null) return;
		double dx = t.x - x, dz = t.z - z, dist = Math.sqrt(near), dy = t.y - y;
		float want = (float) Math.toDegrees(Math.atan2(-dx, dz));
		if (kind != DRAGON) yaw = wrap(yaw + Math.clamp(wrap(want - yaw), -25, 25));
		pitch = (float) -Math.toDegrees(Math.atan2(t.eyeY() - eyeY(), dist + 1e-6));
		if (rng.chance(0.02)) side = -side;
		switch (kind) {
			case SKELETON -> {
				forward = dist > 12 ? 1 : dist < 5 ? -1 : 0;
				strafe = side;
				if (wait == 0 && dist < 16 && a.sees(this, t)) {
					double up = t.y + 1.1 - eyeY() + dist * 0.2, len = Math.sqrt(dx * dx + up * up + dz * dz), miss = 0.05;
					a.arrow(this, x, eyeY() - 0.1, z, dx / len + rng.gauss() * miss, up / len + rng.gauss() * miss, dz / len + rng.gauss() * miss, 1.6F, 2);
					wait = 35;
				}
			}
			case BLAZE -> {
				forward = dist > 8 ? 1 : 0;
				if (wait == 0 && dist < 20) {
					double up = t.y + 1 - eyeY(), len = Math.sqrt(dx * dx + up * up + dz * dz);
					a.arrow(this, x, eyeY() - 0.2, z, dx / len + rng.gauss() * 0.06, up / len, dz / len + rng.gauss() * 0.06, 0.9F, 5);
					a.arrows.getLast().fire = true;
					wait = ++phase % 3 == 0 ? 80 : 8;
				}
			}
			case CREEPER -> {
				if (dist < 3 && Math.abs(dy) < 3) fuse++;
				else fuse = Math.max(0, fuse - 1);
				forward = fuse > 0 ? 0 : 1;
				if (fuse >= 30) {
					for (Fighter f : a.fighters) if (f.team != team && !f.dead) {
						double q = Math.sqrt((f.x - x) * (f.x - x) + (f.y - y) * (f.y - y) + (f.z - z) * (f.z - z));
						if (q < 6) f.hurt(a, this, (float) (43 * Math.pow(1 - q / 6, 1.3)), x, z, false);
					}
					dead = true;
					a.died(this, null);
				}
			}
			case DRAGON -> {
				dragon(t, rng);
				if (dist < 3.5 && Math.abs(dy) < 3 && wait == 0) {
					t.hurt(a, this, DAMAGE[kind], x, z, false);
					wait = 20;
				}
			}
			default -> {
				forward = 1;
				if (kind == SPIDER && ground && dist > 2 && dist < 5 && rng.chance(0.1)) {
					vx += dx / dist * 0.4;
					vz += dz / dist * 0.4;
					vy = 0.4;
				}
				if (kind == ENDERMAN && sinceHurt == 1 && rng.chance(0.3)) {
					double nx = x + rng.range(-5, 5), nz = z + rng.range(-5, 5);
					if (free(a.grid, nx, y, nz) && !free(a.grid, nx, y - 0.5, nz)) {
						x = nx;
						z = nz;
					}
				}
				if (dist < 1.1 + width / 2 + 0.3 && Math.abs(dy) < 2 && wait == 0) {
					t.hurt(a, this, DAMAGE[kind], x, z, false);
					if (kind == RAVAGER) t.knock(1, -dx, -dz);
					sinceHit = 0;
					wait = 20;
				}
			}
		}
		if (bumped && ground) jump = true;
	}

	/** Circles, then dives at its victim and rests for a while on the ground. */
	private void dragon(Fighter t, Rng rng) {
		if (--fuse < 0) {
			phase = (phase + 1) % 3;
			fuse = phase == 2 ? 100 : 60;
			goalX = phase == 1 ? t.x : rng.range(8, 28);
			goalZ = phase == 1 ? t.z : rng.range(8, 28);
			goalY = phase == 0 ? 16 : phase == 1 ? t.y : 6;
		}
		double dx = goalX - x, dy = goalY - y, dz = goalZ - z, len = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-6, v = Math.min(0.45, len * 0.1);
		vx += (dx / len * v - vx) * 0.15;
		vy += (dy / len * v - vy) * 0.15;
		vz += (dz / len * v - vz) * 0.15;
		if (vx * vx + vz * vz > 0.001) yaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
		x += vx;
		y += vy;
		z += vz;
	}

	@Override
	public void physics(Grid g) {
		if (kind == DRAGON) return;
		super.physics(g);
		if (kind == BLAZE && vy < 0) vy *= 0.6;
	}
}
