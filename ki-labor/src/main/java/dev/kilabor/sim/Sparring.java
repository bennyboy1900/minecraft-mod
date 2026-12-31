package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

/**
 * A simple partner that follows rules instead of learning. Bots that only ever meet themselves get used to opponents
 * that dance around and forget how to finish somebody who stands still, runs away or just walks up to them.
 */
public final class Sparring {
	private enum Style {STAND, CHARGE, CIRCLE, FLEE}

	private static final float[] YAW = {-60, -25, -10, -4, -1.2F, 0, 1.2F, 4, 10, 25, 60}, PITCH = {-35, -12, -4, -1.2F, 0, 1.2F, 4, 12, 35};
	private final Rng rng;
	private final Style style;
	/** From 0, clumsy, to 1. */
	private final float skill;
	private int side = 1, wait;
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
