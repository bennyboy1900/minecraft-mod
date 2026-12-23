package dev.lockout.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** All JSON content of the mod. Files in {@code config/lockout/<kind>/} add entries or replace those with the same id. */
public final class GameData {
	private static final Gson GSON = new Gson();
	private static final String ROOT = "/data/lockout/lockout/";

	public final Map<String, ObjectiveDef> objectives = new LinkedHashMap<>();
	/** Quests of the mode Force. Their category is the kind of the quest. */
	public final Map<String, ObjectiveDef> force = new LinkedHashMap<>();
	public final Map<String, RewardDef> rewards = new LinkedHashMap<>();
	public final Map<String, HandicapDef> handicaps = new LinkedHashMap<>();
	public final Map<String, MarketDef.Price> prices = new LinkedHashMap<>();
	public final Map<String, MarketDef.Economy> economy = new LinkedHashMap<>();
	public final Map<String, MarketDef.Offer> shop = new LinkedHashMap<>();
	public final JsonObject balancing;

	private GameData(Path overrides) throws IOException {
		read("objectives", overrides, ObjectiveDef.class).forEach(o -> objectives.put(o.id(), o));
		read("force", overrides, ObjectiveDef.class).forEach(o -> force.put(o.id(), o));
		read("rewards", overrides, RewardDef.class).forEach(r -> rewards.put(r.id(), r));
		read("handicaps", overrides, HandicapDef.class).forEach(h -> handicaps.put(h.id(), h));
		read("market", "goods", overrides, MarketDef.Price.class).forEach(p -> prices.put(p.id(), p));
		read("market", "economy", overrides, MarketDef.Economy.class).forEach(e -> economy.put(e.id(), e));
		read("market", "shop", overrides, MarketDef.Offer.class).forEach(o -> shop.put(o.id(), o));
		balancing = resource("balancing");
	}

	/** @param overrides folder with extra JSON files, may be null or missing */
	public static GameData load(Path overrides) {
		try {
			return new GameData(overrides);
		} catch (IOException e) {
			throw new IllegalStateException("Could not read the LOCKOUT data files", e);
		}
	}

	private static JsonObject resource(String name) throws IOException {
		try (InputStream in = GameData.class.getResourceAsStream(ROOT + name + ".json")) {
			if (in == null) throw new IOException("Missing " + ROOT + name + ".json");
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static <T> List<T> read(String kind, Path overrides, Class<T> type) throws IOException {
		return read(kind, kind, overrides, type);
	}

	/** @param section array inside the file, for files that hold several */
	private static <T> List<T> read(String kind, String section, Path overrides, Class<T> type) throws IOException {
		List<T> list = new ArrayList<>();
		addAll(resource(kind), section, type, list);
		Path folder = overrides == null ? null : overrides.resolve(kind);
		if (folder != null && Files.isDirectory(folder)) {
			try (Stream<Path> files = Files.list(folder)) {
				for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
					try (Reader reader = Files.newBufferedReader(file)) {
						addAll(JsonParser.parseReader(reader).getAsJsonObject(), section, type, list);
					}
				}
			}
		}
		return list;
	}

	private static <T> void addAll(JsonObject json, String kind, Class<T> type, List<T> into) {
		JsonArray array = json.getAsJsonArray(kind);
		// A file of the player may leave out what it does not change.
		if (array == null) return;
		array.forEach(element -> into.add(GSON.fromJson(element, type)));
	}

	public AuctionPlanner.Balance balance() {
		JsonObject pools = balancing.getAsJsonObject("pools");
		Map<String, Double> formats = new HashMap<>();
		balancing.getAsJsonObject("formats").entrySet().forEach(e -> formats.put(e.getKey(), e.getValue().getAsDouble()));
		Map<String, List<Double>> rarity = new HashMap<>();
		balancing.getAsJsonObject("rarity_weights").entrySet().forEach(e -> {
			List<Double> weights = new ArrayList<>();
			e.getValue().getAsJsonArray().forEach(w -> weights.add(w.getAsDouble()));
			rarity.put(e.getKey(), weights);
		});
		return new AuctionPlanner.Balance(pools.get("matching").getAsDouble(), pools.get("universal").getAsDouble(),
				pools.get("wild").getAsDouble(), formats, rarity);
	}

	public double strength(String group, String option) {
		return balancing.getAsJsonObject(group).get(option).getAsDouble();
	}
}
