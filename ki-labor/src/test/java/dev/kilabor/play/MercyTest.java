package dev.kilabor.play;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Going on after a death helps to get to the end, but it never looks better than not dying. */
class MercyTest {
	private static Run run(int nether, int deaths) {
		Run r = new Run();
		int[] at = {1200, 6000, 9000, 12000, 15000, nether - 6000, nether, nether + 12000, nether + 12000, nether + 20000};
		for (int i = 0; i < deaths; i++) {
			r.at = new int[]{1200, 6000, 9000, 12000, -1, -1, -1, -1, -1, -1};
			r.fell();
		}
		r.at = at;
		r.ticks = at[9];
		return r;
	}

	@Test
	void everyDeathCountsLikeThreeMinutes() {
		Run clean = run(42000, 0), died = run(40000, 1);
		assertTrue(clean.won() && died.won());
		assertTrue(clean.score() > died.score(), "100 seconds faster are not worth a death");
		assertEquals(died.at[Stage.DRAGON.ordinal()] + 3600, died.fair(Stage.DRAGON));
		// What was before it does not suffer.
		assertEquals(died.at[Stage.NETHER.ordinal()], died.fair(Stage.NETHER));
	}

	@Test
	void theTrainingSeesIt() {
		var clean = Brain.cut(run(42000, 0), null);
		var died = Brain.cut(run(42000, 2), null);
		assertEquals(Leg.COUNT, died.size());
		assertEquals(clean.get(Leg.NETHER.ordinal()).cost + 6, died.get(Leg.NETHER.ordinal()).cost, 0.01);
		assertEquals(clean.get(Leg.DRAGON.ordinal()).cost, died.get(Leg.DRAGON.ordinal()).cost, 0.01);
	}
}
