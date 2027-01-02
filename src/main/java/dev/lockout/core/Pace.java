package dev.lockout.core;

/** The numbers behind "No Limit": how fast it gets, when something new happens, and how hard it hits. */
public final class Pace {
	/** km/h of somebody who moves one block per tick. */
	public static final double KMH = 72;
	/** km/h at which something new happens. */
	private static final int[] STAGES = {80, 150, 220, 300, 400, 500, 600, 700, 800, 900, 998};
	public static final int LAST = STAGES.length;
	/** Blocks per tick of a sprinting player. */
	public static final double SPRINT = 0.28;
	/** Ticks of running until there is nothing left to gain. */
	public static final int FULL = 500;
	private static final int EASY = 80;

	private Pace() {
	}

	/** @param stage 1 for the first one, 0 for walking */
	public static double from(int stage) {
		return stage <= 0 ? 0 : STAGES[Math.min(stage, LAST) - 1] / KMH;
	}

	public static int stage(double blocksPerTick) {
		int stage = 0;
		while (stage < LAST && blocksPerTick >= from(stage + 1)) stage++;
		return stage;
	}

	/** What the display says. It never goes past 999. */
	public static int shown(double blocksPerTick) {
		return (int) Math.min(999, Math.round(blocksPerTick * KMH));
	}

	/** Times normal speed after so many ticks: 100 km/h after 4 seconds, 200 after 6.5, 400 after 11.5, 999 after 25. */
	public static double factor(int ticks) {
		if (ticks <= EASY) return 1 + Math.max(0, ticks) / 20.0;
		double more = Math.min(ticks, FULL) - EASY;
		return 5 + more * 0.1 + more * more * 0.0000155;
	}

	/** Size of an impact. Grows with the speed all the way, but two players at full speed do not take the whole map with them. */
	public static double heavy(double force) {
		return force <= 9 ? Math.max(0, force) : 9 + (Math.min(force, 28) - 9) * 0.35;
	}

	/** From 300 km/h on an impact reaches further than its size says, at 999 it is three quarters more. */
	public static double wide(double force) {
		return 1 + 0.75 * Math.clamp((force - from(4)) / (from(LAST) - from(4)), 0, 1);
	}

	/** How deep a crater is, measured by how wide it is: round at first, at 999 km/h a shaft. */
	public static double deep(double force) {
		return 1.1 + 0.7 * Math.clamp((force - from(1)) / (from(LAST) - from(1)), 0, 1);
	}

	/** Blocks per tick upwards after an impact. */
	public static double up(double force) {
		return 0.45 + 2.7 * (1 - Math.exp(-force / 5));
	}

	/** Blocks per tick away from the impact. */
	public static double back(double force) {
		return 0.4 + 2.9 * (1 - Math.exp(-force / 6));
	}

	/**
	 * Do two runners hit each other in this tick? Both can cover many blocks in one, so it looks at the whole way.
	 *
	 * @param x  where the second one was, seen from the first
	 * @param vx how the second one moved, seen from the first
	 * @return part of the tick after which they are closest, or -1
	 */
	public static double meet(double x, double y, double z, double vx, double vy, double vz, double reach) {
		double speed = vx * vx + vz * vz;
		if (speed < 1e-6 || x * vx + z * vz >= 0) return -1;
		double t = Math.min(1, -(x * vx + z * vz) / speed);
		double dx = x + vx * t, dy = y + vy * t, dz = z + vz * t;
		return dx * dx + dz * dz <= reach * reach && Math.abs(dy) < 2.4 ? t : -1;
	}

	/** Running next to each other and touching is no crash. */
	public static boolean headOn(double together, double closing) {
		return together > 0.9 && closing > together * 0.35;
	}
}
