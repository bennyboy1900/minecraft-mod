package dev.lockout.quiz;

import dev.lockout.core.Settings;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlannerTest {
	private static List<Planner.Format> evening(long seed, int rounds, int people, Map<String, Double> frequency, Set<String> off) {
		Planner planner = new Planner(new Random(seed), rounds, people, frequency, off);
		for (int i = 0; i < rounds; i++) planner.next(seed % 2);
		return planner.played();
	}

	@Test
	void everyEveningIsMixed() {
		Set<String> seen = new HashSet<>();
		for (long seed = 0; seed < 1000; seed++) {
			List<Planner.Format> plan = evening(seed, 15, 1 + (int) (seed % 6), Map.of(), Set.of());
			assertEquals(1, plan.getFirst().energy(), "starts calm");
			for (int i = 1; i < plan.size(); i++) assertNotEquals(plan.get(i - 1).id(), plan.get(i).id(), "twice in a row");
			assertTrue(plan.stream().map(Planner.Format::id).distinct().count() >= 8, "too few formats in " + plan);
			for (String star : List.of("klappe", "arena", "experiment")) assertTrue(plan.stream().anyMatch(f -> f.id().equals(star)), star + " is missing in evening " + seed);
			plan.forEach(f -> seen.add(f.id()));
		}
		assertEquals(Planner.FORMATS.size(), seen.size(), "every format has its evening");
	}

	@Test
	void nobodyPlaysWhatIsSwitchedOff() {
		for (String family : Planner.FAMILIES) for (long seed = 0; seed < 50; seed++) {
			assertTrue(evening(seed, 12, 4, Map.of(family, 0.0), Set.of()).stream().noneMatch(f -> f.family().equals(family)));
		}
		Map<String, Double> nothing = new HashMap<>();
		Planner.FAMILIES.forEach(f -> nothing.put(f, 0.0));
		assertTrue(evening(1, 5, 2, nothing, Set.of()).stream().allMatch(f -> f.id().equals("wissen")), "there is always something to ask");
		assertTrue(evening(3, 20, 2, Map.of(), Set.of("klappe")).stream().noneMatch(f -> f.id().equals("klappe") || f.people() > 2));
	}

	@Test
	void presetsSetEverythingAndLetGoAfterOneChange() {
		Settings settings = new Settings();
		for (String preset : Settings.def("qz_preset").options()) {
			settings.set("qz_preset", preset);
			assertEquals(preset, settings.get("qz_preset"));
		}
		settings.set("qz_preset", "family");
		assertFalse(settings.on("qz_pvp"));
		settings.set("qz_preset", "classic");
		assertTrue(settings.on("qz_pvp"));
		settings.set("qz_voice", "off");
		assertEquals("classic", settings.get("qz_preset"), "sound is not part of a preset");
		settings.set("qz_pvp", "off");
		assertEquals("custom", settings.get("qz_preset"));
	}

	@Test
	void numbersCanBeReachedWithEveryKey() {
		for (int max : new int[] {5, 20, 60, 137, 1000, 25000, 1_000_000}) {
			int[] steps = new Ask(Ask.Kind.NUMBER, List.of()).range(0, max, 0, 0, "").steps();
			assertEquals(4, steps.length);
			for (int i = 1; i < 4; i++) assertTrue(steps[i] >= steps[i - 1], max + " has steps that shrink");
			assertTrue(steps[0] <= Math.max(1, max / 500), max + " cannot be met exactly enough");
			assertTrue(steps[3] * 12L >= max, max + " needs too many clicks");
		}
	}
}
