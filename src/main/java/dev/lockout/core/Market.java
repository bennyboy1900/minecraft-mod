package dev.lockout.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Supply and demand. Every commodity has a pressure: selling lowers it, buying raises it, and time brings it back to
 * normal. Everything made from a commodity follows its price, so nobody gets around a glut by crafting.
 */
public final class Market {
	public static final double LOWEST = 0.08;
	public static final double HIGHEST = 4;
	/** What buying costs on top. Keeps trading in circles from paying off. */
	public static final double SURCHARGE = 0.25;
	private static final double LN2 = Math.log(2);

	/** @param root index into the list of commodities */
	public record Good(String id, double base, int root, boolean buy) {
	}

	/** A commodity and what currently moves its price. */
	public static final class Root {
		public final String id;
		public final String category;
		public final double base;
		double pressure = 1;
		double event = 1;
		double mood = 1;

		Root(String id, String category, double base) {
			this.id = id;
			this.category = category;
			this.base = base;
		}
	}

	private final Map<String, Good> goods = new HashMap<>();
	private final List<Root> roots = new ArrayList<>();
	private final Map<String, Integer> index = new HashMap<>();
	/** Above 1 prices react more strongly. */
	private final double swing;

	public Market(double swing) {
		this.swing = swing;
	}

	public int root(String id, String category, double base) {
		return index.computeIfAbsent(id, k -> {
			roots.add(new Root(id, category, base));
			return roots.size() - 1;
		});
	}

	public void add(Good good) {
		goods.putIfAbsent(good.id(), good);
	}

	public Good good(String id) {
		return goods.get(id);
	}

	public Map<String, Good> goods() {
		return goods;
	}

	public List<Root> roots() {
		return roots;
	}

	public int indexOf(String root) {
		return index.getOrDefault(root, -1);
	}

	/** Coins of goods, at base price, that halve the price when they are sold at once. */
	public static double depth(double base, double swing) {
		return (350 + 22 * base) / swing;
	}

	private double depth(int root) {
		return depth(roots.get(root).base, swing);
	}

	public double factor(int root) {
		Root r = roots.get(root);
		return r.pressure * r.event * r.mood;
	}

	/** Price of one piece right now. */
	public double price(Good good) {
		return good.base() * factor(good.root());
	}

	/**
	 * What selling brings. The price already falls while the goods change hands, so one big sale and many small ones
	 * bring the same.
	 *
	 * @param worth  goods at base price
	 * @param factor of the commodity right now
	 */
	public static double revenue(double worth, double factor, double pressure, double depth) {
		if (worth <= 0) return 0;
		double around = factor / pressure;
		double untilFloor = pressure <= LOWEST ? 0 : depth * Math.log(pressure / LOWEST) / LN2;
		double falling = Math.min(worth, untilFloor);
		double coins = around * pressure * depth / LN2 * (1 - Math.pow(2, -falling / depth));
		return coins + (worth - falling) * around * Math.min(pressure, LOWEST);
	}

	/** What buying costs, without the surcharge. */
	public static double cost(double worth, double factor, double pressure, double depth) {
		if (worth <= 0) return 0;
		double around = factor / pressure;
		double untilTop = pressure >= HIGHEST ? 0 : depth * Math.log(HIGHEST / pressure) / LN2;
		double rising = Math.min(worth, untilTop);
		double coins = around * pressure * depth / LN2 * (Math.pow(2, rising / depth) - 1);
		return coins + (worth - rising) * around * Math.max(pressure, HIGHEST);
	}

	public double quoteSale(Good good, double amount) {
		return revenue(good.base() * amount, factor(good.root()), roots.get(good.root()).pressure, depth(good.root()));
	}

	public double quotePurchase(Good good, double amount) {
		return cost(good.base() * amount, factor(good.root()), roots.get(good.root()).pressure, depth(good.root()));
	}

	/** Sells and moves the price. */
	public double sell(Good good, double amount) {
		double coins = quoteSale(good, amount);
		Root r = roots.get(good.root());
		r.pressure = Math.max(Math.min(LOWEST, r.pressure), r.pressure * Math.pow(2, -good.base() * amount / depth(good.root())));
		return coins;
	}

	public double buy(Good good, double amount) {
		double coins = quotePurchase(good, amount);
		Root r = roots.get(good.root());
		r.pressure = Math.min(Math.max(HIGHEST, r.pressure), r.pressure * Math.pow(2, good.base() * amount / depth(good.root())));
		return coins;
	}

	/** A sudden change of supply that heals like any other. */
	public void shock(int root, double factor) {
		Root r = roots.get(root);
		r.pressure = Math.clamp(r.pressure * factor, LOWEST, HIGHEST);
	}

	/** Lets a second pass: supply recovers, events come and go softly, and the mood of the traders changes. */
	public void second(List<MarketDef.Economy> running, Random random) {
		double heal = 1 - Math.pow(0.5, 1 / 200.0);
		for (Root r : roots) {
			r.pressure *= Math.pow(1 / r.pressure, heal);
			double wanted = 1;
			for (MarketDef.Economy e : running) {
				double f = e.factor(r.id, r.category);
				wanted *= f >= 1 ? 1 + (f - 1) * Math.min(1.5, swing) : Math.pow(f, Math.min(1.5, swing));
			}
			r.event *= Math.pow(wanted / r.event, 0.18);
			r.mood = Math.clamp(r.mood + (1 - r.mood) * 0.012 + random.nextGaussian() * 0.012 * swing, 0.75, 1.3);
		}
	}

	/** Pressure and factor of every commodity, in thousandths, for the clients. */
	public int[] snapshot() {
		int[] list = new int[roots.size() * 2];
		for (int i = 0; i < roots.size(); i++) {
			list[i * 2] = (int) Math.round(roots.get(i).pressure * 1000);
			list[i * 2 + 1] = (int) Math.round(factor(i) * 1000);
		}
		return list;
	}

	/** Takes over a snapshot, for the copy a client calculates with. */
	public void mirror(int[] list) {
		for (int i = 0; i < roots.size() && i * 2 + 1 < list.length; i++) {
			Root r = roots.get(i);
			r.pressure = Math.max(1, list[i * 2]) / 1000.0;
			r.event = list[i * 2 + 1] / 1000.0 / r.pressure;
			r.mood = 1;
		}
	}

	public double[] state(int root) {
		Root r = roots.get(root);
		return new double[] {r.pressure, r.event, r.mood};
	}

	public void restore(int root, double pressure, double event, double mood) {
		Root r = roots.get(root);
		r.pressure = Math.clamp(pressure, LOWEST, HIGHEST);
		r.event = event <= 0 ? 1 : event;
		r.mood = mood <= 0 ? 1 : mood;
	}
}
