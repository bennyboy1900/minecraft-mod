package dev.lockout.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** Builds balanced boards: weighted by difficulty curve, with the wanted share of every category and without related tasks. */
public final class BoardGenerator {
	/** @param shares percent of the board per category; categories without a share stay away */
	public record Request(int size, int roundMinutes, String difficulty, Map<String, Integer> shares, Set<String> features,
			int teams, long seed) {
		public int cells() {
			return size * size;
		}
	}

	private final List<ObjectiveDef> pool;

	public BoardGenerator(Collection<ObjectiveDef> pool) {
		this.pool = List.copyOf(pool);
	}

	public List<ObjectiveDef> generate(Request request) {
		Random random = Seeds.random(request.seed());
		List<ObjectiveDef> open = new ArrayList<>(pool.stream().filter(o -> eligible(o, request)).toList());
		List<ObjectiveDef> board = new ArrayList<>();
		Set<String> groups = new HashSet<>();
		int cells = request.cells();
		Map<String, Integer> quota = quota(request, random);
		int[] curve = difficultyCurve(request, random);
		for (int cell = 0; cell < cells; cell++) {
			ObjectiveDef pick = pick(open, groups, quota, curve[cell], request, random);
			if (pick == null) break;
			board.add(pick);
			open.remove(pick);
			groups.addAll(pick.groups());
			quota.computeIfPresent(pick.category(), (c, left) -> Math.max(0, left - 1));
		}
		if (board.size() < cells) {
			throw new IllegalStateException("Only " + board.size() + " of " + cells + " tasks fit these settings");
		}
		shuffle(board, random);
		return board;
	}

	/** The biggest board up to the requested size that these settings can fill, or 0. Lets the lobby warn early. */
	public int largestSize(Request request) {
		for (int size = request.size(); size >= 3; size--) {
			try {
				generate(new Request(size, request.roundMinutes(), request.difficulty(), request.shares(),
						request.features(), request.teams(), request.seed()));
				return size;
			} catch (IllegalStateException tooFewTasks) {
				// try the next smaller board
			}
		}
		return 0;
	}

	/** A task of the same kind and difficulty (or as close as possible) that does not clash with the rest of the board. */
	public ObjectiveDef replacement(List<ObjectiveDef> board, int index, Request request) {
		Random random = Seeds.random(request.seed());
		ObjectiveDef old = board.get(index);
		Set<String> groups = new HashSet<>();
		Set<String> ids = new HashSet<>();
		for (int i = 0; i < board.size(); i++) {
			ids.add(board.get(i).id());
			if (i == index) continue;
			groups.addAll(board.get(i).groups());
		}
		List<ObjectiveDef> open = pool.stream().filter(o -> eligible(o, request) && !ids.contains(o.id())).toList();
		return pick(open, groups, Map.of(old.category(), 1), old.difficulty(), request, random);
	}

	static boolean eligible(ObjectiveDef o, Request request) {
		return request.features().containsAll(o.requires())
				&& o.minutes() <= request.roundMinutes() * 0.55
				&& o.difficulty() <= maxDifficulty(request);
	}

	private static int maxDifficulty(Request request) {
		return switch (request.difficulty()) {
			case "easy" -> 2;
			case "hard" -> 5;
			default -> 4;
		};
	}

	/** Target difficulty per cell: mostly the middle of the setting, with a few easy starters and hard outliers. */
	private static int[] difficultyCurve(Request request, Random random) {
		double[] share = switch (request.difficulty()) {
			case "easy" -> new double[] {0.62, 0.38, 0, 0, 0};
			case "hard" -> new double[] {0.08, 0.24, 0.34, 0.24, 0.10};
			default -> new double[] {0.28, 0.36, 0.26, 0.10, 0};
		};
		int cells = request.cells();
		int[] curve = new int[cells];
		int filled = 0;
		for (int d = 4; d >= 1; d--) {
			int count = (int) Math.round(share[d] * cells);
			for (int i = 0; i < count && filled < cells; i++) curve[filled++] = d + 1;
		}
		while (filled < cells) curve[filled++] = 1;
		return curve;
	}

	/** Fields per category. Which categories profit from rounding is left to chance. */
	private static Map<String, Integer> quota(Request request, Random random) {
		List<String> order = new ArrayList<>(request.shares().keySet());
		shuffle(order, random);
		Map<String, Integer> shares = new LinkedHashMap<>();
		order.forEach(c -> shares.put(c, request.shares().get(c)));
		return Settings.distribute(shares, request.cells());
	}

	/**
	 * Looks for a task in the categories that still have fields to fill, first with the right difficulty, then with any.
	 * When nothing is left there, the other wanted categories step in, then related tasks, and only at last unwanted ones.
	 */
	private static ObjectiveDef pick(List<ObjectiveDef> open, Set<String> groups, Map<String, Integer> quota,
			int difficulty, Request request, Random random) {
		Predicate<ObjectiveDef> unrelated = o -> o.groups().stream().noneMatch(groups::contains);
		Predicate<ObjectiveDef> due = o -> quota.getOrDefault(o.category(), 0) > 0;
		Predicate<ObjectiveDef> wanted = o -> request.shares().getOrDefault(o.category(), 0) > 0;
		for (Predicate<ObjectiveDef> rule : List.of(due.and(unrelated), wanted.and(unrelated), wanted, unrelated)) {
			List<ObjectiveDef> allowed = open.stream().filter(rule).toList();
			for (int spread = 0; spread < 5 && !allowed.isEmpty(); spread++) {
				Map<String, List<ObjectiveDef>> candidates = new LinkedHashMap<>();
				for (ObjectiveDef o : allowed) {
					if (Math.abs(o.difficulty() - difficulty) <= spread) candidates.computeIfAbsent(o.category(), c -> new ArrayList<>()).add(o);
				}
				if (candidates.isEmpty()) continue;
				String category = roll(List.copyOf(candidates.keySet()), c -> Math.max(0.01, quota.getOrDefault(c, 0)), random);
				return roll(candidates.get(category), ObjectiveDef::weight, random);
			}
		}
		return null;
	}

	private static <T> T roll(List<T> options, ToDoubleFunction<T> weight, Random random) {
		double roll = random.nextDouble() * options.stream().mapToDouble(weight).sum();
		for (T option : options) {
			roll -= weight.applyAsDouble(option);
			if (roll <= 0) return option;
		}
		return options.getLast();
	}

	private static <T> void shuffle(List<T> list, Random random) {
		java.util.Collections.shuffle(list, random);
	}
}
