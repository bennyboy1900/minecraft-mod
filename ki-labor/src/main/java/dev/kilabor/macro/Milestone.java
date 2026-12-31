package dev.kilabor.macro;

/**
 * Steps on the way to the dragon. The later ones are worth more. Hardly any of them is a must: whoever gets further
 * without a step has skipped it, and that is worth just as much, see {@link Survivor#reach}.
 */
public enum Milestone {
	WOOD("Erstes Holz", "oak_log", 0.3F), TABLE("Werkbank", "crafting_table", 0.4F), WOOD_PICK("Holzspitzhacke", "wooden_pickaxe", 0.6F), STONE("Erster Stein", "cobblestone", 0.4F),
	STONE_PICK("Steinspitzhacke", "stone_pickaxe", 0.6F), FOOD("Etwas gegessen", "cooked_beef", 0.4F), COAL("Kohle", "coal", 0.4F), FURNACE("Ofen", "furnace", 0.5F),
	IRON("Eisen geschmolzen", "iron_ingot", 0.8F), SHIELD("Schild", "shield", 0.4F), IRON_PICK("Eisenspitzhacke", "iron_pickaxe", 1), ARMOR("Eisenrüstung", "iron_chestplate", 0.8F),
	BUCKET("Wassereimer", "water_bucket", 0.6F), DIAMOND("Diamant", "diamond", 1.2F), DIAMOND_PICK("Diamantspitzhacke", "diamond_pickaxe", 1.2F), OBSIDIAN("10 Obsidian", "obsidian", 1.2F),
	CAST("Portal gegossen", "lava_bucket", 0), RUIN("Portalruine repariert", "crying_obsidian", 0),
	NETHER("Nether betreten", "netherrack", 1.6F), FORTRESS("Netherfestung", "nether_bricks", 1), ROD("Lohenrute", "blaze_rod", 1.2F), PEARL("Enderperle", "ender_pearl", 0.8F),
	EYES("12 Enderaugen", "ender_eye", 1.5F), STRONGHOLD("Festung gefunden", "stone_bricks", 1.2F), END("Das Ende", "end_stone", 1.5F), DRAGON("Drache besiegt", "dragon_egg", 5);

	public static final int COUNT = values().length;
	public final String title, icon;
	public final float worth;

	Milestone(String title, String icon, float worth) {
		this.title = title;
		this.icon = icon;
		this.worth = worth;
	}

	/** Whether getting here shows that this step was not needed. */
	public boolean proves(Milestone m) {
		return switch (this) {
			// Three ways to a portal, and one of them is enough.
			case OBSIDIAN -> m == CAST || m == RUIN;
			case CAST -> m == DIAMOND || m == DIAMOND_PICK || m == OBSIDIAN || m == RUIN;
			case RUIN -> m == DIAMOND || m == DIAMOND_PICK || m == OBSIDIAN || m == CAST;
			case NETHER, END, DRAGON -> m.ordinal() < ordinal();
			default -> false;
		};
	}
}
