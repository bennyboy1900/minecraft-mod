package dev.lockout.quiz;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Decides which format comes next. A show starts small, gets louder in waves and never does the same thing twice in a
 * row. Free of Minecraft, so that a test can plan a thousand evenings.
 */
public final class Planner {
	/** What a format asks for. */
	public enum Kind {
		KNOWLEDGE, SENSES, SKILL, LUCK
	}

	/**
	 * @param family  group with one setting for how often it comes
	 * @param energy  1 calm to 5 loud
	 * @param seconds usual length
	 * @param people  least number of candidates
	 * @param hall    needs a set behind the gates
	 */
	public record Format(String id, String family, Kind kind, int energy, int seconds, int people, double weight, boolean hall) {
	}

	public static final List<String> FAMILIES = List.of("knowledge", "stage", "bids", "lab", "arena", "screen", "special");

	public static final List<Format> FORMATS = List.of(
			new Format("wissen", "knowledge", Kind.KNOWLEDGE, 1, 45, 1, 1.5, false),
			new Format("quatsch", "knowledge", Kind.KNOWLEDGE, 1, 40, 1, 0.8, false),
			new Format("sortier", "knowledge", Kind.KNOWLEDGE, 2, 60, 1, 0.8, false),
			new Format("ausreisser", "knowledge", Kind.KNOWLEDGE, 1, 45, 1, 0.8, false),
			new Format("craft", "knowledge", Kind.KNOWLEDGE, 2, 60, 1, 0.9, false),
			new Format("schaetz", "stage", Kind.KNOWLEDGE, 2, 60, 1, 1.4, false),
			new Format("hoeher", "stage", Kind.KNOWLEDGE, 2, 60, 1, 0.8, false),
			new Format("werbinich", "stage", Kind.KNOWLEDGE, 3, 60, 1, 1, false),
			new Format("wasfehlt", "stage", Kind.SENSES, 2, 60, 1, 0.9, false),
			new Format("detektiv", "stage", Kind.SENSES, 2, 60, 1, 0.8, false),
			new Format("sound", "screen", Kind.SENSES, 2, 40, 1, 0.8, false),
			new Format("zoom", "screen", Kind.SENSES, 2, 40, 1, 0.9, false),
			new Format("schirm", "screen", Kind.SKILL, 3, 60, 1, 1.6, false),
			new Format("klappe", "bids", Kind.SKILL, 4, 150, 1, 1.5, true),
			new Format("experiment", "lab", Kind.LUCK, 4, 90, 1, 1.4, true),
			new Format("weiter", "lab", Kind.KNOWLEDGE, 3, 80, 1, 0.8, true),
			new Format("arena", "arena", Kind.SKILL, 5, 110, 1, 2, true),
			new Format("risiko", "special", Kind.LUCK, 3, 60, 1, 0.8, false),
			new Format("kiste", "special", Kind.LUCK, 3, 60, 1, 0.8, false),
			new Format("aussenseiter", "special", Kind.KNOWLEDGE, 2, 50, 3, 0.8, false),
			new Format("duell", "special", Kind.KNOWLEDGE, 4, 90, 3, 0.8, false),
			new Format("blitz", "special", Kind.KNOWLEDGE, 4, 80, 1, 0.8, false));

	private final Random random;
	private final int rounds, people;
	private final Map<String, Double> frequency;
	private final List<Format> allowed;
	private final List<Format> plan = new ArrayList<>();

	/**
	 * @param frequency factor for every family, 0 switches it off
	 * @param off       formats nobody wants
	 */
	public Planner(Random random, int rounds, int people, Map<String, Double> frequency, java.util.Collection<String> off) {
		this.random = random;
		this.rounds = rounds;
		this.people = people;
		this.frequency = frequency;
		List<Format> list = FORMATS.stream().filter(f -> f.people <= people && !off.contains(f.id) && frequency.getOrDefault(f.family, 1.0) > 0).toList();
		// With everything switched off there would be no show at all.
		allowed = list.isEmpty() ? FORMATS.stream().filter(f -> f.id.equals("wissen")).toList() : list;
	}

	public static Format format(String id) {
		return FORMATS.stream().filter(f -> f.id.equals(id)).findFirst().orElseThrow();
	}

	public List<Format> played() {
		return plan;
	}

	/** Loudness that suits this moment: waves that get higher towards the end. */
	static double curve(int index, int rounds) {
		double t = rounds <= 1 ? 1 : index / (double) (rounds - 1);
		return 1.4 + 2.2 * t + 1.1 * Math.sin(index * Math.PI * 2 / 3.4 - 1.2) * Math.min(1, index / 2.0);
	}

	/** @param gap how far the first is ahead of the last, as a share of the leader's points */
	public Format next(double gap) {
		int index = plan.size();
		Format chosen = null;
		double sum = 0;
		Map<String, Double> weights = new TreeMap<>();
		for (Format f : allowed) {
			double w = weight(f, index, gap);
			weights.put(f.id, w);
			sum += w;
		}
		double at = random.nextDouble() * sum;
		for (Format f : allowed) {
			at -= weights.get(f.id);
			if (chosen == null || at + weights.get(f.id) > 0 && at <= 0) chosen = f;
			if (at <= 0) break;
		}
		plan.add(chosen);
		return chosen;
	}

	private double weight(Format f, int index, double gap) {
		double w = f.weight * frequency.getOrDefault(f.family, 1.0);
		if (index == 0) w *= f.kind == Kind.KNOWLEDGE && f.energy == 1 ? 40 : 0.01;
		w *= Math.exp(-Math.pow(f.energy - curve(index, rounds), 2) / 2.2);
		for (int i = 1; i <= Math.min(6, index); i++) {
			Format before = plan.get(index - i);
			if (i == 1 && before.id.equals(f.id) && allowed.size() > 1) return 0;
			if (before.id.equals(f.id)) w *= i <= 2 ? 0.004 : f.weight > 1.3 ? 0.35 : 0.08;
			else if (i == 1 && before.family.equals(f.family)) w *= 0.25;
			if (i == 1 && before.kind == f.kind) w *= 0.45;
			// Two long walks to the arena in a row tire everybody.
			if (i == 1 && before.hall && f.hall) w *= 0.12;
		}
		long times = plan.stream().filter(p -> p.id.equals(f.id)).count();
		w /= 1 + times * (f.weight > 1.3 ? 0.8 : 2.2);
		// What the show is famous for must not be missing.
		if (List.of("klappe", "arena", "experiment").contains(f.id) && rounds >= 5) {
			int wanted = f.id.equals("experiment") ? Math.max(1, rounds / 9) : Math.max(1, rounds / 6);
			int left = rounds - index;
			if (times < wanted && left <= (wanted - times) * 3) w *= 14;
			if (times == 0 && left <= 3) w *= 10_000;
		}
		// Whoever is far behind needs a chance.
		if (gap > 0.5 && index > rounds / 2 && f.family.equals("special")) w *= 1.8;
		return w;
	}
}
