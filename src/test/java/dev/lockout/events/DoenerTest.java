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
			assertEquals(extras & Doener.HOT, fit & Doener.HOT, "hot only for those who want it");
			assertEquals(0, fit & ~extras, "nothing that was not ordered");
		}
	}
}
