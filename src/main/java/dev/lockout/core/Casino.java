package dev.lockout.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** The maths behind the four gambling events. Whatever somebody does, the bank keeps a small share on average. */
public final class Casino {
	/** Share of the stake that comes back on average. */
	public static final double UPGRADE = 0.9, PRIZES = 0.92, CRASH = 0.95;
	public static final double BEST_CHANCE = 0.9;
	/** Pieces of the target that somebody can ask for at once. */
	public static final int MOST = 64;
	/** How fast the rocket climbs: doubled after about four and a half seconds. */
	private static final double CLIMB = 0.0075;
	/** The way to the dragon. Events give these half as often as everything else. */
	public static final List<String> SCARCE = List.of("blaze_rod", "blaze_powder", "ender_pearl", "ender_eye");
	/** Things in one contract. */
	public static final int CONTRACT = 5;

	/** @param value of all pieces together */
	public record Prize(String item, int count, double value) {
	}

	/** @param stack how many fit into one slot */
	public record Good(String id, double value, int stack) {
	}

	/** What can come out, dearest first, and how likely each of it is. */
	public record Table(List<Prize> prizes, double[] chances) {
		/** @param roll from 0 to 1 */
		public int pick(double roll) {
			for (int i = 0; i < chances.length; i++) if ((roll -= chances[i]) < 0) return i;
			return chances.length - 1;
		}

		public double average() {
			double sum = 0;
			for (int i = 0; i < chances.length; i++) sum += chances[i] * prizes.get(i).value;
			return sum;
		}
	}

	private Casino() {
	}

	// ------------------------------------------------------------------ upgrade

	public static double chance(double stake, double target) {
		return stake <= 0 || target <= 0 ? 0 : Math.min(BEST_CHANCE, UPGRADE * stake / target);
	}

	// ------------------------------------------------------------------ crates and contracts

	/** Chances that fall with the value, just steep enough to give back the goal on average. */
	public static Table balance(List<Prize> list, double goal) {
		List<Prize> prizes = new ArrayList<>(list);
		prizes.sort(Comparator.comparingDouble(Prize::value).reversed());
		double low = -12, high = 12;
		for (int i = 0; i < 60; i++) {
			double middle = (low + high) / 2;
			if (weigh(prizes, goal, middle).average() > goal) low = middle;
			else high = middle;
		}
		return halve(weigh(prizes, goal, high));
	}

	/** What is scarce comes half as often. Its neighbours share the rest in a way that the average stays the same. */
	private static Table halve(Table table) {
		List<Prize> prizes = table.prizes;
		double[] chances = table.chances;
		for (int i = 0; i < chances.length; i++) {
			if (!SCARCE.contains(prizes.get(i).item)) continue;
			int up = i - 1, down = i + 1;
			while (up >= 0 && SCARCE.contains(prizes.get(up).item)) up--;
			while (down < chances.length && SCARCE.contains(prizes.get(down).item)) down++;
			if (up < 0 || down >= chances.length) continue;
			double high = prizes.get(up).value, low = prizes.get(down).value, free = chances[i] / 2;
			double share = high - low < 1e-9 ? 0.5 : (prizes.get(i).value - low) / (high - low);
			chances[i] -= free;
			chances[up] += free * share;
			chances[down] += free * (1 - share);
		}
		return table;
	}

	private static Table weigh(List<Prize> prizes, double goal, double steep) {
		double[] chances = new double[prizes.size()];
		double sum = 0;
		for (int i = 0; i < chances.length; i++) sum += chances[i] = Math.pow(prizes.get(i).value / goal, -steep);
		for (int i = 0; i < chances.length; i++) chances[i] /= sum;
		return new Table(prizes, chances);
	}

	/** Bands of a contract: how many prizes, from and to which multiple of what was put in. */
	private static final double[][] BANDS = {{4, 0.02, 0.3}, {5, 0.3, 0.9}, {5, 0.9, 1.8}, {4, 1.8, 6}};
	private static final List<String> DULL = List.of("stairs", "slab", "_wall", "fence", "button", "pressure_plate", "sign", "waxed", "carpet", "_dye", "banner", "stained", "terracotta", "concrete", "shelf", "candle",
			"trapdoor", "_door", "_boat", "_raft", "chiseled", "cut_", "_bars", "_chain", "harness", "bundle", "coral", "_wood", "hyphae", "stripped");

	private static final List<String> FAMILIES = List.of("shulker_box", "spawn_egg", "music_disc", "pottery_sherd", "banner_pattern", "smithing_template", "harness", "_wool", "_bed", "_banner", "candle", "_dye", "_carpet",
			"bundle", "concrete", "terracotta", "stained_glass", "_boat", "_raft", "_log", "_planks", "_leaves", "_sapling", "coral", "copper_lantern", "copper_golem_statue");

	public static boolean dull(String id) {
		return DULL.stream().anyMatch(id::contains);
	}

	/**
	 * What five things may turn into. The same things always lead to the same list, so trying other combinations is worth it.
	 *
	 * @param pool cheapest first
	 */
	public static Table contract(List<Good> pool, double total, long seed) {
		Random random = new Random(seed);
		Set<String> taken = new HashSet<>();
		List<Prize> prizes = new ArrayList<>();
		for (double[] band : BANDS) for (int i = 0; i < band[0]; i++) {
			double wanted = total * band[1] * Math.pow(band[2] / band[1], random.nextDouble());
			List<Prize> fitting = new ArrayList<>(), whole = new ArrayList<>();
			for (Good g : pool) {
				if (taken.contains(family(g.id)) || dull(g.id) && Math.floorMod(g.id.hashCode() * 31L + seed, 9) != 0) continue;
				if (g.value >= wanted * 0.75 && g.value <= wanted * 1.3) fitting.add(new Prize(g.id, 1, g.value));
				int count = (int) Math.round(wanted / g.value);
				if (count > 1 && count <= g.stack && g.value >= wanted / 32) whole.add(new Prize(g.id, count, g.value * count));
			}
			// Several of something cheaper, now and then or when nothing else is worth as much.
			List<Prize> from = fitting.isEmpty() || !whole.isEmpty() && random.nextInt(4) == 0 ? whole : fitting;
			Prize prize = from.isEmpty() ? null : from.get(random.nextInt(from.size()));
			if (prize == null) {
				Good end = wanted < pool.getFirst().value ? free(pool, taken) : free(pool.reversed(), taken);
				int count = Math.clamp(Math.round(wanted / end.value), 1, end.stack);
				prize = new Prize(end.id, count, end.value * count);
			}
			taken.add(family(prize.item));
			prizes.add(prize);
		}
		return balance(prizes, total * PRIZES);
	}

	/** Sixteen colours of the same box would make a boring list, so only one of each kind gets in. */
	static String family(String id) {
		for (String kind : FAMILIES) if (id.contains(kind)) return kind;
		return id;
	}

	private static Good free(List<Good> pool, Set<String> taken) {
		for (Good g : pool) if (!taken.contains(family(g.id))) return g;
		return pool.getFirst();
	}

	// ------------------------------------------------------------------ crash

	/** After so many ticks in the air. */
	public static double multiplier(double ticks) {
		return Math.floor(Math.exp(CLIMB * Math.max(0, ticks)) * 100 + 1e-6) / 100;
	}

	/** @param roll from 0 to 1. Half of the rockets make it to about 1.9, one in ten to 9.5. */
	public static double crashAt(double roll) {
		return Math.max(1, Math.floor(CRASH / Math.max(1e-4, roll) * 100) / 100);
	}

	/** Small money for what does not make a whole piece: the dearest that fits first, never more than it is worth. */
	public static List<Prize> change(double worth, List<Good> coins) {
		List<Prize> list = new ArrayList<>();
		double left = worth + 1e-6;
		for (Good coin : coins) {
			if (list.size() >= 3) break;
			int count = Math.min(coin.stack, (int) (left / coin.value));
			if (count <= 0 || list.stream().anyMatch(p -> p.item.equals(coin.id))) continue;
			list.add(new Prize(coin.id, count, count * coin.value));
			left -= count * coin.value;
		}
		return list;
	}

	// ------------------------------------------------------------------ crates

	/** One crate for every ore. The key is a single piece of it. */
	public record Crate(String id, String key, int color, List<String> contents) {
		public Table table(Map<String, Double> values) {
			List<Prize> prizes = new ArrayList<>();
			for (String entry : contents) {
				String[] parts = entry.strip().split(" ");
				Double value = values.get(parts[0]);
				int count = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
				if (value != null) prizes.add(new Prize(parts[0], count, value * count));
			}
			return balance(prizes, values.getOrDefault(key, 1.0) * PRIZES);
		}
	}

	private static Crate crate(String id, String key, int color, String contents) {
		return new Crate(id, key, color, List.of(contents.split(",")));
	}

	public static final List<Crate> CRATES = List.of(
			crate("copper", "copper_ingot", 0xFFE07A4C, "stick 4, cobblestone 8, coal, torch 4, arrow 3, bread, apple, leather, lapis_lazuli 2, iron_ingot, gold_ingot, slime_ball 3, ender_pearl, shield, golden_apple, diamond, netherite_scrap"),
			crate("iron", "iron_ingot", 0xFFE3E7EC, "coal 2, cooked_beef 2, iron_nugget 9, arrow 6, copper_ingot 3, bucket, iron_ingot 2, gold_ingot, gunpowder 4, ender_pearl, iron_pickaxe, crossbow, obsidian 4, golden_apple, diamond, diamond_pickaxe, totem_of_undying, netherite_ingot"),
			crate("gold", "gold_ingot", 0xFFFFCB3A, "coal 4, bread 2, gold_nugget 5, iron_ingot, golden_carrot 2, copper_ingot 8, gold_ingot 2, ender_pearl, blaze_rod, golden_apple, iron_ingot 8, experience_bottle 6, diamond, diamond_sword, saddle, totem_of_undying, enchanted_golden_apple, netherite_ingot"),
			crate("emerald", "emerald", 0xFF3BE07A, "bread 4, iron_ingot, lapis_lazuli 6, emerald, ender_pearl, gold_ingot 2, iron_ingot 5, ender_eye, emerald 3, golden_apple, blaze_rod 3, diamond, bookshelf 6, diamond_pickaxe, totem_of_undying, diamond_chestplate, trident, elytra"),
			crate("diamond", "diamond", 0xFF52E6E0, "iron_ingot 4, gold_ingot 2, golden_apple, ender_pearl 2, emerald 3, blaze_rod 3, obsidian 12, diamond, diamond_axe, golden_apple 3, diamond 3, diamond_leggings, totem_of_undying, netherite_scrap, diamond_chestplate, enchanted_golden_apple, netherite_ingot, elytra, nether_star"),
			crate("netherite", "netherite_ingot", 0xFFB07CFF, "diamond, golden_apple 4, diamond 3, totem_of_undying, netherite_scrap, ender_eye 12, trident, diamond_block, shulker_box, enchanted_golden_apple, netherite_ingot, netherite_pickaxe, netherite_sword, netherite_chestplate, elytra, mace, nether_star, beacon, netherite_ingot 3, dragon_egg, netherite_block"));

	public static Crate crate(String id) {
		return CRATES.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null);
	}
}
