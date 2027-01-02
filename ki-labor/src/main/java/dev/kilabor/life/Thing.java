package dev.kilabor.life;

/** What can be in the pockets of a bot. */
public enum Thing {
	LOG("Stämme", "oak_log", Stuff.LOG), PLANKS("Bretter", "oak_planks", Stuff.PLANKS), STICK("Stöcke", "stick", -1), TABLE("Werkbank", "crafting_table", Stuff.TABLE),
	COBBLE("Bruchstein", "cobblestone", Stuff.STONE), DIRT("Erde", "dirt", Stuff.GROUND), WOOD_PICK("Holzspitzhacke", "wooden_pickaxe", -1), STONE_PICK("Steinspitzhacke", "stone_pickaxe", -1),
	IRON_PICK("Eisenspitzhacke", "iron_pickaxe", -1), COAL("Kohle", "coal", -1), RAW("Roheisen", "raw_iron", -1), INGOT("Eisenbarren", "iron_ingot", -1), FURNACE("Ofen", "furnace", Stuff.FURNACE),
	WOOD_SWORD("Holzschwert", "wooden_sword", -1), STONE_SWORD("Steinschwert", "stone_sword", -1), BUCKET("Eimer", "bucket", -1), WATER("Wassereimer", "water_bucket", Stuff.WATER), DIAMOND("Diamant", "diamond", -1);

	public static final Thing[] ALL = values();
	public static final int COUNT = ALL.length;
	/** What a bot can take into its hand. */
	public static final Thing[] HELD = {TABLE, COBBLE, DIRT, PLANKS, LOG, WOOD_PICK, STONE_PICK, IRON_PICK, FURNACE, WOOD_SWORD, STONE_SWORD, WATER, BUCKET};

	public final String title, icon;
	/** The block it turns into, or -1. */
	public final byte block;

	Thing(String title, String icon, int block) {
		this.title = title;
		this.icon = icon;
		this.block = (byte) block;
	}

	/** How fast it gets through rock, 0 if it is no pickaxe. */
	public float pick() {
		return switch (this) {
			case WOOD_PICK -> 2;
			case STONE_PICK -> 4;
			case IRON_PICK -> 6;
			default -> 0;
		};
	}

	public float blow() {
		return switch (this) {
			case WOOD_SWORD -> 4;
			case STONE_SWORD -> 5;
			case WOOD_PICK -> 2;
			case STONE_PICK -> 3;
			case IRON_PICK -> 4;
			default -> 1;
		};
	}

	/** Ticks until a blow has its full strength again. */
	public float rest() {
		return switch (this) {
			case WOOD_SWORD, STONE_SWORD -> 12.5F;
			case WOOD_PICK, STONE_PICK, IRON_PICK -> 16.7F;
			default -> 5;
		};
	}
}
