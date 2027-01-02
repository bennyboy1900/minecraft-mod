package dev.lockout.core;

import dev.lockout.core.Spoken.Heard;
import dev.lockout.core.Spoken.Word;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Finds the spells in what a speech recogniser makes of a voice. */
public final class SpokenSpells {
	/** Below this the recogniser is only guessing. */
	private static final float SURE = 0.5F, SURE_IN_SENTENCE = 0.6F;
	/** From so many words on somebody is talking and not casting. */
	private static final int SENTENCE = 4;
	/** The German ears also know many English words, but not the other way round. */
	private static final float HOME = 0.3F, BOTH = 0.4F;
	/** So sure are the ears about ordinary words: if both have heard the same, and if only the free ones have. */
	private static final float CHAT_TWICE = 0.85F, CHAT = 0.95F;
	/** If both ears of a language have heard the same spell and the free ones are this sure, it was no chat. */
	private static final float AGREED = 0.7F;
	private static final int LONGEST = 3;
	/** So many in one breath. */
	public static final int MOST = 3;

	private final Map<String, Map<String, Spell>> names = Map.of("en", new HashMap<>(), "de", new HashMap<>());
	private final Map<String, List<String>> vocabulary = new HashMap<>();

	public SpokenSpells() {
		for (Spell spell : Spell.values()) for (String language : Spoken.LANGUAGES) for (String word : spell.words(language)) {
			if (names.get(language).put(word, spell) != null) throw new IllegalStateException(word + " means two spells");
		}
		for (String language : Spoken.LANGUAGES) vocabulary.put(language, new ArrayList<>(names.get(language).keySet().stream().sorted().toList()));
		// What people usually say, so that not every word has to be a spell.
		try (InputStream in = SpokenSpells.class.getResourceAsStream("/assets/lockout/spoken_blocks.txt")) {
			if (in == null) throw new IOException("spoken_blocks.txt is missing");
			new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().filter(l -> l.startsWith("~")).forEach(line -> {
				String[] words = line.substring(1).strip().split(" ");
				for (int i = 1; i < words.length; i++) if (!vocabulary.get(words[0]).contains(words[i])) vocabulary.get(words[0]).add(words[i]);
			});
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public List<String> vocabulary(String language) {
		return vocabulary.get(language);
	}

	/** All spells in a row of words, the longest names first. */
	List<Spell> find(String language, List<Word> words, float least) {
		List<Spell> found = new ArrayList<>();
		for (int i = 0; i < words.size(); ) {
			int length = Math.min(LONGEST, words.size() - i);
			Spell spell = null;
			for (; length > 0; length--) {
				List<Word> part = words.subList(i, i + length);
				if (part.stream().anyMatch(w -> w.sure() < least)) continue;
				spell = names.get(language).get(part.stream().map(Word::text).collect(Collectors.joining(" ")));
				if (spell != null) break;
			}
			if (spell != null) found.add(spell);
			i += Math.max(1, length);
		}
		return found;
	}

	private static float average(List<Word> words) {
		return (float) words.stream().mapToDouble(Word::sure).average().orElse(0);
	}

	/** What was cast, in the order in which it was said. Nothing if nobody has cast anything. */
	public List<Spell> understand(Map<String, Heard> heard) {
		int words = heard.values().stream().mapToInt(h -> h.free().size()).min().orElse(0);
		List<Spell> found = words >= SENTENCE ? sentence(heard) : call(heard);
		Set<Spell> once = new LinkedHashSet<>(found);
		return once.stream().limit(MOST).toList();
	}

	/** Somebody is talking. Only what the recogniser for the whole language has understood counts. */
	private List<Spell> sentence(Map<String, Heard> heard) {
		String language = heard.keySet().stream().max(Comparator.comparingDouble(l -> average(heard.get(l).free()))).orElseThrow();
		return find(language, heard.get(language).free(), SURE_IN_SENTENCE);
	}

	private static boolean same(Heard h) {
		return h.free().stream().map(Word::text).toList().equals(h.names().stream().map(Word::text).toList());
	}

	/** Whether that was clearly a few ordinary words: the ears for the whole language are sure, and none of it is a spell. */
	private boolean chat(String language, Heard h) {
		List<Word> free = h.free();
		if (free.size() < 2 || !find(language, free, 0).isEmpty()) return false;
		return average(free) >= (same(h) ? CHAT_TWICE : free.size() > 2 ? CHAT : 2);
	}

	private List<Spell> call(Map<String, Heard> heard) {
		boolean agreed = heard.entrySet().stream().anyMatch(e -> find(e.getKey(), e.getValue().names(), SURE).stream().anyMatch(find(e.getKey(), e.getValue().free(), AGREED)::contains));
		for (String language : heard.keySet()) {
			Heard h = heard.get(language);
			if (chat(language, h) && (!agreed || h.free().size() > 2 && same(h))) return List.of();
		}
		List<Spell> best = List.of();
		float most = 0;
		for (String language : heard.keySet()) {
			Heard h = heard.get(language);
			List<Spell> found = find(language, h.names(), SURE), free = find(language, h.free(), 0);
			if (found.isEmpty()) found = find(language, h.free(), 0.8F);
			if (found.isEmpty()) continue;
			float score = average(h.names()) + (language.equals("de") ? HOME : 0) + (found.stream().anyMatch(free::contains) ? BOTH : 0);
			if (score <= most) continue;
			most = score;
			best = found;
		}
		return best;
	}

	// ------------------------------------------------------------------ over the network

	public static String pack(List<Spell> spells) {
		return spells.stream().map(s -> String.valueOf(s.ordinal())).collect(Collectors.joining(" "));
	}

	/** Takes whatever comes. */
	public static List<Spell> unpack(String packed) {
		List<Spell> spells = new ArrayList<>();
		if (!packed.matches("[0-9]{1,3}( [0-9]{1,3}){0," + (MOST - 1) + "}")) return spells;
		for (String index : packed.split(" ")) if (Spell.of(Integer.parseInt(index)) != null) spells.add(Spell.of(Integer.parseInt(index)));
		return spells;
	}
}
