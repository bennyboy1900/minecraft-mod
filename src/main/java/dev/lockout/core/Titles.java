package dev.lockout.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** The titles at the end of a Random Events run. Everyone is measured by the same numbers, so that a title can always be explained. */
public final class Titles {
	/**
	 * @param stat    what is counted
	 * @param atLeast less than this is not worth a title
	 * @param divisor what is counted per unit shown, for example centimetres per block
	 */
	public record Title(String id, String icon, String stat, int atLeast, int divisor) {
		/** Has died the least instead of done the most. */
		public boolean fewest() {
			return id.equals("run_untouched");
		}
	}

	/** @param player place in the list of players */
	public record Pick(Title title, int player) {
	}

	public static final List<Title> ALL = List.of(
			new Title("run_master", "nether_star", "passed", 2, 1),
			new Title("run_unlucky", "skeleton_skull", "deaths", 2, 1),
			new Title("run_untouched", "totem_of_undying", "deaths", 0, 1),
			new Title("run_escape", "golden_apple", "close", 2, 1),
			new Title("run_hunter", "iron_sword", "kills", 10, 1),
			new Title("run_miner", "iron_pickaxe", "mined", 100, 1),
			new Title("run_punchbag", "shield", "hurt", 400, 20),
			new Title("run_clumsy", "feather", "falls", 3, 1),
			new Title("run_marathon", "leather_boots", "distance", 50000, 100),
			new Title("run_glutton", "cooked_beef", "eaten", 8, 1),
			new Title("run_jumper", "slime_ball", "jumps", 200, 1));

	private Titles() {
	}

	/** Whoever is ahead gets the title. Of several with the same number the one with the fewest titles so far. */
	public static <T> List<Pick> award(List<T> players, java.util.function.ToIntBiFunction<T, String> stats) {
		List<Pick> picks = new ArrayList<>();
		int[] won = new int[players.size()];
		for (Title title : ALL) {
			ToIntFunction<T> value = p -> stats.applyAsInt(p, title.stat());
			int most = players.stream().mapToInt(value).max().orElse(0), least = players.stream().mapToInt(value).min().orElse(0);
			// Staying alive is only special if somebody else did not.
			if (title.fewest() ? least > 0 || most == 0 : most < title.atLeast()) continue;
			int best = -1;
			for (int i = 0; i < players.size(); i++) {
				if (value.applyAsInt(players.get(i)) == (title.fewest() ? least : most) && (best < 0 || won[i] < won[best])) best = i;
			}
			won[best]++;
			picks.add(new Pick(title, best));
		}
		return picks;
	}

	public static Title of(String id) {
		return ALL.stream().filter(t -> t.id().equals(id)).findFirst().orElse(null);
	}
}
