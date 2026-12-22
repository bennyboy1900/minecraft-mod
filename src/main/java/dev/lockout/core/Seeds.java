package dev.lockout.core;

import java.util.Random;
import java.util.SplittableRandom;

public final class Seeds {
	private Seeds() {
	}

	/** java.util.Random gives nearly the same first draw for neighbouring seeds, so seeds are mixed before use. */
	public static Random random(long seed) {
		return new Random(new SplittableRandom(seed).nextLong());
	}
}
