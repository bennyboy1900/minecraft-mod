package dev.kilabor.sim;

/**
 * What a bot sees, as numbers around zero. Everything is relative to where it looks, so that a trick learned towards
 * the north works towards the east as well.
 */
public final class Senses {
	public static final int GENES = 6;
	/** What came later, at the very end, so that older networks can go on, see {@link dev.kilabor.lab.Graft}. */
	public static final int EXTRA = 45;
	/** What the first version could already do. The places of these inputs never change. */
	private static final int FIRST = 6;
	private static final int SELF = 26, BLOCKS = 4 + 7 * 3 * 5 + 10, TASK = 9 + Task.COUNT, FOE = 31, FRIEND = 6, ARROW = 7;
	public static final int SIZE = SELF + BLOCKS + TASK + 2 * FOE + FRIEND + ARROW + GENES + EXTRA;

	private Senses() {
	}

	private static float c(double v) {
		return (float) Math.max(-2, Math.min(2, v));
	}

	public static void fill(float[] o, int at, Fighter me, Arena a, Goal goal) {
		java.util.Arrays.fill(o, at, at + SIZE, 0);
		int i = at;
		double sin = Math.sin(me.yaw * Body.DEG), cos = Math.cos(me.yaw * Body.DEG);
		o[i++] = c((-sin * me.vx + cos * me.vz) * 4);
		o[i++] = c((cos * me.vx + sin * me.vz) * 4);
		o[i++] = c(me.vy * 1.5);
		o[i++] = me.ground ? 1 : 0;
		o[i++] = me.water || me.lava ? 1 : 0;
		o[i++] = me.pitch / 90;
		o[i++] = me.sprint ? 1 : 0;
		o[i++] = me.sneak ? 1 : 0;
		o[i++] = me.health / me.maxHealth;
		o[i++] = me.charge();
		if (me.slot < FIRST) o[i + me.slot] = 1;
		i += FIRST;
		o[i++] = me.shielding() ? 1 : 0;
		o[i++] = me.disabled > 0 ? 1 : 0;
		o[i++] = Math.min(1, me.using / 20F);
		o[i++] = me.arrows > 0 && me.kit.bow() ? 1 : 0;
		o[i++] = me.blocks > 0 ? 1 : 0;
		o[i++] = me.bucket ? 1 : 0;
		o[i++] = me.apples > 0 ? 1 : 0;
		o[i++] = c(me.fallen / 10);
		o[i++] = me.invulnerable > 10 ? 1 : 0;
		o[i++] = me.kit.sword() * 0.2F + me.kit.armor() * 0.05F;
		// Blocks around, in the direction of the look.
		Grid g = a.grid;
		Arena.Hit h = a.look(me, Fighter.BUILD_REACH + 1);
		o[i++] = h.hit ? (float) (1 - h.dist / (Fighter.BUILD_REACH + 1)) : 0;
		o[i++] = h.hit ? h.ny : 0;
		o[i++] = h.hit && h.ny == 0 ? 1 : 0;
		o[i++] = h.hit && h.dist <= Fighter.BUILD_REACH ? 1 : 0;
		int fy = Body.floor(me.y + 0.01);
		for (int f = -1; f <= 5; f++) for (int s = -1; s <= 1; s++) {
			int bx = Body.floor(me.x - sin * f + cos * s), bz = Body.floor(me.z + cos * f + sin * s);
			for (int y = -2; y <= 2; y++) {
				byte b = g.get(bx, fy + y, bz);
				o[i++] = b == Grid.LAVA ? -1 : b == Grid.WATER ? -0.4F : Grid.solid(b) ? 1 : 0;
			}
		}
		for (int k = -2; k <= 4; k++) o[i++] = g.top(Body.floor(me.x - sin * 0.35 * k), fy - 1, Body.floor(me.z + cos * 0.35 * k)) > 0 ? 1 : 0;
		o[i++] = g.top(Body.floor(me.x + cos * 0.5), fy - 1, Body.floor(me.z + sin * 0.5)) > 0 ? 1 : 0;
		o[i++] = g.top(Body.floor(me.x - cos * 0.5), fy - 1, Body.floor(me.z - sin * 0.5)) > 0 ? 1 : 0;
		int deep = 0;
		int mx = Body.floor(me.x), mz = Body.floor(me.z);
		while (deep < 32 && !Grid.solid(g.get(mx, fy - 1 - deep, mz)) && g.get(mx, fy - 1 - deep, mz) != Grid.WATER) deep++;
		o[i++] = me.ground ? 0 : c((me.y - fy + deep) / 16);
		// Where to go.
		if (goal != null && goal.task >= 0) {
			double dx = goal.x - me.x, dy = goal.y - me.y, dz = goal.z - me.z, f = -sin * dx + cos * dz, s = cos * dx + sin * dz, len = Math.sqrt(dx * dx + dz * dz) + 1e-6;
			o[i] = c(f / 8);
			o[i + 1] = c(s / 8);
			o[i + 2] = c(dy / 4);
			o[i + 3] = (float) (f / len);
			o[i + 4] = (float) (s / len);
			o[i + 5] = c(len / 4);
			dx = goal.nx - me.x;
			dz = goal.nz - me.z;
			o[i + 6] = c((-sin * dx + cos * dz) / 8);
			o[i + 7] = c((cos * dx + sin * dz) / 8);
			o[i + 8] = c((goal.ny - me.y) / 4);
			o[i + 9 + goal.task] = 1;
		}
		i += TASK;
		Fighter first = null, second = null, friend = null;
		double n1 = 1e9, n2 = 1e9, nf = 1e9;
		for (Fighter f : a.fighters) {
			if (f == me || f.dead) continue;
			double dx = f.x - me.x, dy = f.y - me.y, dz = f.z - me.z, q = dx * dx + dy * dy + dz * dz;
			if (f.team == me.team) {
				if (q < nf) {
					nf = q;
					friend = f;
				}
			} else if (q < n1) {
				second = first;
				n2 = n1;
				first = f;
				n1 = q;
			} else if (q < n2) {
				second = f;
				n2 = q;
			}
		}
		if (first != null) foe(o, i, me, first, sin, cos);
		i += FOE;
		if (second != null) foe(o, i, me, second, sin, cos);
		i += FOE;
		if (friend != null) {
			double dx = friend.x - me.x, dz = friend.z - me.z;
			o[i] = 1;
			o[i + 1] = c((-sin * dx + cos * dz) / 8);
			o[i + 2] = c((cos * dx + sin * dz) / 8);
			o[i + 3] = c(Math.sqrt(nf) / 8);
			o[i + 4] = friend.health / friend.maxHealth;
			o[i + 5] = friend.sinceHurt < 20 ? 1 : 0;
		}
		i += FRIEND;
		Arrow next = null;
		double na = 400;
		for (Arrow r : a.arrows) {
			if (r.by == me || r.by != null && r.by.team == me.team) continue;
			double dx = r.x - me.x, dy = r.y - me.y - 1, dz = r.z - me.z, q = dx * dx + dy * dy + dz * dz;
			if (q < na && dx * r.vx + dz * r.vz < 0) {
				na = q;
				next = r;
			}
		}
		if (next != null) {
			double dx = next.x - me.x, dz = next.z - me.z;
			o[i] = 1;
			o[i + 1] = c((-sin * dx + cos * dz) / 8);
			o[i + 2] = c((cos * dx + sin * dz) / 8);
			o[i + 3] = c((next.y - me.y) / 4);
			o[i + 4] = c((-sin * next.vx + cos * next.vz) / 2);
			o[i + 5] = c((cos * next.vx + sin * next.vz) / 2);
			o[i + 6] = c(1 - Math.sqrt(na) / 20);
		}
		i += ARROW;
		if (me.genes != null) System.arraycopy(me.genes, 0, o, i, GENES);
		i += GENES;
		if (goal == null || goal.task < 0) more(o, i, me, first, a, sin, cos);
	}

	/** Everything about maces, spears, wind, minecarts and totems. */
	private static void more(float[] o, int i, Fighter me, Fighter foe, Arena a, double sin, double cos) {
		if (me.slot >= FIRST) o[i + me.slot - FIRST] = 1;
		i += Fighter.SLOTS - FIRST;
		Kit.Arms k = me.kit.arms();
		o[i++] = k.mace() ? 1 : 0;
		o[i++] = k.spear() ? 1 : 0;
		o[i++] = me.wind > 0 ? 1 : 0;
		o[i++] = me.windWait > 0 ? 1 : 0;
		o[i++] = me.carts > 0 ? 1 : 0;
		o[i++] = Math.min(1, me.totems / 2F);
		o[i++] = k.spear() ? Math.min(1, me.food / 25) : 0;
		o[i++] = me.absorb / 8;
		o[i++] = me.burning > 0 ? 1 : 0;
		o[i++] = me.healing > 0 ? 1 : 0;
		o[i++] = Double.isNaN(me.lifted) ? 0 : 1;
		o[i++] = me.fallen > 1.5 ? 1 : 0;
		o[i++] = c(Kit.smash(me.fallen) / 30);
		o[i++] = me.slot == Fighter.SPEAR ? Math.min(1, me.using / 8F) : 0;
		// How fast it is along its look, that is what a spear lives on.
		double cp = Math.cos(me.pitch * Body.DEG), lx = -sin * cp, ly = -Math.sin(me.pitch * Body.DEG), lz = cos * cp;
		o[i++] = c(lx * me.mx + ly * me.my + lz * me.mz);
		o[i++] = c((me.y - me.arenaFloor(a)) / 8);
		if (foe != null) {
			double dx = foe.x - me.x, dy = foe.y - me.y, dz = foe.z - me.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-6;
			o[i] = c(d / 6);
			o[i + 1] = c(d / 20);
			o[i + 2] = foe.slot == Fighter.MACE ? 1 : 0;
			o[i + 3] = foe.slot == Fighter.SPEAR ? 1 : 0;
			o[i + 4] = foe.slot == Fighter.SPEAR && foe.using > 0 ? 1 : 0;
			o[i + 5] = foe.fallen > 1.5 ? 1 : 0;
			o[i + 6] = foe.absorb / 8;
			o[i + 7] = Math.min(1, foe.totems / 2F);
			o[i + 8] = foe.pitch / 90;
			// How fast both come closer.
			o[i + 9] = c(((me.mx - foe.mx) * dx + (me.my - foe.my) * dy + (me.mz - foe.mz) * dz) / d);
			o[i + 10] = c(dy / 10);
			o[i + 11] = foe.burning > 0 ? 1 : 0;
			o[i + 12] = foe.kit.arms().carts() > 0 ? 1 : 0;
		}
		i += 13;
		Cart best = null;
		double near = 1e9;
		for (Cart t : a.carts) if (!t.gone) {
			double q = (t.x - me.x) * (t.x - me.x) + (t.z - me.z) * (t.z - me.z);
			if (q < near) {
				near = q;
				best = t;
			}
		}
		if (best != null) {
			double dx = best.x - me.x, dz = best.z - me.z, flat = Math.sqrt(near) + 1e-6, ahead = -sin * dx + cos * dz, side = cos * dx + sin * dz;
			o[i] = 1;
			o[i + 1] = c(ahead / 8);
			o[i + 2] = c(side / 8);
			o[i + 3] = c(flat / 6);
			o[i + 4] = c(-Math.toDegrees(Math.atan2(-side, ahead)) / 20);
			o[i + 5] = c((-Math.toDegrees(Math.atan2(best.y + 0.35 - me.eyeY(), flat)) - me.pitch) / 20);
			o[i + 6] = best.by == me ? 1 : 0;
			o[i + 7] = foe == null ? 0 : c(Math.hypot(foe.x - best.x, foe.z - best.z) / 6);
			o[i + 8] = best.fuse >= 0 ? 1 : 0;
		}
		i += 9;
		if (me.slot == Fighter.CART || me.carts > 0) {
			Arena.Hit h = a.look(me, Fighter.BUILD_REACH);
			o[i] = h.hit && h.ny == 1 ? 1 : 0;
			for (int[] r : a.rails) if (h.hit && r[0] == h.x && r[1] == h.y + 1 && r[2] == h.z) o[i + 1] = 1;
			if (foe != null) o[i + 2] = h.hit ? c(Math.hypot(foe.x - h.x - 0.5, foe.z - h.z - 0.5) / 4) : 0;
		}
	}

	private static void foe(float[] o, int i, Fighter me, Fighter f, double sin, double cos) {
		double dx = f.x - me.x, dz = f.z - me.z, dy = f.y + f.height * 0.6 - me.eyeY(), flat = Math.sqrt(dx * dx + dz * dz) + 1e-6;
		double ahead = -sin * dx + cos * dz, side = cos * dx + sin * dz;
		// Positive means the target is further to the right than the crosshair.
		double off = Math.toDegrees(Math.atan2(-side, ahead)), tilt = -Math.toDegrees(Math.atan2(dy, flat)) - me.pitch;
		double fs = Math.sin(f.yaw * Body.DEG), fc = Math.cos(f.yaw * Body.DEG), vx = f.vx, vz = f.vz;
		o[i] = 1;
		o[i + 1] = c(ahead / 8);
		o[i + 2] = c(side / 8);
		o[i + 3] = c((f.y - me.y) / 3);
		o[i + 4] = c(flat / 4);
		o[i + 5] = c(flat / 24);
		o[i + 6] = c(-off / 15);
		o[i + 7] = c(-off / 90);
		o[i + 8] = c(tilt / 15);
		o[i + 9] = c(tilt / 60);
		o[i + 10] = Math.abs(off) < Math.toDegrees(Math.atan2(f.width / 2, flat)) && Math.abs(tilt) < Math.toDegrees(Math.atan2(f.height / 2, flat)) ? 1 : 0;
		o[i + 11] = c((-sin * vx + cos * vz) * 4);
		o[i + 12] = c((cos * vx + sin * vz) * 4);
		o[i + 13] = c(f.vy * 1.5);
		o[i + 14] = (float) ((fs * dx - fc * dz) / flat);
		o[i + 15] = f.health / f.maxHealth;
		o[i + 16] = f.charge();
		o[i + 17] = f.shielding() ? 1 : 0;
		o[i + 18] = f.disabled > 0 ? 1 : 0;
		o[i + 19] = f.using > 0 && f.slot == Fighter.BOW ? 1 : 0;
		o[i + 20] = f.ground ? 1 : 0;
		o[i + 21] = f.invulnerable > 10 ? 1 : 0;
		o[i + 22] = f.slot == Fighter.AXE ? 1 : 0;
		o[i + 23] = f.jumps * 2;
		o[i + 24] = f.strafes * 4;
		o[i + 25] = f.blocking * 2;
		o[i + 26] = f.closing;
		if (f.kind > 0) {
			o[i + 27] = f.kind == Mob.SKELETON || f.kind == Mob.BLAZE ? 1 : -1;
			o[i + 28] = f.kind == Mob.CREEPER ? 1 : 0;
			o[i + 29] = f.kind == Mob.DRAGON || f.kind == Mob.BLAZE ? 1 : 0;
			o[i + 30] = f.maxHealth / 100;
		}
	}
}
