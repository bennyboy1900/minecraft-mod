package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpokenSpellsTest {
	private static final SpokenSpells SPELLS = new SpokenSpells();

	private static List<Spoken.Word> words(String text, float sure) {
		List<Spoken.Word> list = new ArrayList<>();
		float at = 0;
		for (String word : text.split(" ")) list.add(new Spoken.Word(word, sure, at, at += 0.3F));
		return list;
	}

	private static Spoken.Heard heard(String names, String free, float sure) {
		return new Spoken.Heard(words(names, sure), List.of(), words(free, sure));
	}

	@Test
	void everySpellHasWordsInBothLanguages() {
		for (Spell spell : Spell.values()) for (String language : Spoken.LANGUAGES) for (String word : spell.words(language)) {
			assertEquals(List.of(spell), SPELLS.find(language, words(word, 1), 0.5F), word);
			assertTrue(SPELLS.vocabulary(language).contains(word));
		}
	}

	@Test
	void findsWhatWasMeant() {
		Spoken.Heard nothing = heard("the", "the", 0.3F);
		assertEquals(List.of(Spell.FIRE), SPELLS.understand(Map.of("de", heard("feuer", "feuer", 1), "en", heard("for", "foyer", 0.5F))));
		assertEquals(List.of(Spell.FIRE, Spell.ICE), SPELLS.understand(Map.of("de", heard("feuer und eis", "feuer und eis", 1), "en", nothing)));
		assertEquals(List.of(Spell.FIRE), SPELLS.understand(Map.of("de", heard("feuer feuer feuer", "feuer feuer feuer", 1), "en", nothing)));
		assertEquals(List.of(Spell.AWAY), SPELLS.understand(Map.of("de", nothing, "en", heard("go away", "go away", 1))));
		assertTrue(SPELLS.understand(Map.of("de", heard("ja warte", "ja warte", 1), "en", nothing)).isEmpty());
	}

	@Test
	void whoeverTalksOnlyCastsWhatWasReallySaid() {
		Spoken.Heard other = heard("is the", "is get a mall now", 0.4F);
		assertTrue(SPELLS.understand(Map.of("de", heard("ich gehe mal eis", "ich gehe mal leise", 0.9F), "en", other)).isEmpty());
		assertEquals(List.of(Spell.LAVA), SPELLS.understand(Map.of("de", heard("da ist ja lava", "da ist ja lava", 0.9F), "en", other)));
	}

	@Test
	void surviveTheNetwork() {
		List<Spell> all = List.of(Spell.FIRE, Spell.BEES, Spell.DOENER);
		assertEquals(all, SpokenSpells.unpack(SpokenSpells.pack(all)));
		for (String wrong : List.of("", "999", "-1", "1  2", "a", "1 2 3 4", "1 ", "9999999999")) assertTrue(SpokenSpells.unpack(wrong).isEmpty(), wrong);
	}
}
