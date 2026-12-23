package dev.lockout.quiz.arena;

import java.util.function.IntFunction;

/**
 * Something a candidate can boast about.
 *
 * @param group     A fights, B survival, C speed, D memory, E skill
 * @param rules     everything that counts, in one or two short sentences
 * @param lower     fewer is better: a race against the clock
 * @param bonusFrom bids from here on are worth more
 * @param luck      chance has a say, and that is announced
 * @param again     whoever doubted may try it as well
 * @param encore    how many are waiting in an encore, 0 for none
 */
public record Dare(String id, char group, String question, String rules, String unit, int min, int max, int step, int start, boolean lower, int bonusFrom, boolean luck, boolean again, int encore, String icon, String gear, IntFunction<Game> make) {
	/** The game in which this bid has to be kept. */
	public Game game(int bid) {
		Game game = make.apply(bid);
		if (game.target == 0) game.target = bid;
		if (!lower) game.counted = unit;
		return game;
	}

	public boolean beats(int bid, int high) {
		return lower ? bid < high : bid > high;
	}

	public boolean hard(int bid) {
		return lower ? bid <= bonusFrom : bid >= bonusFrom;
	}

	/** The next bid that would be accepted. */
	public int next(int high) {
		return lower ? high - step : high + step;
	}

	public boolean allowed(int bid) {
		return bid >= min && bid <= max;
	}

	/** What an average player can do. Computer candidates boast around it. */
	public int middle() {
		return lower ? bonusFrom + (max - bonusFrom) / 2 : start + (bonusFrom - start) * 2 / 3;
	}
}
