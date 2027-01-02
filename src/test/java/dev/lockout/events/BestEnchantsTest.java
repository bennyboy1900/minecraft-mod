package dev.lockout.events;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Compares the list with the rules Minecraft itself brings along. */
class BestEnchantsTest {
	private static JsonObject read(String path) throws Exception {
		try (var in = BestEnchantsTest.class.getResourceAsStream("/data/minecraft/" + path + ".json")) {
			assertNotNull(in, path);
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	/** A tag is the sum of what Minecraft and every mod put into it. */
	private static JsonArray tag(String path) throws Exception {
		JsonArray all = new JsonArray();
		for (var url : Collections.list(BestEnchantsTest.class.getClassLoader().getResources("data/minecraft/tags/" + path + ".json"))) {
			try (var in = url.openStream()) {
				all.addAll(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("values"));
			}
		}
		assertFalse(all.isEmpty(), path);
		return all;
	}

	/** Names behind an entry, a list or a tag. */
	private static Set<String> names(JsonElement of, String registry) throws Exception {
		Set<String> all = new HashSet<>();
		if (of == null) return all;
		if (of instanceof JsonArray list) for (JsonElement e : list) all.addAll(names(e, registry));
		else {
			String name = of.isJsonObject() ? of.getAsJsonObject().get("id").getAsString() : of.getAsString();
			if (name.startsWith("#minecraft:")) all.addAll(names(tag(registry + "/" + name.substring(11)), registry));
			else if (!name.startsWith("#")) all.add(name.replace("minecraft:", ""));
		}
		return all;
	}

	@Test
	void everythingFits() throws Exception {
		for (var kind : BestEnchants.KINDS.entrySet()) {
			List<String> on = kind.getValue().enchantments();
			assertEquals(on.size(), new HashSet<>(on).size(), kind.getKey());
			for (String name : on) {
				JsonObject rules = read("enchantment/" + name);
				Set<String> items = names(rules.get("supported_items"), "item"), against = names(rules.get("exclusive_set"), "enchantment");
				for (double roll : new double[]{0, 0.5, 0.99}) assertTrue(items.contains(BestEnchants.item(kind.getKey(), roll)), name + " on " + kind.getKey());
				for (String other : on) assertTrue(other.equals(name) || !against.contains(other), name + " and " + other + " on " + kind.getKey());
			}
		}
	}

	@Test
	void armourHasProtection() {
		for (String kind : List.of("helmet", "chestplate", "leggings", "boots")) {
			List<String> on = BestEnchants.KINDS.get(kind).enchantments();
			assertTrue(on.contains("protection"), kind);
			assertTrue(on.stream().noneMatch(e -> e.endsWith("_protection")), kind);
		}
	}

	@Test
	void everyKindComes() {
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 1000; i++) seen.add(BestEnchants.kind(i / 1000.0));
		assertEquals(BestEnchants.KINDS.keySet(), seen);
	}
}
