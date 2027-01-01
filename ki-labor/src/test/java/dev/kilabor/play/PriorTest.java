package dev.kilabor.play;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriorTest {
	@Test
	void whatComesWithTheModIsReadable() throws Exception {
		Brain.Sample[] all;
		try (var in = PriorTest.class.getResourceAsStream("/kilabor/runs/start.json")) {
			all = new com.google.gson.Gson().fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), Brain.Sample[].class);
		}
		assertTrue(all.length > 100);
		for (Brain.Sample s : all) {
			// Written before the last decisions were added. Whatever is missing counts as the first choice.
			assertEquals(all[0].pick.length, s.pick.length);
			assertTrue(s.pick.length >= 12 && s.pick.length <= Gene.COUNT);
			for (Gene g : Gene.values()) if (g.ordinal() < s.pick.length) assertTrue(s.pick[g.ordinal()] >= 0 && s.pick[g.ordinal()] < g.size(), g + " " + s.pick[g.ordinal()]);
			assertTrue(s.cost > 0 && s.cost < 90);
		}
		Brain b = new Brain(new java.util.ArrayList<>());
		b.given(List.of(all));
		for (Gene g : Gene.values()) System.out.println("PRIOR " + g.title + ": " + g.word(b.best().pick[g.ordinal()]));
	}
}
