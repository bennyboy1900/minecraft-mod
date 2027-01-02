package dev.lockout.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PaceTest {
	@Test
	void reachesTheEndAndStaysThere() {
		assertEquals(0, Pace.stage(0.28));
		assertEquals(999, Pace.shown(Pace.SPRINT * Pace.factor(Pace.FULL)));
		assertEquals(Pace.LAST, Pace.stage(Pace.SPRINT * Pace.factor(Pace.FULL)));
		assertEquals(Pace.factor(Pace.FULL), Pace.factor(100000));
		for (int n = 1; n <= Pace.FULL; n++) assertTrue(Pace.factor(n) > Pace.factor(n - 1), "at " + n);
		for (int s = 1; s <= Pace.LAST; s++) assertEquals(s, Pace.stage(Pace.from(s) + 1e-9));
	}

	@Test
	void isInAHurryAfterTheFirstHundred() {
		assertTrue(Pace.shown(Pace.SPRINT * Pace.factor(80)) >= 100);
		assertTrue(Pace.shown(Pace.SPRINT * Pace.factor(130)) >= 200);
		assertTrue(Pace.shown(Pace.SPRINT * Pace.factor(230)) >= 400);
	}

	@Test
	void craterGetsDeeperThanItIsWide() {
		for (double f = 0.5; f < 27; f += 0.5) assertTrue(Pace.deep(f + 0.5) >= Pace.deep(f));
		assertTrue(Pace.deep(0) > 1);
		assertEquals(1.8, Pace.deep(Pace.from(Pace.LAST)), 1e-9);
	}

	@Test
	void harderHitsAreBigger() {
		for (double f = 0.5; f < 27; f += 0.5) {
			assertTrue(Pace.heavy(f + 0.5) > Pace.heavy(f));
			assertTrue(Pace.up(f + 0.5) > Pace.up(f));
			assertTrue(Pace.back(f + 0.5) > Pace.back(f));
			assertTrue(Pace.wide(f + 0.5) >= Pace.wide(f));
		}
		assertEquals(1, Pace.wide(Pace.from(3)), 1e-9);
		assertEquals(1.75, Pace.wide(Pace.from(Pace.LAST)), 1e-9);
		// The game cuts off everything faster than this.
		assertTrue(Pace.up(28) < 3.9 && Pace.back(28) < 3.9);
	}

	@Test
	void runnersMeetBetweenTwoTicks() {
		// 20 blocks apart, 27 blocks closer after one tick: they are past each other, but they did meet.
		assertEquals(20 / 27.0, Pace.meet(20, 0, 0, -27, 0, 0, 1.5), 1e-9);
		assertEquals(-1, Pace.meet(20, 0, 4, -27, 0, 0, 1.5));
		assertEquals(-1, Pace.meet(20, 6, 0, -27, 0, 0, 1.5));
		assertEquals(-1, Pace.meet(60, 0, 0, -27, 0, 0, 1.5));
		assertEquals(-1, Pace.meet(2, 0, 0, 27, 0, 0, 5), "already on the way apart");
	}

	@Test
	void sideBySideIsNoCrash() {
		assertFalse(Pace.headOn(20, 1));
		assertTrue(Pace.headOn(20, 20));
		assertTrue(Pace.headOn(6, 6), "one of them stands still");
		assertFalse(Pace.headOn(0.56, 0.56), "just walking");
	}
}
