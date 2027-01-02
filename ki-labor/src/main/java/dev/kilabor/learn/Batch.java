package dev.kilabor.learn;

/** Experiences of many bots side by side: what they saw, what they did and what came of it. */
public final class Batch {
	public final int slots, steps, obs, heads;
	public final float[] x, logp, reward, value, adv, ret;
	public final int[] act;
	/** 0 goes on, 1 is over, 2 was cut off because the time was up. */
	public final byte[] done;
	/** How far the future counts after this step. Steps of the strategy take different amounts of time. */
	public final float[] gamma;
	/** False for steps of opponents that do not learn. */
	public final boolean[] use;
	/** What the critic thinks of the situation after the last step, or of the one that was cut off. */
	public final float[] tail;
	public final float[] cut;
	/** How much more than usual somebody shall try things out in each situation, or null for everybody the same. */
	public float[] curious;

	public Batch(int slots, int steps, int obs, int heads) {
		this.slots = slots;
		this.steps = steps;
		this.obs = obs;
		this.heads = heads;
		int n = slots * steps;
		x = new float[n * obs];
		act = new int[n * heads];
		logp = new float[n];
		reward = new float[n];
		value = new float[n];
		adv = new float[n];
		ret = new float[n];
		done = new byte[n];
		gamma = new float[n];
		use = new boolean[n];
		tail = new float[slots * obs];
		cut = new float[n];
	}

	public int index(int slot, int step) {
		return slot * steps + step;
	}
}
