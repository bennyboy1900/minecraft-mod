package dev.lockout.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GrowthTest {
	@Test
	void growsWithEveryUse() {
		for (boolean blade : new boolean[]{true, false}) {
			assertEquals(0, Growth.size(0, blade));
			for (int n = 1; Growth.stage(n, blade) < Growth.LAST; n++) {
				assertTrue(Growth.size(n, blade) > Growth.size(n - 1, blade), "at " + n);
				assertEquals(Growth.stage(n, blade), (int) Growth.size(n, blade));
			}
			assertEquals(Growth.LAST, Growth.size(100000, blade));
		}
		assertEquals(Growth.LAST, Growth.stage(10, true));
		assertTrue(Growth.stage(9, true) < Growth.LAST);
		assertTrue(Growth.stage(40, false) < Growth.LAST);
	}

	@Test
	void endsWithNineByNineByNine() {
		assertEquals(1, Growth.wide(0));
		assertEquals(1, Growth.deep(0));
		assertEquals(9, Growth.wide(Growth.LAST));
		assertEquals(9, Growth.deep(Growth.LAST));
		assertEquals(0, Growth.angle(Growth.LAST), 1e-9);
	}

	@Test
	void leavesTheFloor() {
		// Eye level: one row below the block is at the feet.
		assertEquals(-1, Growth.bottom(9, -1));
		assertEquals(0, Growth.bottom(9, 0));
		// Up on a wall the hole is centred.
		assertEquals(-4, Growth.bottom(9, -7));
		// The block below the feet: only downwards is what was asked for.
		assertEquals(0, Growth.bottom(9, 1));
	}
}
