package dev.kilabor.learn;

/** Small and fast random numbers. Every thread and every simulated world has its own. */
public final class Rng {
	private long state;

	public Rng(long seed) {
		state = seed * 0x9E3779B97F4A7C15L ^ 0x5DEECE66DL;
		if (state == 0) state = 1;
		for (int i = 0; i < 4; i++) next();
	}

	public long next() {
		long x = state;
		x ^= x << 13;
		x ^= x >>> 7;
		x ^= x << 17;
		state = x;
		return x * 0x2545F4914F6CDD1DL;
	}

	/** From 0 up to but not including 1. */
	public float unit() {
		return (next() >>> 40) * 0x1p-24F;
	}

	public float range(float from, float to) {
		return from + (to - from) * unit();
	}

	public int below(int bound) {
		return bound <= 1 ? 0 : (int) ((next() >>> 33) * bound >>> 31);
	}

	public boolean chance(double p) {
		return unit() < p;
	}

	public float gauss() {
		double u = Math.max(1e-9, unit());
		return (float) (Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * unit()));
	}
}
