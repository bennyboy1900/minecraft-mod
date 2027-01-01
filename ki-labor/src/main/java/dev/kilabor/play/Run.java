package dev.kilabor.play;

import java.util.Arrays;

/** What is known about one run, with or without a recording of it. */
public final class Run {
	public String id = "";
	/** Of the bot. */
	public String name = "";
	public int generation, number, deaths, ticks;
	public long seed, when;
	public Genes genes = new Genes();
	/** Ticks until each part of the way was done, or -1. */
	public int[] at = new int[Stage.COUNT];
	/** The place in the recording where that was. */
	public int[] mark = new int[Stage.COUNT];
	/** Only this part of the way, for practice, or null for all of it. */
	public Drill drill;
	/** How much of the part he is on was done when it ended, 0 to 1. */
	float reach;
	private int part = -1;
	/** Gave up because it had taken far too long already. */
	public boolean quit;
	/** Ended by a mistake in the program and not by one of his. */
	boolean broken;
	/** His times have gone into the training. */
	boolean noted;
	/** Came with the mod. */
	public boolean sample;

	public Run() {
		Arrays.fill(at, -1);
		Arrays.fill(mark, -1);
	}

	/** @param much of the part of the way he is on right now. What he loses again when he dies still shows that he can get that far. */
	void reach(Leg leg, float much) {
		if (part != leg.ordinal()) reach = 0;
		part = leg.ordinal();
		reach = Math.max(reach, Math.clamp(much, 0, 1));
	}

	public boolean won() {
		return at[Stage.DRAGON.ordinal()] >= 0;
	}

	/** The last part he got to, or null. */
	public Stage far() {
		for (int i = Stage.COUNT - 1; i >= 0; i--) if (at[i] >= 0) return Stage.values()[i];
		return null;
	}

	/** Further is better, and with the same distance faster is. */
	public long score() {
		Stage s = far();
		return s == null ? 0 : (s.ordinal() + 1) * 10_000_000L - at[s.ordinal()];
	}

	public String title() {
		return sample ? name + " (mitgeliefert)" : name + ", Generation " + generation;
	}
}
