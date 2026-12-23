package dev.lockout.core;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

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
	private static final Map<String, Map<String, String>> PRESETS = new LinkedHashMap<>();

	static {
		def("mode", "mode", "nether_star", "auction", "auction", "classic", "events", "swap", "market", "force");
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
		toggle("swap_bonus", "swap", "tnt", true);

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

		preset("quick", "board_size", "3", "time_limit", "15", "auctions", "3", "difficulty", "easy");
		preset("standard", "board_size", "5", "time_limit", "35", "auctions", "5", "difficulty", "mixed");
		preset("competitive", "board_size", "5", "time_limit", "45", "auctions", "6", "difficulty", "mixed", "preview", "full",
				"special_auctions", "off");
		preset("chaos", "board_size", "5", "time_limit", "40", "auctions", "8", "difficulty", "mixed", "chaos_handicaps", "on",
				"special_auctions", "often", "handicap_strength", "high", "reward_strength", "high");
		preset("marathon", "board_size", "7", "time_limit", "90", "auctions", "10", "difficulty", "hard");
	}

	private final Map<String, Integer> values = new LinkedHashMap<>();
	private long customSeed;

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
		if (id.startsWith("force_") && enabledForceKinds().isEmpty()) values.put(id, 1);
	}

	private void applyPreset(String preset) {
		Map<String, String> changes = PRESETS.get(preset);
		if (changes == null) return;
		for (Def def : DEFS.values()) {
			if (def.group().equals("game") || def.group().equals("auction")) values.put(def.id(), def.fallbackIndex());
		}
		changes.forEach((id, option) -> values.put(id, def(id).options().indexOf(option)));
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

	@Override
	public boolean equals(Object o) {
		return o instanceof Settings s && Arrays.equals(toArray(), s.toArray()) && customSeed == s.customSeed;
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(toArray());
	}
}
