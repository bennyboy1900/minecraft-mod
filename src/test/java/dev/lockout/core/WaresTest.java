package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaresTest {
	@Test
	void everybodyGetsAJobAndASquad() {
		for (String plan : Wares.PLANS) for (int people = 1; people <= Wares.MOST; people++) {
			assertEquals(people, Arrays.stream(Wares.share(Wares.jobs(plan), people)).sum(), plan + " jobs for " + people);
			assertEquals(people, Arrays.stream(Wares.share(Wares.squads(plan), people)).sum(), plan + " squads for " + people);
			assertEquals(Wares.JOBS.size(), Wares.jobs(plan).length);
			assertTrue(Wares.ORDERS.containsAll(Wares.orders(plan)));
		}
	}

	@Test
	void levelsEndAndGoodsDoNot() {
		for (Wares.Ware w : Wares.ALL.values()) {
			assertTrue(w.price(0) > 0, w.id());
			assertEquals(w.lasts() ? -1 : w.price(0), w.price(w.levels()), w.id());
			for (int i = 1; i < w.levels(); i++) assertTrue(w.price(i) > w.price(i - 1), w.id());
		}
		assertEquals(Wares.ARMOR.size() - 1, Wares.ALL.get("armor").levels());
		assertEquals(Wares.WEAPON.size() - 1, Wares.ALL.get("weapon").levels());
	}

	@Test
	void everyJobHasSomebodyWhoIsGoodAtIt() {
		for (String job : Wares.JOBS) if (!job.equals("self")) assertTrue(Wares.ARMY.stream().limit(12).anyMatch(r -> Wares.suits(r, job)), job);
	}
}
