package dev.kilabor.lab;

import dev.kilabor.learn.Rng;

/**
 * An unusual idea: for a moment the bot is drawn to something it would rarely do on its own. Chance alone presses a
 * different key every time and never gets anywhere, but an idea lasts long enough to lead to something new.
 */
public final class Whim {
	private final int longest;
	private int head, option, left;
	private float pull;

	/** @param longest how many decisions an idea lasts at most */
	public Whim(int longest) {
		this.longest = longest;
	}

	/** Changes what the network suggests. */
	public void bend(float[] y, int[] heads, Rng rng) {
		if (--left < 0) {
			left = 1 + rng.below(longest);
			head = rng.below(heads.length);
			option = rng.below(heads[head]);
			// Now and then nothing special for a while.
			pull = rng.chance(0.3) ? 0 : rng.range(1.5F, 5);
		}
		int at = option;
		for (int i = 0; i < head; i++) at += heads[i];
		y[at] += pull;
	}
}
