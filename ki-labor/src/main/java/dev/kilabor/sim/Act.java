package dev.kilabor.sim;

/** The keys and the mouse of a bot. One decision holds for two ticks, so a bot decides ten times a second. */
public final class Act {
	public static final int TICKS = 2;
	/** forward, sideways, jump, sprint, sneak, turn, tilt, hand, slot. The last one may only grow at its end, see {@link dev.kilabor.lab.Graft}. */
	public static final int[] HEADS = {3, 3, 2, 2, 2, 11, 9, 3, Fighter.SLOTS + 1};
	private static final float[] YAW = {-60, -25, -10, -4, -1.2F, 0, 1.2F, 4, 10, 25, 60}, PITCH = {-35, -12, -4, -1.2F, 0, 1.2F, 4, 12, 35};

	private Act() {
	}

	public static void apply(Fighter f, int[] a, int at) {
		f.forward = a[at] - 1;
		f.strafe = a[at + 1] - 1;
		f.jump = a[at + 2] == 1;
		f.wantSprint = a[at + 3] == 1;
		f.wantSneak = a[at + 4] == 1;
		f.turnYaw = YAW[a[at + 5]] / TICKS;
		f.turnPitch = PITCH[a[at + 6]] / TICKS;
		f.hand = a[at + 7];
		if (a[at + 8] > 0) f.select(a[at + 8] - 1);
	}

	/** How firm a decision is when nobody learns from it. Below 1 rare whims disappear. */
	private static final double FIRM = 0.45;

	/**
	 * For showing what they can: hardly any whims, and the head turns by the average of what the network has in mind
	 * instead of jumping between several angles.
	 */
	public static void calm(Fighter f, float[] y, dev.kilabor.learn.Rng rng, int[] a) {
		int o = 0;
		float yaw = 0, pitch = 0;
		for (int h = 0; h < HEADS.length; h++) {
			int n = HEADS[h];
			double top = Double.NEGATIVE_INFINITY, sum = 0;
			for (int i = 0; i < n; i++) top = Math.max(top, y[o + i]);
			for (int i = 0; i < n; i++) sum += Math.exp((y[o + i] - top) / FIRM);
			double r = rng.unit() * sum, mean = 0;
			int pick = -1;
			for (int i = 0; i < n; i++) {
				double p = Math.exp((y[o + i] - top) / FIRM);
				if (h == 5) mean += p * YAW[i];
				else if (h == 6) mean += p * PITCH[i];
				if (pick < 0 && (r -= p) <= 0) pick = i;
			}
			a[h] = Math.max(0, pick);
			if (h == 5) yaw = (float) (mean / sum);
			else if (h == 6) pitch = (float) (mean / sum);
			o += n;
		}
		apply(f, a, 0);
		f.turnYaw = yaw / TICKS;
		f.turnPitch = pitch / TICKS;
	}
}
