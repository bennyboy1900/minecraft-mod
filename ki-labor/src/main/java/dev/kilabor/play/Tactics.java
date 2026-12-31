package dev.kilabor.play;

import java.util.Random;

/** How somebody fights in the Nether. Found out by trying, on many short attempts at one part of the way. */
public final class Tactics {
	/** So many blazes at once, and he goes behind his walls. */
	public int swarm = 5;
	/** With so little life he hides, with so much he comes out again, and with less than this he does not start a fight. */
	public int low = 10, well = 18, rest = 15;
	/** Ticks behind the wall without a hit before he goes out, and ticks out there before he may hide again. */
	public int wait = 90, sally = 150;
	/** Settles down right beside their cage. */
	public boolean farm;
	/** Shows himself for a moment to draw them in. */
	public boolean peek;
	/** Endermen: with a boat, and how much life it takes to fight one in the open. */
	public boolean boat = true;
	public int duel = 21, mob = 1;
	/** With so little life he hides from everybody but the blazes. */
	public int shy = 14;

	/** Everything that can be tried, from and to. */
	private static final int[][] RANGE = {{1, 7}, {6, 16}, {12, 19}, {8, 18}, {60, 1200}, {10, 300}, {0, 1}, {0, 1}, {0, 1}, {6, 21}, {1, 5}, {6, 17}};

	int[] values() {
		return new int[]{swarm, low, well, rest, wait, sally, farm ? 1 : 0, peek ? 1 : 0, boat ? 1 : 0, duel, mob, shy};
	}

	static Tactics of(int[] v) {
		Tactics t = new Tactics();
		int[] w = t.values();
		for (int i = 0; i < Math.min(v.length, w.length); i++) w[i] = Math.clamp(v[i], RANGE[i][0], RANGE[i][1]);
		t.swarm = w[0];
		t.low = w[1];
		t.well = Math.max(w[2], w[1] + 1);
		t.rest = w[3];
		t.wait = w[4];
		t.sally = w[5];
		t.farm = w[6] > 0;
		t.peek = w[7] > 0;
		t.boat = w[8] > 0;
		t.duel = w[9];
		t.mob = w[10];
		t.shy = w[11];
		return t;
	}

	static Tactics any(Random r) {
		int[] v = new int[RANGE.length];
		for (int i = 0; i < v.length; i++) v[i] = RANGE[i][0] + r.nextInt(RANGE[i][1] - RANGE[i][0] + 1);
		return of(v);
	}
}
