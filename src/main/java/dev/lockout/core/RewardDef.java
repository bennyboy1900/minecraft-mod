package dev.lockout.core;

import com.google.gson.JsonObject;

import java.util.List;

/**
 * Something a team can win in an auction.
 *
 * @param kind     ability, kit, item or strategic
 * @param pool     universal or wild; tags decide whether it also counts as matching the board
 * @param grants   item ids it hands out, used to keep it away from boards it would trivialise
 * @param items    kit contents: id, count and optional enchantments, potion, damage
 * @param cooldown seconds, for active abilities
 * @param uses     0 for unlimited
 */
public record RewardDef(String id, String icon, String kind, String rarity, String pool, String animation, String color,
		double weight, List<String> tags, List<String> conflicts, List<String> grants, List<JsonObject> items,
		boolean active, int cooldown, int uses, JsonObject params) {
	public RewardDef {
		tags = tags == null ? List.of() : List.copyOf(tags);
		conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
		grants = grants == null ? List.of() : List.copyOf(grants);
		items = items == null ? List.of() : List.copyOf(items);
		params = params == null ? new JsonObject() : params;
		pool = pool == null ? "universal" : pool;
		if (weight <= 0) weight = 1;
	}

	public boolean isAbility() {
		return "ability".equals(kind);
	}

	/** Strategic rewards that do not need a field of the board. */
	public boolean direct() {
		return params.has("direct");
	}

	/** Pointless without an opponent. */
	public boolean versus() {
		return params.has("versus");
	}

	public int rarityLevel() {
		return switch (rarity) {
			case "legendary" -> 3;
			case "epic" -> 2;
			case "rare" -> 1;
			default -> 0;
		};
	}

	public double param(String name, double fallback) {
		return params.has(name) ? params.get(name).getAsDouble() : fallback;
	}
}
