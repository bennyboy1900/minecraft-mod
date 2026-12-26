package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TitlesTest {
	private static Map<String, String> award(List<Map<String, Integer>> players) {
		Map<String, String> result = new java.util.TreeMap<>();
		Titles.award(players, (p, stat) -> p.getOrDefault(stat, 0)).forEach(p -> result.put(p.title().id(), "" + p.player()));
		return result;
	}

	@Test
	void theBestGetsIt() {
		assertEquals(Map.of("run_unlucky", "1", "run_untouched", "0", "run_hunter", "2"),
				award(List.of(Map.of("kills", 3), Map.of("deaths", 4, "kills", 9), Map.of("deaths", 1, "kills", 30))));
	}

	@Test
	void nothingWithoutAReason() {
		assertEquals(Map.of(), award(List.of()));
		assertEquals(Map.of(), award(List.of(Map.of("kills", 9), Map.of())));
		// Everybody died at least once.
		assertEquals(Map.of(), award(List.of(Map.of("deaths", 1), Map.of("deaths", 1))));
	}

	@Test
	void equalNumbersAreShared() {
		assertEquals(Map.of("run_master", "0", "run_hunter", "1"), award(List.of(Map.of("passed", 5, "kills", 20), Map.of("passed", 5, "kills", 20))));
	}
}
