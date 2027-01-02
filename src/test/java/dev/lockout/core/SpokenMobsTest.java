package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpokenMobsTest {
	private static final SpokenMobs MOBS = new SpokenMobs();

	private static List<Spoken.Word> words(String text, float sure) {
		List<Spoken.Word> list = new ArrayList<>();
		float at = 0;
		for (String word : text.split(" ")) if (!word.isEmpty()) list.add(new Spoken.Word(word, sure, at, at += 0.4F));
		return list;
	}

	private static String called(Map<String, Spoken.Heard> heard) {
		return MOBS.understand(heard).stream().map(c -> c.mob() + ":" + c.count()).collect(Collectors.joining(" "));
	}

	/** Both ears hear the same, but the other one does not understand a word. */
	private static String said(String language, String text) {
		Spoken.Heard nothing = new Spoken.Heard(List.of(), List.of(), words("x y", 0.2F)), heard = new Spoken.Heard(words(text, 1), List.of(), words(text, 1));
		return called(Map.of(language, heard, language.equals("de") ? "en" : "de", nothing));
	}

	@Test
	void countsInBothLanguages() {
		assertEquals("sheep:1", said("en", "sheep"));
		assertEquals("sheep:10", said("de", "zehn schafe"));
		assertEquals("chicken:25", said("en", "twenty five chickens"));
		assertEquals("cow:25", said("de", "fünfundzwanzig kühe"));
		assertEquals("cow:25", said("de", "fünf und zwanzig kühe"));
		assertEquals("pig:20", said("de", "zwanzig schweine"));
		assertEquals("wither_skeleton:3", said("en", "three wither skeletons"));
	}

	@Test
	void neverMoreThanAHundred() {
		assertEquals("sheep:100", said("de", "hundert schafe"));
		assertEquals("sheep:100", said("en", "three hundred sheep"));
		assertEquals("sheep:100", said("de", "tausend schafe"));
		assertEquals("zombie:100", said("de", "hunde zombies"));
		assertEquals("wolf:1 zombie:1", said("de", "hunde und zombies"));
		assertEquals("sheep:100", said("de", "neunzig schafe neunzig schafe"));
	}

	@Test
	void sayingItOftenCountsToo() {
		assertEquals("sheep:5", said("en", "sheep sheep sheep sheep sheep"));
		assertEquals("wolf:3 cat:2", said("de", "drei hunde und zwei katzen"));
	}

	@Test
	void talkingIsNotCalling() {
		assertEquals("", said("de", "warte mal ich komme gleich wieder"));
		assertEquals("", said("de", "gib mir bitte das holz"));
		assertEquals("", said("de", "bitte"));
		assertEquals("wither:10", said("de", "zehn wieder"));
		assertEquals("sheep:10", said("de", "ich will jetzt zehn schafe haben"));
	}

	@Test
	void oneEarHelpsTheOther() {
		Spoken.Heard german = new Spoken.Heard(words("zehn halt", 0.7F), List.of(), words("zehn kripo", 0.5F)), english = new Spoken.Heard(words("then creeper", 1), List.of(), words("then creeper", 1));
		assertEquals("creeper:10", called(Map.of("de", german, "en", english)));
	}

	@Test
	void surviveTheNetwork() {
		List<SpokenMobs.Call> calls = List.of(new SpokenMobs.Call("sheep", 100), new SpokenMobs.Call("wither", 3));
		assertEquals(calls, MOBS.unpack(MOBS.pack(calls)));
		for (String wrong : List.of("", "1", "1:", "999:5", "0:0", "1:1 ", "a:b", "-1:5", "1:99999")) assertTrue(MOBS.unpack(wrong).isEmpty(), wrong);
		assertEquals(100, MOBS.unpack("0:999").getFirst().count());
	}

	@Test
	void everyWordStandsOnlyOnce() {
		assertEquals(MOBS.mobs().size(), new HashSet<>(MOBS.mobs()).size());
		assertFalse(MOBS.vocabulary("de").stream().anyMatch(w -> w.isBlank() || w.contains("~") || w.contains("^")));
	}
}
