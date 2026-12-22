package dev.lockout.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.ToIntFunction;

/** Decides who takes whose place. */
public final class SwapPairs {
	private static final int TRIES = 300;

	private SwapPairs() {
	}

	/**
	 * Nobody keeps their own place. Among the random orders the one with the fewest places of team mates and the fewest
	 * repetitions of the last swap wins.
	 *
	 * @param last who took whose place the last time
	 * @return player to the one whose place they take, empty with fewer than two players
	 */
	public static <T> Map<T, T> pair(List<T> players, ToIntFunction<T> team, Map<T, T> last, Random random) {
		if (players.size() < 2) return Map.of();
		List<T> order = new ArrayList<>(players);
		Map<T, T> best = Map.of();
		int bestCost = Integer.MAX_VALUE;
		for (int i = 0; i < TRIES && bestCost > 0; i++) {
			Collections.shuffle(order, random);
			Map<T, T> pairs = new HashMap<>();
			int cost = 0;
			for (int n = 0; n < order.size(); n++) {
				T player = players.get(n);
				T place = order.get(n);
				if (player.equals(place)) {
					pairs = null;
					break;
				}
				pairs.put(player, place);
				if (team.applyAsInt(player) == team.applyAsInt(place)) cost += 10;
				if (place.equals(last.get(player))) cost++;
			}
			if (pairs == null || cost >= bestCost) continue;
			best = pairs;
			bestCost = cost;
		}
		if (!best.isEmpty()) return best;
		// Only thinkable with absurd luck: everybody moves up by one.
		Map<T, T> round = new HashMap<>();
		for (int n = 0; n < players.size(); n++) round.put(players.get(n), players.get((n + 1) % players.size()));
		return round;
	}
}
