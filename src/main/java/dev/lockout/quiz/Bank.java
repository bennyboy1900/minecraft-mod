package dev.lockout.quiz;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.lockout.Lockout;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Everything the editors have prepared: questions, guesses and the words of the host. Part of it is written down in
 * tools/quiz, the rest is worked out from the data of the running game by {@link Facts}, so it cannot be out of date.
 * The bank remembers across shows what has been used.
 */
public final class Bank {
	public record Line(String text, String voice, int ticks) {
	}

	/**
	 * @param type    choice, true, multi or order
	 * @param answers the right one first; with multi the first {@code right} ones; with order in the right order
	 * @param right   choice: always 1. true: 1 for a true statement, else 0. multi: number of right answers
	 * @param level   1 easy, 2 medium, 3 hard
	 * @param icons   one for the question, or one for each answer
	 * @param show    what appears on the stage with the answer, see {@link Demo}
	 */
	public record Question(String id, String category, int level, String type, String text, List<String> answers, int right, String info, List<String> icons, String show) implements Entry {
	}

	/** @param show see {@link Demo} */
	public record Guess(String id, int level, String text, int value, int decimals, String unit, int min, int max, String info, String icon, String show) implements Entry {
		public String shown(int value) {
			return number(value, decimals) + (unit.isEmpty() ? "" : " " + unit);
		}
	}

	public interface Entry {
		String id();

		int level();
	}

	private static Bank current;
	private static MinecraftServer owner;

	private final Map<String, List<Line>> lines = new HashMap<>();
	public final List<Question> questions = new ArrayList<>();
	public final List<Guess> guesses = new ArrayList<>();
	private final Path file = FabricLoader.getInstance().getConfigDir().resolve(Lockout.MOD_ID).resolve("quiz_history.json");
	/** When something was last used, counted in uses. */
	private final Map<String, Integer> history = new HashMap<>();
	private int clock;

	/** Recipes and registries belong to a server, so the bank does as well. */
	public static Bank of(MinecraftServer server) {
		if (current == null || owner != server) {
			current = new Bank(server);
			owner = server;
		}
		return current;
	}

	private Bank(MinecraftServer server) {
		JsonObject spoken = read("lines").getAsJsonObject();
		for (String category : spoken.keySet()) {
			List<Line> list = new ArrayList<>();
			for (JsonElement e : spoken.getAsJsonArray(category)) {
				JsonObject o = e.getAsJsonObject();
				int ticks = o.has("ticks") ? o.get("ticks").getAsInt() : 0;
				list.add(new Line(o.get("text").getAsString(), ticks > 0 ? category + "_" + list.size() : "", ticks));
			}
			lines.put(category, list);
		}
		for (JsonElement e : read("questions").getAsJsonArray()) questions.add(question(e.getAsJsonObject()));
		for (JsonElement e : read("guesses").getAsJsonArray()) guesses.add(guess(e.getAsJsonObject()));
		new Facts(server).collect(this);
		if (Files.exists(file)) {
			try {
				JsonObject o = new Gson().fromJson(Files.readString(file), JsonObject.class);
				for (String key : o.keySet()) history.put(key, o.get(key).getAsInt());
				clock = history.values().stream().mapToInt(i -> i).max().orElse(0);
			} catch (IOException | RuntimeException broken) {
				Lockout.LOGGER.warn("Could not read {}, starting a new history", file, broken);
				history.clear();
			}
		}
		Lockout.LOGGER.info("Quiz: {} questions, {} guesses, {} lines", questions.size(), guesses.size(), lines.values().stream().mapToInt(List::size).sum());
	}

	private static JsonElement read(String name) {
		try (InputStream in = Bank.class.getResourceAsStream("/data/lockout/quiz/" + name + ".json")) {
			return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonElement.class);
		} catch (IOException | NullPointerException e) {
			throw new IllegalStateException(name + ".json is missing", e);
		}
	}

	private static List<String> texts(JsonObject o, String key) {
		List<String> list = new ArrayList<>();
		JsonArray array = o.getAsJsonArray(key);
		if (array != null) array.forEach(e -> list.add(e.getAsString()));
		return list;
	}

	private static String text(JsonObject o, String key) {
		return o.has(key) ? o.get(key).getAsString() : "";
	}

	private static Question question(JsonObject o) {
		return new Question(text(o, "id"), text(o, "cat"), o.get("level").getAsInt(), text(o, "type"), text(o, "q"), texts(o, "a"), o.has("right") ? o.get("right").getAsInt() : 1,
				text(o, "info"), texts(o, "icons"), text(o, "show"));
	}

	private static Guess guess(JsonObject o) {
		return new Guess(text(o, "id"), o.get("level").getAsInt(), text(o, "q"), o.get("value").getAsInt(), o.has("dec") ? o.get("dec").getAsInt() : 0, text(o, "unit"),
				o.get("min").getAsInt(), o.get("max").getAsInt(), text(o, "info"), text(o, "icon"), text(o, "show"));
	}

	public List<Line> lines(String category) {
		return lines.getOrDefault(category, List.of());
	}

	/**
	 * Something that fits and was not used for the longest time.
	 *
	 * @param level wanted difficulty; neighbours are taken when there is nothing new left
	 */
	public <T extends Entry> T draw(List<T> from, Random random, int level, Predicate<T> fits) {
		List<T> list = new ArrayList<>(from.stream().filter(fits).toList());
		if (list.isEmpty()) return null;
		java.util.Collections.shuffle(list, random);
		T best = list.stream().min(Comparator.comparingInt((T t) -> history.getOrDefault(t.id(), 0) + (t.level() == level ? 0 : 60 * Math.abs(t.level() - level)))).get();
		used(best.id());
		return best;
	}

	/** The option that was used longest ago, for things that are not questions. */
	public String oldest(List<String> ids, Random random) {
		List<String> list = new ArrayList<>(ids);
		java.util.Collections.shuffle(list, random);
		String best = list.stream().min(Comparator.comparingInt(id -> history.getOrDefault(id, 0))).orElseThrow();
		used(best);
		return best;
	}

	public void used(String id) {
		history.put(id, ++clock);
	}

	public void save() {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, new Gson().toJson(history));
		} catch (IOException e) {
			Lockout.LOGGER.warn("Could not write {}", file, e);
		}
	}

	public void forget() {
		history.clear();
		clock = 0;
		save();
	}

	/** 129 with one decimal is "12,9". */
	public static String number(int value, int decimals) {
		if (decimals == 0) return Math.abs(value) >= 10000 ? String.format(java.util.Locale.GERMAN, "%,d", value) : Integer.toString(value);
		return String.format(java.util.Locale.GERMAN, "%." + decimals + "f", value / Math.pow(10, decimals));
	}
}
