package dev.kilabor.macro;

/** What counts on the way to the dragon. {@code need} is how much of it is useful at once. */
public enum Item {
	LOG("oak_log", 8, "Holz"), PLANK("oak_planks", 12, "Bretter"), STICK("stick", 8, "Stock"), TABLE("crafting_table", 1, "Werkbank"), COBBLE("cobblestone", 20, "Bruchstein"), COAL("coal", 8, "Kohle"),
	RAW_IRON("raw_iron", 12, "Roheisen"), IRON("iron_ingot", 12, "Eisen"), DIAMOND("diamond", 5, "Diamant"), FLINT("flint", 2, "Feuerstein"), RAW_MEAT("beef", 6, "rohes Fleisch"), MEAT("cooked_beef", 8, "Braten"),
	STRING("string", 3, "Faden"), FEATHER("feather", 4, "Feder"), OBSIDIAN("obsidian", 10, "Obsidian"), ROD("blaze_rod", 7, "Lohenrute"), POWDER("blaze_powder", 12, "Lohenstaub"), PEARL("ender_pearl", 12, "Enderperle"), EYE("ender_eye", 12, "Enderauge"),
	ARROW("arrow", 16, "Pfeil"), FURNACE("furnace", 1, "Ofen"), WOOD_PICK("wooden_pickaxe", 1, "Holzspitzhacke"), STONE_PICK("stone_pickaxe", 1, "Steinspitzhacke"), IRON_PICK("iron_pickaxe", 1, "Eisenspitzhacke"), DIAMOND_PICK("diamond_pickaxe", 1, "Diamantspitzhacke"),
	WOOD_SWORD("wooden_sword", 1, "Holzschwert"), STONE_SWORD("stone_sword", 1, "Steinschwert"), IRON_SWORD("iron_sword", 1, "Eisenschwert"), DIAMOND_SWORD("diamond_sword", 1, "Diamantschwert"),
	ARMOR("iron_chestplate", 4, "Rüstung"), SHIELD("shield", 1, "Schild"), BUCKET("bucket", 1, "Eimer"), WATER("water_bucket", 1, "Wassereimer"), LIGHTER("flint_and_steel", 1, "Feuerzeug"), BOW("bow", 1, "Bogen");

	public static final int COUNT = values().length;
	public final String id;
	public final int need;
	public final String title;

	Item(String id, int need, String title) {
		this.id = id;
		this.need = need;
		this.title = title;
	}
}
