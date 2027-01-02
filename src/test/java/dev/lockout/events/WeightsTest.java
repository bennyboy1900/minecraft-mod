package dev.lockout.events;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WeightsTest {
	@Test
	void tenSizes() {
		int[] kg = {0, 25, 60, 120, 200, 320, 480, 700, 950, 1200};
		for (int i = 0; i < 10; i++) assertEquals(i + 1, Weights.pack(kg[i], 1));
		assertEquals(10, Weights.pack(50000, 3));
	}

	@Test
	void shrinksLate() {
		assertEquals(5, Weights.pack(195, 5));
		assertEquals(4, Weights.pack(195, 4));
		assertEquals(4, Weights.pack(180, 5));
		assertEquals(1, Weights.pack(0, 10));
	}
}
