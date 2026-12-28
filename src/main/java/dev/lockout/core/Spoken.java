package dev.lockout.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What people call the blocks, in English and German, and how to find that in what a speech recogniser makes of a voice.
 * The words themselves are in spoken_blocks.txt.
 */
public final class Spoken {
	public static final List<String> LANGUAGES = List.of("en", "de");
	/** Below this the recogniser is only guessing. */
	private static final float SURE = 0.5F, SURE_IN_SENTENCE = 0.6F;
	/** From so many words on somebody is talking and not naming a block. */
	private static final int SENTENCE = 3;
	/** The German ears also know the English words, but not the other way round. */
	private static final float HOME = 0.3F, BOTH = 0.3F;
	/** How much worse than the best guess another one may be. */
	private static final float NEAR = 2;
	/** Seconds between two words that belong together, like "red wool". */
	private static final float TOGETHER = 0.15F;
	private static final int LONGEST_NAME = 4, MOST_OPTIONS = 5;

	/** One way to say a meaning. */
	public record Entry(String language, String said, String shown, int meaning) {
	}

	/** @param sure 0 to 1 */
	public record Word(String text, float sure, float from, float to) {
	}

	/** @param entries usually one, more if they only make sense together */
	public record Phrase(List<Integer> entries, float sure, float from, float to) {
	}

	/** Something else the words could have been. @param distance how much less likely than the best guess */
	public record Guess(float distance, List<Word> words) {
	}

	/**
	 * What one recogniser made of a voice.
	 *
	 * @param names   when it only knows the names of blocks and what people usually say
	 * @param guesses the same, everything else it could have been
	 * @param free    when it knows the whole language
	 */
	public record Heard(List<Word> names, List<Guess> guesses, List<Word> free) {
	}

	private final List<Entry> entries = new ArrayList<>();
	private final List<BitSet> meanings = new ArrayList<>();
	private final Map<String, String> groups = new HashMap<>();
	private final Map<String, Map<String, Integer>> names = Map.of("en", new HashMap<>(), "de", new HashMap<>());
	private final Map<String, List<String>> talk = Map.of("en", new ArrayList<>(), "de", new ArrayList<>());
	private final List<String> blocks;

	/** @param blocks the ids of all blocks, without a namespace */
	public Spoken(Collection<String> blocks) {
		this.blocks = List.copyOf(blocks);
		try (InputStream in = Spoken.class.getResourceAsStream("/assets/lockout/spoken_blocks.txt")) {
			if (in == null) throw new IOException("spoken_blocks.txt is missing");
			new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().map(String::strip).forEach(this::read);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void read(String line) {
		if (line.isEmpty() || line.startsWith("#")) return;
		if (line.startsWith("~")) {
			String[] words = line.substring(1).split(" ");
			for (int i = 1; i < words.length; i++) talk.get(words[0]).add(words[i]);
			return;
		}
		if (line.startsWith("@") && line.contains(" = ")) {
			String[] parts = line.split(" = ");
			groups.put(parts[0], parts[1]);
			return;
		}
		String[] parts = line.split("\\|");
		BitSet fits = new BitSet();
		for (int i = 0; i < blocks.size(); i++) if (fits(parts[0].strip(), blocks.get(i))) fits.set(i);
		for (int i = 0; i < LANGUAGES.size(); i++) {
			String language = LANGUAGES.get(i);
			for (String way : parts[i + 1].split(",")) {
				String[] both = way.strip().split(">");
				if (names.get(language).putIfAbsent(both[0], entries.size()) != null) continue;
				entries.add(new Entry(language, both[0], both.length > 1 ? both[1] : capital(both[0]), meanings.size()));
			}
		}
		meanings.add(fits);
	}

	private static String capital(String words) {
		StringBuilder out = new StringBuilder();
		for (String word : words.split(" ")) out.append(out.isEmpty() ? "" : " ").append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
		return out.toString();
	}

	private boolean fits(String rule, String id) {
		List<String> words = List.of(id.split("_"));
		for (String all : rule.split(" ")) {
			boolean not = all.startsWith("!"), any = false;
			for (String one : (not ? all.substring(1) : all).split("/")) {
				any |= one.startsWith("@") ? fits(groups.get(one), id) : one.startsWith("=") ? id.equals(one.substring(1)) : one.contains("_") ? id.equals(one) : words.contains(one);
			}
			if (any == not) return false;
		}
		return true;
	}

	public Entry entry(int index) {
		return index < 0 || index >= entries.size() ? null : entries.get(index);
	}

	/** All words a recogniser for block names has to know. */
	public List<String> vocabulary(String language) {
		List<String> all = new ArrayList<>(names.get(language).keySet());
		all.sort(Comparator.naturalOrder());
		all.addAll(talk.get(language));
		return all;
	}

	/** The blocks that all of these words fit, nothing if there is something wrong with them. */
	public List<String> blocks(List<Integer> phrase) {
		BitSet fits = common(phrase);
		return fits.stream().mapToObj(blocks::get).toList();
	}

	private BitSet common(List<Integer> phrase) {
		BitSet fits = null;
		for (int index : phrase) {
			Entry entry = entry(index);
			if (entry == null) return new BitSet();
			if (fits == null) fits = (BitSet) meanings.get(entry.meaning).clone();
			else fits.and(meanings.get(entry.meaning));
		}
		return fits == null ? new BitSet() : fits;
	}

	/** The way it is written, not the way it was heard. */
	public String shown(List<Integer> phrase) {
		return phrase.stream().map(i -> entry(i).shown).collect(Collectors.joining(" "));
	}

	/** Finds the names of blocks in a row of words. */
	List<Phrase> find(String language, List<Word> words, float least) {
		List<Phrase> found = new ArrayList<>();
		float last = -9;
		for (int i = 0; i < words.size(); ) {
			Integer entry = null;
			int length = Math.min(LONGEST_NAME, words.size() - i);
			for (; length > 0; length--) {
				entry = names.get(language).get(words.subList(i, i + length).stream().map(Word::text).collect(Collectors.joining(" ")));
				if (entry != null) break;
			}
			if (entry == null) {
				last = -9;
				i++;
				continue;
			}
			List<Word> part = words.subList(i, i + length);
			i += length;
			float sure = (float) part.stream().mapToDouble(Word::sure).min().orElse(0), from = part.getFirst().from, to = part.getLast().to;
			if (sure < least) {
				last = -9;
				continue;
			}
			if (!found.isEmpty() && from - last < TOGETHER) {
				Phrase before = found.getLast();
				List<Integer> both = new ArrayList<>(before.entries);
				both.add(entry);
				if (!common(both).isEmpty()) {
					found.set(found.size() - 1, new Phrase(both, Math.min(sure, before.sure), before.from, to));
					last = to;
					continue;
				}
			}
			found.add(new Phrase(List.of(entry), sure, from, to));
			last = to;
		}
		return found;
	}

	private static float average(List<Word> words) {
		return (float) words.stream().mapToDouble(Word::sure).average().orElse(0);
	}

	/** Everything that was said, in the language that fits better. */
	public static String text(Map<String, Heard> heard) {
		return heard.values().stream().map(Heard::free).filter(w -> !w.isEmpty()).max(Comparator.comparingDouble(Spoken::average))
				.map(w -> w.stream().map(Word::text).collect(Collectors.joining(" "))).orElse("");
	}

	/**
	 * What could have been meant, the most likely first. Whoever knows which blocks are around takes the first one that is there.
	 */
	public List<List<Phrase>> understand(Map<String, Heard> heard) {
		int words = heard.values().stream().mapToInt(h -> h.free.size()).min().orElse(0);
		return words >= SENTENCE ? sentence(heard) : name(heard);
	}

	/** Somebody is talking. Only what the recogniser for the whole language has understood too counts, or where it had no idea. */
	private List<List<Phrase>> sentence(Map<String, Heard> heard) {
		String language = LANGUAGES.stream().filter(heard::containsKey).max(Comparator.comparingDouble(l -> average(heard.get(l).free))).orElseThrow();
		Heard best = heard.get(language);
		List<Phrase> found = new ArrayList<>(find(language, best.free, SURE_IN_SENTENCE));
		int certain = found.size();
		for (Phrase phrase : find(language, best.names, 0.9F)) {
			if (found.subList(0, certain).stream().anyMatch(p -> share(p, phrase))) continue;
			List<Word> there = best.free.stream().filter(w -> w.from < phrase.to - 0.05F && w.to > phrase.from + 0.05F).toList();
			if (!there.isEmpty() && average(there) < SURE_IN_SENTENCE) found.add(phrase);
		}
		return found.isEmpty() ? List.of() : List.of(found);
	}

	private boolean share(Phrase a, Phrase b) {
		return common(a.entries).intersects(common(b.entries));
	}

	private record Option(float score, List<Phrase> phrases) {
	}

	private List<List<Phrase>> name(Map<String, Heard> heard) {
		List<Option> sure = new ArrayList<>(), unsure = new ArrayList<>();
		heard.forEach((language, h) -> {
			float home = language.equals("de") ? HOME : 0;
			List<Phrase> found = find(language, h.names, SURE);
			if (!found.isEmpty()) {
				List<Phrase> free = find(language, h.free, 0);
				boolean both = found.stream().anyMatch(p -> free.stream().anyMatch(q -> share(p, q)));
				sure.add(new Option(average(h.names) + home + (both ? BOTH : 0), found));
			}
			for (Guess guess : h.guesses) {
				if (guess.distance > NEAR) continue;
				List<Phrase> other = find(language, guess.words, 0);
				if (!other.isEmpty()) unsure.add(new Option(-guess.distance + (language.equals("de") ? 0.5F : 0), other));
			}
		});
		Comparator<Option> order = Comparator.comparingDouble(o -> -o.score);
		sure.sort(order);
		unsure.sort(order);
		sure.addAll(unsure);
		return sure.stream().map(Option::phrases).limit(MOST_OPTIONS).toList();
	}

	// ------------------------------------------------------------------ over the network

	/** "12.40 33|17": options, phrases and entries. */
	public static String pack(List<List<Phrase>> options, int most) {
		StringBuilder out = new StringBuilder();
		for (List<Phrase> option : options) {
			String next = option.stream().map(p -> p.entries.stream().map(String::valueOf).collect(Collectors.joining("."))).collect(Collectors.joining(" "));
			if (out.length() + next.length() + 1 > most) {
				// Of a long speech at least the beginning.
				if (out.isEmpty()) out.append(next, 0, Math.max(0, next.lastIndexOf(' ', most)));
				break;
			}
			if (!out.isEmpty()) out.append('|');
			out.append(next);
		}
		return out.toString();
	}

	/** Takes whatever comes. */
	public List<List<List<Integer>>> unpack(String packed) {
		List<List<List<Integer>>> options = new ArrayList<>();
		if (!packed.matches("[0-9]{1,4}([.| ][0-9]{1,4})*")) return options;
		for (String option : packed.split("\\|")) {
			List<List<Integer>> phrases = new ArrayList<>();
			for (String phrase : option.split(" ")) {
				List<Integer> list = new ArrayList<>();
				for (String index : phrase.split("\\.")) if (entry(Integer.parseInt(index)) != null) list.add(Integer.parseInt(index));
				if (!common(list).isEmpty()) phrases.add(list);
			}
			if (!phrases.isEmpty()) options.add(phrases);
		}
		return options;
	}
}
