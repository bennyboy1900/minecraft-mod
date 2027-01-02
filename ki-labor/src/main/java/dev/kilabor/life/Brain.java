package dev.kilabor.life;

import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;

/** What one generation has learned, ready to play. */
public record Brain(int generation, Net net) {
	/** Looks through the eyes of a bot and decides which keys to press. */
	public void decide(float[] seen, Net.Pass pass, Rng r, int[] keys) {
		Policy.sample(Life.KEYS, net.forward(seen, 0, pass), r, false, keys, 0);
	}
}
