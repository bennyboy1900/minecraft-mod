package dev.kilabor.learn;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** Proximal Policy Optimization: actions that turned out better than expected become more likely, in small safe steps. */
public final class Ppo {
	private static final float CLIP = 0.2F, LAMBDA = 0.95F, TARGET_KL = 0.012F;

	public record Report(float loss, float valueLoss, float entropy, float kl, int samples) {
	}

	/** Situations in which somebody did well, and what was done. */
	public record Examples(float[] x, int[] act, int count) {
	}

	/** Knows what a situation looks like in a mirror. */
	public interface Mirror {
		void senses(float[] x, int at, float[] to);

		int act(int head, int option);
	}

	private static final class Work {
		final float[][] scratch;
		final Net.Pass[] actor = new Net.Pass[Net.TOGETHER], critic = new Net.Pass[Net.TOGETHER];
		final Net.Slopes ga, gc;
		final float[] dy;
		final float[] dv = new float[1];
		double loss, valueLoss, entropy, kl;

		Work(Policy p) {
			for (int i = 0; i < Net.TOGETHER; i++) {
				actor[i] = p.actor.pass();
				critic[i] = p.critic.pass();
			}
			ga = p.actor.slopes();
			gc = p.critic.slopes();
			dy = new float[p.logits];
			scratch = new float[Net.TOGETHER][p.obs];
		}
	}

	private Ppo() {
	}

	private static void run(ExecutorService pool, int parts, java.util.function.IntConsumer job) {
		List<Future<?>> all = new ArrayList<>();
		for (int i = 0; i < parts; i++) {
			int part = i;
			all.add(pool.submit(() -> job.accept(part)));
		}
		try {
			for (Future<?> f : all) f.get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		} catch (ExecutionException e) {
			throw new IllegalStateException(e.getCause());
		}
	}

	/** @param fixed keeps the learning rate where it is if above 0 */
	public static Report update(Policy policy, List<Batch> batches, int epochs, int mini, float entropy, float fixed, ExecutorService pool, int threads, Rng rng) {
		return update(policy, batches, epochs, mini, entropy, fixed, null, 0, null, pool, threads, rng);
	}

	/** @param examples good attempts to learn from besides the own experiences, can be null
	 * @param example how much they count
	 * @param mirror if every experience counts for the other side as well, null if there are no sides */
	public static Report update(Policy policy, List<Batch> batches, int epochs, int mini, float entropy, float fixed, Examples examples, float example, Mirror mirror, ExecutorService pool, int threads, Rng rng) {
		Work[] work = new Work[threads];
		for (int i = 0; i < threads; i++) work[i] = new Work(policy);
		float[] ga = new float[policy.actor.p.length], gc = new float[policy.critic.p.length];
		// Judge every situation and work out how much better than expected each action was.
		int total = 0;
		for (Batch b : batches) {
			b.flip = mirror == null ? null : new float[b.use.length];
			AtomicInteger next = new AtomicInteger();
			run(pool, threads, part -> {
				Work w = work[part];
				for (int s; (s = next.getAndIncrement()) < b.slots; ) {
					advantage(policy, b, s, w);
					if (mirror != null) flip(policy, b, s, w, mirror);
				}
			});
			for (boolean u : b.use) if (u) total++;
		}
		if (total < 64) return new Report(0, 0, 0, 0, 0);
		int[] list = new int[total * 2];
		int k = 0;
		double mean = 0, square = 0;
		for (int bi = 0; bi < batches.size(); bi++) {
			Batch b = batches.get(bi);
			for (int i = 0; i < b.use.length; i++) if (b.use[i]) {
				list[k++] = bi;
				list[k++] = i;
				mean += b.adv[i];
				square += (double) b.adv[i] * b.adv[i];
			}
		}
		mean /= total;
		float m = (float) mean, sd = (float) Math.sqrt(Math.max(1e-8, square / total - mean * mean)) + 1e-6F;
		double loss = 0, valueLoss = 0, ent = 0, kl = 0;
		int seen = 0;
		for (int e = 0; e < epochs; e++) {
			int turn = e;
			for (int i = total - 1; i > 0; i--) {
				int j = rng.below(i + 1), a = list[2 * i], c = list[2 * i + 1];
				list[2 * i] = list[2 * j];
				list[2 * i + 1] = list[2 * j + 1];
				list[2 * j] = a;
				list[2 * j + 1] = c;
			}
			for (int from = 0; from + Math.min(mini, total) <= total; from += mini) {
				int start = from, count = Math.min(mini, total - from);
				AtomicInteger next = new AtomicInteger(), copy = new AtomicInteger();
				int more = examples == null ? 0 : count / 8, first = examples == null ? 0 : rng.below(examples.count);
				run(pool, threads, part -> {
					Work w = work[part];
					w.ga.clear();
					w.gc.clear();
					w.loss = w.valueLoss = w.entropy = w.kl = 0;
					// Whoever is done first takes the next piece, so that nobody waits for a busy core.
					for (int i; (i = start + next.getAndAdd(Net.TOGETHER)) + Net.TOGETHER <= start + count; ) {
						for (int j = 0; j < Net.TOGETHER; j++) sample(policy, batches.get(list[2 * (i + j)]), list[2 * (i + j) + 1], w, j, m, sd, entropy, 1F / count, (list[2 * (i + j) + 1] + turn) % 2 == 0 ? null : mirror);
						policy.actor.gather(w.actor, w.ga);
						policy.critic.gather(w.critic, w.gc);
					}
					for (int i; (i = copy.getAndAdd(Net.TOGETHER)) + Net.TOGETHER <= more; ) {
						for (int j = 0; j < Net.TOGETHER; j++) copy(policy, examples, (first + i + j) % examples.count, w, j, example / more, (i + j + turn) % 2 == 0 ? null : mirror);
						policy.actor.gather(w.actor, w.ga);
					}
				});
				java.util.Arrays.fill(ga, 0);
				java.util.Arrays.fill(gc, 0);
				double now = 0;
				for (Work w : work) {
					w.ga.to(ga);
					w.gc.to(gc);
					loss += w.loss;
					valueLoss += w.valueLoss;
					ent += w.entropy;
					now += w.kl;
				}
				kl += now;
				seen += count;
				now /= count;
				if (fixed > 0) policy.rate = fixed;
				else if (now > TARGET_KL * 2) policy.rate = Math.max(2e-5F, policy.rate / 1.4F);
				else if (now < TARGET_KL / 2) policy.rate = Math.min(1.5e-3F, policy.rate * 1.15F);
				policy.actorAdam.step(policy.actor, ga, policy.rate, 0.5F);
				policy.criticAdam.step(policy.critic, gc, Math.max(3e-4F, policy.rate), 1);
			}
		}
		policy.samples += total;
		policy.updates++;
		return new Report((float) (loss / seen), (float) (valueLoss / seen), (float) (ent / seen), (float) (kl / seen), total);
	}

	private static void advantage(Policy policy, Batch b, int s, Work w) {
		for (int t = 0; t < b.steps; t++) {
			int i = b.index(s, t);
			if (b.use[i]) b.value[i] = policy.critic.forward(b.x, i * b.obs, w.critic[0])[0];
		}
		float next = policy.critic.forward(b.tail, s * b.obs, w.critic[0])[0], gae = 0;
		for (int t = b.steps - 1; t >= 0; t--) {
			int i = b.index(s, t);
			if (!b.use[i]) {
				gae = 0;
				next = 0;
				continue;
			}
			float after = b.done[i] == 1 ? 0 : b.done[i] == 2 ? b.value[i] : next;
			float delta = b.reward[i] + b.gamma[i] * after - b.value[i];
			gae = delta + (b.done[i] != 0 ? 0 : b.gamma[i] * LAMBDA * gae);
			b.adv[i] = gae;
			b.ret[i] = gae + b.value[i];
			next = b.value[i];
		}
	}

	/** How likely the same would have been the other way round. */
	private static void flip(Policy policy, Batch b, int s, Work w, Mirror mirror) {
		float[] x = w.scratch[0];
		int[] heads = policy.heads;
		for (int t = 0; t < b.steps; t++) {
			int i = b.index(s, t);
			if (!b.use[i]) continue;
			mirror.senses(b.x, i * b.obs, x);
			float[] y = policy.actor.forward(x, 0, w.actor[0]);
			float log = 0;
			int o = 0;
			for (int h = 0; h < heads.length; h++) {
				float top = Float.NEGATIVE_INFINITY;
				for (int j = 0; j < heads[h]; j++) top = Math.max(top, y[o + j]);
				double sum = 0;
				for (int j = 0; j < heads[h]; j++) sum += Math.exp(y[o + j] - top);
				log += (float) (y[o + mirror.act(h, b.act[i * heads.length + h])] - top - Math.log(sum));
				o += heads[h];
			}
			b.flip[i] = log;
		}
	}

	/** Makes what was done in a good attempt a little more likely. */
	private static void copy(Policy policy, Examples e, int i, Work w, int k, float weight, Mirror mirror) {
		if (mirror != null) mirror.senses(e.x, i * policy.obs, w.scratch[k]);
		float[] y = mirror == null ? policy.actor.forward(e.x, i * policy.obs, w.actor[k]) : policy.actor.forward(w.scratch[k], 0, w.actor[k]), dy = w.dy;
		int[] heads = policy.heads;
		int o = 0;
		for (int h = 0; h < heads.length; h++) {
			int n = heads[h], a = side(mirror, h, e.act[i * heads.length + h]);
			float top = Float.NEGATIVE_INFINITY;
			for (int j = 0; j < n; j++) top = Math.max(top, y[o + j]);
			double sum = 0;
			for (int j = 0; j < n; j++) sum += Math.exp(y[o + j] - top);
			for (int j = 0; j < n; j++) dy[o + j] = weight * ((float) (Math.exp(y[o + j] - top) / sum) - (j == a ? 1 : 0));
			o += n;
		}
		policy.actor.backward(w.actor[k], dy);
	}

	private static int side(Mirror mirror, int head, int option) {
		return mirror == null ? option : mirror.act(head, option);
	}

	private static void sample(Policy policy, Batch b, int i, Work w, int k, float mean, float sd, float entropy, float weight, Mirror mirror) {
		float[] x = b.x;
		int at = i * b.obs;
		if (mirror != null) {
			mirror.senses(x, at, w.scratch[k]);
			x = w.scratch[k];
			at = 0;
		}
		float[] y = policy.actor.forward(x, at, w.actor[k]), dy = w.dy;
		int[] heads = policy.heads;
		float log = 0;
		double ent = 0;
		int o = 0;
		// dy holds the probabilities for a moment.
		for (int h = 0; h < heads.length; h++) {
			int n = heads[h];
			float top = Float.NEGATIVE_INFINITY;
			for (int j = 0; j < n; j++) top = Math.max(top, y[o + j]);
			double sum = 0;
			for (int j = 0; j < n; j++) {
				double e = Math.exp(y[o + j] - top);
				dy[o + j] = (float) e;
				sum += e;
			}
			for (int j = 0; j < n; j++) dy[o + j] /= (float) sum;
			log += (float) (y[o + side(mirror, h, b.act[i * heads.length + h])] - top - Math.log(sum));
			o += n;
		}
		float diff = Math.clamp(log - (mirror == null ? b.logp[i] : b.flip[i]), -10, 10), ratio = (float) Math.exp(diff), adv = (b.adv[i] - mean) / sd;
		boolean flat = adv > 0 ? ratio > 1 + CLIP : ratio < 1 - CLIP;
		float push = flat ? 0 : -adv * ratio * weight;
		o = 0;
		for (int h = 0; h < heads.length; h++) {
			int n = heads[h], a = side(mirror, h, b.act[i * heads.length + h]);
			double hh = 0;
			for (int j = 0; j < n; j++) hh -= dy[o + j] * Math.log(dy[o + j] + 1e-9);
			ent += hh;
			for (int j = 0; j < n; j++) {
				float p = dy[o + j];
				float g = push * ((j == a ? 1 : 0) - p);
				// The slope of the entropy keeps the bot curious.
				g += entropy * weight * p * (float) (Math.log(p + 1e-9) + hh);
				dy[o + j] = g;
			}
			o += n;
		}
		policy.actor.backward(w.actor[k], dy);
		float v = policy.critic.forward(x, at, w.critic[k])[0], miss = v - b.ret[i];
		w.dv[0] = Math.clamp(miss, -5, 5) * weight;
		policy.critic.backward(w.critic[k], w.dv);
		w.loss += -Math.min(ratio * adv, Math.clamp(ratio, 1 - CLIP, 1 + CLIP) * adv);
		w.valueLoss += 0.5 * miss * miss;
		w.entropy += ent;
		w.kl += ratio - 1 - diff;
	}
}
