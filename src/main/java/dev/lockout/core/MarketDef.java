package dev.lockout.core;

import java.util.Map;

/** The three kinds of entries in market.json. */
public final class MarketDef {
	private MarketDef() {
	}

	/**
	 * Base price of something that is not crafted.
	 *
	 * @param id   item, * stands for any text
	 * @param root commodity whose supply it shares
	 * @param buy  false for things the market takes but never offers
	 */
	public record Price(String id, double price, String root, String category, boolean buy) {
	}

	/**
	 * Something that happens to the whole economy.
	 *
	 * @param factors commodity, category or * to the factor on its price
	 * @param special tax, discount or free_trade, else null
	 */
	public record Economy(String id, String icon, int seconds, Map<String, Double> factors, double weight, String special) {
		public Economy {
			factors = factors == null ? Map.of() : Map.copyOf(factors);
			special = special == null ? "" : special;
		}

		/** The most exact entry counts: commodity before category before everything. */
		public double factor(String root, String category) {
			if (factors.containsKey(root)) return factors.get(root);
			return factors.getOrDefault(category, factors.getOrDefault("*", 1.0));
		}
	}

	/** @param kind special, service, goods or book */
	public record Offer(String id, String icon, int price, String kind, int count, boolean rivalry, String enchantment, int level) {
		public Offer {
			if (count <= 0) count = 1;
		}
	}
}
