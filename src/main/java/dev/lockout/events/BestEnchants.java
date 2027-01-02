package dev.lockout.events;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the event "Fully Enchanted" can give, and which enchantments are the best on each. All of them come at their highest level. */
final class BestEnchants {
	/** @param extra what the thing needs to be of any use, or empty */
	record Kind(double weight, boolean material, String extra, List<String> enchantments) {
	}

	static final Map<String, Double> MATERIALS = new LinkedHashMap<>();
	static final Map<String, Kind> KINDS = new LinkedHashMap<>();

	static {
		MATERIALS.put("iron", 35.0);
		MATERIALS.put("diamond", 50.0);
		MATERIALS.put("netherite", 15.0);

		// Armour always gets the normal Protection, never the kinds that only help against one thing.
		made("helmet", 1, "protection respiration aqua_affinity thorns unbreaking mending");
		made("chestplate", 1, "protection thorns unbreaking mending");
		made("leggings", 1, "protection swift_sneak thorns unbreaking mending");
		made("boots", 1, "protection feather_falling depth_strider soul_speed thorns unbreaking mending");
		made("sword", 1, "sharpness looting sweeping_edge fire_aspect unbreaking mending");
		made("spear", 0.7, "sharpness looting fire_aspect lunge unbreaking mending");
		made("pickaxe", 1.2, "efficiency fortune unbreaking mending");
		made("axe", 1, "sharpness efficiency fortune unbreaking mending");
		made("shovel", 0.5, "efficiency fortune unbreaking mending");
		made("hoe", 0.3, "efficiency fortune unbreaking mending");
		// With Infinity one arrow is enough.
		KINDS.put("bow", new Kind(1, false, "arrow 1", List.of("power", "infinity", "punch", "flame", "unbreaking")));
		KINDS.put("crossbow", new Kind(0.7, false, "arrow 32", List.of("quick_charge", "multishot", "unbreaking", "mending")));
		KINDS.put("trident", new Kind(0.5, false, "", List.of("loyalty", "impaling", "channeling", "unbreaking", "mending")));
		KINDS.put("mace", new Kind(0.3, false, "", List.of("density", "wind_burst", "fire_aspect", "unbreaking", "mending")));
		KINDS.put("fishing_rod", new Kind(0.3, false, "", List.of("luck_of_the_sea", "lure", "unbreaking", "mending")));
	}

	private BestEnchants() {
	}

	private static void made(String kind, double weight, String enchantments) {
		KINDS.put(kind, new Kind(weight, true, "", List.of(enchantments.split(" "))));
	}

	/** @param roll from 0 to 1 */
	static String kind(double roll) {
		double left = roll * KINDS.values().stream().mapToDouble(Kind::weight).sum();
		for (var e : KINDS.entrySet()) if ((left -= e.getValue().weight) < 0) return e.getKey();
		return "pickaxe";
	}

	/** @param roll from 0 to 1 */
	static String item(String kind, double roll) {
		if (!KINDS.get(kind).material) return kind;
		double left = roll * MATERIALS.values().stream().mapToDouble(d -> d).sum();
		for (var e : MATERIALS.entrySet()) if ((left -= e.getValue()) < 0) return e.getKey() + "_" + kind;
		return "diamond_" + kind;
	}
}
