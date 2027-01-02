package dev.lockout.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** The maths behind betting and voting. */
public final class Wager {
	private Wager() {
	}

	/** Everybody who is as close to the result as nobody else. */
	public static boolean[] closest(double[] tips, double result) {
		double best = Double.MAX_VALUE;
		for (double tip : tips) best = Math.min(best, Math.abs(tip - result));
		boolean[] right = new boolean[tips.length];
		for (int i = 0; i < tips.length; i++) right[i] = Math.abs(tips[i] - result) <= best + 1e-9;
		return right;
	}

	/** @param count pieces that are all worth the same */
	public record Piece(double value, int count) {
	}

	/**
	 * Hands out what the losers have put in. Whoever risked more gets more, as exactly as whole pieces allow.
	 *
	 * @param stakes what each winner has put in
	 * @return for every piece how many of it each winner gets
	 */
	public static int[][] share(List<Piece> pieces, double[] stakes) {
		int[][] shares = new int[pieces.size()][stakes.length];
		if (stakes.length == 0) return shares;
		double pot = 0, sum = 0;
		for (Piece p : pieces) pot += p.value * p.count;
		for (double s : stakes) sum += s;
		double[] due = new double[stakes.length];
		for (int i = 0; i < stakes.length; i++) due[i] = sum <= 0 ? pot / stakes.length : pot * stakes[i] / sum;
		// The dear things first, so that the small ones can make up for them.
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < pieces.size(); i++) order.add(i);
		order.sort((a, b) -> Double.compare(pieces.get(b).value, pieces.get(a).value));
		for (int index : order) for (int n = 0; n < pieces.get(index).count; n++) {
			int next = 0;
			for (int i = 1; i < due.length; i++) if (due[i] > due[next] + 1e-9) next = i;
			shares[index][next]++;
			due[next] -= pieces.get(index).value;
		}
		return shares;
	}

	/** The option with the most votes. Among equals chance decides, also when nobody has voted at all. */
	public static int elect(int[] votes, Random random) {
		int most = 0;
		for (int v : votes) most = Math.max(most, v);
		List<Integer> best = new ArrayList<>();
		for (int i = 0; i < votes.length; i++) if (votes[i] == most) best.add(i);
		return best.get(random.nextInt(best.size()));
	}

	/** One card of every pile for everybody. Nobody gets the same as somebody else as long as the pile is high enough. */
	public static <T> List<List<T>> deal(List<List<T>> piles, int players, Random random) {
		List<List<T>> hands = new ArrayList<>();
		for (int i = 0; i < players; i++) hands.add(new ArrayList<>());
		for (List<T> pile : piles) {
			List<T> mixed = new ArrayList<>(pile);
			Collections.shuffle(mixed, random);
			for (int i = 0; i < players; i++) hands.get(i).add(mixed.get(i % mixed.size()));
		}
		return hands;
	}

	/** How often everybody may ban something. Each of them bans a thing of their own, so more players need fewer turns. */
	public static int bans(int players) {
		return players <= 2 ? 4 : players == 3 ? 3 : 2;
	}

	/** How often a group votes on a new rule: two players four times, three twice, from four on only once. */
	public static int rounds(int players) {
		return players <= 2 ? 4 : players == 3 ? 2 : 1;
	}
}
