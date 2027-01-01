package dev.kilabor.play;

/** The parts of a run that are timed one by one. Somebody who lost a lot of time in the nether may still have had the best start of all. */
public enum Leg {
	IRON("Start bis Eisen", "iron_ingot", 14), PORTAL("Eisen bis Nether", "obsidian", 16), NETHER("Ruten und Perlen", "blaze_rod", 30), SEARCH("Weg ins Ende", "ender_eye", 20), DRAGON("Drachenkampf", "dragon_head", 15);

	public static final int COUNT = values().length;
	public final String title, icon;
	/** Minutes it counts as when somebody does not get through. */
	public final int most;

	Leg(String title, String icon, int most) {
		this.title = title;
		this.icon = icon;
		this.most = most;
	}

	/** When he was through with it, or -1. */
	int end(int[] at) {
		return switch (this) {
			case IRON -> at[Stage.IRON.ordinal()];
			case PORTAL -> at[Stage.NETHER.ordinal()];
			case NETHER -> at[Stage.RODS.ordinal()] < 0 || at[Stage.PEARLS.ordinal()] < 0 ? -1 : Math.max(at[Stage.RODS.ordinal()], at[Stage.PEARLS.ordinal()]);
			case SEARCH -> at[Stage.END.ordinal()];
			case DRAGON -> at[Stage.DRAGON.ordinal()];
		};
	}
}
