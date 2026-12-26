package dev.lockout.core;

/** The numbers behind "Throw Your Homies": the needle, what six good clicks are worth, and the way through the air. */
public final class Toss {
	public static final int MOST = 6;
	/** Half of the green part, if the whole scale goes from -1 to 1. */
	private static final double[] GREEN = {0.42, 0.33, 0.26, 0.2, 0.15, 0.11};
	/** Ticks of the needle from one end to the other and back. */
	private static final int[] SWEEP = {34, 32, 30, 28, 26, 25};
	/** From here on by stage, and stage 0 is a friend that slips out of the hands. */
	private static final int[] REACH = {2, 10, 20, 35, 52, 74, 100}, FLIGHT = {7, 12, 16, 22, 28, 36, 44}, WINDUP = {5, 7, 8, 10, 13, 22, 32};
	/** Blocks of wall that can be flown through. */
	private static final double[] WALL = {0, 0, 3, 7, 14, 30, Double.MAX_VALUE};
	/** Size of the hole. */
	private static final double[] HOLE = {0, 0, 0.9, 1.2, 1.8, 2.4, 3.1};
	/** How much of the speed is lost on the way. */
	private static final double DRAG = 0.6;

	private Toss() {
	}

	/** @param next the stage this click would reach, 1 to 6 */
	public static double green(int next) {
		return GREEN[Math.clamp(next, 1, MOST) - 1];
	}

	/** Where the needle is, from -1 on the left to 1 on the right. It starts on the left. */
	public static double needle(int next, double ticks) {
		double t = Math.max(0, ticks) / SWEEP[Math.clamp(next, 1, MOST) - 1];
		t -= Math.floor(t);
		return t < 0.5 ? t * 4 - 1 : 3 - t * 4;
	}

	public static boolean hit(int next, double needle) {
		return Math.abs(needle) <= green(next);
	}

	private static int at(int stage) {
		return Math.clamp(stage, 0, MOST);
	}

	public static int reach(int stage) {
		return REACH[at(stage)];
	}

	/** Ticks a throw over the whole distance takes. */
	public static int flight(int stage) {
		return FLIGHT[at(stage)];
	}

	public static int windup(int stage) {
		return WINDUP[at(stage)];
	}

	public static double wall(int stage) {
		return WALL[at(stage)];
	}

	public static double hole(int stage) {
		return HOLE[at(stage)];
	}

	/** Blocks along the way after so many ticks: fast at first, and still moving at the end. */
	public static double along(int stage, double ticks) {
		double u = Math.clamp(ticks / flight(stage), 0, 1);
		return reach(stage) * ((1 + DRAG) * u - DRAG * u * u);
	}

	/** Blocks per tick at that moment. */
	public static double speed(int stage, double ticks) {
		double u = Math.clamp(ticks / flight(stage), 0, 1);
		return reach(stage) * (1 + DRAG - 2 * DRAG * u) / flight(stage);
	}

	/** The tick at which somebody has come so far. */
	public static double when(int stage, double distance) {
		double part = Math.clamp(distance / reach(stage), 0, 1), a = 1 + DRAG;
		return flight(stage) * (a - Math.sqrt(a * a - 4 * DRAG * part)) / (2 * DRAG);
	}

	/** The small bow on top of the straight way. Straight up or down there is none. */
	public static double rise(int stage, double distance, double level) {
		double u = Math.clamp(distance / reach(stage), 0, 1);
		return 4 * u * (1 - u) * Math.min(3.5, 0.8 + reach(stage) * 0.05) * Math.clamp(level, 0, 1);
	}
}
