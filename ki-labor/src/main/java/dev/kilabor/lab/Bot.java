package dev.kilabor.lab;

import dev.kilabor.learn.Rng;
import dev.kilabor.sim.Senses;

/** One bot of a group: its character, its family and what it has done so far. */
public final class Bot {
	private static final String[] A = {"Mo", "Ka", "Li", "To", "Ze", "Ru", "Pi", "Na", "Bo", "Fe", "Jo", "Ma", "Ti", "Lu", "Ko", "Sa", "Vi", "Ha", "Do", "Ne"};
	private static final String[] B = {"ra", "lo", "mi", "xo", "ki", "ben", "tu", "ris", "nik", "la", "vo", "sel", "dan", "po", "rin", "zi", "mor", "ta", "fin", "go"};

	public String name;
	/** An input of all networks. Bots with different values behave differently, and evolution keeps what works. */
	public final float[] genes = new float[Senses.GENES];
	public int born, parent = -1, children;
	public final long[] tries = new long[Skill.COUNT], wins = new long[Skill.COUNT];
	/** Recent results compared with the rest of the group, 0 is average. */
	public float fitness;
	public final float[] form = new float[Skill.COUNT];
	public long hits, swings, crits, sprintHits, blocks, kills;
	public float dealt, taken;
	public int bestCombo, longest, fastest, steps;
	public float bridge;
	/** Fitness at the end of each of the last generations. */
	public float[] past = new float[0];

	public Bot(int index, Rng rng) {
		name = A[index % A.length] + B[(index * 7 + index / A.length) % B.length];
		for (int i = 0; i < genes.length; i++) genes[i] = rng.gauss() * 0.5F;
	}

	public long tries() {
		long n = 0;
		for (long t : tries) n += t;
		return n;
	}

	public long wins() {
		long n = 0;
		for (long t : wins) n += t;
		return n;
	}

	public void remember() {
		int n = Math.min(past.length, 59);
		float[] next = new float[n + 1];
		System.arraycopy(past, past.length - n, next, 0, n);
		next[n] = fitness;
		past = next;
	}
}
