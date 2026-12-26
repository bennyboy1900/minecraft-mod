package dev.lockout.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TossTest {
	@Test
	void theGreenPartShrinksAndTheThrowGrows() {
		for (int s = 2; s <= Toss.MOST; s++) {
			assertTrue(Toss.green(s) < Toss.green(s - 1));
			assertTrue(Toss.reach(s) > Toss.reach(s - 1));
			assertTrue(Toss.windup(s) > Toss.windup(s - 1));
			assertTrue(Toss.hole(s) > Toss.hole(s - 1));
			assertTrue(Toss.wall(s) > Toss.wall(s - 1));
		}
		assertEquals(100, Toss.reach(6));
		assertEquals(0, Toss.wall(1));
	}

	@Test
	void theNeedleGoesThereAndBack() {
		for (int s = 1; s <= Toss.MOST; s++) {
			assertEquals(-1, Toss.needle(s, 0), 1e-9);
			double most = -1, least = 1;
			for (double t = 0; t < 80; t += 0.05) {
				double n = Toss.needle(s, t);
				most = Math.max(most, n);
				least = Math.min(least, n);
			}
			assertTrue(most > 0.98 && most <= 1 && least >= -1);
			assertTrue(Toss.hit(s, 0));
			assertFalse(Toss.hit(s, 0.5));
		}
	}

	@Test
	void everyStageLeavesEnoughTimeToClick() {
		for (int s = 1; s <= Toss.MOST; s++) {
			int in = 0;
			// Milliseconds in the green on the way from one end to the other.
			for (double t = 0; t < 12; t += 0.02) if (Toss.hit(s, Toss.needle(s, t))) in++;
			assertTrue(in >= 50, "stage " + s + " only has " + in + " ms");
		}
	}

	@Test
	void theWayEndsWhereItShould() {
		for (int s = 0; s <= Toss.MOST; s++) {
			assertEquals(0, Toss.along(s, 0), 1e-9);
			assertEquals(Toss.reach(s), Toss.along(s, Toss.flight(s)), 1e-9);
			assertTrue(Toss.speed(s, Toss.flight(s)) > 0);
			for (double t = 0; t < Toss.flight(s); t += 0.7) assertEquals(t, Toss.when(s, Toss.along(s, t)), 1e-6);
			assertEquals(0, Toss.rise(s, Toss.reach(s), 1), 1e-9);
			assertEquals(0, Toss.rise(s, 1, 0), 1e-9);
		}
	}
}
