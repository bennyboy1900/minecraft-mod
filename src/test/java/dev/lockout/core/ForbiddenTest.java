package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForbiddenTest {
	private static List<Spoken.Word> words(String text, float sure) {
		List<Spoken.Word> list = new ArrayList<>();
		float at = 0;
		if (!text.isEmpty()) for (String word : text.split(" ")) list.add(new Spoken.Word(word, sure, at, at += 0.3F));
		return list;
	}

	private static Set<String> found(List<Spoken.Word> names, List<Spoken.Word> free) {
		return Forbidden.find(Map.of("de", new Spoken.Heard(names, List.of(), free))).stream().map(i -> Forbidden.words().get(i).shown()).collect(Collectors.toSet());
	}

	@Test
	void hearsSentencesAndShouts() {
		assertEquals(Set.of("ja", "warte", "gleich", "da"), found(List.of(), words("ja warte ich bin gleich da", 1)));
		assertEquals(Set.of("digga", "was"), found(words("digger was", 0.8F), words("die gar was machst du", 1)));
		assertEquals(Set.of("danke"), found(words("danke", 0.75F), words("tanker", 0.9F)));
		// In a sentence the recogniser that only knows our words hears them everywhere.
		assertEquals(Set.of(), found(words("weg falsch", 1), words("wir bauen eine brücke", 1)));
		assertEquals(Set.of(), found(List.of(), List.of()));
	}

	@Test
	void everybodyGetsAnotherWord() {
		Set<Integer> had = new HashSet<>();
		int other = Forbidden.pick("de", Set.of(), Set.of(), new Random(1));
		for (int i = 0; i < 40; i++) {
			int next = Forbidden.pick("de", Set.of(other), had, new Random(i));
			assertNotEquals(other, next);
			assertEquals("de", Forbidden.words().get(next).language());
			assertTrue(had.add(next));
		}
		for (String language : Spoken.LANGUAGES) assertTrue(Forbidden.vocabulary(language).size() > 40);
	}

	@Test
	void surviveTheNetwork() {
		assertEquals(Set.of(3, 0, 20), Forbidden.unpack(Forbidden.pack(Set.of(3, 0, 20))));
		for (String wrong : List.of("", "999", "1..2", "a", ".", "12 ", "99999999")) assertTrue(Forbidden.unpack(wrong).isEmpty());
	}
}
