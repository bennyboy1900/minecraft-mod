package dev.lockout.events;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DoenerTest {
	@Test
	void nobodyGetsEverything() {
		for (int extras = 0; extras < 1 << Doener.EXTRAS.size(); extras++) {
			int fit = Doener.fit(extras);
			assertTrue(Doener.count(fit) <= Doener.ROOM);
			assertEquals(Math.min(Doener.ROOM, Doener.count(extras)), Doener.count(fit));
			assertTrue((fit & Doener.HOT) != 0, "it is always hot");
			assertEquals(0, fit & ~(extras | Doener.HOT), "nothing that was not ordered");
		}
	}
}
