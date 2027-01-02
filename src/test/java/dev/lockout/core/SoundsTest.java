package dev.lockout.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** A sound that is missing in sounds.json is simply silent, and nobody gets to know. */
class SoundsTest {
	private static final Path ASSETS = Path.of("src/main/resources/assets/lockout");

	private static JsonObject sounds() throws IOException {
		return JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"))).getAsJsonObject();
	}

	@Test
	void everyFileIsUsedAndEveryUsedFileIsThere() throws IOException {
		Set<String> used = new TreeSet<>(), there = new TreeSet<>();
		for (var event : sounds().entrySet()) for (JsonElement sound : event.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
			String name = sound.isJsonObject() ? sound.getAsJsonObject().get("name").getAsString() : sound.getAsString();
			if (name.startsWith("lockout:")) used.add(name.substring(8));
		}
		Path folder = ASSETS.resolve("sounds");
		try (var files = Files.walk(folder)) {
			files.filter(f -> f.toString().endsWith(".ogg")).forEach(f -> there.add(folder.relativize(f).toString().replace('\\', '/').replace(".ogg", "")));
		}
		assertEquals(there, used);
	}

	@Test
	void everySoundOfTheHeroesExists() throws IOException {
		JsonObject sounds = sounds(), cues = JsonParser.parseString(Files.readString(ASSETS.resolve("cues.json"))).getAsJsonObject();
		for (var cue : cues.entrySet()) for (JsonElement layer : cue.getValue().getAsJsonArray()) assertTrue(sounds.has(layer.getAsJsonArray().get(0).getAsString().substring(8)), cue.getKey());
		Pattern call = Pattern.compile("hear(?:Only)?\\(([^;]*?), *[\\d(]"), name = Pattern.compile("\"([a-z_]+)\"");
		Set<String> asked = new TreeSet<>();
		try (var files = Files.list(Path.of("src/main/java/dev/lockout/events"))) {
			for (Path file : files.filter(f -> f.toString().endsWith("Kit.java") || f.endsWith("Heroes.java")).toList()) {
				Matcher m = call.matcher(Files.readString(file));
				while (m.find()) for (Matcher n = name.matcher(m.group(1)); n.find(); ) asked.add(n.group(1));
			}
		}
		assertTrue(asked.size() > 50, "only " + asked);
		for (String one : asked) assertTrue(cues.has("hero." + one), one);
	}

	@Test
	void theGoofyPackHasAllItsSounds() throws IOException {
		JsonObject sounds = sounds();
		String table = Files.readString(Path.of("src/client/java/dev/lockout/client/events/GoofySounds.java")).split("\"\"\"")[1];
		Matcher line = Pattern.compile("(?m)^\\s*(\\w+)\\s+\\S").matcher(table);
		int count = 0;
		for (; line.find(); count++) assertTrue(sounds.has("goofy." + line.group(1)), line.group(1));
		assertTrue(count > 40);
	}
}
