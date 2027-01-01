package dev.kilabor.lab;

import dev.kilabor.macro.Quest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimerTest {
	@Test
	void newFightersCanFightAlready() {
		Group g = new Group("pvp-test", new Config(Quest.PVP), 1);
		float[] before = g.live[Brain.FIGHT.ordinal()].p.clone();
		assertTrue(Primer.teach(g));
		g.begin();
		assertFalse(java.util.Arrays.equals(before, g.live[Brain.FIGHT.ordinal()].p));
		for (float v : g.live[Brain.FIGHT.ordinal()].p) assertTrue(Float.isFinite(v));
		assertTrue(g.elo > 1000, "elo " + g.elo);
		assertEquals(1, g.generations.size());
		System.out.println("PRIMER elo " + g.elo + " score " + java.util.Arrays.toString(g.score) + " art " + java.util.Arrays.toString(g.art) + " phase " + g.phase());
	}
}
