package dev.lockout.core;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Picks the next random event so that a run keeps feeling new and active events never fight over the same system. */
public final class EventPicker {
	/**
	 * @param channels systems the event takes over while active, for example gravity, size, camera or terrain
	 * @param mood     good, bad or mixed
	 */
	public record Entry(String id, String category, double weight, Set<String> channels, String mood) {
	}

	private final Random random;
	private final Map<String, Integer> seen = new HashMap<>();
	private final Deque<Entry> recent = new ArrayDeque<>();

	public EventPicker(long seed) {
		this.random = Seeds.random(seed);
	}

	/**
	 * @param eligible     events whose own conditions hold right now
	 * @param busyChannels channels of all events that are still running
	 */
	public Entry pick(Collection<Entry> eligible, Set<String> busyChannels) {
		List<Entry> open = eligible.stream().filter(e -> e.channels().stream().noneMatch(busyChannels::contains)).toList();
		if (open.isEmpty()) return null;
		int least = open.stream().mapToInt(e -> seen.getOrDefault(e.id(), 0)).min().orElse(0);
		Entry pick = AuctionPlanner.weighted(open, e -> weight(e, least), random);
		remember(pick);
		return pick;
	}

	private double weight(Entry entry, int least) {
		// Every repetition beyond the least seen event makes it a hundred times less likely.
		double weight = entry.weight() * Math.pow(0.01, seen.getOrDefault(entry.id(), 0) - least);
		int age = 0;
		for (Entry old : recent) {
			if (old.category().equals(entry.category())) weight *= age < 2 ? 0.15 : 0.6;
			if (age < 2 && old.mood().equals("bad") && entry.mood().equals("bad")) weight *= 0.5;
			age++;
		}
		return weight;
	}

	/** Counts an event as seen, also one that was not picked here. */
	public void remember(Entry entry) {
		seen.merge(entry.id(), 1, Integer::sum);
		recent.addFirst(entry);
		while (recent.size() > 5) recent.removeLast();
	}

	public Map<String, Integer> history() {
		return Map.copyOf(seen);
	}

	public void restore(Map<String, Integer> history) {
		seen.clear();
		seen.putAll(history);
	}
}
