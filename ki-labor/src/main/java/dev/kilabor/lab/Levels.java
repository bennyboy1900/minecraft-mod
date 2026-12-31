package dev.kilabor.lab;

import dev.kilabor.learn.Rng;

/**
 * How hard the exercises are. Remembers for every difficulty how often it works out and mostly picks what works out
 * sometimes, because nothing can be learned from what always works or never does. One difficulty that is out of the
 * ordinary does not hold up everything behind it.
 */
public final class Levels {
	public static final int STEPS = 24;
	/** From 0 to 1, average over all difficulties. */
	public final float[] level = new float[Skill.COUNT];
	/** Share of successful attempts lately. */
	public final float[] rate = new float[Skill.COUNT];
	private final float[][] works = new float[Skill.COUNT][STEPS];
	private final int[][] seen = new int[Skill.COUNT][STEPS];

	private float weight(int skill, int k) {
		float[] p = works[skill];
		boolean open = k < 2;
		for (int i = 1; i <= 3 && k - i >= 0; i++) open |= p[k - i] > 0.25F;
		if (!open && p[k] < 0.05F) return 0;
		if (seen[skill][k] < 40) return 0.6F;
		return 4 * p[k] * (1 - p[k]) + 0.07F;
	}

	/** A difficulty from which something can be learned. */
	public synchronized float draw(int skill, Rng rng) {
		float sum = 0;
		for (int k = 0; k < STEPS; k++) sum += weight(skill, k);
		float r = rng.unit() * sum;
		for (int k = 0; k < STEPS; k++) if ((r -= weight(skill, k)) <= 0) return (k + rng.unit()) / STEPS;
		return 0;
	}

	/** How much there is still to gain in this skill, compared with others. */
	public synchronized float need(int skill) {
		return 1.08F - level[skill];
	}

	public synchronized void note(int skill, float at, boolean success) {
		int k = Math.clamp((int) (at * STEPS), 0, STEPS - 1);
		float hit = success ? 1 : 0;
		// The first attempts count more, so that a first impression comes quickly.
		works[skill][k] += (hit - works[skill][k]) * Math.max(0.04F, 1F / (++seen[skill][k] + 1));
		rate[skill] += (hit - rate[skill]) * 0.02F;
		float sum = 0;
		for (float v : works[skill]) sum += v;
		level[skill] = sum / STEPS;
	}

	/** Guesses the details from the averages, after they were read from a file. They correct themselves within seconds. */
	public synchronized void restore() {
		for (int s = 0; s < Skill.COUNT; s++) for (int k = 0; k < STEPS; k++) {
			works[s][k] = k < level[s] * STEPS ? 0.9F : 0;
			seen[s][k] = 0;
		}
	}
}
