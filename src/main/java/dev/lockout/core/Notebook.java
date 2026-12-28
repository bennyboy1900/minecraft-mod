package dev.lockout.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/**
 * What players think of the random events: one note per event and player, and which events have been looked at. Lies as
 * notizen.json next to the worlds, so it belongs to no world, and as notizen.md for whoever wants to read it.
 */
public final class Notebook {
	/** Longest note, in characters. */
	public static final int LONGEST = 2000;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** @param when milliseconds since 1970, the newer one wins when two books come together */
	public record Note(String player, String text, long when) {
	}

	private final Path json, readable;
	/** Event, then the id of the player. An empty text stays in the book, or an older copy would bring a deleted note back. */
	private final Map<String, Map<String, Note>> notes = new LinkedHashMap<>();
	private final Set<String> seen = new TreeSet<>();
	private boolean changed;

	/** @param folder null for a book that is only kept in mind */
	public Notebook(Path folder) {
		json = folder == null ? null : folder.resolve("notizen.json");
		readable = folder == null ? null : folder.resolve("notizen.md");
	}

	/** Reads what is there. A broken file is put aside and never overwritten. */
	public void load() throws IOException {
		if (json == null || !Files.exists(json)) return;
		try {
			JsonObject root = JsonParser.parseString(Files.readString(json)).getAsJsonObject();
			Map<String, Map<String, Note>> read = new LinkedHashMap<>();
			for (var event : root.getAsJsonObject("notes").entrySet()) {
				for (var entry : event.getValue().getAsJsonObject().entrySet()) {
					JsonObject n = entry.getValue().getAsJsonObject();
					read.computeIfAbsent(event.getKey(), k -> new LinkedHashMap<>()).put(entry.getKey(), new Note(n.get("player").getAsString(), n.get("text").getAsString(), n.get("when").getAsLong()));
				}
			}
			Set<String> looked = new TreeSet<>();
			for (JsonElement id : root.getAsJsonArray("seen")) looked.add(id.getAsString());
			notes.putAll(read);
			seen.addAll(looked);
		} catch (JsonParseException | IllegalStateException | NullPointerException | UnsupportedOperationException broken) {
			Files.move(json, json.resolveSibling("notizen-kaputt-" + System.currentTimeMillis() + ".json"));
			throw new IOException("The notes were damaged and have been put aside", broken);
		}
	}

	/** Tidies up a text the way it is kept. */
	public static String tidy(String text) {
		String clean = text.replace("\r", "").replaceAll("[\\p{Cntrl}&&[^\n]]", "").strip();
		return clean.length() > LONGEST ? clean.substring(0, LONGEST) : clean;
	}

	/** @return whether that was anything new */
	public boolean write(String event, String id, Note note) {
		Note before = notes.getOrDefault(event, Map.of()).get(id);
		String text = tidy(note.text);
		if (before == null ? text.isEmpty() : before.text.equals(text) || before.when > note.when) return false;
		notes.computeIfAbsent(event, k -> new LinkedHashMap<>()).put(id, new Note(note.player, text, note.when));
		return changed = true;
	}

	/** Notes on one event that say something, by player id. */
	public Map<String, Note> of(String event) {
		Map<String, Note> list = new LinkedHashMap<>();
		notes.getOrDefault(event, Map.of()).forEach((id, n) -> {
			if (!n.text.isEmpty()) list.put(id, n);
		});
		return list;
	}

	/** Everything, deleted notes included. */
	public Map<String, Map<String, Note>> all() {
		return notes;
	}

	/** How many events somebody has written about. */
	public int written() {
		return (int) notes.keySet().stream().filter(e -> !of(e).isEmpty()).count();
	}

	public boolean seen(String event) {
		return seen.contains(event);
	}

	public Set<String> seen() {
		return seen;
	}

	public void see(String event) {
		changed |= seen.add(event);
	}

	/** Starts over with looking. The notes stay. */
	public void forget() {
		changed |= !seen.isEmpty();
		seen.clear();
	}

	/** Writes both files if there is anything new. */
	public void save(UnaryOperator<String> names, int events) throws IOException {
		if (!changed || json == null) return;
		Files.createDirectories(json.getParent());
		JsonObject root = new JsonObject(), all = new JsonObject();
		notes.forEach((event, list) -> {
			JsonObject of = new JsonObject();
			list.forEach((id, n) -> of.add(id, GSON.toJsonTree(n)));
			all.add(event, of);
		});
		root.add("notes", all);
		root.add("seen", GSON.toJsonTree(seen));
		replace(json, GSON.toJson(root));
		replace(readable, text(names, events));
		changed = false;
	}

	/** A game that crashes in the middle leaves the old file behind and not half of the new one. */
	private static void replace(Path file, String text) throws IOException {
		Path next = file.resolveSibling(file.getFileName() + ".neu");
		Files.write(next, text.getBytes(StandardCharsets.UTF_8));
		Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
	}

	String text(UnaryOperator<String> names, int events) {
		StringBuilder out = new StringBuilder("# Event-Review\n\n" + seen.size() + " von " + events + " Events angeschaut, " + written() + " mit Notizen.\n");
		for (String event : notes.keySet()) {
			Map<String, Note> list = of(event);
			if (list.isEmpty()) continue;
			out.append("\n## ").append(names.apply(event)).append(" (`").append(event).append("`)\n");
			list.values().forEach(n -> {
				out.append("\n**").append(n.player).append(":**\n");
				points(n.text).forEach(p -> out.append("- ").append(p).append('\n'));
			});
		}
		return out.toString();
	}

	/** Every line is a point of its own, whether somebody has put a dash in front of it or not. */
	public static java.util.List<String> points(String text) {
		return text.lines().map(l -> l.strip().replaceFirst("^[-*•]\\s*", "")).filter(l -> !l.isEmpty()).toList();
	}
}
