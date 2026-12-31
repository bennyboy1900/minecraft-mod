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
	CAST("Portal gießen"), REPAIR("Portalruine reparieren"),
	// To netherite.
	GOLD_ORE("Gold suchen"), FIND_BASTION("Bastion suchen"), LOOT_BASTION("Bastion plündern"), DEBRIS("antiken Schrott graben"), BLAST_DEBRIS("mit Betten sprengen"), CRAFT_BED("Bett", true, 1, BED, 1, WOOL, 3, PLANK, 3),
	SMELT_DEBRIS("Schrott schmelzen", false, 8, SCRAP, 1, Item.DEBRIS, 1), CRAFT_NETHERITE("Netheritbarren", true, 4, Item.NETHERITE, 1, SCRAP, 4, GOLD, 4), CRAFT_DIAMOND_ARMOR("Diamantrüstung", true, 4, DIAMOND_ARMOR, 1, Item.DIAMOND, 6),
	COPY_TEMPLATE("Vorlage verdoppeln", true, 1, TEMPLATE, 2, TEMPLATE, 1, Item.DIAMOND, 7, COBBLE, 1), CRAFT_SMITHING("Schmiedetisch", true, 1, SMITHING, 1, Item.IRON, 2, PLANK, 4),
	UPGRADE("mit Netherit aufwerten", false, 4, NETHERITE_ARMOR, 1, DIAMOND_ARMOR, 1, Item.NETHERITE, 1, TEMPLATE, 1),
	// To all effects: collect,
	WARTS("Netherwarzen ernten"), CRAFT_STAND("Braustand", true, 1, STAND, 1, Item.ROD, 1, COBBLE, 3), HERBS("Trankzutaten sammeln"), NETHER_HERBS("Ghasts und Magmawürfel jagen"), TRIALS("Prüfungskammer räumen"),
	BREW("Tränke der Oberwelt brauen", false, 1, DRINK, 1, HERB, 10, WART, 3, POWDER, 1), BREW_FIRE("Tränke des Nethers brauen", false, 1, FIRE_DRINK, 1, TEAR, 2, WART, 1, POWDER, 1),
	BREW_WIND("Tränke der Prüfungskammer brauen", false, 1, WIND_DRINK, 1, BREEZE, 1, WART, 1, HERB, 4), CRAFT_APPLE("goldener Apfel", true, 1, APPLE, 1, GOLD, 8), FISH("Kugelfisch fangen"), FLOWERS("Eintopf mit Blume"),
	GLOWSTONE("Leuchtstein abbauen"), CRAFT_SPECTRAL("Spektralpfeile", true, 1, SPECTRAL, 2, GLOW, 4, ARROW, 1), SKULLS("Witherskelette jagen"), WITHER("Wither beschwören"), CRAFT_BEACON("Leuchtfeuer", true, 1, BEACON, 1, STAR, 1, OBSIDIAN, 3),
	SEA("das Meer absuchen"), CRAFT_CONDUIT("Aquisator", true, 1, CONDUIT, 1, HEART, 1, SHELL, 8), SHULKERS("Shulker fangen"), BASE("Basis bauen"),
	// and then everything in the right order.
	MONUMENT("zum Großen Wächter"), OMEN("Unheilsflasche trinken"), VILLAGE("mit Unheil ins Dorf"), RAID("Überfall abwehren"), CHAMBER("mit Unheil in die Prüfungskammer"), DRINK_ALL("Tränke der Oberwelt trinken"), DRINK_FIRE("Tränke des Nethers trinken"),
	DRINK_WIND("Tränke der Prüfungskammer trinken"), EAT_APPLE("goldenen Apfel essen"), EAT_PUFFER("Kugelfisch essen"), EAT_STEW("Eintopf essen"), GLOW_ARROW("sich mit Spektralpfeil treffen"), OPEN_SHULKER("vom Shulker treffen lassen"),
	SCREAM("Sculk-Kreischer auslösen"), SMELL_ROSE("in die Witherrose stellen");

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
