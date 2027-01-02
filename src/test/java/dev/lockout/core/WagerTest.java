package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WagerTest {
	@Test
	void closestTipWinsAndEqualsShare() {
		assertArrayEquals(new boolean[]{false, true, false}, Wager.closest(new double[]{10, 48, 80}, 50));
		assertArrayEquals(new boolean[]{true, true, false}, Wager.closest(new double[]{45, 55, 80}, 50));
	}

	@Test
	void oneWinnerTakesEverything() {
		assertArrayEquals(new int[][]{{3}, {64}}, Wager.share(List.of(new Wager.Piece(25, 3), new Wager.Piece(0.4, 64)), new double[]{12}));
	}

	@Test
	void nothingIsLostAndMoreRiskGetsMore() {
		List<Wager.Piece> pot = List.of(new Wager.Piece(25, 5), new Wager.Piece(2, 40), new Wager.Piece(0.4, 64), new Wager.Piece(250, 1));
		double[] stakes = {100, 50, 10};
		int[][] shares = Wager.share(pot, stakes);
		double[] got = new double[3];
		for (int i = 0; i < pot.size(); i++) {
			int sum = 0;
			for (int w = 0; w < 3; w++) {
				sum += shares[i][w];
				got[w] += shares[i][w] * pot.get(i).value();
			}
			assertEquals(pot.get(i).count(), sum);
		}
		assertTrue(got[0] > got[1] && got[1] > got[2], got[0] + " " + got[1] + " " + got[2]);
	}

	@Test
	void votesDecideAndTiesAreDrawn() {
		assertEquals(2, Wager.elect(new int[]{1, 0, 3}, new Random(1)));
		Set<Integer> seen = new HashSet<>();
		for (int i = 0; i < 60; i++) seen.add(Wager.elect(new int[]{2, 0, 2}, new Random(i * 7919L)));
		assertEquals(Set.of(0, 2), seen);
	}

	@Test
	void everybodyGetsOneOfEachPile() {
		List<List<String>> hands = Wager.deal(List.of(List.of("a", "b", "c"), List.of("d", "e", "f"), List.of("g", "h", "i")), 3, new Random(5));
		Set<String> all = new HashSet<>();
		for (List<String> hand : hands) {
			assertTrue("abc".contains(hand.get(0)) && "def".contains(hand.get(1)) && "ghi".contains(hand.get(2)));
			all.addAll(hand);
		}
		assertEquals(9, all.size());
	}

	@Test
	void morePlayersVoteLessOften() {
		int[] rounds = {4, 4, 2, 1, 1}, bans = {4, 4, 3, 2, 2};
		for (int i = 0; i < bans.length; i++) assertEquals(bans[i], Wager.bans(i + 1));
		for (int i = 0; i < rounds.length; i++) assertEquals(rounds[i], Wager.rounds(i + 1));
	}
}
