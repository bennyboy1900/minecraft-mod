package dev.lockout.mole;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static dev.lockout.mole.Town.DEEP;

/** A piece of work in a few steps, done with what the game has anyway: digging, crafting, feeding, building. */
final class Quest {
	/**
	 * @param kind   what has to be done, see {@link Works}
	 * @param item   what it is about, also the picture next to it
	 * @param places where, any of them counts
	 */
	record Step(String kind, int goal, String item, int[]... places) {
	}

	/** What everybody can be asked to do. The first ones are always possible with one hand full of tools. */
	static final List<String> ALL = List.of("iron", "coal", "bread", "wool", "milk", "pipes", "fuse", "crate", "fish", "valves", "candles", "vermin", "targets", "post", "sample", "dig", "rails");
	/** Those that lead down into the mine, so that nobody can do everything in the streets. */
	private static final Set<String> BELOW = Set.of("iron", "coal", "valves", "dig", "rails");

	final String id;
	final List<Step> steps;
	int step, progress;
	/** End of a step in which one only has to wait. */
	int readyAt = -1;
	/** Numbers of the places that are already done in this step. */
	final Set<Integer> done = new HashSet<>();

	private Quest(String id, Step... steps) {
		this.id = id;
		this.steps = List.of(steps);
	}

	boolean finished() {
		return step >= steps.size();
	}

	Step now() {
		return finished() ? null : steps.get(step);
	}

	/** From 0 to 1. */
	double value() {
		return finished() ? 1 : (step + Math.min(1, progress / (double) now().goal)) / steps.size();
	}

	/** @return true when that was the end of a step */
	boolean advance(int amount) {
		progress += amount;
		if (progress < now().goal) return false;
		next();
		return true;
	}

	void next() {
		step++;
		progress = 0;
		readyAt = -1;
		done.clear();
	}

	/** @param effort 0 light, 1 normal, 2 heavy */
	static Quest of(String id, int effort, Random random) {
		int[] smelter = {40, 1, 30}, baker = {-15, 0, 15}, doctor = {-39, 0, 30};
		return switch (id) {
			case "iron" -> new Quest(id, new Step("mine", pick(effort, 6, 10, 16), "raw_iron", new int[] {4, DEEP, -32}), new Step("give", 1, "raw_iron", smelter), new Step("wait", 20 * pick(effort, 6, 10, 14), "blast_furnace", smelter), new Step("use", 1, "iron_ingot", smelter));
			case "coal" -> new Quest(id, new Step("mine", pick(effort, 5, 8, 12), "coal", new int[] {38, DEEP, 10}), new Step("give", 1, "coal", Town.BOILER));
			case "bread" -> new Quest(id, new Step("crop", pick(effort, 3, 6, 9), "wheat", new int[] {-38, 0, -18}), new Step("craft", pick(effort, 1, 2, 3), "bread", new int[] {-15, 0, 20}), new Step("villager", 1, "bread", baker));
			case "wool" -> new Quest(id, new Step("shear", pick(effort, 2, 3, 5), "white_wool", new int[] {-44, 0, -35}), new Step("give", 1, "white_wool", new int[] {-45, 0, 17}));
			case "milk" -> new Quest(id, new Step("milk", 1, "milk_bucket", new int[] {-26, 0, -38}), new Step("villager", 1, "milk_bucket", doctor));
			case "pipes" -> new Quest(id, new Step("pipes", pick(effort, 2, 3, 3), "waxed_oxidized_copper", Town.PIPES));
			case "fuse" -> new Quest(id, new Step("fuse", pick(effort, 2, 3, 4), "redstone", new int[] {29, 0, -1}));
			case "crate" -> new Quest(id, new Step("use", 1, "barrel", Town.CRATES), new Step("carry", 1, "barrel", Town.DROPS[random.nextInt(Town.DROPS.length)]));
			case "fish" -> new Quest(id, new Step("fish", pick(effort, 1, 2, 3), "cod", new int[] {-5, 0, 37}), new Step("give", 1, "cod", new int[] {-16, 0, 20}));
			case "valves" -> new Quest(id, new Step("valves", 3, "lever", Town.VALVES));
			case "candles" -> new Quest(id, new Step("candles", pick(effort, 3, 5, 5), "white_candle", Town.CANDLES));
			case "vermin" -> new Quest(id, new Step("vermin", pick(effort, 2, 3, 5), "silverfish_spawn_egg", new int[] {29, 0, -31}));
			case "targets" -> new Quest(id, new Step("shoot", pick(effort, 2, 3, 5), "target", Town.TARGETS));
			case "post" -> new Quest(id, new Step("use", 1, "paper", Town.POST), new Step("mail", 3, "paper", some(Town.MAILBOXES, 3, random)));
			case "sample" -> new Quest(id, new Step("use", 1, "glass_bottle", Town.BREWER), new Step("wait", 20 * pick(effort, 15, 25, 40), "brewing_stand", Town.BREWER), new Step("use", 1, "potion", Town.BREWER));
			case "dig" -> new Quest(id, new Step("dig", pick(effort, 1, 2, 3), "brush", Town.DIGS));
			case "rails" -> {
				int[][] gaps = new int[Town.RAIL_GAPS.length][];
				for (int i = 0; i < gaps.length; i++) gaps[i] = new int[] {Town.RAIL_GAPS[i], DEEP, Town.RAIL_Z};
				yield new Quest(id, new Step("rails", 3, "rail", gaps), new Step("use", 1, "chest_minecart", Town.RAIL_LEVER));
			}
			default -> throw new IllegalArgumentException("Unknown quest " + id);
		};
	}

	private static int pick(int effort, int light, int normal, int heavy) {
		return effort == 0 ? light : effort == 1 ? normal : heavy;
	}

	private static int[][] some(int[][] all, int count, Random random) {
		List<int[]> list = new ArrayList<>(Arrays.asList(all));
		java.util.Collections.shuffle(list, random);
		return list.subList(0, count).toArray(int[][]::new);
	}

	/** Shares the work out: everybody has a way down into the mine, and nobody does the same twice. */
	static List<List<String>> deal(int people, int each, Random random) {
		List<List<String>> all = new ArrayList<>();
		List<String> bag = new ArrayList<>();
		for (int i = 0; i < people; i++) {
			List<String> mine = new ArrayList<>();
			while (mine.size() < each) {
				if (bag.stream().allMatch(mine::contains)) {
					List<String> more = new ArrayList<>(ALL);
					java.util.Collections.shuffle(more, random);
					bag.addAll(more);
				}
				boolean below = mine.stream().anyMatch(BELOW::contains), last = mine.size() == each - 1, need = last && !below;
				String next = bag.stream().filter(q -> !mine.contains(q) && (!need || BELOW.contains(q))).findFirst().orElse(null);
				if (next == null) next = BELOW.stream().filter(q -> !mine.contains(q)).findFirst().orElseThrow();
				else bag.remove(next);
				mine.add(next);
			}
			java.util.Collections.shuffle(mine, random);
			all.add(mine);
		}
		return all;
	}
}
