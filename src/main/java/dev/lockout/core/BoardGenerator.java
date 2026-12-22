package dev.lockout.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Builds balanced boards: weighted by difficulty curve and category, never with two related tasks. */
public final class BoardGenerator {
	public record Request(int size, int roundMinutes, String difficulty, Set<String> categories, Set<String> features,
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
		Map<String, Integer> perCategory = new HashMap<>();
		int cells = request.cells();
		int[] curve = difficultyCurve(request, random);
		for (int cell = 0; cell < cells; cell++) {
			ObjectiveDef pick = pick(open, groups, perCategory, curve[cell], request, random);
			if (pick == null) break;
			board.add(pick);
			open.remove(pick);
			groups.addAll(pick.groups());
			perCategory.merge(pick.category(), 1, Integer::sum);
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
				generate(new Request(size, request.roundMinutes(), request.difficulty(), request.categories(),
						request.features(), request.teams(), request.seed()));
				return size;
			} catch (IllegalStateException tooFewTasks) {
				// try the next smaller board
			}
		}
		return 0;
	}

	/** A task of the same difficulty (or as close as possible) that does not clash with the rest of the board. */
	public ObjectiveDef replacement(List<ObjectiveDef> board, int index, Request request) {
		Random random = Seeds.random(request.seed());
		ObjectiveDef old = board.get(index);
		Set<String> groups = new HashSet<>();
		Set<String> ids = new HashSet<>();
		Map<String, Integer> perCategory = new HashMap<>();
		for (int i = 0; i < board.size(); i++) {
			ids.add(board.get(i).id());
			if (i == index) continue;
			groups.addAll(board.get(i).groups());
			perCategory.merge(board.get(i).category(), 1, Integer::sum);
		}
		List<ObjectiveDef> open = pool.stream().filter(o -> eligible(o, request) && !ids.contains(o.id())).toList();
		return pick(open, groups, perCategory, old.difficulty(), request, random);
	}

	static boolean eligible(ObjectiveDef o, Request request) {
		return request.categories().contains(o.category())
				&& request.features().containsAll(o.requires())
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

	private static ObjectiveDef pick(List<ObjectiveDef> open, Set<String> groups, Map<String, Integer> perCategory,
			int difficulty, Request request, Random random) {
		int categoryLimit = (int) Math.ceil(request.cells() * 1.6 / Math.max(1, request.categories().size()));
		// Relax step by step: first the neighbouring difficulties, then the category limit. Groups are never relaxed.
		for (int relax = 0; relax < 6; relax++) {
			int limit = relax < 4 ? categoryLimit : Integer.MAX_VALUE;
			int spread = relax < 4 ? relax : 5;
			double total = 0;
			List<ObjectiveDef> candidates = new ArrayList<>();
			for (ObjectiveDef o : open) {
				if (Math.abs(o.difficulty() - difficulty) > spread) continue;
				if (perCategory.getOrDefault(o.category(), 0) >= limit) continue;
				if (o.groups().stream().anyMatch(groups::contains)) continue;
				candidates.add(o);
				total += weight(o, perCategory);
			}
			double roll = random.nextDouble() * total;
			for (ObjectiveDef o : candidates) {
				roll -= weight(o, perCategory);
				if (roll <= 0) return o;
			}
		}
		return null;
	}

	private static double weight(ObjectiveDef o, Map<String, Integer> perCategory) {
		return o.weight() / (1 + perCategory.getOrDefault(o.category(), 0));
	}

	private static <T> void shuffle(List<T> list, Random random) {
		java.util.Collections.shuffle(list, random);
	}
}
