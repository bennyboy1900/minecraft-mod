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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * What people call the creatures, in English and German, and how many of them they want. The words are in spoken_mobs.txt.
 * Both recognisers listen at once, and the best parts of both count: "zehn" is German, "creeper" only the English one knows.
 */
public final class SpokenMobs {
	/** Nobody gets more than this at once. */
	public static final int MOST = 100;
	/** Different creatures in one breath. */
	private static final int KINDS = 6;
	private static final int LONGEST_NAME = 3;
	/** Below this the recogniser is only guessing. */
	private static final float SURE = 0.55F, SURE_COUNTED = 0.4F, SURE_IN_SENTENCE = 0.6F, VERY_SURE = 0.9F;
	/** What the ears that understand less of the rest have to reach. */
	private static final float SURE_ABROAD = 0.7F;
	/** From so many other words on somebody is talking and not calling for creatures. */
	private static final int SENTENCE = 3;
	/** Seconds between a number and what it counts, and how far two words may run into each other. */
	private static final float TOGETHER = 1.2F, OVERLAP = 0.08F;

	/** One kind of creature and how many of it. */
	public record Call(String mob, int count) {
	}

	/**
	 * @param loose  means something else in a normal sentence
	 * @param strict and even when it is said alone
	 */
	private record Name(String mob, boolean loose, boolean strict) {
	}

	/**
	 * A creature, or a number if there is none.
	 *
	 * @param counted there is a number right in front of it
	 */
	private record Item(Name name, int number, int words, boolean counted, float sure, float from, float to) {
		boolean overlaps(Item other) {
			return from < other.to - OVERLAP && to > other.from + OVERLAP;
		}

		float middle() {
			return (from + to) / 2;
		}
	}

	private final List<String> mobs = new ArrayList<>();
	private final Map<String, Map<String, Name>> names = Map.of("en", new HashMap<>(), "de", new HashMap<>());
	private final Map<String, Map<String, Integer>> numbers = Map.of("en", english(), "de", german());
	private final Map<String, List<String>> vocabulary = new HashMap<>();

	public SpokenMobs() {
		lines("spoken_mobs.txt").forEach(line -> {
			if (line.isEmpty() || line.startsWith("#")) return;
			String[] parts = line.split("\\|");
			String mob = parts[0].strip();
			mobs.add(mob);
			for (int i = 0; i < Spoken.LANGUAGES.size(); i++) for (String way : parts[i + 1].split(",")) {
				String word = way.strip();
				boolean strict = word.startsWith("^"), loose = strict || word.startsWith("~");
				names.get(Spoken.LANGUAGES.get(i)).putIfAbsent(loose ? word.substring(1) : word, new Name(mob, loose, strict));
			}
		});
		// What people say besides, so that not everything has to be a creature.
		Map<String, Set<String>> talk = Map.of("en", new TreeSet<>(), "de", new TreeSet<>());
		lines("spoken_blocks.txt").forEach(line -> {
			if (!line.startsWith("~")) return;
			String[] words = line.substring(1).split(" ");
			for (int i = 1; i < words.length; i++) talk.get(words[0]).add(words[i]);
		});
		for (String language : Spoken.LANGUAGES) {
			Set<String> all = talk.get(language);
			all.addAll(names.get(language).keySet());
			all.addAll(numbers.get(language).keySet());
			all.add(and(language));
			vocabulary.put(language, List.copyOf(all));
		}
	}

	private static List<String> lines(String file) {
		try (InputStream in = SpokenMobs.class.getResourceAsStream("/assets/lockout/" + file)) {
			if (in == null) throw new IOException(file + " is missing");
			return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().map(String::strip).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Every creature somebody can ask for. */
	public List<String> mobs() {
		return List.copyOf(mobs);
	}

	/** All words a recogniser has to know. */
	public List<String> vocabulary(String language) {
		return vocabulary.get(language);
	}

	// ------------------------------------------------------------------ numbers

	private static String and(String language) {
		return language.equals("de") ? "und" : "and";
	}

	private static Map<String, Integer> english() {
		Map<String, Integer> map = new HashMap<>();
		String[] small = "a one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
		for (int i = 0; i < small.length; i++) map.put(small[i], Math.max(1, i));
		String[] tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
		for (int i = 0; i < tens.length; i++) map.put(tens[i], (i + 2) * 10);
		map.putAll(Map.of("an", 1, "couple", 2, "few", 3, "many", 20, "dozen", 12, "hundred", 100, "thousand", 1000, "million", 1000));
		return map;
	}

	private static Map<String, Integer> german() {
		Map<String, Integer> map = new HashMap<>();
		String[] small = "ein zwei drei vier fünf sechs sieben acht neun zehn elf zwölf dreizehn vierzehn fünfzehn sechzehn siebzehn achtzehn neunzehn".split(" ");
		for (int i = 0; i < small.length; i++) map.put(small[i], i + 1);
		String[] tens = "zwanzig dreißig vierzig fünfzig sechzig siebzig achtzig neunzig".split(" ");
		for (int i = 0; i < tens.length; i++) {
			map.put(tens[i], (i + 2) * 10);
			for (int k = 1; k < 10; k++) map.put(small[k - 1] + "und" + tens[i], (i + 2) * 10 + k);
		}
		for (String one : "eins eine einen einer".split(" ")) map.put(one, 1);
		map.putAll(Map.of("zwo", 2, "paar", 3, "viele", 20, "dutzend", 12, "hundert", 100, "einhundert", 100, "tausend", 1000, "million", 1000, "millionen", 1000));
		return map;
	}

	/** Adds one more word to a number. @return 0 if the two do not go together */
	private static int join(int before, int next, boolean and) {
		if (next <= 0) return 0;
		// "three hundred", "hundred and five", "twenty five", "fünf und zwanzig"
		if (next >= 100) return before < 100 ? before * next : 0;
		if (before >= 100) return before + next;
		if (before >= 20 && before % 10 == 0 && next < 10 && !and) return before + next;
		return and && before < 10 && next >= 20 && next % 10 == 0 ? before + next : 0;
	}

	// ------------------------------------------------------------------ understanding

	/** All creatures and numbers in a row of words. */
	private List<Item> find(String language, List<Word> words, float least) {
		List<Item> found = new ArrayList<>();
		int counted = -1;
		for (int i = 0; i < words.size(); ) {
			Name name = null;
			int length = Math.min(LONGEST_NAME, words.size() - i);
			for (; length > 0; length--) {
				name = names.get(language).get(words.subList(i, i + length).stream().map(Word::text).collect(Collectors.joining(" ")));
				if (name != null) break;
			}
			int number = 0;
			// "hundert zombies" sounds like "hunde zombies", and nobody calls for two creatures without a pause or an "und".
			if (name != null && words.get(i).text().equals("hunde") && i + 1 < words.size() && words.get(i + 1).from() - words.get(i).to() < 0.25F && !words.get(i + 1).text().equals("hunde") && names.get(language).containsKey(words.get(i + 1).text())) {
				name = null;
				number = 100;
			} else if (name == null) {
				length = 1;
				number = numbers.get(language).getOrDefault(words.get(i).text(), 0);
				while (number > 0 && i + length < words.size()) {
					boolean and = words.get(i + length).text().equals(and(language));
					int at = i + length + (and ? 1 : 0), both = at >= words.size() ? 0 : join(number, numbers.get(language).getOrDefault(words.get(at).text(), -1), and);
					if (both <= 0 || words.get(at).from() - words.get(i + length - 1).to() > 0.6F) break;
					number = both;
					length = at - i + 1;
				}
			}
			List<Word> part = words.subList(i, i + length);
			boolean after = counted == i;
			i += length;
			if (number > 1) counted = i;
			float sure = (float) part.stream().mapToDouble(Word::sure).min().orElse(0);
			if ((name != null || number > 0) && sure >= (after || number > 0 ? Math.min(least, SURE_COUNTED) : least)) found.add(new Item(name, number, length, after, sure, part.getFirst().from(), part.getLast().to()));
		}
		return found;
	}

	private static float average(List<Word> words) {
		return (float) words.stream().mapToDouble(Word::sure).average().orElse(0);
	}

	/** Words that are neither a creature nor a number. */
	private int others(String language, List<Word> words) {
		List<Item> items = find(language, words, 0);
		return (int) words.stream().filter(w -> items.stream().noneMatch(i -> w.from() >= i.from - 0.001F && w.to() <= i.to + 0.001F)).count();
	}

	/** What somebody wants to have, in the order in which they said it. Nothing if it was about something else. */
	public List<Call> understand(Map<String, Heard> heard) {
		if (heard.isEmpty()) return List.of();
		boolean talking = heard.entrySet().stream().allMatch(e -> others(e.getKey(), e.getValue().free()) >= SENTENCE)
				// "schaf schaf schaf schaf" is no sentence, however strange it sounds to somebody who expects one.
				&& heard.entrySet().stream().noneMatch(e -> !e.getValue().names().isEmpty() && others(e.getKey(), e.getValue().names()) == 0 && average(e.getValue().names()) > 0.85F);
		return count(talking ? sentence(heard) : calls(heard), talking);
	}

	/** Short and clear. Of everything both ears have heard the surest counts, and then whatever fits beside it. */
	private List<Item> calls(Map<String, Heard> heard) {
		record Rated(Item item, float score) {
		}
		String home = heard.keySet().stream().max(Comparator.comparingDouble(l -> average(heard.get(l).names()) - 0.25 * others(l, heard.get(l).names()) + (l.equals("de") ? 0.1 : 0))).orElseThrow();
		List<Item> free = new ArrayList<>();
		heard.forEach((language, h) -> free.addAll(find(language, h.free(), 0)));
		List<Item> creatures = new ArrayList<>();
		heard.forEach((language, h) -> find(language, h.names(), SURE).stream().filter(i -> i.name != null).forEach(creatures::add));
		List<Rated> rated = new ArrayList<>();
		heard.forEach((language, h) -> {
			boolean alone = others(language, h.names()) == 0;
			for (Item item : find(language, h.names(), language.equals(home) ? SURE : SURE_ABROAD)) {
				if (item.name == null ? item.number == 1 || !counts(item, creatures) : item.name.loose && !item.counted && (item.name.strict || !alone)) continue;
				float score = item.sure + (language.equals(home) ? 0.15F : 0);
				// A long name says more than one of its words, and a number without a creature is not even here.
				if (item.name == null) score += 0.2F;
				else score += 0.2F + 0.35F * (item.words - 1) - (item.name.loose && !item.counted ? 0.2F : 0);
				// Somebody who knows the whole language has heard the same.
				if (free.stream().anyMatch(f -> f.overlaps(item) && same(f, item))) score += 0.3F;
				rated.add(new Rated(item, score));
			}
		});
		rated.sort(Comparator.comparingDouble(r -> -r.score));
		List<Item> taken = new ArrayList<>();
		for (Rated r : rated) if (taken.stream().noneMatch(t -> t.overlaps(r.item))) taken.add(r.item);
		return taken;
	}

	/** Whether something follows that this number could belong to. */
	private static boolean counts(Item number, List<Item> creatures) {
		return creatures.stream().anyMatch(c -> c.from >= number.to - OVERLAP && c.from - number.to < TOGETHER);
	}

	private static boolean same(Item a, Item b) {
		return a.name == null ? b.name == null && a.number == b.number : b.name != null && a.name.mob.equals(b.name.mob);
	}

	/** Somebody is talking. Only what the recogniser for the whole language has understood too counts, or where it had no idea. */
	private List<Item> sentence(Map<String, Heard> heard) {
		String language = heard.keySet().stream().max(Comparator.comparingDouble(l -> average(heard.get(l).free()))).orElseThrow();
		List<Word> free = heard.get(language).free();
		List<Item> found = new ArrayList<>(find(language, free, SURE_IN_SENTENCE));
		List<Item> names = new ArrayList<>(find(language, heard.get(language).names(), VERY_SURE));
		// Creatures the own language has no word for.
		List<Item> foreign = heard.entrySet().stream().filter(e -> !e.getKey().equals(language)).flatMap(e -> find(e.getKey(), e.getValue().names(), VERY_SURE).stream()).filter(i -> i.name != null && !i.name.loose).toList();
		names.addAll(foreign);
		for (Item item : names) {
			if (found.stream().anyMatch(f -> f.overlaps(item))) continue;
			// "zehn schafe" is clear enough, even if it could have been something sharp.
			if (item.name != null && item.counted && !foreign.contains(item) || item.name == null && item.number > 1 && counts(item, names.stream().filter(Item::counted).toList())) {
				found.add(item);
				continue;
			}
			List<Word> there = free.stream().filter(w -> w.from() < item.to - 0.05F && w.to() > item.from + 0.05F).toList();
			if (!there.isEmpty() && average(there) < SURE_IN_SENTENCE) found.add(item);
		}
		return found;
	}

	/** Every number belongs to the creature right after it. */
	private List<Call> count(List<Item> items, boolean talking) {
		items = items.stream().sorted(Comparator.comparingDouble(Item::middle)).toList();
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (int i = 0; i < items.size(); i++) {
			Item item = items.get(i), before = i == 0 ? null : items.get(i - 1);
			if (item.name == null) continue;
			int number = before != null && before.name == null && item.from - before.to < TOGETHER ? before.number : 0;
			if (talking && item.name.loose && number < 2) continue;
			if (counts.size() < KINDS || counts.containsKey(item.name.mob)) counts.merge(item.name.mob, Math.max(1, number), (a, b) -> Math.min(MOST, a + b));
		}
		return counts.entrySet().stream().map(e -> new Call(e.getKey(), Math.min(MOST, e.getValue()))).toList();
	}

	// ------------------------------------------------------------------ over the network

	/** "12:10 3:1": which creature on the list, and how many. */
	public String pack(List<Call> calls) {
		return calls.stream().map(c -> mobs.indexOf(c.mob) + ":" + c.count).collect(Collectors.joining(" "));
	}

	/** Takes whatever comes. */
	public List<Call> unpack(String packed) {
		List<Call> calls = new ArrayList<>();
		if (!packed.matches("[0-9]{1,3}:[0-9]{1,3}( [0-9]{1,3}:[0-9]{1,3}){0," + (KINDS - 1) + "}")) return calls;
		for (String call : packed.split(" ")) {
			String[] parts = call.split(":");
			int mob = Integer.parseInt(parts[0]), count = Integer.parseInt(parts[1]);
			if (mob < mobs.size() && count > 0) calls.add(new Call(mobs.get(mob), Math.min(MOST, count)));
		}
		return calls;
	}
}
