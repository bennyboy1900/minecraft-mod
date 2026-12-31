package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

/**
 * Shows what maces, spears, wind charges and minecarts with TNT are good for. It follows fixed rules and knows neither
 * tactics nor defence. Bots only see it to get the idea of a trick with several steps, when and how to use it well is
 * something they have to find out in their own fights.
 */
public final class Tutor {
	private static final float[] YAW = {-60, -25, -10, -4, -1.2F, 0, 1.2F, 4, 10, 25, 60}, PITCH = {-35, -12, -4, -1.2F, 0, 1.2F, 4, 12, 35};
	private final Rng rng;
	private int phase, side = 1, melee, away;
	private boolean leaving;

	public Tutor(Rng rng) {
		this.rng = rng;
	}

	private static int nearest(float[] of, float to) {
		int best = 0;
		for (int i = 1; i < of.length; i++) if (Math.abs(of[i] - to) < Math.abs(of[best] - to)) best = i;
		return best;
	}

	private static void look(Fighter me, double yaw, double pitch, int[] a) {
		a[5] = nearest(YAW, Body.wrap((float) yaw - me.yaw));
		a[6] = nearest(PITCH, (float) pitch - me.pitch);
	}

	private static double pitch(Fighter me, double y, double flat) {
		return -Math.toDegrees(Math.atan2(y - me.eyeY(), Math.max(0.2, flat)));
	}

	private static boolean hits(Fighter me, Fighter foe, double reach) {
		double cp = Math.cos(me.pitch * Body.DEG);
		return me.ray(foe, -Math.sin(me.yaw * Body.DEG) * cp, -Math.sin(me.pitch * Body.DEG), Math.cos(me.yaw * Body.DEG) * cp, reach) >= 0;
	}

	/** Fills in what to press, in the same way as a network does. */
	public void act(Arena arena, Fighter me, Fighter foe, int[] a) {
		a[0] = a[1] = 1;
		a[2] = a[3] = a[4] = a[7] = a[8] = 0;
		a[5] = 5;
		a[6] = 4;
		if (foe == null) return;
		Kit.Arms k = me.kit.arms();
		// Where the other one will be in a moment.
		double dx = foe.x + foe.mx * 2 - me.x, dz = foe.z + foe.mz * 2 - me.z, dist = Math.sqrt(dx * dx + dz * dz), yaw = Math.toDegrees(Math.atan2(-dx, dz));
		if (phase > 0) phase--;
		if (melee > 0) melee--;
		if (rng.chance(0.05)) side = -side;
		if (me.health + me.absorb < 9 && me.apples > 0 && me.healing == 0 && (dist > 4 || me.using > 0 && me.slot == Fighter.FOOD || !me.ground)) {
			a[8] = Fighter.FOOD + 1;
			a[7] = 2;
			look(me, yaw + 180, 10, a);
			a[0] = 2;
			return;
		}
		if (k.carts() > 0) carts(arena, me, foe, a, yaw, dist);
		else if (k.mace()) mace(me, foe, a, yaw, dist, k);
		else if (k.spear()) spear(me, foe, a, yaw, dist);
		else blade(me, foe, a, yaw, dist);
	}

	private void blade(Fighter me, Fighter foe, int[] a, double yaw, double dist) {
		look(me, yaw, pitch(me, foe.y + 1.2, dist), a);
		a[8] = (me.kit.sword() > 0 ? Fighter.SWORD : me.kit.axe() > 0 ? Fighter.AXE : me.kit.arms().mace() ? Fighter.MACE : Fighter.SWORD) + 1;
		a[0] = dist > 2.3 ? 2 : 1;
		a[1] = dist < 4 ? 1 + side : 1;
		a[3] = dist > 3 ? 1 : 0;
		if (dist < 3.2 && me.ground && me.charge() > 0.6F) a[2] = 1;
		if (hits(me, foe, 3) && me.charge() > 0.92F && (me.vy < 0 || me.ground)) a[7] = 1;
	}

	/** Up on a wind charge, over to the other one and down with all the weight. */
	private void mace(Fighter me, Fighter foe, int[] a, double yaw, double dist, Kit.Arms k) {
		if (me.ground && me.vy <= 0.1) {
			if (k.spear() && dist > 5.5 && me.food >= 12) {
				look(me, yaw, 0, a);
				a[8] = Fighter.SPEAR + 1;
				a[0] = 2;
				a[3] = 1;
				if (me.slot == Fighter.SPEAR && me.charge() >= 1) a[2] = 1;
				return;
			}
			if (me.wind > 0) {
				a[8] = Fighter.WIND + 1;
				look(me, yaw, 88, a);
				a[0] = dist > 2 ? 2 : 1;
				a[3] = 1;
				if (dist < 9 && me.slot == Fighter.WIND && me.windWait <= 1 && me.pitch > 72) {
					a[2] = 1;
					a[7] = 2;
				}
				return;
			}
			blade(me, foe, a, yaw, dist);
			return;
		}
		look(me, yaw, pitch(me, foe.y + 1.5, dist), a);
		a[0] = dist > 0.8 ? 2 : dist < 0.4 ? 0 : 1;
		a[3] = 1;
		if (k.spear() && dist > 4.5 && me.food >= 12 && (me.slot != Fighter.MACE || me.vy > 0.3)) {
			a[8] = Fighter.SPEAR + 1;
			a[6] = nearest(PITCH, -me.pitch);
			if (me.slot == Fighter.SPEAR && me.charge() >= 1 && Math.abs(Body.wrap((float) yaw - me.yaw)) < 12) a[7] = 1;
			return;
		}
		a[8] = Fighter.MACE + 1;
		if (me.slot == Fighter.MACE && me.vy < 0 && me.fallen > 1.5 && hits(me, foe, 2.95) && foe.invulnerable <= 12) a[7] = 1;
	}

	/** A leap with Lunge, and the tip held out in front of it on the way. Close by, the same leap first makes room. */
	private void spear(Fighter me, Fighter foe, int[] a, double yaw, double dist) {
		if (away > 0) away--;
		if (me.slot == Fighter.SPEAR && phase > 0) {
			// On its way.
			look(me, yaw, pitch(me, foe.y + 1, dist), a);
			a[0] = 2;
			a[3] = 1;
			a[7] = away > 0 ? 0 : 2;
			if (phase == 1 || away == 0 && dist < 1) {
				phase = 0;
				melee = leaving ? 0 : 12 + rng.below(14);
				leaving = false;
			}
			return;
		}
		if (melee > 0 || me.food < 12) {
			blade(me, foe, a, yaw, dist);
			if (me.kit.sword() == 0) {
				a[8] = Fighter.SPEAR + 1;
				a[0] = dist < 2.6 ? 0 : 2;
				a[7] = me.charge() >= 1 && hits(me, foe, 4.6) && dist > 1.6 ? 1 : 0;
				a[2] = 0;
			}
			return;
		}
		boolean leave = dist < 4;
		double to = leave ? yaw + 180 : yaw;
		look(me, to, me.ground || leave ? -3 : pitch(me, foe.y + 1, dist) - 3, a);
		a[8] = Fighter.SPEAR + 1;
		a[0] = 2;
		a[3] = 1;
		if (me.slot != Fighter.SPEAR || me.charge() < 0.93F) {
			if (leave && me.charge() < 0.7F) {
				look(me, yaw, pitch(me, foe.y + 1, dist), a);
				a[0] = 0;
				a[1] = 1 + side;
			}
			return;
		}
		if (me.ground) a[2] = 1;
		else if (me.charge() >= 1 && Math.abs(Body.wrap((float) to - me.yaw)) < (leave ? 40 : 8)) {
			a[7] = 1;
			phase = leave ? 9 : 14;
			away = leave ? 9 : 0;
			leaving = leave;
		}
	}

	/** Rail, minecart, a few steps back, and a burning arrow into it. */
	private void carts(Arena arena, Fighter me, Fighter foe, int[] a, double yaw, double dist) {
		Cart best = null;
		double near = 3.2;
		for (Cart c : arena.carts) {
			double d = Math.hypot(c.x - foe.x, c.z - foe.z);
			if (!c.gone && d < near) {
				near = d;
				best = c;
			}
		}
		if (best != null) {
			double cx = best.x - me.x, cz = best.z - me.z, far = Math.hypot(cx, cz);
			look(me, Math.toDegrees(Math.atan2(-cx, cz)), pitch(me, best.y + 0.45, far) - far * 0.25, a);
			a[8] = Fighter.BOW + 1;
			a[0] = far < 5.5 ? 0 : 1;
			boolean aimed = Math.abs(a[5] - 5) <= 1 && Math.abs(a[6] - 4) <= 1;
			a[7] = me.slot == Fighter.BOW && me.using >= 9 && aimed && (far > 3 || me.using > 16) || me.arrows == 0 ? 0 : 2;
			return;
		}
		if (me.carts == 0 || dist > 4.6) {
			blade(me, foe, a, yaw, dist);
			if (me.carts > 0) a[8] = (dist < 6 ? Fighter.CART : Fighter.SWORD) + 1;
			return;
		}
		// On the ground right in front of the feet of the other one.
		double at = Math.max(1.3, dist - 0.9);
		look(me, yaw, pitch(me, Math.floor(foe.y + 0.01), at), a);
		a[8] = Fighter.CART + 1;
		a[0] = dist < 2.5 ? 0 : 1;
		if (me.slot == Fighter.CART && Math.abs(a[5] - 5) <= 3 && Math.abs(a[6] - 4) <= 2) a[7] = 2;
	}
}
