package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class CasinoTest {
	private static final List<Casino.Good> POOL = IntStream.range(0, 1200).mapToObj(i -> new Casino.Good("thing_" + i, 0.01 * Math.pow(1.0095, i), i % 5 == 0 ? 1 : 64)).toList();

	@Test
	void nobodyEarnsMoneyInTheLongRun() {
		for (double stake : new double[]{0.1, 6.4, 64, 250}) for (double target : new double[]{0.05, 2, 250, 900}) {
			assertTrue(Casino.chance(stake, target) * target <= stake * Casino.UPGRADE + 1e-9);
		}
		Random random = new Random(3);
		for (double out : new double[]{1.2, 2, 7}) {
			int made = 0, flights = 400000;
			for (int i = 0; i < flights; i++) if (Casino.crashAt(random.nextDouble()) > out) made++;
			assertEquals(Casino.CRASH, made * out / flights, 0.02);
		}
	}

	@Test
	void contractsAreWorthWhatWasPutIn() {
		for (long seed = 0; seed < 200; seed++) {
			double total = Math.pow(10, seed % 40 / 10.0 - 0.7);
			Casino.Table table = Casino.contract(POOL, total, seed);
			assertEquals(18, table.prizes().size());
			assertEquals(18, new HashSet<>(table.prizes().stream().map(Casino.Prize::item).toList()).size());
			assertEquals(1, IntStream.range(0, 18).mapToDouble(i -> table.chances()[i]).sum(), 1e-9);
			assertEquals(total * Casino.PRIZES, table.average(), total * 0.02, "seed " + seed);
			assertEquals(table.prizes(), Casino.contract(POOL, total, seed).prizes());
			for (Casino.Prize p : table.prizes()) assertTrue(p.count() >= 1 && p.count() <= 64);
		}
	}

	@Test
	void changeNeverExceedsTheRest() {
		List<Casino.Good> coins = new ArrayList<>(List.of(new Casino.Good("scrap", 58.5, 64), new Casino.Good("gold", 4, 64), new Casino.Good("nugget", 4 / 9.0, 64)));
		List<Casino.Prize> change = Casino.change(150, coins);
		assertEquals(List.of("scrap", "gold", "nugget"), change.stream().map(Casino.Prize::item).toList());
		double sum = change.stream().mapToDouble(Casino.Prize::value).sum();
		assertTrue(sum <= 150.001 && sum > 149);
		assertTrue(Casino.change(0.01, coins).isEmpty());
	}

	@Test
	void scarceThingsComeHalfAsOften() {
		for (String scarce : List.of("ender_pearl", "blaze_rod")) {
			List<Casino.Prize> list = List.of(new Casino.Prize("coal", 1, 1), new Casino.Prize("iron", 1, 5), new Casino.Prize(scarce, 1, 9), new Casino.Prize("gold", 1, 12), new Casino.Prize("diamond", 1, 60));
			Casino.Table with = Casino.balance(list, 8), without = Casino.balance(list.stream().map(p -> p.item().equals(scarce) ? new Casino.Prize("thing", 1, 9) : p).toList(), 8);
			assertEquals(without.chances()[2] / 2, with.chances()[2], 1e-9);
			assertEquals(without.average(), with.average(), 1e-9);
			assertEquals(1, java.util.Arrays.stream(with.chances()).sum(), 1e-9);
		}
	}
}
