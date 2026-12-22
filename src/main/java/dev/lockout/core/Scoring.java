package dev.lockout.core;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Pure win conditions, independent of Minecraft so they can be tested. */
public final class Scoring {
	private Scoring() {
	}

	public record Result(boolean over, Integer winner, boolean tie) {
		static final Result OPEN = new Result(false, null, false);
	}

	/** @param openValue sum of the points of all fields nobody owns yet */
	public static Result evaluate(Map<Integer, Integer> scores, int openValue, boolean timeUp) {
		if (scores.isEmpty()) return new Result(true, null, false);
		List<Map.Entry<Integer, Integer>> order = scores.entrySet().stream()
				.sorted((a, b) -> Integer.compare(b.getValue(), a.getValue())).toList();
		int best = order.getFirst().getValue();
		if (order.size() == 1) {
			return openValue == 0 || timeUp ? new Result(true, order.getFirst().getKey(), false) : Result.OPEN;
		}
		int second = order.get(1).getValue();
		if (best > second + openValue || (timeUp || openValue == 0) && best > second) {
			return new Result(true, order.getFirst().getKey(), false);
		}
		return timeUp || openValue == 0 ? new Result(true, null, true) : Result.OPEN;
	}

	/** True when the leader wins with the next field worth {@code nextValue}. */
	public static boolean matchPoint(Map<Integer, Integer> scores, int openValue, int nextValue) {
		if (scores.size() < 2 || openValue < nextValue) return false;
		List<Integer> order = scores.values().stream().sorted((a, b) -> b - a).toList();
		return order.get(0) + nextValue > order.get(1) + openValue - nextValue;
	}

	public static int fieldValue(ObjectiveDef objective, boolean weighted) {
		return weighted ? objective.difficulty() : 1;
	}

	public static int sum(Collection<Integer> values) {
		return values.stream().mapToInt(Integer::intValue).sum();
	}
}
