package dev.lockout.core;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** All host settings as named option lists. The wall, the network and the save file only deal with option indices. */
public final class Settings {
	public record Def(String id, String group, String icon, List<String> options, String fallback) {
		int fallbackIndex() {
			return options.indexOf(fallback);
		}
	}

	private static final Map<String, Def> DEFS = new LinkedHashMap<>();
	private static final List<String> SWITCH = List.of("off", "on");
	/** Kinds of quests in the mode Force. */
	public static final List<String> FORCE_KINDS = List.of("item", "block", "mob", "craft", "biome", "structure", "height", "death", "advancement", "challenge");
	public static final List<String> CATEGORIES = List.of("items", "crafting", "combat", "exploration", "movement",
			"special", "survival", "nether", "animals", "chaos");
	/** Percent steps of the sliders for the kinds of tasks. */
	private static final List<String> SHARES = IntStream.rangeClosed(0, 100).mapToObj(Integer::toString).toList();
	public static final List<String> EVENT_CATEGORIES = List.of("physics", "body", "mechanics", "challenge", "world", "loot",
			"camera", "mobs", "multiplayer", "rules", "special");
	/** Arenas of Lucky Pillars. */
	public static final List<String> PILLAR_MAPS = List.of("classic", "inferno", "vault", "rising_lava", "frozen_peaks", "sky_ruins", "deep_ocean", "clockwork", "abyss", "collapse", "toybox", "greenhouse");
	/** Kinds of ordinary items that can fall into the hands of the players on the pillars. */
	public static final List<String> PILLAR_KINDS = List.of("blocks", "weapons", "armor", "tools", "food", "projectiles", "redstone", "potions", "eggs", "enchanted", "buckets", "decoration", "transport", "rare");
	/** What moles can break. */
	public static final List<String> MOLE_SABOTAGES = List.of("lights", "boiler", "gas", "radio", "doors", "rocks", "masks");
	/** The people of the public order office who hunt when there is nobody else. */
	public static final List<String> MANHUNT_KINDS = List.of("blitzer", "kontrolleur", "hausmeister", "finanzamt", "tuev", "praktikant");
	/** Modes that are not on the wall but in a corner of the menu. */
	public static final List<String> EXTRAS = List.of("speedrun", "battle");
	public static final List<String> TROOPS = List.of("soldier", "trapper", "mole", "sniper", "wrecker", "blaster", "bouncer", "medic", "ninja", "bather");
	public static final int CUSTOM_BOTS = 10;
	/** Creatures that can fight in an army. */
	public static final List<String> BEASTS = List.of("zombie", "husk", "drowned", "zombified_piglin", "skeleton", "stray", "bogged", "wither_skeleton", "creeper", "spider", "cave_spider", "silverfish", "endermite", "enderman", "slime", "magma_cube", "blaze", "breeze", "ghast",
			"piglin_brute", "hoglin", "zoglin", "pillager", "vindicator", "evoker", "witch", "ravager", "warden", "wither", "giant", "iron_golem", "snow_golem", "wolf", "polar_bear", "panda", "bee", "goat", "llama", "villager", "cow", "pig", "sheep", "chicken");
	private static final Map<String, Map<String, String>> PRESETS = new LinkedHashMap<>();

	/** Formats of the quiz show and the picture on their switch. */
	public static final Map<String, String> QUIZ_FORMATS = new LinkedHashMap<>();
	/** Families of formats whose frequency can be set. */
	public static final List<String> QUIZ_FAMILIES = List.of("knowledge", "stage", "bids", "lab", "arena", "screen", "special");

	static {
		def("mode", "mode", "nether_star", "auction", "auction", "classic", "events", "swap", "market", "force", "pillars", "quiz", "mole", "manhunt", "warlord", "speedrun", "battle");
		def("preset", "mode", "book", "standard", "quick", "standard", "competitive", "chaos", "marathon", "custom");

		def("team_size", "teams", "player_head", "1", "free", "1", "2", "3", "4");
		def("test_bots", "teams", "armor_stand", "0", "0", "1", "2", "3");

		def("board_size", "game", "painting", "5", "3", "4", "5", "6", "7");
		def("time_limit", "game", "clock", "35", "10", "15", "20", "25", "30", "35", "40", "45", "60", "90", "120");
		def("difficulty", "game", "iron_sword", "mixed", "easy", "mixed", "hard");
		def("scoring", "game", "gold_ingot", "fields", "fields", "weighted");
		def("spawn_type", "game", "red_bed", "balanced", "same", "nearby", "spread", "balanced");
		toggle("keep_inventory", "game", "chest", true);
		toggle("pvp", "game", "diamond_sword", false);
		def("world_border", "game", "structure_void", "off", "off", "1000", "2000", "4000");
		toggle("sudden_death", "game", "wither_skeleton_skull", true);

		def("auctions", "auction", "bell", "5", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12");
		def("preview", "auction", "ender_eye", "full", "full", "partial", "progressive", "hidden");
		def("bid_time", "auction", "clock", "15", "8", "10", "15", "20", "30");
		def("reward_strength", "auction", "diamond", "normal", "low", "normal", "high");
		def("handicap_strength", "auction", "anvil", "normal", "low", "normal", "high");
		def("max_wins", "auction", "golden_helmet", "auto", "auto", "1", "2", "3", "4", "5", "6");
		def("special_auctions", "auction", "firework_rocket", "rare", "off", "rare", "often");
		toggle("chaos_handicaps", "auction", "slime_ball", false);
		toggle("vision_effects", "auction", "ink_sac", true);
		toggle("reward_ability", "auction", "blaze_powder", true);
		toggle("reward_kit", "auction", "bundle", true);
		toggle("reward_item", "auction", "totem_of_undying", true);
		toggle("reward_strategic", "auction", "compass", true);

		def("seed", "world", "wheat_seeds", "random", "random", "custom");
		def("start_time", "world", "sunflower", "day", "day", "noon", "night");
		def("weather", "world", "water_bucket", "clear", "clear", "rain", "natural");
		def("tutorial", "world", "writable_book", "always", "always", "once", "off");
		toggle("nether", "world", "netherrack", true);
		toggle("end", "world", "end_stone", false);
		toggle("structures", "world", "mossy_cobblestone", true);
		def("rejoin_grace", "world", "name_tag", "5", "1", "3", "5", "10");

		String[] icons = {"diamond", "crafting_table", "bow", "filled_map", "rabbit_foot", "enchanted_book", "cactus", "blaze_rod", "bone", "tnt"};
		for (int i = 0; i < CATEGORIES.size(); i++) DEFS.put("cat_" + CATEGORIES.get(i), new Def("cat_" + CATEGORIES.get(i), "objectives", icons[i], SHARES, Integer.toString(100 / CATEGORIES.size())));

		def("event_interval", "events", "clock", "60", "30", "45", "60", "90", "120", "180");
		def("event_intensity", "events", "blaze_powder", "normal", "calm", "normal", "wild");
		def("event_goal", "events", "dragon_egg", "dragon", "dragon", "endless");
		def("event_specials", "events", "nether_star", "rare", "off", "rare", "often");
		def("event_lives", "events", "totem_of_undying", "endless", "endless", "10", "5", "3", "1");
		toggle("event_death_ends", "events", "skeleton_skull", false);
		toggle("event_camera", "events", "spyglass", true);
		def("disease_time", "events", "fermented_spider_eye", "90", "30", "60", "90", "120", "180");
		def("disease_strength", "events", "poisonous_potato", "random", "random", "mild", "medium", "severe");
		String[] eventIcons = {"feather", "armor_stand", "lever", "target", "grass_block", "chest", "spyglass", "creeper_head",
				"player_head", "writable_book", "nether_star"};
		for (int i = 0; i < EVENT_CATEGORIES.size(); i++) {
			if (EVENT_CATEGORIES.get(i).equals("special") || EVENT_CATEGORIES.get(i).equals("camera")) continue;
			toggle("ev_" + EVENT_CATEGORIES.get(i), "events", eventIcons[i], true);
		}

		def("swap_interval", "swap", "ender_pearl", "300", "60", "120", "180", "300", "420", "600");
		def("swap_first", "swap", "clock", "same", "same", "3", "5", "10", "15");
		def("swap_clock", "swap", "recovery_compass", "visible", "visible", "late", "hidden");
		def("swap_lives", "swap", "totem_of_undying", "3", "1", "2", "3", "5", "endless");
		def("swap_limit", "swap", "sunflower", "60", "off", "30", "45", "60", "90", "120");
		toggle("swap_abilities", "swap", "nether_star", true);
		def("swap_slots", "swap", "bundle", "3", "1", "2", "3", "5");

		def("market_time", "market", "clock", "45", "20", "30", "45", "60", "90", "120");
		def("market_start", "market", "gold_nugget", "1000", "500", "1000", "2000", "5000");
		def("market_swing", "market", "slime_ball", "normal", "calm", "normal", "wild");
		def("market_events", "market", "bell", "180", "off", "120", "180", "300");
		toggle("market_orders", "market", "villager_spawn_egg", true);
		def("market_shop", "market", "emerald", "full", "full", "simple", "off");
		toggle("market_rivalry", "market", "iron_bars", true);
		def("market_board", "market", "spyglass", "visible", "visible", "late", "hidden");
		def("market_death", "market", "skeleton_skull", "10", "0", "5", "10", "25");
		def("market_wealth", "market", "chest", "coins", "coins", "all");

		def("force_time", "force", "clock", "60", "20", "30", "45", "60", "90", "120");
		def("force_pace", "force", "sugar", "normal", "quick", "normal", "relaxed");
		def("force_curve", "force", "blaze_powder", "normal", "gentle", "normal", "steep");
		toggle("force_skip", "force", "ender_pearl", true);
		toggle("force_decider", "force", "golden_sword", true);
		String[] forceIcons = {"diamond", "grass_block", "zombie_head", "crafting_table", "cherry_sapling", "bell", "ladder", "skeleton_skull", "experience_bottle", "rabbit_foot"};
		for (int i = 0; i < FORCE_KINDS.size(); i++) toggle("force_" + FORCE_KINDS.get(i), "force", forceIcons[i], true);

		pillars();
		quiz();
		mole();
		manhunt();
		warlord();
		extras();

		preset("quick", "board_size", "3", "time_limit", "15", "auctions", "3", "difficulty", "easy");
		preset("standard", "board_size", "5", "time_limit", "35", "auctions", "5", "difficulty", "mixed");
		preset("competitive", "board_size", "5", "time_limit", "45", "auctions", "6", "difficulty", "mixed", "preview", "full",
				"special_auctions", "off");
		preset("chaos", "board_size", "5", "time_limit", "40", "auctions", "8", "difficulty", "mixed", "chaos_handicaps", "on",
				"special_auctions", "often", "handicap_strength", "high", "reward_strength", "high");
		preset("marathon", "board_size", "7", "time_limit", "90", "auctions", "10", "difficulty", "hard");
	}

	/** Lucky Pillars. The group names are the tabs on the wall. */
	private static void pillars() {
		def("pl_preset", "pillars", "book", "enhanced", "classic", "enhanced", "chaos", "competitive", "overpowered", "party", "custom");

		String[] maps = Stream.concat(Stream.of("random"), PILLAR_MAPS.stream()).toArray(String[]::new);
		def("pl_map", "pillars_arena", "filled_map", "random", maps);
		def("pl_height", "pillars_arena", "ladder", "24", "16", "24", "32", "48");
		def("pl_width", "pillars_arena", "polished_blackstone_wall", "3", "1", "2", "3", "5");
		def("pl_spacing", "pillars_arena", "spyglass", "18", "14", "18", "22", "28");
		def("pl_layout", "pillars_arena", "compass", "map", "map", "ring", "star", "rows", "scattered");
		def("pl_limit", "pillars_arena", "scaffolding", "30", "off", "12", "20", "30", "45");
		def("pl_border", "pillars_arena", "structure_void", "late", "off", "late", "always");
		def("pl_border_speed", "pillars_arena", "sugar", "normal", "slow", "normal", "fast");
		def("pl_pace", "pillars_arena", "comparator", "calm", "off", "calm", "normal", "wild");

		def("pl_interval", "pillars_items", "clock", "5", "2", "3", "5", "7", "10", "15", "20", "30");
		def("pl_spread", "pillars_items", "lockout:lucky_dice", "balanced", "true", "balanced", "progressive", "same", "chaos");
		toggle("pl_same", "pillars_items", "player_head", false);
		def("pl_double", "pillars_items", "bundle", "0", "0", "10", "25", "50", "100");
		def("pl_loot", "pillars_items", "chest", "refill", "off", "once", "refill");
		toggle("pl_custom", "pillars_items", "nether_star", true);
		def("pl_custom_rate", "pillars_items", "amethyst_shard", "10", "5", "10", "20", "35", "50", "100");
		def("pl_custom_max", "pillars_items", "hopper", "3", "1", "2", "3", "5", "10", "unlimited");
		String[] icons = {"bricks", "iron_sword", "iron_chestplate", "iron_pickaxe", "bread", "arrow", "redstone", "potion", "creeper_spawn_egg", "enchanted_book", "water_bucket", "flower_pot", "oak_boat", "enchanted_golden_apple"};
		for (int i = 0; i < PILLAR_KINDS.size(); i++) toggle("plk_" + PILLAR_KINDS.get(i), "pillars_kinds", icons[i], true);

		toggle("pl_abilities", "pillars_powers", "blaze_powder", true);
		def("pl_assign", "pillars_powers", "writable_book", "choice", "random", "choice", "free", "same", "rotate");
		def("pl_rotate", "pillars_powers", "recovery_compass", "60", "30", "60", "90", "120");
		def("pl_cooldown", "pillars_powers", "clock", "100", "50", "75", "100", "150", "200");

		def("pl_time", "pillars_rules", "sunflower", "8", "3", "5", "8", "12", "20");
		toggle("pl_sudden", "pillars_rules", "wither_skeleton_skull", true);
		def("pl_lives", "pillars_rules", "totem_of_undying", "1", "1", "2", "3", "5");
		def("pl_kit", "pillars_rules", "chest", "none", "none", "blocks", "basic", "armored");
		toggle("pl_fall", "pillars_rules", "feather", true);
		toggle("pl_regen", "pillars_rules", "golden_carrot", true);
		toggle("pl_hunger", "pillars_rules", "rotten_flesh", false);
		def("pl_knockback", "pillars_rules", "slime_ball", "100", "50", "100", "150", "200", "300");
		toggle("pl_friendly", "pillars_rules", "wooden_sword", false);

		preset("pl_classic", "pl_map", "classic", "pl_width", "1", "pl_spread", "true", "pl_custom", "off", "pl_abilities", "off");
		preset("pl_enhanced");
		preset("pl_chaos", "pl_interval", "3", "pl_spread", "chaos", "pl_double", "25", "pl_custom_rate", "20", "pl_custom_max", "10", "pl_assign", "rotate", "pl_rotate", "60", "pl_cooldown", "50",
				"pl_lives", "2", "pl_pace", "wild", "pl_knockback", "150");
		preset("pl_competitive", "pl_interval", "7", "pl_same", "on", "pl_custom", "off", "pl_assign", "same", "pl_border", "always", "pl_regen", "off", "pl_time", "5");
		preset("pl_overpowered", "pl_interval", "3", "pl_spread", "chaos", "pl_double", "50", "pl_custom_rate", "35", "pl_custom_max", "unlimited", "pl_kit", "armored", "pl_assign", "free", "pl_cooldown", "75", "pl_lives", "2", "pl_time", "5");
		preset("pl_party", "pl_double", "10", "pl_custom_rate", "35", "pl_custom_max", "10", "pl_assign", "choice", "pl_knockback", "200", "pl_fall", "off", "pl_lives", "3", "pl_width", "5");
	}

	private static void quiz() {
		def("qz_preset", "quiz", "book", "classic", "classic", "evening", "arena", "mouth", "party", "family", "expert", "quick", "custom");
		def("qz_rounds", "quiz", "clock", "15", "5", "8", "10", "12", "15", "18", "20", "25");
		def("qz_pace", "quiz", "sugar", "normal", "short", "normal", "long");
		def("qz_level", "quiz", "enchanted_book", "normal", "easy", "normal", "hard", "expert");
		def("qz_topics", "quiz", "filled_map", "all", "all", "mobs", "things", "world", "history");
		def("qz_time", "quiz", "recovery_compass", "100", "60", "80", "100", "130", "170", "250");
		def("qz_bots", "quiz", "armor_stand", "auto", "auto", "0", "1", "2", "3", "4");
		toggle("qz_finale", "quiz", "golden_helmet", true);
		toggle("qz_joker", "quiz", "totem_of_undying", true);

		String[] pictures = {"book", "spyglass", "goat_horn", "tnt", "iron_sword", "painting", "gold_block"};
		for (int i = 0; i < QUIZ_FAMILIES.size(); i++) def("qz_" + QUIZ_FAMILIES.get(i), "quiz_mix", pictures[i], "normal", "off", "rare", "normal", "often");
		toggle("qz_mobs", "quiz_mix", "zombie_head", true);
		toggle("qz_pvp", "quiz_mix", "snowball", true);
		toggle("qz_skill", "quiz_mix", "water_bucket", true);

		String[] formats = {"wissen", "book", "quatsch", "poisonous_potato", "sortier", "hopper", "ausreisser", "sweet_berries", "craft", "crafting_table", "schaetz", "spyglass", "hoeher", "ladder", "werbinich", "player_head",
				"wasfehlt", "item_frame", "detektiv", "brush", "sound", "note_block", "zoom", "ender_eye", "schirm", "painting", "klappe", "goat_horn", "experiment", "tnt", "weiter", "lever", "arena", "iron_sword",
				"risiko", "gold_block", "kiste", "chest", "aussenseiter", "wither_rose", "duell", "golden_sword", "blitz", "lightning_rod"};
		for (int i = 0; i < formats.length; i += 2) {
			QUIZ_FORMATS.put(formats[i], formats[i + 1]);
			toggle("qf_" + formats[i], "quiz_formats", formats[i + 1], true);
		}

		def("qz_talk", "quiz_show", "writable_book", "normal", "few", "normal", "many");
		toggle("qz_voice", "quiz_show", "goat_horn", true);
		def("qz_camera", "quiz_show", "spyglass", "full", "full", "reduced");
		def("qz_crowd", "quiz_show", "player_head", "100", "0", "30", "60", "100");
		toggle("qz_eco", "quiz_show", "redstone_torch", false);
		def("qz_history", "quiz_show", "bookshelf", "keep", "keep", "reset");

		preset("qz_classic");
		preset("qz_evening", "qz_knowledge", "often", "qz_stage", "often", "qz_arena", "rare", "qz_bids", "rare", "qz_lab", "rare", "qz_skill", "off");
		preset("qz_arena", "qz_arena", "often", "qz_bids", "often", "qz_knowledge", "rare", "qz_screen", "rare", "qz_stage", "rare");
		preset("qz_mouth", "qz_bids", "often", "qz_arena", "rare", "qz_screen", "rare", "qz_special", "rare", "qz_talk", "many");
		preset("qz_party", "qz_arena", "often", "qz_screen", "often", "qz_special", "often", "qz_knowledge", "rare", "qz_level", "easy", "qz_talk", "many");
		preset("qz_family", "qz_level", "easy", "qz_time", "130", "qz_mobs", "off", "qz_pvp", "off", "qz_skill", "off", "qz_special", "rare");
		preset("qz_expert", "qz_level", "expert", "qz_time", "80", "qz_joker", "off", "qz_bids", "often", "qz_talk", "few");
		preset("qz_quick", "qz_rounds", "8", "qz_pace", "short", "qz_time", "80", "qz_talk", "few");
	}

	/** The mole. What belongs to the tabs is changed on the airship above the town. */
	private static void mole() {
		def("mo_preset", "mole", "book", "standard", "standard", "beginner", "detective", "chaos", "quick", "custom");

		def("mo_moles", "mole_roles", "netherite_shovel", "auto", "auto", "1", "2", "3");
		def("mo_bots", "mole_roles", "armor_stand", "auto", "auto", "0", "1", "2", "3", "4", "5");
		toggle("mo_guard", "mole_roles", "crossbow", false);
		toggle("mo_medic", "mole_roles", "golden_apple", false);
		def("mo_kill", "mole_roles", "clock", "25", "15", "20", "25", "30", "40", "50");
		def("mo_reach", "mole_roles", "stick", "normal", "short", "normal", "long");
		toggle("mo_burrow", "mole_roles", "rooted_dirt", true);
		toggle("mo_special", "mole_roles", "amethyst_shard", true);
		toggle("mo_finale", "mole_roles", "rail", true);

		def("mo_quests", "mole_quests", "writable_book", "4", "2", "3", "4", "5", "6", "8");
		def("mo_effort", "mole_quests", "iron_pickaxe", "normal", "light", "normal", "heavy");
		def("mo_bar", "mole_quests", "experience_bottle", "always", "always", "meetings", "hidden");
		toggle("mo_ghosts", "mole_quests", "soul_lantern", true);
		def("mo_time", "mole_quests", "sunflower", "off", "off", "10", "15", "20", "30");

		def("mo_talk", "mole_meetings", "goat_horn", "30", "0", "15", "30", "45", "60", "90", "120");
		def("mo_vote", "mole_meetings", "recovery_compass", "45", "15", "30", "45", "60", "90", "120");
		toggle("mo_secret", "mole_meetings", "ink_sac", false);
		toggle("mo_reveal", "mole_meetings", "ender_eye", true);
		def("mo_bell", "mole_meetings", "bell", "1", "0", "1", "2", "3");
		def("mo_bell_wait", "mole_meetings", "repeater", "20", "0", "10", "20", "40", "60");

		def("mo_sab_wait", "mole_sabotage", "clock", "25", "15", "25", "35", "50");
		String[] icons = {"redstone_lamp", "blast_furnace", "tinted_glass", "note_block", "iron_bars", "cobbled_deepslate", "carved_pumpkin"};
		for (int i = 0; i < MOLE_SABOTAGES.size(); i++) toggle("mo_s_" + MOLE_SABOTAGES.get(i), "mole_sabotage", icons[i], true);

		preset("mo_standard");
		preset("mo_beginner", "mo_quests", "3", "mo_effort", "light", "mo_kill", "40", "mo_talk", "45", "mo_vote", "60", "mo_sab_wait", "50", "mo_special", "off");
		preset("mo_detective", "mo_guard", "on", "mo_medic", "on", "mo_quests", "5", "mo_bar", "meetings", "mo_reveal", "off", "mo_talk", "60", "mo_vote", "60", "mo_kill", "30");
		preset("mo_chaos", "mo_kill", "15", "mo_reach", "long", "mo_sab_wait", "15", "mo_guard", "on", "mo_bell", "2", "mo_talk", "15", "mo_vote", "30");
		preset("mo_quick", "mo_quests", "2", "mo_effort", "light", "mo_kill", "20", "mo_talk", "15", "mo_vote", "30", "mo_time", "10");
	}

	/** People command, bots fight. */
	private static void warlord() {
		def("wl_versus", "warlord", "white_banner", "friends", "friends", "computer");
		def("wl_ai", "warlord", "comparator", "normal", "easy", "normal", "hard");
		def("wl_size", "warlord", "player_head", "12", "6", "8", "10", "12", "16", "20");
		def("wl_level", "warlord", "iron_sword", "hard", "easy", "normal", "hard", "brutal", "mixed");
		def("wl_prep", "warlord", "clock", "180", "90", "120", "180", "240", "300");
		def("wl_coins", "warlord", "gold_nugget", "normal", "few", "normal", "many");
		def("wl_beds", "warlord", "red_bed", "12", "6", "9", "12", "15", "20", "off");
		def("wl_map", "warlord", "filled_map", "fort", "fort", "island", "canyon", "sky", "random");
		def("wl_look", "warlord", "grass_block", "meadow", "random", "meadow", "desert", "snow", "nether", "mushroom");
		def("wl_distance", "warlord", "lead", "80", "60", "80", "120");
	}

	/** Bots play, people watch. */
	private static void extras() {
		String[] levels = {"easy", "normal", "hard", "brutal"}, gears = {"none", "stone", "iron", "diamond"};
		def("sr_runners", "speedrun", "leather_boots", "1", IntStream.rangeClosed(1, 10).mapToObj(Integer::toString).toArray(String[]::new));
		def("sr_level", "speedrun", "ender_eye", "brutal", levels);
		def("sr_hunters", "speedrun", "compass", "0", IntStream.rangeClosed(0, 20).mapToObj(Integer::toString).toArray(String[]::new));
		def("sr_hlevel", "speedrun", "iron_sword", "normal", levels);
		def("sr_start", "speedrun", "clock", "30", "0", "3", "5", "15", "30", "60", "120", "300", "600");
		def("sr_lives", "speedrun", "totem_of_undying", "endless", "1", "2", "3", "5", "endless");
		def("sr_respawn", "speedrun", "recovery_compass", "5", "5", "10", "30", "60");
		def("sr_limit", "speedrun", "sunflower", "off", "off", "30", "45", "60", "90", "120");
		for (int i = 1; i <= CUSTOM_BOTS; i++) {
			def("sr_r" + i + "_level", "speedrun_runners", "ender_eye", "same", "same", "easy", "normal", "hard", "brutal");
			def("sr_r" + i + "_gear", "speedrun_runners", "chest", "none", gears);
		}
		for (int i = 1; i <= CUSTOM_BOTS; i++) {
			def("sr_h" + i + "_level", "speedrun_hunters", "iron_sword", "same", "same", "easy", "normal", "hard", "brutal");
			def("sr_h" + i + "_kind", "speedrun_hunters", "name_tag", "mixed", Stream.concat(Stream.of("mixed"), MANHUNT_KINDS.stream()).toArray(String[]::new));
			def("sr_h" + i + "_gear", "speedrun_hunters", "chest", "none", gears);
		}
		def("bt_preset", "battle_presets", "book", "standard", "standard", "hundred", "wardens", "maces", "apocalypse", "raid", "goliath", "withers", "farm", "custom");
		def("bt_distance", "battle", "lead", "60", "10", "20", "40", "60", "80", "120", "200");
		def("bt_prep", "battle", "clock", "60", "0", "15", "30", "60", "120", "180", "300", "600");
		def("bt_limit", "battle", "sunflower", "off", "off", "3", "5", "10", "15", "20", "30");
		def("bt_regen", "battle", "golden_carrot", "normal", "off", "normal", "fast");
		def("bt_respawn", "battle", "recovery_compass", "5", "0", "5", "10", "20", "30");
		toggle("bt_loot", "battle", "chest", true);
		toggle("bt_break", "battle", "tnt", true);
		def("bt_events", "battle", "firework_rocket", "off", "off", "120", "60", "30", "15");
		def("bt_glow", "battle", "glow_ink_sac", "beasts", "off", "beasts", "all");
		def("bt_map", "battle_place", "filled_map", "random", "random", "ant", "island", "canyon", "sky", "colosseum", "world");
		def("bt_look", "battle_place", "grass_block", "random", "random", "meadow", "desert", "snow", "nether", "mushroom");
		def("bt_biome", "battle_place", "oak_sapling", "random", "random", "plains", "forest", "desert", "savanna", "jungle", "badlands", "taiga", "snowy", "mountain");
		def("bt_extent", "battle_place", "map", "100", "50", "75", "100", "150", "200", "300");
		def("bt_rich", "battle_place", "diamond_ore", "normal", "none", "normal", "rich", "absurd");
		def("bt_time", "battle_place", "clock", "day", "day", "noon", "sunset", "night");
		def("bt_weather", "battle_place", "water_bucket", "clear", "clear", "rain", "thunder");
		def("bt_gravity", "battle_place", "feather", "100", "25", "50", "75", "100", "150", "200");
		String[] beasts = Stream.concat(Stream.of("none"), BEASTS.stream()).toArray(String[]::new);
		String[] few = {"0", "1", "2", "3", "5", "8", "16", "32", "64"}, swords = {"standard", "wooden_sword", "stone_sword", "iron_sword", "diamond_sword", "netherite_sword", "stone_axe", "iron_axe", "diamond_axe", "netherite_axe", "mace", "trident"};
		for (String side : List.of("r", "b")) {
			String group = side.equals("r") ? "battle_red" : "battle_blue";
			def("bt_" + side + "_size", group, "player_head", "20", "0", "1", "2", "3", "5", "10", "15", "20", "30", "50", "75", "100", "150", "200", "300", "400", "500");
			def("bt_" + side + "_level", group, "iron_sword", "normal", "easy", "normal", "hard", "brutal", "mixed");
			def("bt_" + side + "_kind", group, "name_tag", "mixed", Stream.concat(Stream.of("mixed"), TROOPS.stream()).toArray(String[]::new));
			def("bt_" + side + "_gear", group, "chest", "stone", "none", "stone", "iron", "diamond", "op");
			def("bt_" + side + "_tactic", group, "compass", "random", "random", "storm", "wall", "pincer", "hoard", "vault");
			for (int i = 1; i <= 3; i++) {
				def("bt_" + side + "_beast" + i, group, "zombie_spawn_egg", "none", beasts);
				def("bt_" + side + "_count" + i, group, "spawner", "5", "1", "2", "3", "5", "10", "15", "20", "30", "50", "75", "100", "150", "200", "300");
			}
			def("bt_" + side + "_lives", group, "totem_of_undying", "1", "1", "2", "3", "5", "10");
			def("bt_" + side + "_life", group, "golden_apple", "100", "10", "25", "50", "75", "100", "150", "200", "300", "500", "1000");
			def("bt_" + side + "_power", group, "blaze_powder", "100", "25", "50", "75", "100", "150", "200", "300", "500", "1000");
			def("bt_" + side + "_speed", group, "sugar", "100", "50", "75", "100", "125", "150", "200", "300");
			def("bt_" + side + "_scale", group, "slime_ball", "100", "25", "50", "75", "100", "150", "200", "300", "500");
			String kit = group + "_kit";
			def("bt_" + side + "_weapon", kit, "mace", "standard", swords);
			def("bt_" + side + "_armor", kit, "iron_chestplate", "standard", "standard", "none", "leather", "golden", "chainmail", "iron", "diamond", "netherite");
			def("bt_" + side + "_spells", kit, "enchanted_book", "none", "none", "good", "most");
			def("bt_" + side + "_off", kit, "shield", "standard", "standard", "none", "shield", "totem");
			def("bt_" + side + "_arrows", kit, "bow", "0", few);
			def("bt_" + side + "_gapple", kit, "golden_apple", "0", few);
			def("bt_" + side + "_napple", kit, "enchanted_golden_apple", "0", few);
			def("bt_" + side + "_totem", kit, "totem_of_undying", "0", few);
			def("bt_" + side + "_pearl", kit, "ender_pearl", "0", few);
			def("bt_" + side + "_wind", kit, "wind_charge", "0", few);
			def("bt_" + side + "_tnt", kit, "tnt", "0", few);
			def("bt_" + side + "_food", kit, "cooked_beef", "0", few);
			def("bt_" + side + "_blocks", kit, "cobblestone", "0", few);
			def("bt_" + side + "_lava", kit, "lava_bucket", "0", "0", "1", "2", "3");
		}
		toggle("sh_meddle", "show", "blaze_rod", true);
		String[] red = {"bt_r_size", "0", "bt_b_size", "0", "bt_prep", "0"};
		preset("bt_standard");
		preset("bt_hundred", "bt_r_size", "100", "bt_r_level", "easy", "bt_b_size", "10", "bt_b_level", "brutal", "bt_b_gear", "iron");
		battle("bt_wardens", red, "bt_r_beast1", "warden", "bt_r_count1", "3", "bt_b_beast1", "iron_golem", "bt_b_count1", "30", "bt_map", "colosseum", "bt_distance", "40");
		preset("bt_maces", "bt_r_gear", "diamond", "bt_b_gear", "diamond", "bt_r_weapon", "mace", "bt_b_weapon", "mace", "bt_r_wind", "32", "bt_b_wind", "32", "bt_r_level", "hard", "bt_b_level", "hard", "bt_prep", "0", "bt_map", "colosseum", "bt_distance", "40");
		preset("bt_apocalypse", "bt_r_size", "20", "bt_r_level", "hard", "bt_r_gear", "iron", "bt_r_tactic", "wall", "bt_b_size", "0", "bt_b_beast1", "zombie", "bt_b_count1", "150", "bt_b_beast2", "husk", "bt_b_count2", "50", "bt_b_beast3", "creeper", "bt_b_count3", "10", "bt_map", "island", "bt_look", "meadow");
		preset("bt_raid", "bt_r_size", "20", "bt_r_beast1", "iron_golem", "bt_r_count1", "3", "bt_r_gear", "iron", "bt_b_size", "0", "bt_b_beast1", "pillager", "bt_b_count1", "20", "bt_b_beast2", "vindicator", "bt_b_count2", "15", "bt_b_beast3", "ravager", "bt_b_count3", "3", "bt_prep", "30", "bt_map", "island", "bt_look", "meadow");
		preset("bt_goliath", "bt_r_size", "1", "bt_r_level", "brutal", "bt_r_gear", "diamond", "bt_r_kind", "soldier", "bt_r_scale", "300", "bt_r_life", "1000", "bt_r_power", "300", "bt_b_size", "50", "bt_b_level", "easy", "bt_b_scale", "50", "bt_prep", "0", "bt_map", "colosseum", "bt_distance", "40");
		preset("bt_withers", "bt_r_size", "50", "bt_r_level", "hard", "bt_r_gear", "op", "bt_b_size", "0", "bt_b_beast1", "wither", "bt_b_count1", "2", "bt_b_life", "300", "bt_prep", "0", "bt_map", "canyon");
		battle("bt_farm", red, "bt_r_beast1", "chicken", "bt_r_count1", "100", "bt_b_beast1", "wolf", "bt_b_count1", "15", "bt_map", "colosseum", "bt_distance", "20");
	}

	/** One runs, the others hunt. The way to play sets everything that belongs to it, and all of that can still be changed. */
	private static void manhunt() {
		def("mh_variant", "manhunt", "compass", "normal", "normal", "balanced", "bots");

		def("mh_runners", "manhunt_rules", "leather_boots", "1", "1", "2", "3", "4", "team");
		def("mh_start", "manhunt_rules", "clock", "30", "0", "3", "5", "15", "30", "60", "120", "180");
		def("mh_lives", "manhunt_rules", "totem_of_undying", "1", "1", "2", "3", "5");
		def("mh_limit", "manhunt_rules", "sunflower", "off", "off", "30", "45", "60", "90", "120", "180");
		def("mh_compass", "manhunt_rules", "compass", "live", "live", "pulse", "click");
		def("mh_respawn", "manhunt_rules", "recovery_compass", "0", "0", "10", "20", "30", "60");
		toggle("mh_hearts", "manhunt_rules", "golden_apple", false);
		toggle("mh_portal", "manhunt_rules", "obsidian", false);
		toggle("mh_heart", "manhunt_rules", "sculk_sensor", false);
		toggle("mh_keep", "manhunt_rules", "chest", false);
		def("mh_leash", "manhunt_rules", "lead", "100", "50", "100", "200", "off");

		def("mh_bots", "manhunt_bots", "armor_stand", "3", IntStream.rangeClosed(1, 10).mapToObj(Integer::toString).toArray(String[]::new));
		def("mh_level", "manhunt_bots", "iron_sword", "normal", "easy", "normal", "hard", "brutal");
		def("mh_kind", "manhunt_bots", "name_tag", "mixed", Stream.concat(Stream.of("mixed"), MANHUNT_KINDS.stream()).toArray(String[]::new));

		preset("mh_normal");
		preset("mh_balanced", "mh_start", "60", "mh_compass", "pulse", "mh_respawn", "20", "mh_hearts", "on", "mh_portal", "on", "mh_heart", "on");
		preset("mh_bots", "mh_start", "3", "mh_respawn", "30", "mh_heart", "on");
	}

	private static void battle(String id, String[] first, String... rest) {
		preset(id, Stream.concat(Stream.of(first), Stream.of(rest)).toArray(String[]::new));
	}

	private void applyBattle(String option) {
		Map<String, String> preset = PRESETS.get("bt_" + option);
		if (preset == null) return;
		for (Def def : DEFS.values()) if (def.id().startsWith("bt_") && !def.id().equals("bt_preset")) values.put(def.id(), def.options().indexOf(preset.getOrDefault(def.id(), def.fallback())));
	}

	/** The leash and the bots have nothing to do with the way to play. */
	private void applyManhunt(String option) {
		Map<String, String> preset = PRESETS.get("mh_" + option);
		for (Def def : DEFS.values()) if (def.group().equals("manhunt_rules") && !def.id().equals("mh_leash")) values.put(def.id(), def.options().indexOf(preset.getOrDefault(def.id(), def.fallback())));
	}

	private void applyMole(String option) {
		if (option.equals("custom")) return;
		Map<String, String> preset = PRESETS.get("mo_" + option);
		for (Def def : DEFS.values()) if (def.group().startsWith("mole_")) values.put(def.id(), def.options().indexOf(preset.getOrDefault(def.id(), def.fallback())));
	}

	/** Sound, picture and history have nothing to do with the kind of evening, so a preset leaves them alone. */
	private void applyQuiz(String option) {
		if (option.equals("custom")) return;
		Map<String, String> preset = PRESETS.get("qz_" + option);
		for (Def def : DEFS.values()) {
			if (!def.group().startsWith("quiz") || def.id().equals("qz_preset") || def.group().equals("quiz_show") && !def.id().equals("qz_talk")) continue;
			values.put(def.id(), def.options().indexOf(preset.getOrDefault(def.id(), def.fallback())));
		}
	}

	/**
	 * What a running round picks up at once. Everything else shapes the place, the board, the lots or the start, which
	 * exist already, and waits for the next round.
	 */
	private static final Set<String> LIVE = Set.of("time_limit", "scoring", "keep_inventory", "pvp", "world_border", "sudden_death", "bid_time", "weather", "nether", "rejoin_grace",
			"event_interval", "event_intensity", "event_goal", "event_specials", "event_lives", "event_death_ends", "event_camera", "disease_time", "disease_strength",
			"swap_interval", "swap_clock", "swap_limit", "swap_abilities", "swap_slots",
			"market_time", "market_events", "market_orders", "market_shop", "market_rivalry", "market_board", "market_death", "market_wealth",
			"force_time", "force_pace", "force_curve", "force_skip", "force_decider",
			"pl_limit", "pl_border", "pl_border_speed", "pl_pace", "pl_interval", "pl_spread", "pl_same", "pl_double", "pl_custom", "pl_custom_rate", "pl_custom_max", "pl_abilities", "pl_rotate", "pl_cooldown",
			"pl_time", "pl_sudden", "pl_fall", "pl_regen", "pl_hunger", "pl_knockback", "pl_friendly",
			"qz_pace", "qz_level", "qz_topics", "qz_time", "qz_finale", "qz_joker", "qz_mobs", "qz_pvp", "qz_skill", "qz_talk", "qz_voice", "qz_camera", "qz_crowd", "qz_eco",
			"mo_kill", "mo_reach", "mo_burrow", "mo_special", "mo_finale", "mo_bar", "mo_ghosts", "mo_time", "mo_talk", "mo_vote", "mo_secret", "mo_reveal", "mo_bell_wait", "mo_sab_wait",
			"mh_limit", "mh_compass", "mh_respawn", "mh_hearts", "mh_portal", "mh_heart", "mh_keep", "mh_leash", "mh_bots", "mh_level");

	public static boolean live(String id) {
		return LIVE.contains(id) || id.startsWith("ev_") || id.startsWith("plk_") || id.startsWith("force_") || id.startsWith("mo_s_");
	}

	/** The general settings that mean something in a mode. */
	public static List<Def> common(String mode, String group) {
		if (mode.equals("auction") || mode.equals("classic")) return group(group);
		List<String> ids = group.equals("game") ? switch (mode) {
			case "events" -> List.of("keep_inventory", "pvp", "world_border");
			case "swap", "market", "force" -> List.of("keep_inventory", "pvp", "spawn_type", "world_border");
			case "manhunt" -> List.of("world_border");
			default -> List.of();
		} : switch (mode) {
			case "events" -> List.of("seed", "start_time", "weather", "rejoin_grace", "end", "tutorial");
			case "swap" -> List.of("seed", "start_time", "weather", "nether", "end", "rejoin_grace", "tutorial");
			case "market" -> List.of("seed", "start_time", "weather", "nether", "end", "structures", "tutorial");
			case "force" -> List.of("seed", "start_time", "weather", "nether", "structures", "rejoin_grace", "tutorial");
			case "manhunt" -> List.of("seed", "start_time", "weather", "rejoin_grace");
			case "speedrun" -> List.of("seed", "start_time", "weather");
			case "battle", "warlord" -> List.of("seed");
			default -> List.of("tutorial");
		};
		return group(group).stream().filter(d -> ids.contains(d.id())).toList();
	}

	/** Everything that can be set for a mode, in the order of the menu. The keys are group names. */
	public static Map<String, List<Def>> sections(String mode) {
		Map<String, List<Def>> all = new LinkedHashMap<>();
		switch (mode) {
			case "auction", "classic" -> {
				all.put("presets", List.of(def("preset")));
				all.put("game", common(mode, "game"));
				if (mode.equals("auction")) all.put("auction", group("auction"));
				all.put("objectives", group("objectives"));
			}
			case "events", "force" -> {
				List<Def> plain = new ArrayList<>(), kinds = new ArrayList<>();
				for (Def d : group(mode)) (d.id().startsWith("ev_") || d.id().equals("event_camera") || d.id().startsWith("force_") && FORCE_KINDS.contains(d.id().substring(6)) ? kinds : plain).add(d);
				all.put(mode, plain);
				all.put(mode + "_kinds", kinds);
			}
			case "pillars" -> {
				all.put("presets", List.of(def("pl_preset")));
				for (String tab : List.of("arena", "items", "kinds", "powers", "rules")) all.put("pillars_" + tab, group("pillars_" + tab));
			}
			case "quiz" -> {
				all.put("presets", List.of(def("qz_preset")));
				all.put("quiz", group("quiz").stream().filter(d -> !d.id().equals("qz_preset")).toList());
				for (String tab : List.of("quiz_mix", "quiz_formats", "quiz_show")) all.put(tab, group(tab));
			}
			case "mole" -> {
				all.put("presets", List.of(def("mo_preset")));
				for (String tab : List.of("mole_roles", "mole_quests", "mole_meetings", "mole_sabotage")) all.put(tab, group(tab));
			}
			case "manhunt" -> {
				all.put("presets", List.of(def("mh_variant")));
				for (String tab : List.of("manhunt_rules", "manhunt_bots")) all.put(tab, group(tab));
			}
			case "speedrun" -> {
				for (String tab : List.of("speedrun", "speedrun_runners", "speedrun_hunters", "show")) all.put(tab, group(tab));
			}
			case "battle" -> {
				all.put("presets", List.of(def("bt_preset")));
				for (String tab : List.of("battle", "battle_place", "battle_red", "battle_red_kit", "battle_blue", "battle_blue_kit", "show")) all.put(tab, group(tab));
			}
			default -> all.put(mode, group(mode));
		}
		if (!all.containsKey("game") && !common(mode, "game").isEmpty()) all.put("game", common(mode, "game"));
		if (mode.equals("battle")) all.computeIfPresent("battle_place", (id, defs) -> java.util.stream.Stream.concat(defs.stream(), common(mode, "world").stream()).toList());
		else all.put("world", common(mode, "world"));
		if (!EXTRAS.contains(mode)) all.put("teams", group("teams").stream().filter(d -> !d.id().equals("test_bots") || mode.equals("auction") || mode.equals("classic")).toList());
		return all;
	}

	/** Ids of everything that can be set for a mode. */
	public static List<String> ids(String mode) {
		return sections(mode).values().stream().flatMap(List::stream).map(Def::id).toList();
	}

	private final Map<String, Integer> values = new LinkedHashMap<>();
	/** Single items, own items, abilities and events the host has crossed out on the pillars. */
	private final Set<String> banned = new TreeSet<>();
	private long customSeed;
	/** What the armies of a battle get on top of everything else: "r:diamond_sword" and how many. */
	private final Map<String, Integer> bag = new LinkedHashMap<>();
	public static final int BAG = 27;

	public Map<String, Integer> bag() {
		return bag;
	}

	/** @param what the side and the item, like b:tnt */
	public void bag(String what, int count) {
		if (!what.matches("[rb]:[a-z0-9_/.]{1,60}")) return;
		if (count <= 0) bag.remove(what);
		else if (bag.containsKey(what) || bag.keySet().stream().filter(k -> k.charAt(0) == what.charAt(0)).count() < BAG) bag.put(what, Math.min(count, 999));
	}

	/** Everything out again on one side. */
	public void unpack(char side) {
		bag.keySet().removeIf(k -> k.charAt(0) == side);
	}

	public Settings() {
		DEFS.values().forEach(d -> values.put(d.id(), d.fallbackIndex()));
	}

	private static void def(String id, String group, String icon, String fallback, String... options) {
		DEFS.put(id, new Def(id, group, icon, List.of(options), fallback));
	}

	private static void toggle(String id, String group, String icon, boolean on) {
		DEFS.put(id, new Def(id, group, icon, SWITCH, on ? "on" : "off"));
	}

	private static void preset(String id, String... pairs) {
		Map<String, String> map = new LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2) map.put(pairs[i], pairs[i + 1]);
		PRESETS.put(id, map);
	}

	public static List<Def> defs() {
		return List.copyOf(DEFS.values());
	}

	public static List<Def> group(String group) {
		return DEFS.values().stream().filter(d -> d.group().equals(group)).toList();
	}

	public static Def def(String id) {
		Def def = DEFS.get(id);
		if (def == null) throw new IllegalArgumentException("Unknown setting " + id);
		return def;
	}

	public String get(String id) {
		return def(id).options().get(values.get(id));
	}

	public int getInt(String id) {
		return Integer.parseInt(get(id));
	}

	public boolean on(String id) {
		return get(id).equals("on");
	}

	/** Steps through the options in either direction. Changing a preset value turns the preset into "custom". */
	public void cycle(String id, int direction) {
		if (id.startsWith("cat_")) {
			share(id.substring(4), getInt(id) + direction * 5);
			return;
		}
		Def def = def(id);
		int index = Math.floorMod(values.get(id) + direction, def.options().size());
		set(id, def.options().get(index));
	}

	public void set(String id, String option) {
		int index = def(id).options().indexOf(option);
		if (index < 0) throw new IllegalArgumentException(option + " is no option of " + id);
		if (id.startsWith("cat_")) {
			share(id.substring(4), index);
			return;
		}
		values.put(id, index);
		if (id.equals("preset")) {
			applyPreset(option);
		} else if (List.of("game", "auction").contains(def(id).group())) {
			values.put("preset", def("preset").options().indexOf("custom"));
		}
		if (id.equals("qz_preset")) {
			applyQuiz(option);
		} else if (def(id).group().startsWith("quiz") && (!def(id).group().equals("quiz_show") || id.equals("qz_talk"))) {
			values.put("qz_preset", def("qz_preset").options().indexOf("custom"));
		}
		if (id.equals("mo_preset")) {
			applyMole(option);
		} else if (def(id).group().startsWith("mole_")) {
			values.put("mo_preset", def("mo_preset").options().indexOf("custom"));
		}
		if (id.equals("mh_variant")) applyManhunt(option);
		if (id.equals("bt_preset")) applyBattle(option);
		else if (id.startsWith("bt_")) values.put("bt_preset", def("bt_preset").options().indexOf("custom"));
		if (id.equals("pl_preset")) {
			applyPillars(option);
		} else if (def(id).group().startsWith("pillars") && !id.equals("pl_map")) {
			values.put("pl_preset", def("pl_preset").options().indexOf("custom"));
		}
		if (id.startsWith("plk_") && PILLAR_KINDS.stream().noneMatch(k -> on("plk_" + k))) values.put(id, 1);
		if (id.startsWith("force_") && enabledForceKinds().isEmpty()) values.put(id, 1);
	}

	/** Takes over a single value as it is, without what usually follows from it. */
	public void adopt(Settings other, String id) {
		values.put(id, other.values.get(id));
	}

	/** Takes over everything but the block list. */
	public void copy(Settings other) {
		values.putAll(other.values);
		customSeed = other.customSeed;
	}

	/** Back to the values a new world has. */
	public void restore(Collection<String> ids) {
		for (String id : ids) values.put(id, def(id).fallbackIndex());
	}

	private void applyPreset(String preset) {
		Map<String, String> changes = PRESETS.get(preset);
		if (changes == null) return;
		for (Def def : DEFS.values()) {
			if (def.group().equals("game") || def.group().equals("auction")) values.put(def.id(), def.fallbackIndex());
		}
		changes.forEach((id, option) -> values.put(id, def(id).options().indexOf(option)));
	}

	private void applyPillars(String preset) {
		Map<String, String> changes = PRESETS.get("pl_" + preset);
		if (changes == null) return;
		for (Def def : DEFS.values()) if (def.group().startsWith("pillars_") && !def.id().equals("pl_map")) values.put(def.id(), def.fallbackIndex());
		changes.forEach((id, option) -> values.put(id, def(id).options().indexOf(option)));
	}

	/** Settings that do nothing right now stay off the wall. */
	public boolean relevant(String id) {
		if (id.matches("bt_[rb]_.*")) {
			String side = id.substring(0, 5), what = id.substring(5);
			if (what.startsWith("beast")) return what.equals("beast1") || !get(side + "beast" + (what.charAt(5) - '1')).equals("none") || !get(id).equals("none");
			if (what.startsWith("count")) return !get(side + "beast" + what.charAt(5)).equals("none");
			boolean bots = getInt(side + "size") > 0;
			return bots || List.of("size", "lives", "life", "power", "speed", "scale").contains(what);
		}
		if (id.matches("sr_[rh]\\d+_.*")) return Integer.parseInt(id.substring(4, id.lastIndexOf('_'))) <= getInt(id.charAt(3) == 'r' ? "sr_runners" : "sr_hunters");
		return switch (id) {
			case "pl_pace" -> !List.of("classic", "sky_ruins", "clockwork", "abyss", "deep_ocean", "greenhouse").contains(get("pl_map"));
			case "pl_border_speed" -> !get("pl_border").equals("off");
			case "pl_same" -> !get("pl_spread").equals("same");
			case "pl_custom_rate", "pl_custom_max" -> on("pl_custom");
			case "pl_assign", "pl_cooldown" -> on("pl_abilities");
			case "pl_rotate" -> on("pl_abilities") && get("pl_assign").equals("rotate");
			case "mh_runners", "mh_compass", "mh_hearts" -> !get("mh_variant").equals("bots");
			case "bt_look" -> !List.of("world", "colosseum").contains(get("bt_map"));
			case "bt_biome", "bt_time", "bt_weather" -> get("bt_map").equals("world");
			case "bt_extent" -> !get("bt_map").equals("world");
			case "bt_respawn" -> getInt("bt_r_lives") > 1 || getInt("bt_b_lives") > 1;
			case "sr_hlevel", "sr_start" -> getInt("sr_hunters") > 0;
			case "mh_bots", "mh_level", "mh_kind" -> get("mh_variant").equals("bots");
			default -> true;
		};
	}

	public Set<String> banned() {
		return banned;
	}

	public void ban(String id, boolean on) {
		if (on && banned.size() < 1500) banned.add(id);
		else banned.remove(id);
	}

	public void allowAll() {
		banned.clear();
	}

	/** How many percent of the board each kind of task gets. Together always 100. */
	public Map<String, Integer> shares() {
		Map<String, Integer> shares = new LinkedHashMap<>();
		for (String c : CATEGORIES) shares.put(c, getInt("cat_" + c));
		return shares;
	}

	/** Moves one slider. The others give or take in proportion, so that the sum stays at 100. */
	public void share(String category, int percent) {
		if (!CATEGORIES.contains(category)) throw new IllegalArgumentException("Unknown category " + category);
		int wanted = Math.clamp(percent, 0, 100);
		Map<String, Integer> others = shares();
		others.remove(category);
		// With everything on one kind there is no proportion left to keep.
		if (others.values().stream().allMatch(v -> v == 0)) others.replaceAll((c, v) -> 1);
		values.put("cat_" + category, wanted);
		distribute(others, 100 - wanted).forEach((c, v) -> values.put("cat_" + c, v));
	}

	public void evenShares() {
		CATEGORIES.forEach(c -> values.put("cat_" + c, def("cat_" + c).fallbackIndex()));
	}

	/** Splits a whole number by weights; the largest remainders get what rounding leaves over. */
	static Map<String, Integer> distribute(Map<String, Integer> weights, int total) {
		int sum = weights.values().stream().mapToInt(Integer::intValue).sum();
		Map<String, Integer> result = new LinkedHashMap<>();
		if (sum == 0) return result;
		weights.forEach((c, w) -> result.put(c, total * w / sum));
		int left = total - result.values().stream().mapToInt(Integer::intValue).sum();
		weights.keySet().stream().sorted(Comparator.comparingInt((String c) -> -(total * weights.get(c) % sum))).limit(left).forEach(c -> result.merge(c, 1, Integer::sum));
		return result;
	}

	public List<String> enabledForceKinds() {
		return FORCE_KINDS.stream().filter(k -> on("force_" + k)).toList();
	}

	/** Three wins for five auctions, scaled for other counts. */
	public int maxWins() {
		return get("max_wins").equals("auto") ? Math.max(1, (int) Math.ceil(getInt("auctions") * 0.6)) : getInt("max_wins");
	}

	public long customSeed() {
		return customSeed;
	}

	public void customSeed(long seed) {
		customSeed = seed;
	}

	public int[] toArray() {
		return values.values().stream().mapToInt(Integer::intValue).toArray();
	}

	/** Ignores arrays of another version instead of applying shifted values. */
	public boolean fromArray(int[] indices) {
		if (indices.length != DEFS.size()) return false;
		List<Def> defs = defs();
		for (int i = 0; i < indices.length; i++) {
			if (indices[i] < 0 || indices[i] >= defs.get(i).options().size()) return false;
		}
		for (int i = 0; i < indices.length; i++) values.put(defs.get(i).id(), indices[i]);
		return true;
	}

	/** For the save file: by name, so that new or removed settings do not touch the others. */
	public Map<String, String> toMap() {
		Map<String, String> map = new LinkedHashMap<>();
		for (String id : DEFS.keySet()) map.put(id, get(id));
		return map;
	}

	public void fromMap(Map<String, String> map) {
		map.forEach((id, option) -> {
			int index = DEFS.containsKey(id) ? def(id).options().indexOf(option) : -1;
			if (index >= 0) values.put(id, index);
		});
	}

	/** Worlds saved up to the version that still had the trap bonus of Death Swap hold plain numbers, with that one after "swap_slots". */
	public void fromOldSave(int[] indices) {
		int removed = List.copyOf(DEFS.keySet()).indexOf("swap_slots") + 1;
		if (indices.length == DEFS.size() + 1) fromArray(IntStream.range(0, indices.length).filter(i -> i != removed).map(i -> indices[i]).toArray());
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Settings s && Arrays.equals(toArray(), s.toArray()) && customSeed == s.customSeed;
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(toArray());
	}
}
