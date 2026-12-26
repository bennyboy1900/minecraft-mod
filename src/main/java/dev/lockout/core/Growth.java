package dev.lockout.core;

/** The numbers behind tools that grow with every use: when the next size comes and how much it takes with it. */
public final class Growth {
	/** Blocks of one's own that each size needs. What the tool takes along does not count, so the biggest one has to be earned. */
	private static final int[] BLOCKS = {3, 9, 18, 30, 45};
	private static final int[] KILLS = {1, 3, 5, 7, 10};
	private static final int[] WIDE = {1, 3, 3, 5, 7, 9}, DEEP = {1, 1, 3, 5, 7, 9};
	public static final int LAST = BLOCKS.length;

	private Growth() {
	}

	private static int[] steps(boolean blade) {
		return blade ? KILLS : BLOCKS;
	}

	/** @return 0 for a normal tool, {@link #LAST} for the biggest */
	public static int stage(int count, boolean blade) {
		int stage = 0;
		while (stage < LAST && count >= steps(blade)[stage]) stage++;
		return stage;
	}

	/** The stage with everything on the way to the next one, so that the tool grows a little every time. */
	public static double size(int count, boolean blade) {
		int stage = stage(count, blade);
		if (stage == LAST) return LAST;
		int from = stage == 0 ? 0 : steps(blade)[stage - 1];
		return stage + (count - from) / (double) (steps(blade)[stage] - from);
	}

	/** Blocks from one side of the hole to the other. */
	public static int wide(int stage) {
		return WIDE[Math.clamp(stage, 0, LAST)];
	}

	public static int deep(int stage) {
		return DEEP[Math.clamp(stage, 0, LAST)];
	}

	/** How far a blade reaches. */
	public static double reach(int stage) {
		return stage <= 0 ? 3 : 3 + stage * 1.2;
	}

	/** Cosine of the angle to both sides that a blade covers. The biggest one hits everything in front of its owner. */
	public static double angle(int stage) {
		return stage <= 0 ? 1 : 0.8 - 0.16 * Math.min(stage, LAST);
	}

	/**
	 * The lowest row of the hole, counted from the block that was mined. The floor stays where it is, unless somebody digs down.
	 *
	 * @param feet how far the feet are above that block
	 */
	public static int bottom(int wide, int feet) {
		return Math.min(0, Math.max(-(wide / 2), feet));
	}
}
