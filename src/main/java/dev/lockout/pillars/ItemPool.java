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
import net.minecraft.world.item.MinecartItem;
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
import java.util.EnumMap;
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
			"air", "firework_star", "dragon_egg", "sculk_shrieker");
	private static final Set<String> RARE = Set.of("golden_apple", "enchanted_golden_apple", "totem_of_undying", "elytra", "mace", "trident", "end_crystal", "nether_star", "beacon", "heavy_core",
			"netherite_ingot", "netherite_block", "diamond_block", "emerald_block", "wither_skeleton_skull", "respawn_anchor", "conduit", "netherite_upgrade_smithing_template");
	private static final Set<String> GREAT = Set.of("ender_pearl", "tnt", "lava_bucket", "water_bucket", "powder_snow_bucket", "wind_charge", "cobweb", "slime_block", "honey_block", "bow", "crossbow", "shield",
			"scaffolding", "obsidian", "anvil", "flint_and_steel", "fire_charge", "tnt_minecart", "creeper_spawn_egg", "ravager_spawn_egg", "blaze_spawn_egg", "ghast_spawn_egg", "breeze_spawn_egg", "iron_golem_spawn_egg", "crying_obsidian");

	/** @param worth from 0, nearly useless, to 3, decides fights */
	public record Entry(String id, String kind, int worth, Item item) {
	}

	private static List<Entry> all;

	private final Settings settings;
	private final HolderLookup.Provider registries;
	private final Map<String, List<Entry>> kinds = new HashMap<>();
	private final List<Entry> allowed = new ArrayList<>();
	private final List<Toy> toys;
	/** The sequence everybody shares when all get the same. */
	private final List<ItemStack> shared = new ArrayList<>();
	private final Map<Toy.Tier, List<Toy>> tiers = new EnumMap<>(Toy.Tier.class);

	ItemPool(Settings settings, HolderLookup.Provider registries) {
		this.settings = settings;
		this.registries = registries;
		for (Entry e : all()) {
			if (!settings.on("plk_" + e.kind) || settings.banned().contains(e.id)) continue;
			allowed.add(e);
			kinds.computeIfAbsent(e.kind, k -> new ArrayList<>()).add(e);
		}
		toys = settings.on("pl_custom") ? Toy.ALL.stream().filter(t -> !settings.banned().contains("lockout:" + t.id())).toList() : List.of();
		for (Toy t : toys) tiers.computeIfAbsent(t.tier(), k -> new ArrayList<>()).add(t);
	}

	/** Every ordinary item that may ever appear, whatever the settings say. Also used by the list where single items are crossed out. */
	public static synchronized List<Entry> all() {
		if (all != null) return all;
		List<Entry> list = new ArrayList<>();
		for (Item item : BuiltInRegistries.ITEM) {
			Identifier key = BuiltInRegistries.ITEM.getKey(item);
			String name = key.getPath();
			if (key.getNamespace().equals(Lockout.MOD_ID) || NEVER.contains(name) || name.startsWith("infested_") || item instanceof GameMasterBlockItem) continue;
			String kind = kind(item, name);
			list.add(new Entry(key.toString(), kind, worth(item, name, kind), item));
		}
		// These only exist with contents, which are rolled when somebody gets one.
		for (Item item : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) list.add(new Entry(key(item), "potions", 2, item));
		list.add(new Entry(key(Items.TIPPED_ARROW), "projectiles", 2, Items.TIPPED_ARROW));
		list.add(new Entry(key(Items.ENCHANTED_BOOK), "enchanted", 1, Items.ENCHANTED_BOOK));
		all = List.copyOf(list);
		return all;
	}

	private static String key(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	private static boolean in(Item item, net.minecraft.tags.TagKey<Item> tag) {
		return item.builtInRegistryHolder().is(tag);
	}

	private static String kind(Item item, String name) {
		if (RARE.contains(name)) return "rare";
		if (item instanceof SpawnEggItem) return "eggs";
		if (item instanceof BucketItem || name.endsWith("bucket")) return "buckets";
		if (item instanceof PotionItem || name.equals("experience_bottle") || name.equals("ominous_bottle") || name.equals("brewing_stand")) return "potions";
		if (item instanceof ArrowItem || name.equals("snowball") || name.endsWith("egg") || name.equals("wind_charge") || name.equals("ender_pearl") || name.equals("fire_charge") || name.equals("firework_rocket")) return "projectiles";
		if (item instanceof BoatItem || item instanceof MinecartItem || name.endsWith("rail") || name.endsWith("saddle") || name.endsWith("harness") || name.equals("lead") || name.contains("on_a_stick")) return "transport";
		var equip = item.components().get(DataComponents.EQUIPPABLE);
		if (equip != null && equip.slot().isArmor() && item.components().has(DataComponents.ATTRIBUTE_MODIFIERS) && item.components().has(DataComponents.MAX_DAMAGE)) return "armor";
		if (in(item, ItemTags.SWORDS) || in(item, ItemTags.SPEARS) || in(item, ItemTags.AXES) || item instanceof BowItem || item instanceof CrossbowItem || name.equals("shield") || name.equals("tnt")) return "weapons";
		if (item.components().has(DataComponents.TOOL) || item.components().has(DataComponents.MAX_DAMAGE) || Set.of("compass", "clock", "spyglass", "recovery_compass", "name_tag", "bundle").contains(name)) return "tools";
		if (item.components().has(DataComponents.FOOD) || name.equals("cake")) return "food";
		if (List.of("redstone", "piston", "lever", "button", "pressure_plate", "repeater", "comparator", "observer", "dispenser", "dropper", "hopper", "target", "tripwire", "daylight", "lightning_rod",
				"crafter", "sculk_sensor", "note_block", "copper_bulb").stream().anyMatch(name::contains)) return "redstone";
		if (item instanceof BlockItem b) return full(b.getBlock()) ? "blocks" : "decoration";
		return "decoration";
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
			case "transport" -> item instanceof BoatItem ? 1 : 0;
			default -> 0;
		};
	}

	// ------------------------------------------------------------------ choosing

	/**
	 * @param number   how many items this player already got
	 * @param progress of the round, from 0 to 1 and beyond in the end game
	 * @param dry      items without anything useful in a row
	 */
	ItemStack next(Random random, int number, double progress, int dry) {
		String spread = settings.get("pl_spread");
		if (!spread.equals("same") && !settings.on("pl_same")) return roll(random, spread, progress, dry);
		while (shared.size() <= number) shared.add(roll(random, spread, progress, 0));
		return shared.get(number).copy();
	}

	private ItemStack roll(Random random, String spread, double progress, int dry) {
		if (!toys.isEmpty() && (allowed.isEmpty() || random.nextInt(100) < settings.getInt("pl_custom_rate"))) return toy(random, spread.equals("chaos") ? 1 : progress);
		if (allowed.isEmpty()) return new ItemStack(Items.STONE, 16);
		return switch (spread) {
			case "true" -> stack(allowed.get(random.nextInt(allowed.size())), random, 1);
			case "progressive" -> {
				double want = Math.min(3, progress * 3.2);
				yield stack(weighted(random, e -> Math.max(0.03, 1.3 - Math.abs(e.worth - want))), random, 0.6 + progress);
			}
			case "chaos" -> {
				Entry e = random.nextInt(3) == 0 ? weighted(random, x -> x.worth * x.worth) : allowed.get(random.nextInt(allowed.size()));
				yield stack(e, random, new double[] {0.1, 1, 2.5, 5}[random.nextInt(4)]);
			}
			default -> stack(weighted(random, e -> switch (e.worth) {
				case 0 -> dry >= 2 ? 0 : 0.45;
				case 1 -> 1;
				case 2 -> 0.7 + Math.min(0.4, progress * 0.4) + (dry >= 2 ? 0.8 : 0);
				default -> 0.1 + Math.min(0.25, progress * 0.25);
			}), random, 1);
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
				case "blocks" -> 3.2;
				case "weapons", "projectiles" -> 1.5;
				case "decoration", "transport", "redstone" -> 0.7;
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

	ItemStack toy(Random random, double progress) {
		List<Toy.Tier> open = new ArrayList<>(tiers.keySet());
		if (open.isEmpty()) return roll(random, "balanced", progress, 2);
		Toy.Tier tier = pick(random, open, t -> switch (t) {
			case COMMON -> 1.0;
			case RARE -> 0.6 + progress * 0.4;
			case LEGENDARY -> 0.12 + progress * 0.25;
		});
		List<Toy> list = tiers.get(tier);
		return list.get(random.nextInt(list.size())).stack();
	}

	/** Prize of a task: always one of the better ones. */
	ItemStack prize(Random random) {
		List<Toy> good = toys.stream().filter(t -> t.tier() != Toy.Tier.COMMON).toList();
		if (!good.isEmpty()) return pick(random, good, t -> t.tier() == Toy.Tier.LEGENDARY ? 1.4 : 1.0).stack();
		List<Entry> best = allowed.stream().filter(e -> e.worth >= 2).toList();
		return best.isEmpty() ? roll(random, "balanced", 1, 2) : stack(best.get(random.nextInt(best.size())), random, 1);
	}

	/** What lies in a chest of the map. */
	ItemStack loot(Random random, int tier) {
		if (tier >= 2) return prize(random);
		return stack(weighted(random, e -> e.worth == tier + 1 ? 1 : e.worth == tier ? 0.4 : 0.05), random, 0.7);
	}

	// ------------------------------------------------------------------ amounts and contents

	private ItemStack stack(Entry entry, Random random, double more) {
		RandomSource source = RandomSource.create(random.nextLong());
		ItemStack stack = contents(entry, source);
		if (stack.isEmpty()) return new ItemStack(Items.COBBLESTONE, 16);
		int most = stack.getMaxStackSize();
		if (most == 1) return stack;
		int low = 1, high = 1;
		String name = Identifier.parse(entry.id).getPath();
		switch (entry.kind) {
			case "blocks" -> {
				low = entry.worth > 1 ? 2 : 12;
				high = entry.worth > 1 ? 6 : 40;
			}
			case "food" -> {
				low = 2;
				high = 6;
			}
			case "projectiles" -> {
				boolean many = entry.item instanceof ArrowItem || name.equals("snowball") || name.endsWith("egg");
				low = many ? 6 : 1;
				high = many ? 16 : 4;
			}
			case "redstone", "decoration", "transport" -> {
				low = 1;
				high = 6;
			}
			case "weapons", "potions" -> high = 3;
			case "eggs" -> high = entry.worth > 1 ? 1 : 2;
			default -> {
			}
		}
		if (name.equals("cobweb") || name.equals("scaffolding") || name.equals("ladder")) {
			low = 4;
			high = 12;
		}
		double amount = settings.on("pl_amounts") ? low + random.nextDouble() * (high - low) : (low + high) / 2.0;
		stack.setCount(Math.clamp(Math.round((float) (amount * more)), 1, most));
		return stack;
	}

	private ItemStack contents(Entry entry, RandomSource random) {
		Item item = entry.item;
		if (item == Items.POTION || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION || item == Items.TIPPED_ARROW) {
			List<Holder.Reference<Potion>> brews = BuiltInRegistries.POTION.listElements().filter(p -> !p.value().getEffects().isEmpty()).toList();
			return PotionContents.createItemStack(item, brews.get(random.nextInt(brews.size())));
		}
		ItemStack stack = new ItemStack(item);
		boolean book = item == Items.ENCHANTED_BOOK;
		boolean gear = stack.isEnchantable() && settings.on("plk_enchanted") && random.nextInt(100) < 22;
		if (!book && !gear) return stack;
		var lookup = registries.lookupOrThrow(Registries.ENCHANTMENT);
		Stream<Holder<net.minecraft.world.item.enchantment.Enchantment>> source = lookup.get(EnchantmentTags.IN_ENCHANTING_TABLE).map(net.minecraft.core.HolderSet::stream).orElse(Stream.empty());
		return EnchantmentHelper.enchantItem(random, book ? new ItemStack(Items.BOOK) : stack, 8 + random.nextInt(22), source);
	}
}
