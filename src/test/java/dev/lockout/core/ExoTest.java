package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ExoTest {
	private static final double[] UP = {0, 1, 0}, AHEAD = {0, 0, 1};

	private static double gap(Tendril t, int a, int b) {
		return Math.sqrt(Math.pow(t.x(a) - t.x(b), 2) + Math.pow(t.y(a) - t.y(b), 2) + Math.pow(t.z(a) - t.z(b), 2));
	}

	@Test
	void handIsWhereItBelongsAndPiecesKeepTheirLength() {
		Tendril t = new Tendril();
		double[] root = {0, 0, 0}, tip = {3, 1, 4};
		t.rest(0, 0, 0);
		for (int i = 0; i < 60; i++) t.move(0.33, root, UP, tip, AHEAD, 7, null);
		int last = Tendril.JOINTS - 1;
		assertEquals(3, t.x(last), 1e-6);
		assertEquals(1, t.y(last), 1e-6);
		assertEquals(4, t.z(last), 1e-6);
		assertEquals(0, t.y(0), 1e-6);
		for (int i = 1; i <= last; i++) assertEquals(7.0 / last, gap(t, i, i - 1), 0.05, "piece " + i);
		assertTrue(t.y(3) > 0.8, "leaves the shoulder upwards");
	}

	@Test
	void neverBreaks() {
		Tendril t = new Tendril();
		Random r = new Random(5);
		int last = Tendril.JOINTS - 1;
		for (int i = 0; i < 3000; i++) {
			double[] tip = {r.nextGaussian() * 9, r.nextGaussian() * 9, r.nextGaussian() * 9};
			t.move(r.nextDouble() * 9, new double[]{0, 0, 0}, UP, tip, AHEAD, r.nextDouble() * 12, new double[]{0, 0.5, -0.5, 0.45});
			for (int j = 0; j <= last; j++) assertTrue(Double.isFinite(t.x(j) + t.y(j) + t.z(j)));
			assertEquals(tip[0], t.x(last), 1e-6);
			double sum = 0;
			for (int j = 1; j <= last; j++) sum += gap(t, j, j - 1);
			assertTrue(sum < t.length() * 1.3 + 0.1, sum + " instead of " + t.length());
		}
	}

	@Test
	void withoutArmsThereIsOnlyTheFall() {
		double[] v = {0, 0, 0};
		for (int i = 0; i < 20; i++) v = Grips.step(v, new double[]{0, 1, 1}, new double[0][], null);
		assertEquals(0, v[2], 1e-9);
		assertTrue(v[1] < -1.2);
	}

	@Test
	void hangsStillFromTheCeiling() {
		double[] v = {0, -0.6, 0}, load = new double[3];
		double[][] arms = {{3, 6, 0}, {-3, 6, 1}, {0, 7, -3}};
		for (int i = 0; i < 40; i++) v = Grips.step(v, new double[3], arms, load);
		assertEquals(0, v[1], 0.02);
		assertTrue(load[0] > 0.1);
	}

	@Test
	void farGroundCarriesNobody() {
		double[] v = new double[3];
		double[][] arms = {{3, -9, 0}, {-3, -9, 0}, {0, -9, 3}, {0, -9, -3}};
		for (int i = 0; i < 10; i++) v = Grips.step(v, new double[]{0, 0.5, 0}, arms, null);
		assertTrue(v[1] < -0.2, "no flying above a plain: " + v[1]);
		double[] low = new double[3];
		double[][] legs = {{2, -3, 0}, {-2, -3, 0}, {0, -3, 2}, {0, -3, -2}};
		for (int i = 0; i < 10; i++) low = Grips.step(low, new double[3], legs, null);
		assertEquals(0, low[1], 0.05, "but standing on the arms works");
	}

	@Test
	void pullsAheadOnlyWhereThereIsSomethingAhead() {
		double[] goal = {0, 0, 1};
		double[] with = new double[3], without = new double[3];
		for (int i = 0; i < 8; i++) {
			with = Grips.step(with, goal, new double[][]{{4, 3, 8}, {-4, 3, 8}, {3, 4, 6}, {-3, 4, 6}}, null);
			without = Grips.step(without, goal, new double[][]{{4, 7, -8}, {-4, 7, -8}, {3, 7, -6}, {-3, 7, -6}}, null);
		}
		assertTrue(with[2] > 0.5, "ahead " + with[2]);
		assertTrue(without[2] < with[2] * 0.6, "behind " + without[2]);
	}
}
