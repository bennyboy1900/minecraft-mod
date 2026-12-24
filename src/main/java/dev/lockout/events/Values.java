package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.core.Casino;
import dev.lockout.core.MarketDef;
import dev.lockout.game.Marks;
import dev.lockout.market.Goods;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * What every single item is worth at the gambling events. An iron ingot is 2, a netherite ingot 250. Nothing is ever worth
 * more than what it is made of, whatever way somebody finds to make it, so crafting back and forth earns nothing.
 */
public final class Values {
	/** The table of the market counts in coins. */
	private static final double COIN = 0.16;
	private static final double LEVEL = 1.2;
	/** Replaces the table. The ores are set by hand, because everything else hangs on them. */
	private static final String FIXED = """
			dirt 0.1, coarse_dirt 0.1, cobblestone 0.05, cobbled_deepslate 0.06, netherrack 0.02, sand 0.06, red_sand 0.07, gravel 0.06, stone 0.07, deepslate 0.08,
			coal 0.4, charcoal 0.35, coal_ore 0.6, deepslate_coal_ore 0.6, copper_ingot 0.6, raw_copper 0.6, copper_ore 1.2, deepslate_copper_ore 1.2,
			iron_ingot 2, raw_iron 2, iron_ore 2.2, deepslate_iron_ore 2.2, gold_ingot 4, raw_gold 4, gold_ore 4.4, deepslate_gold_ore 4.4, nether_gold_ore 4,
			emerald 6, emerald_ore 7, deepslate_emerald_ore 7, diamond 25, diamond_ore 28, deepslate_diamond_ore 28, netherite_scrap 58.5, ancient_debris 58.5,
			redstone 0.4, lapis_lazuli 0.5, quartz 0.6, amethyst_shard 0.6, glowstone_dust 0.5, obsidian 1.5, ender_pearl 5, blaze_rod 5, totem_of_undying 60,
			spawner 150, trial_spawner 200, vault 200, bedrock 500, barrier 500, light 10, structure_void 10, command_block 500, chain_command_block 500, repeating_command_block 500, command_block_minecart 500,
			structure_block 500, jigsaw 500, test_block 500, test_instance_block 500, debug_stick 500, knowledge_book 5, end_portal_frame 100, reinforced_deepslate 60, budding_amethyst 20, petrified_oak_slab 1,
			infested_stone 0.07, infested_deepslate 0.08, infested_cobblestone 0.05, infested_stone_bricks 0.07, infested_mossy_stone_bricks 0.1, infested_cracked_stone_bricks 0.07, infested_chiseled_stone_bricks 0.07,
			gold_nugget 0.45, experience_bottle 2, dirt_path 0.1, farmland 0.1, filled_map 0.6, written_book 1, firework_rocket 0.5, dragon_egg 900, creeper_head 12, sculk_shrieker 10, painting 0.6""";
	/** Turned into each other without a recipe: result, from, what is added. */
	private static final String BY_HAND = """
			water_bucket bucket 0.05, lava_bucket bucket 0.5, milk_bucket bucket 0.3, powder_snow_bucket bucket 0.5, cod_bucket bucket 0.6, salmon_bucket bucket 0.6, pufferfish_bucket bucket 1.2,
			tropical_fish_bucket bucket 1, axolotl_bucket bucket 1.5, tadpole_bucket bucket 1, exposed_copper copper_block 0.1, weathered_copper copper_block 0.2, oxidized_copper copper_block 0.3,
			carved_pumpkin pumpkin 0.01, chipped_anvil anvil 0, damaged_anvil anvil 0, wet_sponge sponge 0, honey_bottle glass_bottle 0.7, dragon_breath glass_bottle 6, experience_bottle glass_bottle 2,
			potion glass_bottle 1.5, splash_potion glass_bottle 2, lingering_potion glass_bottle 5, ominous_bottle glass_bottle 5, enchanted_book book 1.2""";
	/** Exists, may be put in, but nobody can win it. */
	private static final Pattern NO_PRIZE = Pattern.compile("air|.*:.*|.*command_block.*|structure_.*|jigsaw|barrier|light|bedrock|test_.*|debug_stick|knowledge_book|end_portal_frame|reinforced_deepslate|.*spawner|vault|"
			+ "budding_amethyst|petrified_oak_slab|infested_.*|dirt_path|farmland|filled_map|written_book|player_head|potion|splash_potion|lingering_potion|tipped_arrow|enchanted_book|suspicious_.*|firework_star|chorus_plant|"
			+ "frogspawn|ominous_bottle|(ender_dragon|wither|warden|elder_guardian)_spawn_egg|goat_horn|map|.*_map");
	/** Small change that everybody can use. */
	private static final List<String> COINS = List.of("diamond", "emerald", "gold_ingot", "iron_ingot", "copper_ingot", "coal", "iron_nugget", "stick");
	private static final Map<String, List<String>> ALIKE = Map.of(
			"mobs", List.of("ghast_tear", "blaze_rod", "blaze_powder", "phantom_membrane", "slime_ball", "gunpowder", "bone", "string", "rotten_flesh"),
			"food", List.of("golden_carrot", "cooked_beef", "cooked_chicken", "bread", "apple", "carrot"),
			"nature", List.of("leather", "honeycomb", "pumpkin", "sugar_cane", "wheat", "bone_meal", "wheat_seeds"),
			"nether", List.of("ghast_tear", "blaze_rod", "blaze_powder", "quartz", "glowstone_dust", "nether_wart", "soul_sand", "netherrack"),
			"ocean", List.of("nautilus_shell", "prismarine_crystals", "prismarine_shard", "cod", "ink_sac", "kelp"),
			"end", List.of("ender_pearl", "chorus_fruit", "end_stone"),
			"wood", List.of("oak_log", "oak_planks", "stick"),
			"stone", List.of("cobblestone"));
	/** Like the table of a card game: known to everybody who sits at it. The client gets it from the server. */
	public static Values client = new Values(Map.of(), Set.of(), Map.of());

	public final Map<String, Double> all;
	private final Set<String> prizes;
	/** What a thing falls apart into, dearest first. */
	private final Map<String, List<String>> kin;
	/** Everything that can be won, cheapest first. */
	public final List<Casino.Good> pool = new ArrayList<>();

	private Values(Map<String, Double> all, Set<String> prizes, Map<String, List<String>> kin) {
		this.all = all;
		this.prizes = prizes;
		this.kin = kin;
		for (String id : prizes) pool.add(good(id));
		pool.sort(Comparator.comparingDouble(Casino.Good::value).thenComparing(Casino.Good::id));
	}

	private Casino.Good good(String id) {
		return new Casino.Good(id, all.get(id), Goods.stack(id, 1).getMaxStackSize());
	}

	public boolean prize(String id) {
		return prizes.contains(id);
	}

	// ------------------------------------------------------------------ on the server

	private static ServerLevel builtFor;
	private static Values built;

	static Values of(ServerLevel level) {
		if (builtFor != level) {
			built = build(level);
			builtFor = level;
		}
		return built;
	}

	private static Values build(ServerLevel level) {
		List<String> ids = BuiltInRegistries.ITEM.stream().map(Goods::id).toList();
		Map<String, MarketDef.Price> listed = Goods.listed(ids);
		Map<String, Double> all = new TreeMap<>();
		listed.forEach((id, price) -> all.put(id, price.price() * COIN));
		for (String entry : FIXED.split(",")) {
			String[] parts = entry.strip().split(" ");
			if (ids.contains(parts[0])) all.put(parts[0], Double.parseDouble(parts[1]));
		}
		List<Goods.Work> works = new ArrayList<>(Goods.works(level));
		for (String entry : BY_HAND.split(",")) {
			String[] parts = entry.strip().split(" ");
			if (ids.contains(parts[0])) works.add(new Goods.Work(parts[0], 1, List.of(List.of(parts[1])), List.of(), Double.parseDouble(parts[2])));
		}
		cheapest(all, works);
		List<String> guessed = new ArrayList<>();
		for (String id : ids) {
			if (all.containsKey(id) || id.equals("air")) continue;
			all.put(id, id.endsWith("_spawn_egg") ? 40.0 : id.startsWith("lockout:") ? 8.0 : id.endsWith("_map") ? 2 : 1.0);
			if (!id.endsWith("_map") && !id.endsWith("_spawn_egg") && !id.startsWith("lockout:")) guessed.add(id);
		}
		cheapest(all, works);
		if (!guessed.isEmpty()) Lockout.LOGGER.info("No idea what these are worth, so they count as 1: {}", guessed);
		Set<String> prizes = new HashSet<>();
		for (String id : ids) if (all.containsKey(id) && !NO_PRIZE.matcher(id).matches()) prizes.add(id);
		return new Values(all, prizes, kin(all, works, listed));
	}

	/** Lowers every value to the cheapest way of making the thing, until nothing changes any more. */
	private static void cheapest(Map<String, Double> all, List<Goods.Work> works) {
		boolean changed = true;
		for (int pass = 0; pass < 60 && changed; pass++) {
			changed = false;
			next:
			for (Goods.Work work : works) {
				double sum = work.extra() * COIN;
				for (List<String> options : work.ingredients()) {
					double best = Double.MAX_VALUE;
					for (String option : options) best = Math.min(best, all.getOrDefault(option, Double.MAX_VALUE));
					if (best == Double.MAX_VALUE) continue next;
					sum += best;
				}
				for (String rest : work.left()) sum -= all.getOrDefault(rest, 0.0);
				double each = Math.max(0.004, sum / work.count());
				if (each < all.getOrDefault(work.result(), Double.MAX_VALUE) - 1e-9) {
					all.put(work.result(), each);
					changed = true;
				}
			}
		}
	}

	/** Nuggets for an ingot, scrap for netherite, diamonds and sticks for a sword. */
	private static Map<String, List<String>> kin(Map<String, Double> all, List<Goods.Work> works, Map<String, MarketDef.Price> listed) {
		Map<String, Set<String>> parts = new HashMap<>();
		for (Goods.Work work : works) {
			List<String> single = work.ingredients().size() == 1 ? work.ingredients().getFirst() : List.of();
			// An ingot becomes nuggets, a log becomes planks.
			if (work.count() > 1) for (String from : single) parts.computeIfAbsent(from, k -> new HashSet<>()).add(work.result());
			if (work.ingredients().size() > 1) for (List<String> options : work.ingredients()) if (options.size() < 4) parts.computeIfAbsent(work.result(), k -> new HashSet<>()).add(options.getFirst());
		}
		Map<String, List<String>> kin = new HashMap<>();
		for (String id : all.keySet()) {
			Set<String> found = new HashSet<>(parts.getOrDefault(id, Set.of()));
			for (int depth = 0; depth < 2; depth++) for (String part : List.copyOf(found)) found.addAll(parts.getOrDefault(part, Set.of()));
			found.removeIf(p -> !all.containsKey(p) || all.get(p) >= all.get(id) || NO_PRIZE.matcher(p).matches() || Casino.dull(p) || p.contains("template"));
			List<String> list = new ArrayList<>(found);
			list.sort(Comparator.comparingDouble((String p) -> -all.get(p)).thenComparing(p -> p));
			MarketDef.Price price = listed.get(id);
			if (price != null) for (String alike : ALIKE.getOrDefault(price.category(), List.of())) if (all.getOrDefault(alike, Double.MAX_VALUE) < all.get(id) && !list.contains(alike)) list.add(alike);
			kin.put(id, list.size() > 14 ? new ArrayList<>(list.subList(0, 14)) : list);
		}
		return kin;
	}

	/** What the rest of a payout in this thing may come in. */
	List<String> coins(ItemStack stack) {
		String id = Goods.id(stack);
		List<String> list = new ArrayList<>(kin.getOrDefault(id, List.of()));
		for (String coin : COINS) if (!list.contains(coin) && !coin.equals(id)) list.add(coin);
		return list;
	}

	// ------------------------------------------------------------------ on both sides

	CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		all.forEach((id, value) -> tag.putDouble(id, prizes.contains(id) ? value : -value));
		return tag;
	}

	public static Values read(CompoundTag tag) {
		Map<String, Double> all = new LinkedHashMap<>();
		Set<String> prizes = new HashSet<>();
		for (String id : tag.keySet()) {
			double value = tag.getDoubleOr(id, 0);
			all.put(id, Math.abs(value));
			if (value > 0) prizes.add(id);
		}
		return new Values(all, prizes, Map.of());
	}

	/** Can be put in at all. What is only borrowed or has something inside stays with its owner. */
	public static boolean takes(ItemStack stack) {
		return !stack.isEmpty() && !Marks.borrowed(stack) && !Marks.locked(stack) && !stack.has(Marks.EDIBLE) && !stack.has(Marks.BREW)
				&& !stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext()
				&& stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).isEmpty();
	}

	/** One piece of the stack, with its wear and its enchantments. */
	public double each(ItemStack stack) {
		if (stack.isEmpty()) return 0;
		String id = Goods.id(stack);
		if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
			PotionContents potion = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
			if (potion.potion().isEmpty() || potion.is(Potions.WATER) || potion.is(Potions.MUNDANE) || potion.is(Potions.THICK)) id = "glass_bottle";
		}
		double condition = stack.isDamageableItem() ? Math.max(0.05, 1 - stack.getDamageValue() / (double) stack.getMaxDamage()) : 1;
		int levels = 0;
		for (var entry : stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) levels += entry.getIntValue();
		for (var entry : stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) levels += entry.getIntValue();
		return all.getOrDefault(id, 0.0) * condition + levels * LEVEL * condition;
	}

	public double of(ItemStack stack) {
		return each(stack) * stack.getCount();
	}

	// ------------------------------------------------------------------ payout of the rocket

	/**
	 * The stake times the multiplier: whole pieces of the same thing, and the rest in what it is made of.
	 * One netherite ingot at 1.6 is one ingot, two scrap and some gold.
	 */
	public List<ItemStack> payout(ItemStack stake, double multiplier, List<String> coins) {
		List<ItemStack> list = new ArrayList<>();
		double pieces = stake.getCount() * multiplier + 1e-9, unit = each(stake);
		int whole = (int) pieces;
		for (int left = whole; left > 0; left -= stake.getMaxStackSize()) list.add(stake.copyWithCount(Math.min(left, stake.getMaxStackSize())));
		List<Casino.Good> change = coins.stream().filter(all::containsKey).map(this::good).toList();
		for (Casino.Prize p : Casino.change((pieces - whole) * unit, change)) list.add(Goods.stack(p.item(), p.count()));
		return list;
	}

	static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}
}
