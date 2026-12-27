package dev.lockout.core;

/**
 * What arms that hold on to something can do with the body between them. Every arm only has so much strength: it pulls well, pushes
 * only while it is short, and hardly holds against a push from the side. Without anything to hold on to there is only the fall.
 */
public final class Grips {
	/** How far an arm reaches, in blocks. */
	public static final double REACH = 18;
	/** Pull of the ground in blocks per tick, every tick. */
	public static final double GRAVITY = 0.08;
	private static final double PULL = 0.085, PUSH = 0.075, SIDE = 0.034;
	/** Up to the first length an arm pushes with full strength, from the second on it only bends. */
	private static final double STIFF = 4, LIMP = 7.5;
	/** How fast the arms want to reach the speed they are asked for. */
	private static final double GAIN = 0.17;
	private static final int ROUNDS = 14;

	private Grips() {
	}

	/** How hard an arm of this length can push. */
	public static double push(double far) {
		return PUSH * Math.clamp((LIMP - far) / (LIMP - STIFF), 0, 1);
	}

	/** The speed the arms allow. Whoever reaches far takes big steps. */
	public static double pace(double[][] arms) {
		double sum = 0;
		for (double[] a : arms) sum += Math.min(REACH, len(a));
		return arms.length == 0 ? 0 : Math.clamp(0.36 + sum / arms.length * 0.075, 0.42, 1.15);
	}

	/**
	 * Spreads a wanted force over the arms.
	 *
	 * @param arms from the body to every place that is held
	 * @param want the force that would be needed
	 * @param load gets how hard every arm has to work, from 0 to 1, or null
	 * @return what the arms really manage
	 */
	public static double[] force(double[][] arms, double[] want, double[] load) {
		int n = arms.length;
		double[] sum = new double[3], along = new double[n];
		double[][] aside = new double[n][3], way = new double[n][];
		double[] far = new double[n];
		for (int i = 0; i < n; i++) {
			far[i] = Math.max(0.01, len(arms[i]));
			way[i] = new double[]{arms[i][0] / far[i], arms[i][1] / far[i], arms[i][2] / far[i]};
		}
		double share = n == 0 ? 0 : Math.max(0.25, 1.5 / n);
		for (int r = 0; r < ROUNDS; r++) for (int i = 0; i < n; i++) {
			double[] d = way[i], l = aside[i];
			double x = want[0] - sum[0], y = want[1] - sum[1], z = want[2] - sum[2], dot = x * d[0] + y * d[1] + z * d[2];
			double before = along[i];
			along[i] = Math.clamp(before + dot * share, -push(far[i]), PULL);
			double more = along[i] - before, sx = l[0], sy = l[1], sz = l[2];
			l[0] += (x - d[0] * dot) * share;
			l[1] += (y - d[1] * dot) * share;
			l[2] += (z - d[2] * dot) * share;
			double most = SIDE * Math.max(0.25, 1 - far[i] / REACH * 0.75), now = len(l);
			if (now > most) for (int k = 0; k < 3; k++) l[k] *= most / now;
			sum[0] += more * d[0] + l[0] - sx;
			sum[1] += more * d[1] + l[1] - sy;
			sum[2] += more * d[2] + l[2] - sz;
		}
		if (load != null) for (int i = 0; i < n; i++) load[i] = Math.min(1, Math.abs(along[i]) / PULL + len(aside[i]) / SIDE * 0.5);
		return sum;
	}

	/**
	 * One tick of a body between its arms.
	 *
	 * @param v    its speed
	 * @param goal the speed it would like to have
	 * @return the new speed
	 */
	public static double[] step(double[] v, double[] goal, double[][] arms, double[] load) {
		double[] want = {(goal[0] - v[0]) * GAIN, (goal[1] - v[1]) * GAIN + GRAVITY, (goal[2] - v[2]) * GAIN};
		double[] f = force(arms, want, load);
		double[] next = {(v[0] + f[0]) * 0.995, (v[1] + f[1] - GRAVITY) * 0.99, (v[2] + f[2]) * 0.995};
		// An arm at its full length lets the body swing around the place it holds, but not get away from it.
		for (double[] a : arms) {
			double x = a[0] - next[0], y = a[1] - next[1], z = a[2] - next[2], far = Math.sqrt(x * x + y * y + z * z), over = far - REACH;
			if (over <= 0) continue;
			double k = Math.min(over, 0.6) / far;
			next[0] += x * k;
			next[1] += y * k;
			next[2] += z * k;
		}
		return next;
	}

	private static double len(double[] a) {
		return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
	}
}
