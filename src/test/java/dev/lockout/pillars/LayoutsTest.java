package dev.lockout.pillars;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayoutsTest {
	@Test
	void pillarsKeepTheirDistanceInEveryFormation() {
		for (String layout : List.of("ring", "star", "rows", "scattered")) for (int players = 1; players <= 24; players++) for (long seed = 0; seed < 5; seed++) {
			List<double[]> pads = Layouts.place(layout, players, 18, 17, new Random(seed));
			assertEquals(players, pads.size());
			assertTrue(Layouts.apart(pads, 18), layout + " " + players);
			for (double[] p : pads) assertTrue(Math.hypot(p[0], p[1]) >= 16.99, layout + " " + players);
		}
	}
}
