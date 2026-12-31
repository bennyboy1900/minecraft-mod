package dev.lockout.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything a commander in the mode Warlord can choose from: what coins buy, what bots can do before the fight, and the ready-made plans. */
public final class Wares {
	/** What a ware is bought for: one squad, the whole army, one more fighter, or a place somebody points at. */
	public enum Shelf {
		GEAR, UPGRADE, TROOP, POWER;

		public final String id = name().toLowerCase(java.util.Locale.ROOT);
	}

	/** @param prices one for every level. A ware with one level that is not an upgrade can be bought again and again. */
	public record Ware(String id, Shelf shelf, String icon, List<Integer> prices) {
		public int levels() {
			return prices.size();
		}

		/** Whether it stays, so that there is a next level and at some point a last one. */
		public boolean lasts() {
			return shelf == Shelf.UPGRADE || id.equals("armor") || id.equals("weapon");
		}

		/** Price of the next one, or -1 when there is nothing better any more. */
		public int price(int level) {
			return !lasts() ? prices.getFirst() : level >= prices.size() ? -1 : prices.get(level);
		}
	}

	public static final Map<String, Ware> ALL = new LinkedHashMap<>();
	/** What the levels of armour and weapons are made of. Level 0 is what everybody has. */
	public static final List<String> ARMOR = List.of("none", "chainmail", "iron", "diamond", "netherite"), WEAPON = List.of("stone", "iron", "diamond", "netherite");
	/** What bots can do before the fight, and the workers during it. */
	public static final List<String> JOBS = List.of("wood", "iron", "gems", "loot", "smith", "build", "trap", "self");
	public static final List<String> PLANS = List.of("balanced", "rush", "fort", "rich");
	/** What a squad can be told. */
	public static final List<String> ORDERS = List.of("bed", "flag0", "flag1", "flag2", "defend", "back");
	/** Kinds of fighters, in the order in which an army gets them. */
	public static final List<String> ARMY = List.of("soldier", "mole", "sniper", "bouncer", "trapper", "soldier", "medic", "mole", "ninja", "blaster", "soldier", "bather", "sniper", "bouncer", "mole", "soldier", "ninja", "medic", "trapper", "blaster");
	public static final int MOST = 24;

	private static void ware(String id, Shelf shelf, String icon, Integer... prices) {
		ALL.put(id, new Ware(id, shelf, icon, List.of(prices)));
	}

	static {
		ware("armor", Shelf.GEAR, "iron_chestplate", 50, 110, 230, 380);
		ware("weapon", Shelf.GEAR, "iron_sword", 45, 120, 220);
		ware("bow", Shelf.GEAR, "bow", 50);
		ware("gapple", Shelf.GEAR, "golden_apple", 60);
		ware("pearl", Shelf.GEAR, "ender_pearl", 45);
		ware("mace", Shelf.GEAR, "mace", 130);
		ware("totem", Shelf.GEAR, "totem_of_undying", 160);
		ware("food", Shelf.GEAR, "cooked_beef", 20);

		ware("sharp", Shelf.UPGRADE, "blaze_powder", 70, 130, 220);
		ware("guard", Shelf.UPGRADE, "shield", 70, 130, 220);
		ware("speed", Shelf.UPGRADE, "sugar", 60, 120);
		ware("wage", Shelf.UPGRADE, "gold_ingot", 60, 110, 180);
		ware("back", Shelf.UPGRADE, "recovery_compass", 50, 90);
		ware("bed", Shelf.UPGRADE, "obsidian", 60, 110);

		ware("soldier", Shelf.TROOP, "iron_sword", 50);
		ware("sniper", Shelf.TROOP, "bow", 65);
		ware("bouncer", Shelf.TROOP, "shield", 70);
		ware("medic", Shelf.TROOP, "splash_potion", 75);
		ware("ninja", Shelf.TROOP, "ender_pearl", 80);
		ware("wrecker", Shelf.TROOP, "mace", 130);
		ware("iron_golem", Shelf.TROOP, "iron_block", 150);
		ware("ravager", Shelf.TROOP, "ravager_spawn_egg", 240);

		ware("heal", Shelf.POWER, "ghast_tear", 45);
		ware("rage", Shelf.POWER, "blaze_powder", 60);
		ware("freeze", Shelf.POWER, "powder_snow_bucket", 50);
		ware("bolt", Shelf.POWER, "lightning_rod", 40);
		ware("wall", Shelf.POWER, "bricks", 35);
		ware("crate", Shelf.POWER, "barrel", 55);
		ware("tnt", Shelf.POWER, "tnt", 80);
		ware("meteors", Shelf.POWER, "fire_charge", 120);
	}

	private Wares() {
	}

	public static List<Ware> of(Shelf shelf) {
		return ALL.values().stream().filter(w -> w.shelf == shelf).toList();
	}

	/** Whether somebody of that kind is better at it than the others. */
	public static boolean suits(String role, String job) {
		return switch (job) {
			case "wood" -> role.equals("soldier") || role.equals("medic");
			case "iron" -> role.equals("mole") || role.equals("wrecker");
			case "gems" -> role.equals("mole") || role.equals("blaster");
			case "loot" -> role.equals("ninja") || role.equals("sniper");
			case "smith" -> role.equals("bather") || role.equals("medic");
			case "build" -> role.equals("bouncer") || role.equals("soldier");
			case "trap" -> role.equals("trapper") || role.equals("blaster");
			default -> false;
		};
	}

	/** How many of twelve do what in a plan, in the order of {@link #JOBS}. */
	public static int[] jobs(String plan) {
		return switch (plan) {
			case "rush" -> new int[]{2, 6, 0, 1, 2, 1, 0, 0};
			case "fort" -> new int[]{2, 3, 0, 1, 1, 3, 2, 0};
			case "rich" -> new int[]{1, 3, 4, 2, 1, 1, 0, 0};
			default -> new int[]{2, 4, 2, 1, 1, 1, 1, 0};
		};
	}

	/** How many of twelve go to the workers and to the three squads. */
	public static int[] squads(String plan) {
		return switch (plan) {
			case "rush" -> new int[]{0, 5, 5, 2};
			case "fort" -> new int[]{2, 2, 3, 5};
			case "rich" -> new int[]{4, 3, 3, 2};
			default -> new int[]{2, 4, 3, 3};
		};
	}

	/** What the three squads do first. */
	public static List<String> orders(String plan) {
		return switch (plan) {
			case "rush" -> List.of("bed", "bed", "defend");
			case "fort" -> List.of("flag0", "flag1", "defend");
			case "rich" -> List.of("flag0", "flag2", "defend");
			default -> List.of("bed", "flag1", "defend");
		};
	}

	/** Shares out that many people like twelve would have been, and nobody is left over. */
	public static int[] share(int[] ofTwelve, int people) {
		int sum = 0, given = 0;
		for (int n : ofTwelve) sum += n;
		int[] out = new int[ofTwelve.length];
		double[] rest = new double[ofTwelve.length];
		for (int i = 0; i < out.length; i++) {
			double exact = ofTwelve[i] * people / (double) sum;
			out[i] = (int) exact;
			rest[i] = exact - out[i];
			given += out[i];
		}
		for (; given < people; given++) {
			int most = 0;
			for (int i = 1; i < out.length; i++) if (rest[i] > rest[most] + 1e-9) most = i;
			out[most]++;
			rest[most] = -1;
		}
		return out;
	}
}
