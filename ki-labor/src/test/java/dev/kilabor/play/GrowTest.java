package dev.kilabor.play;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** They begin with two left hands and only get better at what they practise. */
class GrowTest {
	@Test
	void practiceMakesProsOnePartAtATime(@TempDir Path dir) {
		School.open(dir);
		School.forget();
		for (Leg l : Leg.values()) assertEquals(0, School.level(l));
		int last = 0;
		for (int i = 0; i < 140; i++) {
			School.practise(Leg.NETHER, false, 1);
			assertTrue(School.level(Leg.NETHER) >= last);
			last = School.level(Leg.NETHER);
		}
		assertEquals(3, School.level(Leg.NETHER));
		assertEquals(0, School.level(Leg.DRAGON));
		assertFalse(School.grown());
		School.wipe();
		assertEquals(0, School.level(Leg.NETHER));
	}

	@Test
	void nobodyIsAProWithoutPractice(@TempDir Path dir) throws Exception {
		Files.createDirectories(dir.resolve("speedrun/runs"));
		Files.writeString(dir.resolve("speedrun/training.json"), "{\"bots\":4,\"classes\":[{\"number\":1,\"runs\":[]}],\"best\":[],\"samples\":[]}");
		School.open(dir);
		for (Leg l : Leg.values()) assertEquals(0, School.level(l));
		assertFalse(School.know());
		School.wipe();
	}

	@Test
	void beginnersSayNothingAboutTactics(@TempDir Path dir) {
		School.open(dir);
		School.wipe();
		int before = School.brain().samples();
		Run r = new Run();
		r.at = new int[]{1200, 6000, 9000, 12000, -1, -1, -1, -1, -1, -1};
		r.ticks = 13000;
		r.hands = new int[]{1, 3, 0, -1, -1};
		School.note(r);
		assertEquals(before + 1, School.brain().samples());
		School.wipe();
	}

	@Test
	void ownRoundsAreTraining(@TempDir Path dir) {
		School.open(dir);
		School.wipe();
		long home = School.seed();
		var runs = School.crowd(7, 20, -1);
		for (Run r : runs) {
			assertEquals(0, r.genes.skill);
			assertEquals(1, r.generation);
			r.ticks = 13000;
			r.at[0] = 1200;
		}
		assertEquals(20, runs.stream().map(r -> r.id).distinct().count());
		School.learn(runs, java.util.List.of(), true);
		assertEquals(1, School.classes().size());
		assertTrue(School.classes().getFirst().own);
		assertEquals(20, School.ever().size());
		assertEquals(2, School.next());
		assertEquals(home, School.seed());
		School.wipe();
	}
}
