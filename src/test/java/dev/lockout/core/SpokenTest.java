package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpokenTest {
	private static final Spoken SPOKEN = new Spoken(List.of("dirt", "coarse_dirt", "grass_block", "short_grass", "stone", "stone_stairs", "sandstone", "oak_log", "oak_stairs", "oak_leaves", "red_wool", "white_wool", "red_bed",
			"diamond_ore", "deepslate_diamond_ore", "deepslate", "chest", "water", "lava", "bedrock", "netherrack", "dead_bush", "light_blue_bed", "blue_bed"));

	private static List<Spoken.Word> words(String text, float sure) {
		List<Spoken.Word> list = new ArrayList<>();
		float at = 0;
		for (String word : text.split(" ")) list.add(new Spoken.Word(word, sure, at, at += 0.3F));
		return list;
	}

	private static List<List<String>> found(String language, String text) {
		return SPOKEN.find(language, words(text, 1), 0.5F).stream().map(p -> SPOKEN.blocks(p.entries())).toList();
	}

	@Test
	void germanAndEnglishMeanTheSame() {
		for (String word : List.of("erde", "dreck")) assertEquals(List.of(List.of("dirt", "coarse_dirt", "grass_block")), found("de", word));
		assertEquals(List.of(List.of("dirt", "coarse_dirt", "grass_block")), found("en", "dirt"));
		assertEquals(found("en", "stone"), found("de", "stein"));
		assertFalse(found("de", "stein").getFirst().contains("sandstone"));
		assertEquals(List.of(List.of("diamond_ore", "deepslate_diamond_ore")), found("de", "diamant"));
		assertEquals(List.of(List.of("chest")), found("de", "kiste"));
		assertEquals(List.of(List.of("water")), found("de", "wasser"));
		assertTrue(found("de", "bett").getFirst().contains("red_bed"));
		assertFalse(found("de", "bett").getFirst().contains("bedrock"));
	}

	@Test
	void wordsThatBelongTogetherNarrowItDown() {
		assertEquals(List.of(List.of("red_wool")), found("de", "rote wolle"));
		assertEquals(List.of(List.of("light_blue_bed")), found("en", "light blue bed"));
		assertEquals(2, found("de", "stein erde").size());
		assertEquals(2, found("de", "stein und erde").size());
	}

	@Test
	void aSentenceOnlyCountsWhereItNamesABlock() {
		Spoken.Heard talk = new Spoken.Heard(words("ich gehe mal lava", 0.95F), List.of(), words("ich gehe mal langsam", 0.9F));
		Spoken.Heard other = new Spoken.Heard(List.of(), List.of(), words("is get a mall", 0.4F));
		assertTrue(SPOKEN.understand(Map.of("de", talk, "en", other)).isEmpty());
		Spoken.Heard named = new Spoken.Heard(words("da ist noch stein", 1), List.of(), words("da ist noch stein", 0.9F));
		assertEquals(1, SPOKEN.understand(Map.of("de", named, "en", other)).getFirst().size());
	}

	@Test
	void surviveTheNetwork() {
		List<List<Spoken.Phrase>> options = List.of(SPOKEN.find("de", words("rote wolle und stein", 1), 0), SPOKEN.find("en", words("bed", 1), 0));
		List<List<List<Integer>>> back = SPOKEN.unpack(Spoken.pack(options, 60));
		assertEquals(options.stream().map(o -> o.stream().map(Spoken.Phrase::entries).toList()).toList(), back);
		assertEquals("Netherrack", SPOKEN.shown(SPOKEN.find("en", words("nether rack", 1), 0).getFirst().entries()));
		for (String wrong : List.of("", "9999", "1..2", "a", "|", "12 ", "99999999999")) assertTrue(SPOKEN.unpack(wrong).isEmpty());
	}
}
