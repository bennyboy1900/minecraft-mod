package dev.lockout.client.market;

import com.google.gson.Gson;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.core.Market;
import dev.lockout.core.MarketDef;
import dev.lockout.market.Goods;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The client's copy of the market: calculates the same quotes as the server and remembers how prices moved. */
public final class MarketClient {
	private static final Gson GSON = new Gson();
	private static final int HISTORY = 120;
	private static final int STEP = 100;
	public static Market market;
	public static List<MarketDef.Offer> shop = List.of();
	public static Map<String, MarketDef.Economy> economy = Map.of();
	private static final List<int[]> PRICES = new ArrayList<>();
	private static int[] seen;
	private static int lastSample;

	private MarketClient() {
	}

	public static void clear() {
		market = null;
		seen = null;
		PRICES.clear();
		lastSample = 0;
	}

	public static void catalog(CompoundTag tag) {
		clear();
		Market built = new Market(tag.getDoubleOr("swing", 1));
		for (String line : strings(tag, "roots")) {
			String[] p = line.split("\\|");
			built.root(p[0], p[1], Double.parseDouble(p[2]));
		}
		for (String line : strings(tag, "goods")) {
			String[] p = line.split("\\|");
			built.add(new Market.Good(p[0], Double.parseDouble(p[1]), Integer.parseInt(p[2]), p[3].equals("1")));
		}
		shop = strings(tag, "shop").stream().map(s -> GSON.fromJson(s, MarketDef.Offer.class)).toList();
		Map<String, MarketDef.Economy> events = new LinkedHashMap<>();
		strings(tag, "economy").stream().map(s -> GSON.fromJson(s, MarketDef.Economy.class)).forEach(e -> events.put(e.id(), e));
		economy = events;
		market = built;
		Lockout.LOGGER.debug("Received a market with {} goods", built.goods().size());
	}

	private static List<String> strings(CompoundTag tag, String key) {
		return tag.getListOrEmpty(key).stream().map(t -> t.asString().orElse("")).filter(s -> !s.isEmpty()).toList();
	}

	public static CompoundTag data() {
		return ClientMatch.raw.getCompoundOrEmpty("market");
	}

	public static List<CompoundTag> list(String key) {
		return data().getListOrEmpty(key).stream().map(t -> (CompoundTag) t).toList();
	}

	public static void tick() {
		if (market == null || !ClientMatch.is("market")) return;
		int[] now = data().getIntArray("prices").orElse(null);
		if (now == null) return;
		if (now != seen) {
			seen = now;
			market.mirror(now);
		}
		if (PRICES.isEmpty() || ClientMatch.running - lastSample >= STEP) {
			lastSample = ClientMatch.running;
			PRICES.add(now);
			if (PRICES.size() > HISTORY) PRICES.removeFirst();
		}
	}

	/** Price factors of a commodity over the last ten minutes, oldest first. */
	public static float[] history(int root) {
		float[] list = new float[PRICES.size() + 1];
		for (int i = 0; i < PRICES.size(); i++) list[i] = PRICES.get(i)[root * 2 + 1] / 1000F;
		list[PRICES.size()] = (float) market.factor(root);
		return list;
	}

	public static int coins() {
		return list("players").stream().filter(p -> p.getBooleanOr("me", false)).findFirst().map(p -> p.getIntOr("coins", 0)).orElse(0);
	}

	/** What selling this stack brings right now, or -1 when nobody buys it. */
	public static double quote(ItemStack stack) {
		if (market == null) return -1;
		Goods.Worth worth = Goods.of(market, stack);
		return worth == null ? -1 : market.quoteSale(worth.good(), worth.units()) * data().getDoubleOr("sale", 1);
	}

	public static double quote(String id, double units) {
		Market.Good good = market == null ? null : market.good(id);
		return good == null ? -1 : market.quoteSale(good, units) * data().getDoubleOr("sale", 1);
	}

	public static int cost(Market.Good good, int count) {
		return (int) Math.ceil(market.quotePurchase(good, count) * (data().getBooleanOr("free", false) ? 1 : 1 + Market.SURCHARGE));
	}

	public static int shopPrice(int index) {
		int[] prices = data().getIntArray("shop").orElse(new int[0]);
		return index < prices.length ? prices[index] : -1;
	}

	/** Slots that take part in trading, like on the server. */
	public static int[] pockets() {
		int[] slots = new int[37];
		Arrays.setAll(slots, i -> i == 36 ? 40 : i);
		return slots;
	}

	public static int owned(String id) {
		var player = Minecraft.getInstance().player;
		int sum = 0;
		if (player != null) for (int slot : pockets()) if (Goods.id(player.getInventory().getItem(slot)).equals(id)) sum += player.getInventory().getItem(slot).getCount();
		return sum;
	}
}
