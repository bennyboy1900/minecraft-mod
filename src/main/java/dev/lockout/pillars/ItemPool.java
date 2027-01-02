package dev.lockout.pillars;

import dev.lockout.Lockout;
import dev.lockout.core.Settings;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

/** Everything that can fall into the hands of a player, sorted by kind and worth, and the ways to choose from it. */
public final class ItemPool {
	/** Only for operators, broken without a creative inventory, or the end of every round. */
	private static final Set<String> NEVER = Set.of("bedrock", "barrier", "light", "structure_void", "structure_block", "jigsaw", "command_block", "chain_command_block",
			"repeating_command_block", "command_block_minecart", "debug_stick", "knowledge_book", "test_block", "test_instance_block", "spawner", "trial_spawner", "vault",
			"end_portal_frame", "reinforced_deepslate", "petrified_oak_slab", "budding_amethyst", "written_book", "filled_map", "player_head", "potion", "splash_potion", "lingering_potion",
			"tipped_arrow", "enchanted_book", "suspicious_stew", "farmland", "dirt_path", "frogspawn", "chorus_plant", "wither_spawn_egg", "ender_dragon_spawn_egg", "warden_spawn_egg", "elder_guardian_spawn_egg",
			"air", "firework_star", "dragon_egg", "sculk_shrieker",
			// Nobody is happy about these on a pillar.
			"experience_bottle", "ominous_bottle", "brewing_stand", "compass", "recovery_compass", "clock", "name_tag", "lead", "empty_map", "map", "wolf_armor",
			"hopper", "repeater", "comparator", "daylight_detector", "lightning_rod", "sculk_sensor", "calibrated_sculk_sensor", "flower_pot", "sea_pickle", "conduit", "end_portal", "decorated_pot");
	/** Small stuff that only lies or stands around. */
	private static final List<String> DULL = List.of("carpet", "candle", "_head", "_skull", "_bud", "amethyst_cluster", "rail", "minecart", "saddle", "harness", "horse_armor", "nautilus_armor", "on_a_stick", "bundle", "lightning_rod", "golem_statue");
	/** Good for something, although the rules below would not see it. */
	private static final Set<String> USEFUL = Set.of("cobweb", "ladder", "scaffolding", "vine", "twisting_vines", "weeping_vines", "goat_horn");
	/** Comes more often than the other rare things. */
	private static final Set<String> STARS = Set.of("elytra", "mace");
	/** How many things in a row are all different. */
	private static final int FRESH = 25;
	private static final Set<String> RARE = Set.of("golden_apple", "enchanted_golden_apple", "totem_of_undying", "elytra", "mace", "trident", "end_crystal", "respawn_anchor");
	private static final Set<String> GREAT = Set.of("ender_pearl", "tnt", "lava_bucket", "water_bucket", "powder_snow_bucket", "wind_charge", "cobweb", "slime_block", "honey_block", "bow", "crossbow", "shield",
			"scaffolding", "obsidian", "anvil", "flint_and_steel", "fire_charge", "creeper_spawn_egg", "ravager_spawn_egg", "blaze_spawn_egg", "ghast_spawn_egg", "breeze_spawn_egg", "iron_golem_spawn_egg", "crying_obsidian");

	/** @param worth from 0, nearly useless, to 3, decides fights */
	public record Entry(String id, String kind, int worth, Item item) {
	}

	private static List<Entry> all;

	private final Settings settings;
	private final HolderLookup.Provider registries;
	private final Map<String, List<Entry>> kinds = new HashMap<>();
	private final List<Entry> allowed = new ArrayList<>();
	private List<Toy> toys;
	/** The sequence everybody shares when all get the same. */
	private final List<ItemStack> shared = new ArrayList<>();
	private final List<String> last = new ArrayList<>();

	ItemPool(Settings settings, HolderLookup.Provider registries) {
		this.settings = settings;
		this.registries = registries;
		refresh();
	}

	/** Works out again what may come. What everybody shares already stays as it is. */
	void refresh() {
		allowed.clear();
		kinds.clear();
		for (Entry e : all()) {
			if (!settings.on("plk_" + e.kind) || settings.banned().contains(e.id)) continue;
			allowed.add(e);
			kinds.computeIfAbsent(e.kind, k -> new ArrayList<>()).add(e);
		}
		toys = settings.on("pl_custom") ? Toy.ALL.stream().filter(t -> !settings.banned().contains("lockout:" + t.id())).toList() : List.of();
	}

	/** Every ordinary item that may ever appear, whatever the settings say. Also used by the list where single items are crossed out. */
	public static synchronized List<Entry> all() {
		if (all != null) return all;
		List<Entry> list = new ArrayList<>();
		for (Item item : BuiltInRegistries.ITEM) {
			Identifier key = BuiltInRegistries.ITEM.getKey(item);
			String name = key.getPath();
			if (key.getNamespace().equals(Lockout.MOD_ID) || NEVER.contains(name) || name.startsWith("infested_") || item instanceof GameMasterBlockItem || DULL.stream().anyMatch(name::contains)) continue;
			String kind = kind(item, name);
			if (kind == null) continue;
			list.add(new Entry(key.toString(), kind, worth(item, name, kind), item));
		}
		// These only exist with contents, which are rolled when somebody gets one.
		for (Item item : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) list.add(new Entry(key(item), "potions", 2, item));
		list.add(new Entry(key(Items.TIPPED_ARROW), "projectiles", 2, Items.TIPPED_ARROW));
		all = List.copyOf(list);
		return all;
	}

	private static String key(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	private static boolean in(Item item, net.minecraft.tags.TagKey<Item> tag) {
		return item.builtInRegistryHolder().is(tag);
	}

	/** What it is good for, or null for materials, dust, torches and everything else that does nothing on a pillar. */
	private static String kind(Item item, String name) {
		if (RARE.contains(name)) return "rare";
		if (item instanceof SpawnEggItem) return "eggs";
		if (item instanceof BucketItem || name.endsWith("bucket")) return "buckets";
		if (item instanceof PotionItem) return "potions";
		if (item instanceof ProjectileItem || name.equals("ender_pearl")) return "projectiles";
		if (item instanceof BoatItem) return "transport";
		var equip = item.components().get(DataComponents.EQUIPPABLE);
		if (equip != null && equip.slot().isArmor() && item.components().has(DataComponents.ATTRIBUTE_MODIFIERS) && item.components().has(DataComponents.MAX_DAMAGE)) return "armor";
		if (in(item, ItemTags.SWORDS) || in(item, ItemTags.SPEARS) || in(item, ItemTags.AXES) || item instanceof BowItem || item instanceof CrossbowItem || name.equals("shield") || name.equals("tnt")) return "weapons";
		if (item.components().has(DataComponents.TOOL) || item.components().has(DataComponents.MAX_DAMAGE) || name.equals("spyglass") || name.equals("goat_horn")) return "tools";
		if (item.components().has(DataComponents.FOOD) || name.equals("cake")) return "food";
		if (!(item instanceof BlockItem b)) return null;
		if (full(b.getBlock())) return "blocks";
		// Stairs, fences and doors are something to stand on, flowers and torches are not.
		return USEFUL.contains(name) || !b.getBlock().defaultBlockState().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? "decoration" : null;
	}

	private static boolean full(Block block) {
		return !(block instanceof EntityBlock) && block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	private static int worth(Item item, String name, String kind) {
		if (kind.equals("rare")) return 3;
		if (name.startsWith("netherite_")) return 3;
		if (GREAT.contains(name) || name.startsWith("diamond_") || name.startsWith("iron_") && !kind.equals("decoration")) return 2;
		return switch (kind) {
			case "blocks", "weapons", "armor", "projectiles", "buckets", "eggs" -> 1;
			case "tools", "food" -> name.startsWith("wooden_") || name.startsWith("golden_") ? 0 : 1;
			case "transport" -> 1;
			default -> 0;
		};
	}

	// ------------------------------------------------------------------ choosing

	/**
	 * @param number   how many items this player already got
	 * @param progress of the round, from 0 to 1 and beyond in the end game
	 * @param dry      items without anything useful in a row
	 * @param toys     how many toys this player already got
	 * @param recent   what this player got last, which does not come again so soon
	 */
	ItemStack next(Random random, int number, double progress, int dry, int toys, List<String> recent) {
		String spread = settings.get("pl_spread");
		if (!spread.equals("same") && !settings.on("pl_same")) return fresh(random, spread, progress, dry, toys, recent);
		while (shared.size() <= number) shared.add(fresh(random, spread, progress, 0, (int) shared.stream().filter(s -> Toy.of(s) != null).count(), last));
		return shared.get(number).copy();
	}

	/** Rolls again when something was there only a moment ago. */
	private ItemStack fresh(Random random, String spread, double progress, int dry, int had, List<String> recent) {
		ItemStack stack = roll(random, spread, progress, dry, had);
		for (int i = 0; i < 8 && recent.contains(key(stack.getItem())); i++) stack = roll(random, spread, progress, dry, had);
		recent.add(key(stack.getItem()));
		if (recent.size() > FRESH) recent.removeFirst();
		return stack;
	}

	private ItemStack roll(Random random, String spread, double progress, int dry, int had) {
		String most = settings.get("pl_custom_max");
		boolean enough = !most.equals("unlimited") && had >= Integer.parseInt(most);
		if (!toys.isEmpty() && (allowed.isEmpty() || !enough && random.nextInt(100) < settings.getInt("pl_custom_rate"))) return toys.get(random.nextInt(toys.size())).stack();
		if (allowed.isEmpty()) return new ItemStack(Items.STONE);
		if (random.nextInt(100) < 3) {
			List<Entry> stars = allowed.stream().filter(e -> STARS.contains(BuiltInRegistries.ITEM.getKey(e.item).getPath())).toList();
			if (!stars.isEmpty()) return stack(stars.get(random.nextInt(stars.size())), random);
		}
		return switch (spread) {
			case "true" -> stack(allowed.get(random.nextInt(allowed.size())), random);
			case "progressive" -> {
				double want = Math.min(3, progress * 3.2);
				yield stack(weighted(random, e -> Math.max(0.03, 1.3 - Math.abs(e.worth - want))), random);
			}
			case "chaos" -> {
				Entry e = random.nextInt(3) == 0 ? weighted(random, x -> x.worth * x.worth) : allowed.get(random.nextInt(allowed.size()));
				yield stack(e, random);
			}
			default -> stack(weighted(random, e -> switch (e.worth) {
				case 0 -> dry >= 2 ? 0 : 0.45;
				case 1 -> 1;
				case 2 -> 0.7 + Math.min(0.4, progress * 0.4) + (dry >= 2 ? 0.8 : 0);
				default -> 0.1 + Math.min(0.25, progress * 0.25);
			}), random);
		};
	}

	/** First a kind, then something of it. Otherwise the many blocks of the game would push everything else out. */
	private Entry weighted(Random random, java.util.function.ToDoubleFunction<Entry> weight) {
		Map<String, Double> mass = new java.util.LinkedHashMap<>();
		for (String kind : Settings.PILLAR_KINDS) {
			List<Entry> list = kinds.get(kind);
			if (list == null) continue;
			double best = list.stream().mapToDouble(weight).average().orElse(0);
			mass.put(kind, best * switch (kind) {
				case "blocks" -> 6.5;
				case "weapons", "projectiles", "tools" -> 1.5;
				case "transport" -> 0.4;
				default -> 1;
			});
		}
		List<Entry> list = kinds.get(pick(random, new ArrayList<>(mass.keySet()), mass::get));
		return pick(random, list, weight::applyAsDouble);
	}

	static <T> T pick(Random random, List<T> list, java.util.function.Function<T, Double> weight) {
		double sum = 0;
		for (T t : list) sum += Math.max(0, weight.apply(t));
		if (sum <= 0) return list.get(random.nextInt(list.size()));
		double roll = random.nextDouble() * sum;
		for (T t : list) if ((roll -= Math.max(0, weight.apply(t))) < 0) return t;
		return list.getLast();
	}

	/** What lies in a chest of the map: mostly good ordinary things, now and then a toy. */
	ItemStack loot(Random random, int tier) {
		if (tier >= 2 && !toys.isEmpty() && random.nextInt(4) == 0) return toys.get(random.nextInt(toys.size())).stack();
		return stack(weighted(random, e -> e.worth == tier + 1 ? 1 : e.worth == tier ? 0.4 : 0.05), random);
	}

	// ------------------------------------------------------------------ contents

	/** Always a single piece. Only a setting can make it two. */
	private ItemStack stack(Entry entry, Random random) {
		ItemStack stack = contents(entry, RandomSource.create(random.nextLong()));
		if (stack.isEmpty()) return new ItemStack(Items.COBBLESTONE);
		stack.setCount(stack.getMaxStackSize() > 1 && random.nextInt(100) < settings.getInt("pl_double") ? 2 : 1);
		return stack;
	}

	private ItemStack contents(Entry entry, RandomSource random) {
		Item item = entry.item;
		if (item == Items.POTION || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION || item == Items.TIPPED_ARROW) {
			List<Holder.Reference<Potion>> brews = BuiltInRegistries.POTION.listElements().filter(p -> !p.value().getEffects().isEmpty()).toList();
			return PotionContents.createItemStack(item, brews.get(random.nextInt(brews.size())));
		}
		ItemStack stack = new ItemStack(item);
		if (!stack.isEnchantable() || item == Items.BOOK || !settings.on("plk_enchanted") || random.nextInt(100) >= 35) return stack;
		var lookup = registries.lookupOrThrow(Registries.ENCHANTMENT);
		Stream<Holder<net.minecraft.world.item.enchantment.Enchantment>> source = lookup.get(EnchantmentTags.IN_ENCHANTING_TABLE).map(net.minecraft.core.HolderSet::stream).orElse(Stream.empty());
		return EnchantmentHelper.enchantItem(random, stack, 8 + random.nextInt(22), source);
	}
}
