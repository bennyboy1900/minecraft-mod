package dev.kilabor.play;

/**
 * Everything about the way somebody plays that he may decide for himself. None of it says what would be good, only
 * what there is to choose from. Which choice gets him to the dragon faster is what the training finds out.
 */
public enum Gene {
	HURRY("Vorbereitung", "iron_pickaxe", 0, new int[]{1, 0}, "nur das Nötigste", "erst gut ausrüsten"),
	VILLAGE("Dorf", "bell", 0, new int[]{1, 0}, "mitnehmen, wenn eins nah ist", "links liegen lassen"),
	BOW("Bogen", "bow", 1, new int[]{1, 0}, "besorgen", "weglassen"),
	BEDS("Betten für den Drachen", "red_wool", 2, new int[]{3, 5, 7, 9}, "3", "5", "7", "9"),
	MEALS("Essen einpacken", "cooked_beef", 1, new int[]{7, 11, 15, 20}, "7", "11", "15", "20"),
	STONES("Blöcke einpacken", "cobblestone", 2, new int[]{16, 32, 56}, "16", "32", "56"),
	MAIL("Eisenrüstung", "iron_chestplate", 2, new int[]{0, 1, 2, 4}, "gar keine", "nur Brustpanzer", "Brust und Hose", "komplett"),
	RODS("Lohenruten", "blaze_rod", 0, new int[]{7, 8, 9}, "7", "8", "9"),
	PEARLS("Enderperlen", "ender_pearl", 1, new int[]{13, 14, 15, 16}, "13", "14", "15", "16"),
	ROOF("Gegen Endermen", "ender_eye", 0, new int[]{0, 1}, "offener Kampf mit Schild", "unter einem niedrigen Dach"),
	CARE("In Deckung gehen", "shield", 1, new int[]{0, 1, 2}, "erst bei wenig Leben", "normal", "schon früh"),
	TOWERS("Kristalle im Ende", "end_crystal", 1, new int[]{0, 1, 2}, "ignorieren, sofort Betten", "nur wenn Betten knapp sind", "erst alle zerstören"),
	// The order is written into files, new ones only at the end.
	SOURCE("Woher die Perlen", "gold_ingot", 1, new int[]{1, 0, 2}, "Endermen im Wirrwald", "was näher liegt", "Gold der Bastion tauschen");

	public static final int COUNT = values().length;
	public final String title, icon;
	/** What goes into the game, and what it says on the screen. */
	final int[] values;
	final int usual;
	private final String[] words;

	Gene(String title, String icon, int usual, int[] values, String... words) {
		this.title = title;
		this.icon = icon;
		this.usual = usual;
		this.values = values;
		this.words = words;
	}

	/** Whether they can choose that already. */
	public boolean open() {
		return this != SOURCE || Hoard.ON;
	}

	public int size() {
		return values.length;
	}

	public String word(int choice) {
		return words[Math.clamp(choice, 0, words.length - 1)];
	}

	/** Whether it can make a difference on that part of the way at all. */
	public boolean matters(Leg leg) {
		return switch (this) {
			case HURRY, MAIL -> true;
			case VILLAGE -> leg == Leg.IRON || leg == Leg.PORTAL || leg == Leg.DRAGON;
			case BOW, BEDS -> leg != Leg.SEARCH;
			case MEALS, STONES -> leg != Leg.IRON;
			case RODS, ROOF, SOURCE -> leg == Leg.NETHER;
			case PEARLS -> leg == Leg.NETHER || leg == Leg.SEARCH;
			case CARE -> leg == Leg.NETHER || leg == Leg.DRAGON;
			case TOWERS -> leg == Leg.DRAGON;
		};
	}
}
