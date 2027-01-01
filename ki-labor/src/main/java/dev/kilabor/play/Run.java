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
	/** What made somebody pick this world, or null if it is just any. Times from both kinds do not compare. */
	public Scout.Site site;
	/** Only this part of the way, for practice, or null for all of it. */
	public Drill drill;
	/** How much of the part he is on was done when it ended, 0 to 1. */
	float reach;
	private int part = -1;
	/** How often he died in each part of the way and went on from the last safe place, or null. */
	int[] falls;
	/** How sure his hands were in each part of the way, 0 to 3, or -1 where he never got. Null in older runs. */
	public int[] hands;

	/** How good he is at what he does right now, 0 to 3. */
	public int level() {
		if (hands != null) for (int i = Leg.COUNT - 1; i >= 0; i--) if (hands[i] >= 0) return hands[i];
		return genes.skill;
	}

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

	/** In a few words where he had to play, for the screens. */
	public String world() {
		return site == null ? "Zufällige Welt" : "Ausgesuchte Welt: " + site.words();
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
		return s == null ? 0 : (s.ordinal() + 1) * 10_000_000L - fair(s);
	}

	/** The ticks it took him, and a few minutes more for every death. Somebody who never died is worth more. */
	public int fair(Stage s) {
		int t = at[s.ordinal()];
		if (falls != null) for (int i = 0; i < Leg.COUNT; i++) if (i <= part(s)) t += falls[i] * LOST;
		return t;
	}

	private static int part(Stage s) {
		return switch (s) {
			case TOOLS, IRON -> 0;
			case PORTAL, NETHER -> 1;
			case FORTRESS, RODS, PEARLS -> 2;
			case STRONGHOLD, END -> 3;
			case DRAGON -> 4;
		};
	}

	/** Ticks that a death counts when runs are compared. */
	static final int LOST = 3 * 1200;

	/** He died there and may go on. */
	void fell() {
		if (falls == null) falls = new int[Leg.COUNT];
		for (Leg l : Leg.values()) if (l.end(at) < 0) {
			falls[l.ordinal()]++;
			return;
		}
	}

	public String title() {
		return sample ? name + " (mitgeliefert)" : name + ", Generation " + generation;
	}
}
