package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

/**
 * A simple partner that follows rules instead of learning. Bots that only ever meet themselves get used to opponents
 * that dance around and forget how to finish somebody who stands still, runs away or just walks up to them.
 */
public final class Sparring {
	private enum Style {STAND, CHARGE, CIRCLE, FLEE, TRICK}

	private static final float[] YAW = {-60, -25, -10, -4, -1.2F, 0, 1.2F, 4, 10, 25, 60}, PITCH = {-35, -12, -4, -1.2F, 0, 1.2F, 4, 12, 35};
	private final Rng rng;
	private final Style style;
	/** From 0, clumsy, to 1. */
	private final float skill;
	private int side = 1, wait, phase;
	private float missYaw, missPitch;

	public Sparring(Rng rng) {
		this.rng = rng;
		style = Style.values()[rng.below(Style.values().length)];
		skill = rng.unit();
	}

	private static int nearest(float[] of, float to) {
		int best = 0;
		for (int i = 1; i < of.length; i++) if (Math.abs(of[i] - to) < Math.abs(of[best] - to)) best = i;
		return best;
	}

	private static void look(Fighter me, float yaw, float pitch, int[] a) {
		a[5] = nearest(YAW, Body.wrap(yaw - me.yaw));
		a[6] = nearest(PITCH, pitch - me.pitch);
	}

	/** What people do with these weapons, clumsily. Somebody has to show the bots what is coming at them. */
	private boolean trick(Fighter me, Fighter foe, int[] a, float to, double dist, Kit.Arms k) {
		if (phase > 0) phase--;
		float down = (float) -Math.toDegrees(Math.atan2(foe.y + 1 - me.eyeY(), Math.max(0.3, dist)));
		if (k.carts() > 0) {
			if (dist < 6) {
				// Puts it down in front of the feet of the other one and steps back.
				if (phase == 0 && me.carts > 0) phase = 30;
				if (phase > 18) {
					look(me, to, 45, a);
					a[8] = Fighter.CART + 1;
					a[7] = me.slot == Fighter.CART && me.pitch > 25 ? 2 : 0;
					return true;
				}
				look(me, to, down + 8, a);
				a[0] = 0;
				a[8] = Fighter.BOW + 1;
				a[7] = me.slot == Fighter.BOW && me.using < 12 ? 2 : 0;
				return true;
			}
			return false;
		}
		if (me.ground) {
			if (me.wind > 0 && dist < 7 && dist > 1.5) {
				look(me, to, 90, a);
				a[8] = Fighter.WIND + 1;
				a[0] = 2;
				if (me.pitch > 70 && me.slot == Fighter.WIND) {
					a[2] = 1;
					a[7] = 2;
				}
				return true;
			}
			if (k.spear() && dist > 5 && me.charge() >= 1) {
				look(me, to, 0, a);
				a[8] = Fighter.SPEAR + 1;
				a[0] = 2;
				a[2] = 1;
				return true;
			}
			return false;
		}
		look(me, to, down, a);
		a[0] = dist > 1.5 ? 2 : 1;
		a[3] = 1;
		if (k.spear() && dist > 5 && me.vy > -0.3) {
			a[8] = Fighter.SPEAR + 1;
			a[6] = nearest(PITCH, -me.pitch);
			if (me.slot == Fighter.SPEAR && me.charge() >= 1) a[7] = 1;
			else if (me.slot == Fighter.SPEAR) a[7] = 2;
			return true;
		}
		if (!k.mace()) {
			a[7] = 2;
			return true;
		}
		a[8] = Fighter.MACE + 1;
		double dy = foe.y + 0.9 - me.eyeY();
		if (Math.sqrt(dist * dist + dy * dy) < 3.4 && me.vy < 0) a[7] = 1;
		return true;
	}

	/** Fills in what to press, in the same way as a network does. */
	public void act(Fighter me, Fighter foe, int[] a) {
		a[0] = a[1] = 1;
		a[2] = a[3] = a[4] = a[7] = a[8] = 0;
		a[5] = 5;
		a[6] = 4;
		if (foe == null || style == Style.STAND) return;
		if (wait-- <= 0) {
			wait = 5 + rng.below(20);
			if (rng.chance(0.4)) side = -side;
			missYaw = (float) rng.gauss() * (12 - 10 * skill);
			missPitch = (float) rng.gauss() * (7 - 6 * skill);
		}
		double dx = foe.x - me.x, dz = foe.z - me.z, dist = Math.sqrt(dx * dx + dz * dz), dy = foe.y + 1.2 - me.y - 1.62;
		float to = (float) Math.toDegrees(Math.atan2(-dx, dz)), up = (float) -Math.toDegrees(Math.atan2(dy, Math.max(0.3, dist)));
		Kit.Arms k = me.kit.arms();
		if (style == Style.TRICK && (k.mace() || k.spear() || k.carts() > 0) && trick(me, foe, a, to, dist, k)) return;
		boolean away = style == Style.FLEE && me.health < me.maxHealth * 0.8F;
		float turn = Body.wrap(to + (away ? 180 : 0) + missYaw - me.yaw);
		a[5] = nearest(YAW, turn * (0.5F + 0.5F * skill));
		a[6] = nearest(PITCH, Math.clamp(up + missPitch, -80, 80) - me.pitch);
		if (Math.abs(turn) < 60) a[0] = away || dist > 2.4 ? 2 : 1;
		a[3] = a[0] == 2 && (dist > 4 || away || skill > 0.6F) ? 1 : 0;
		if (style == Style.CIRCLE && dist < 5) a[1] = 1 + side;
		if (away && rng.chance(0.2)) a[2] = 1;
		if (style == Style.CIRCLE && skill > 0.5F && dist < 3.5 && me.charge() > 0.6F && rng.chance(0.3)) a[2] = 1;
		if (!away && dist < 3.4 && Math.abs(turn) < 25 && me.charge() > 0.4F + 0.55F * skill) a[7] = 1;
	}
}
