package dev.kilabor.life;

/**
 * What a bot is asked to do. A task says when it is done and nothing about how. The ones with a step follow one another
 * in a whole run.
 */
public enum Task {
	WALK("Laufen", "Lauf zum Ziel", "leather_boots", -1, 200, null, 0),
	JUMP("Springen", "Über Lücken zum Ziel", "rabbit_foot", -1, 200, null, 0),
	WOOD("Holz", "Hol 8 Stämme", "oak_log", 0, 700, Thing.LOG, 8),
	TABLE("Werkbank", "Stell eine Werkbank hin", "crafting_table", 1, 200, null, 0),
	WOOD_PICK("Holzspitzhacke", "Bau eine Holzspitzhacke", "wooden_pickaxe", 2, 200, Thing.WOOD_PICK, 1),
	STONE("Stein", "Hol 11 Bruchstein", "cobblestone", 3, 600, Thing.COBBLE, 11),
	STONE_PICK("Steinspitzhacke", "Bau eine Steinspitzhacke", "stone_pickaxe", 4, 250, Thing.STONE_PICK, 1),
	IRON("Eisen", "Find 3 Roheisen", "raw_iron", 5, 1200, Thing.RAW, 3),
	FURNACE("Ofen", "Stell einen Ofen hin", "furnace", 6, 300, null, 0),
	INGOT("Schmelzen", "Schmilz 3 Barren", "iron_ingot", 7, 400, Thing.INGOT, 3),
	IRON_PICK("Eisenspitzhacke", "Bau eine Eisenspitzhacke", "iron_pickaxe", 8, 300, Thing.IRON_PICK, 1),
	DIAMOND("Diamant", "Find einen Diamanten", "diamond", 9, 1200, Thing.DIAMOND, 1),
	FIGHT("Kämpfen", "Besieg die Zombies", "iron_sword", -1, 300, null, 0),
	BUILD("Bauen", "Bau dich zum Ziel", "bricks", -1, 250, null, 0),
	WATER("Wasser-MLG", "Überleb den Sturz", "water_bucket", -1, 60, null, 0);

	public static final Task[] ALL = values();
	public static final int COUNT = ALL.length;
	/** The steps of a whole run. */
	public static final Task[] RUN = {WOOD, TABLE, WOOD_PICK, STONE, STONE_PICK, IRON, FURNACE, INGOT, IRON_PICK, DIAMOND};

	public final String title, words, icon;
	public final int step, time;
	public final Thing thing;
	public final int many;

	/** @param time decisions until he has to be done */
	Task(String title, String words, String icon, int step, int time, Thing thing, int many) {
		this.title = title;
		this.words = words;
		this.icon = icon;
		this.step = step;
		this.time = time;
		this.thing = thing;
		this.many = many;
	}

	/** Practised only once this one works to some degree. Nobody learns to chop wood who cannot even walk. */
	public Task after() {
		return switch (this) {
			case WALK -> null;
			case JUMP, WOOD, FIGHT, WATER -> WALK;
			case BUILD -> JUMP;
			default -> RUN[step - 1];
		};
	}

	/** Whether he is told where to go. Everything else has to be found. */
	public boolean led() {
		return this == WALK || this == JUMP || this == BUILD;
	}

	/** The block somebody with this task is after. */
	public boolean wants(byte b) {
		return switch (this) {
			case WOOD -> b == Stuff.LOG;
			case STONE -> b == Stuff.STONE;
			case IRON -> b == Stuff.IRON;
			case DIAMOND -> b == Stuff.DIAMOND;
			default -> false;
		};
	}
}
