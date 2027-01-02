package dev.kilabor.learn;

/**
 * What a brain consists of: a network that picks actions and one that judges how good a situation is. An action is
 * several choices at once, one per head, like fingers on different keys.
 */
public final class Policy {
	public final int[] heads;
	public final int obs, logits;
	public final Net actor, critic;
	public final Adam actorAdam, criticAdam;
	/** Adjusts itself so that the behaviour changes neither too fast nor too slowly. */
	public float rate = 3e-4F;
	public long samples;
	public int updates;

	public Policy(int obs, int width, int[] heads, long seed) {
		this(obs, width, width, heads, seed);
	}

	/** @param second how wide the second layer of the actor is */
	public Policy(int obs, int width, int second, int[] heads, long seed) {
		this.obs = obs;
		this.heads = heads;
		int sum = 0;
		for (int h : heads) sum += h;
		logits = sum;
		Rng rng = new Rng(seed);
		actor = new Net(obs, width, second, sum).init(rng, 0.01F);
		critic = new Net(obs, width * 3 / 4, width / 2, 1).init(rng, 1);
		actorAdam = new Adam(actor.p.length);
		criticAdam = new Adam(critic.p.length);
	}

	/** Picks one option per head. @return the logarithm of the probability of exactly this choice */
	public static float sample(int[] heads, float[] y, Rng rng, boolean best, int[] act, int at) {
		float log = 0;
		int o = 0;
		for (int h = 0; h < heads.length; h++) {
			int n = heads[h];
			float top = Float.NEGATIVE_INFINITY;
			int arg = 0;
			for (int i = 0; i < n; i++) if (y[o + i] > top) {
				top = y[o + i];
				arg = i;
			}
			double sum = 0;
			for (int i = 0; i < n; i++) sum += Math.exp(y[o + i] - top);
			int pick = arg;
			if (!best) {
				double r = rng.unit() * sum;
				for (int i = 0; i < n; i++) {
					r -= Math.exp(y[o + i] - top);
					if (r <= 0) {
						pick = i;
						break;
					}
				}
			}
			act[at + h] = pick;
			log += (float) (y[o + pick] - top - Math.log(sum));
			o += n;
		}
		return log;
	}
}
