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
	EYES("12 Enderaugen", "ender_eye", 1.5F), STRONGHOLD("Festung gefunden", "stone_bricks", 1.2F), END("Das Ende", "end_stone", 1.5F), DRAGON("Drache besiegt", "dragon_egg", 5),
	// Only for other goals than the dragon, see Quest. The order is written into files.
	GOLD("Gold", "gold_ingot", 0.5F), DIAMOND_ARMOR("Volle Diamantrüstung", "diamond_chestplate", 2), BASTION("Bastion gefunden", "gilded_blackstone", 1), TEMPLATE("Schmiedevorlage", "netherite_upgrade_smithing_template", 1.5F),
	DEBRIS("Antiker Schrott", "ancient_debris", 1.2F), NETHERITE("Netheritbarren", "netherite_ingot", 1.5F), UPGRADE("Erstes Netherit-Teil", "netherite_boots", 2), FULL_NETHERITE("Full Netherite", "netherite_chestplate", 5),
	STAND("Braustand", "brewing_stand", 0.8F), BREWED("Alle Tränke gebraut", "potion", 2), WITHER("Wither besiegt", "nether_star", 2.5F), BASE("Basis mit Leuchtfeuer", "beacon", 2), SHULKER("Shulker gefangen", "shulker_shell", 1.5F),
	HERO("Held des Dorfes", "totem_of_undying", 1.5F), TEN("10 Effekte zugleich", "glass_bottle", 1), TWENTY("20 Effekte zugleich", "splash_potion", 1.5F), THIRTY("30 Effekte zugleich", "lingering_potion", 2), ALL_EFFECTS("Alle 35 Effekte", "milk_bucket", 6);

	public static final int COUNT = values().length;
	public final String title, icon;
	public final float worth;

	Milestone(String title, String icon, float worth) {
		this.title = title;
		this.icon = icon;
		this.worth = worth;
	}

	/** Whether getting here shows that this step was not needed. */
	public boolean proves(Milestone m, Quest q) {
		int at = q.place(m), here = q.place(this);
		return at >= 0 && !(q.must(m) && this != q.path.getLast()) && switch (this) {
			// Three ways to a portal, and one of them is enough.
			case OBSIDIAN -> m == CAST || m == RUIN;
			case CAST -> m == DIAMOND || m == DIAMOND_PICK || m == OBSIDIAN || m == RUIN;
			case RUIN -> m == DIAMOND || m == DIAMOND_PICK || m == OBSIDIAN || m == CAST;
			case NETHER, END, DRAGON, FULL_NETHERITE, ALL_EFFECTS -> at < here;
			default -> false;
		};
	}
}
