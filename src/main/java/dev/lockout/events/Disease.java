package dev.lockout.events;

import java.util.List;

/** What somebody can come down with, and how it shows. Known to both sides, and free of anything of the game, so that it can be tested. */
public enum Disease {
	COVID("covid", 0xE2403C, 0.95, 120, 130, 230, Symptom.COUGH),
	FLU("flu", 0x5AA8F4, 0.88, 0, 130, 220, Symptom.SHIVER, Symptom.SHIVER, Symptom.SNEEZE),
	NORO("noro", 0x62D03A, 0.96, 0, 260, 420, Symptom.VOMIT),
	SALMONELLA("salmonella", 0xF6C02C, 0.97, 0, 190, 320, Symptom.CRAMP),
	POX("pox", 0xF08078, 1, 0, 130, 230, Symptom.SCRATCH),
	MALARIA("malaria", 0xF0603A, 0.97, 0, 170, 260, Symptom.FEVER),
	LYME("lyme", 0xE0A040, 0.94, 0, 190, 300, Symptom.STIFF),
	MONO("mono", 0xB98CF8, 0.92, 76, 200, 330, Symptom.YAWN),
	TETANUS("tetanus", 0xC8A8DC, 0.97, 0, 110, 220, Symptom.SPASM),
	/** Has hardly anything of its own. It makes everything else worse, and catches a little of what the others have. */
	HIV("hiv", 0xE8483E, 1, 0, 240, 380, Symptom.WEAK, Symptom.COUGH, Symptom.SHIVER, Symptom.CRAMP);

	/** One attack. It never hurts by itself. */
	public enum Symptom {
		COUGH(34, 0.75, false),
		SNEEZE(26, 0.8, false),
		SHIVER(56, 0.8, false),
		VOMIT(58, 0.2, true),
		CRAMP(46, 0.45, true),
		SCRATCH(48, 0.85, false),
		FEVER(220, 0.72, false),
		STIFF(70, 0.45, true),
		YAWN(54, 0.75, false),
		SPASM(28, 0.12, true),
		WEAK(60, 0.75, false);

		public final int ticks;
		/** What is left of the speed at medium strength. */
		public final double speed;
		/** Holds the body: no jumping, and only where nobody can fall or drown because of it. */
		public final boolean holds;

		Symptom(int ticks, double speed, boolean holds) {
			this.ticks = ticks;
			this.speed = speed;
			this.holds = holds;
		}

		/** The muscles let go again and again, so the walk is a series of jerks. */
		public double speed(int age) {
			return this == SPASM && age / 4 % 2 == 1 ? 1 : speed;
		}
	}

	public final String id;
	public final int colour;
	/** What is left of the speed all the time, at medium strength. */
	public final double speed;
	/** Ticks of running until the breath is gone at medium strength, 0 for as long as anybody likes. */
	public final int breath;
	/** Ticks from one attack to the next at medium strength. */
	public final int least, most;
	public final List<Symptom> symptoms;

	/** Ticks of the animations at which something bursts out. */
	public static final int[] COUGHS = {4, 13, 22};
	public static final int SNEEZES = 13;
	public static final int VOMITS = 14, VOMITED = 36;

	Disease(String id, int colour, double speed, int breath, int least, int most, Symptom... symptoms) {
		this.id = id;
		this.colour = colour;
		this.speed = speed;
		this.breath = breath;
		this.least = least;
		this.most = most;
		this.symptoms = List.of(symptoms);
	}

	/** How much of everything a level means. @param level 1 mild, 2 medium, 3 severe */
	public static double strength(int level) {
		return level <= 1 ? 0.65 : level == 2 ? 1 : 1.3;
	}

	/** Turns what is left of something at medium strength into what is left at this level. Always leaves enough to get away. */
	public static double weaker(double left, int level) {
		return Math.max(left < 0.2 ? 0.1 : 0.2, 1 - (1 - left) * strength(level));
	}

	/** Ticks until the breath is gone. */
	public int breath(int level) {
		return (int) (breath / strength(level));
	}
}
