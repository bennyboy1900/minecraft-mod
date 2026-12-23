package dev.lockout.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/** Chooses the next quest of the mode Force: every kind gets its turn and the quests get harder towards the end. */
public final class ForcePicker {
	/** So many kinds have to come in between before one may return. */
	private static final int PAUSE = 2;
	private static final double REACH = 1.3;

	private final List<ObjectiveDef> pool;
	private final Set<String> used = new HashSet<>();
	private final Deque<String> kinds = new ArrayDeque<>();
	private final Deque<String> groups = new ArrayDeque<>();

	public ForcePicker(Collection<ObjectiveDef> pool) {
		this.pool = List.copyOf(pool);
	}

	/**
	 * How hard quests should be now, from 1 to 5.
	 *
	 * @param share how much of the round is over, from 0 to 1
	 */
	public static double difficulty(String curve, double share) {
		double t = Math.clamp(share, 0, 1);
		return switch (curve) {
			case "gentle" -> 1 + 2.1 * t;
			case "steep" -> 1.8 + 3.2 * t;
			default -> 1 + 3.4 * t;
		};
	}

	/**
	 * @param fits asked last and only for the quest that would be taken, because the answer may be expensive
	 * @return null when really nothing fits
	 */
	public ObjectiveDef next(double difficulty, Predicate<ObjectiveDef> allowed, Predicate<ObjectiveDef> fits, Random random) {
		List<ObjectiveDef> all = pool.stream().filter(allowed).toList();
		// First strict, then with a wider range, at last also what was there before.
		for (int relax = 0; relax < 3; relax++) {
			double reach = relax == 0 ? REACH : 5;
			if (relax == 2) used.clear();
			boolean strict = relax == 0;
			List<ObjectiveDef> open = new ArrayList<>(all.stream().filter(q -> !used.contains(q.id()) && Math.abs(q.difficulty() - difficulty) <= reach)
					.filter(q -> !strict || !kinds.contains(q.category()) && q.groups().stream().noneMatch(groups::contains)).toList());
			while (!open.isEmpty()) {
				ObjectiveDef pick = draw(open, difficulty, random);
				if (fits.test(pick)) {
					take(pick);
					return pick;
				}
				open.remove(pick);
			}
		}
		return null;
	}

	/** The kind first, so that a kind with many quests does not come more often. */
	private static ObjectiveDef draw(List<ObjectiveDef> open, double difficulty, Random random) {
		List<String> kinds = open.stream().map(ObjectiveDef::category).distinct().toList();
		String kind = kinds.get(random.nextInt(kinds.size()));
		List<ObjectiveDef> list = open.stream().filter(q -> q.category().equals(kind)).toList();
		double[] weight = list.stream().mapToDouble(q -> q.weight() * Math.exp(-1.4 * Math.pow(q.difficulty() - difficulty, 2))).toArray();
		double roll = random.nextDouble() * java.util.Arrays.stream(weight).sum();
		int index = 0;
		while (index < weight.length - 1 && (roll -= weight[index]) > 0) index++;
		return list.get(index);
	}

	/** Remembers a quest as played. */
	public void take(ObjectiveDef quest) {
		used.add(quest.id());
		kinds.addLast(quest.category());
		if (kinds.size() > PAUSE) kinds.removeFirst();
		quest.groups().forEach(groups::addLast);
		while (groups.size() > 12) groups.removeFirst();
	}
}
