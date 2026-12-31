package dev.kilabor.macro;

import static dev.kilabor.macro.Item.*;

/** What a bot can decide to do next. Nobody tells it when something makes sense or which order is right, and most of it
 * is not even possible before somebody in the group has found out about it, see {@link Lore}. */
public enum Deed {
	EXPLORE("erkunden"), WOOD("Holz holen"), STONE("Stein abbauen"), COAL_ORE("Kohle suchen"), IRON_ORE("Eisen suchen"), DIAMOND_ORE("Diamanten suchen"), GRAVEL("Feuerstein suchen"),
	OBSIDIAN_BLOCK("Obsidian abbauen"), FILL("Wasser holen"), HUNT("Tiere jagen"), FIGHT("kämpfen"), FLEE("fliehen"), SHELTER("eingraben und ausruhen"), EAT("essen"),
	PLANKS("Bretter", false, 1, PLANK, 4, LOG, 1), STICKS("Stöcke", false, 1, STICK, 4, PLANK, 2), CRAFT_TABLE("Werkbank", false, 1, TABLE, 1, PLANK, 4),
	CRAFT_WOOD_PICK("Holzspitzhacke", true, 1, WOOD_PICK, 1, PLANK, 3, STICK, 2), CRAFT_WOOD_SWORD("Holzschwert", true, 1, WOOD_SWORD, 1, PLANK, 2, STICK, 1),
	CRAFT_STONE_PICK("Steinspitzhacke", true, 1, STONE_PICK, 1, COBBLE, 3, STICK, 2), CRAFT_STONE_SWORD("Steinschwert", true, 1, STONE_SWORD, 1, COBBLE, 2, STICK, 1),
	CRAFT_FURNACE("Ofen", true, 1, Item.FURNACE, 1, COBBLE, 8), SMELT("Eisen schmelzen", false, 8, Item.IRON, 1, RAW_IRON, 1), COOK("Fleisch braten", false, 8, MEAT, 1, RAW_MEAT, 1),
	CRAFT_IRON_PICK("Eisenspitzhacke", true, 1, IRON_PICK, 1, Item.IRON, 3, STICK, 2), CRAFT_IRON_SWORD("Eisenschwert", true, 1, IRON_SWORD, 1, Item.IRON, 2, STICK, 1),
	CRAFT_ARMOR("Eisenrüstung", true, 1, Item.ARMOR, 1, Item.IRON, 6), CRAFT_SHIELD("Schild", true, 1, Item.SHIELD, 1, PLANK, 6, Item.IRON, 1), CRAFT_BUCKET("Eimer", true, 1, Item.BUCKET, 1, Item.IRON, 3),
	CRAFT_LIGHTER("Feuerzeug", false, 1, LIGHTER, 1, Item.IRON, 1, FLINT, 1), CRAFT_DIAMOND_PICK("Diamantspitzhacke", true, 1, DIAMOND_PICK, 1, Item.DIAMOND, 3, STICK, 2),
	CRAFT_DIAMOND_SWORD("Diamantschwert", true, 1, DIAMOND_SWORD, 1, Item.DIAMOND, 2, STICK, 1), CRAFT_BOW("Bogen", true, 1, BOW, 1, STICK, 3, STRING, 3), CRAFT_ARROW("Pfeile", true, 4, ARROW, 4, FLINT, 1, STICK, 1, FEATHER, 1),
	PORTAL("Portal benutzen"), FIND_FORTRESS("Netherfestung suchen"), BLAZES("Lohen jagen"), ENDERMEN("Endermen jagen"),
	CRAFT_POWDER("Lohenstaub", false, 8, POWDER, 2, Item.ROD, 1), CRAFT_EYE("Enderaugen", false, 16, EYE, 1, POWDER, 1, PEARL, 1),
	FIND_STRONGHOLD("Festung suchen"), ENTER_END("Endportal aktivieren"), CRYSTALS("Endkristalle zerstören"), HIT_DRAGON("Drachen angreifen"), GIVE("Items teilen"),
	// All that is left to somebody who knows nothing yet.
	DIG("in die Tiefe graben"), TRY_BREAK("Unbekanntes abbauen"), TRY_HIT("unbekanntes Wesen angreifen"), TRY_USE("etwas ausprobieren"), TRY_MIX("Dinge kombinieren"),
	// Ways to a portal without a single diamond.
	CAST("Portal gießen"), REPAIR("Portalruine reparieren");

	public static final int COUNT = values().length;
	public final String title;
	public final boolean table;
	/** How often it is made at once, as long as there is enough. */
	public final int times;
	public final Item out;
	public final int amount;
	public final Item[] from;
	public final int[] cost;

	Deed(String title) {
		this.title = title;
		table = false;
		times = 0;
		out = null;
		amount = 0;
		from = new Item[0];
		cost = new int[0];
	}

	Deed(String title, boolean table, int times, Item out, int amount, Object... recipe) {
		this.title = title;
		this.table = table;
		this.times = times;
		this.out = out;
		this.amount = amount;
		from = new Item[recipe.length / 2];
		cost = new int[recipe.length / 2];
		for (int i = 0; i < from.length; i++) {
			from[i] = (Item) recipe[i * 2];
			cost[i] = (Integer) recipe[i * 2 + 1];
		}
	}

	public boolean crafts() {
		return out != null;
	}
}
