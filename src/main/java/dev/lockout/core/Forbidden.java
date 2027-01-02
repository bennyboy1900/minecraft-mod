package dev.lockout.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The words of the event in which nobody may say a certain one, and how to hear them. They are in forbidden_words.txt. */
public final class Forbidden {
	/** What the recogniser for the whole language has to be sure of, and the one that only knows our words. */
	private static final float SURE = 0.5F, CERTAIN = 0.9F, FAIRLY = 0.7F;
	/** Up to so many words it is a shout and not a sentence. The recogniser for the whole language is bad at those. */
	private static final int SHOUT = 2;
	/** More than anybody can say at once. */
	private static final int MOST = 24;

	/** @param loose the recogniser for the whole language does not know it */
	public record Word(String language, String shown, List<String> heard, boolean loose) {
	}

	private static final List<Word> WORDS = read();

	private Forbidden() {
	}

	private static List<Word> read() {
		try (InputStream in = Forbidden.class.getResourceAsStream("/assets/lockout/forbidden_words.txt")) {
			if (in == null) throw new IOException("forbidden_words.txt is missing");
			return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().filter(l -> !l.isBlank() && !l.startsWith("#")).map(line -> {
				String[] parts = line.split("\\|");
				String shown = parts[1].strip();
				boolean loose = shown.endsWith("*");
				return new Word(parts[0].strip(), loose ? shown.substring(0, shown.length() - 1) : shown, Arrays.stream(parts[2].split(",")).map(String::strip).toList(), loose);
			}).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static List<Word> words() {
		return WORDS;
	}

	/** All words a recogniser has to know. */
	public static List<String> vocabulary(String language) {
		return WORDS.stream().filter(w -> w.language.equals(language)).flatMap(w -> w.heard.stream()).distinct().toList();
	}

	/** A word nobody has right now and this player has not had yet. */
	public static int pick(String language, Collection<Integer> taken, Collection<Integer> had, RandomGenerator random) {
		List<Integer> all = IntStream.range(0, WORDS.size()).filter(i -> WORDS.get(i).language.equals(language) && !taken.contains(i)).boxed().toList();
		List<Integer> fresh = all.stream().filter(i -> !had.contains(i)).toList();
		List<Integer> from = fresh.isEmpty() ? all : fresh;
		return from.get(random.nextInt(from.size()));
	}

	/** Every word of ours that was said, in all languages. */
	public static Set<Integer> find(Map<String, Spoken.Heard> heard) {
		Set<Integer> found = new LinkedHashSet<>();
		heard.forEach((language, h) -> {
			boolean shout = h.free().size() <= SHOUT;
			for (int i = 0; i < WORDS.size(); i++) {
				Word word = WORDS.get(i);
				if (!word.language.equals(language)) continue;
				if (h.free().stream().anyMatch(w -> w.sure() >= SURE && word.heard.contains(w.text()))
						|| h.names().stream().anyMatch(w -> word.heard.contains(w.text()) && (w.sure() >= (word.loose || shout ? FAIRLY : CERTAIN) && (word.loose || shout || unsure(h, w))))) found.add(i);
			}
		});
		return found;
	}

	/** The recogniser for the whole language had no good idea what was said there. */
	private static boolean unsure(Spoken.Heard heard, Spoken.Word word) {
		return heard.free().stream().filter(w -> w.from() < word.to() - 0.05F && w.to() > word.from() + 0.05F).mapToDouble(Spoken.Word::sure).average().orElse(0) < FAIRLY;
	}

	// ------------------------------------------------------------------ over the network

	public static String pack(Set<Integer> words) {
		return words.stream().limit(14).map(String::valueOf).collect(Collectors.joining("."));
	}

	/** Takes whatever comes. */
	public static Set<Integer> unpack(String packed) {
		Set<Integer> words = new LinkedHashSet<>();
		if (!packed.matches("[0-9]{1,3}(\\.[0-9]{1,3}){0," + MOST + "}")) return words;
		for (String index : packed.split("\\.")) if (Integer.parseInt(index) < WORDS.size()) words.add(Integer.parseInt(index));
		return words;
	}
}
