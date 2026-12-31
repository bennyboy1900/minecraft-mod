package dev.kilabor.learn;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/** Proximal Policy Optimization: actions that turned out better than expected become more likely, in small safe steps. */
public final class Ppo {
	private static final float CLIP = 0.2F, LAMBDA = 0.95F, TARGET_KL = 0.012F;

	public record Report(float loss, float valueLoss, float entropy, float kl, int samples) {
	}

	private static final class Work {
		final Net.Pass[] actor = new Net.Pass[4], critic = new Net.Pass[4];
		final float[] ga, gc, dy;
		final float[] dv = new float[1];
		double loss, valueLoss, entropy, kl;

		Work(Policy p) {
			for (int i = 0; i < 4; i++) {
				actor[i] = p.actor.pass();
				critic[i] = p.critic.pass();
			}
			ga = new float[p.actor.p.length];
			gc = new float[p.critic.p.length];
			dy = new float[p.logits];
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
		Work[] work = new Work[threads];
		for (int i = 0; i < threads; i++) work[i] = new Work(policy);
		// Judge every situation and work out how much better than expected each action was.
		int total = 0;
		for (Batch b : batches) {
			run(pool, threads, part -> {
				Work w = work[part];
				for (int s = part; s < b.slots; s += threads) advantage(policy, b, s, w);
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
			for (int i = total - 1; i > 0; i--) {
				int j = rng.below(i + 1), a = list[2 * i], c = list[2 * i + 1];
				list[2 * i] = list[2 * j];
				list[2 * i + 1] = list[2 * j + 1];
				list[2 * j] = a;
				list[2 * j + 1] = c;
			}
			for (int from = 0; from + Math.min(mini, total) <= total; from += mini) {
				int start = from, count = Math.min(mini, total - from);
				run(pool, threads, part -> {
					Work w = work[part];
					java.util.Arrays.fill(w.ga, 0);
					java.util.Arrays.fill(w.gc, 0);
					w.loss = w.valueLoss = w.entropy = w.kl = 0;
					for (int i = start + part * 4; i + 3 < start + count; i += threads * 4) {
						for (int j = 0; j < 4; j++) sample(policy, batches.get(list[2 * (i + j)]), list[2 * (i + j) + 1], w, j, m, sd, entropy, 1F / count);
						policy.actor.gather(w.actor, w.ga);
						policy.critic.gather(w.critic, w.gc);
					}
				});
				for (int i = 1; i < threads; i++) {
					float[] a = work[0].ga, b = work[i].ga, c = work[0].gc, d = work[i].gc;
					for (int j = 0; j < a.length; j++) a[j] += b[j];
					for (int j = 0; j < c.length; j++) c[j] += d[j];
				}
				double now = 0;
				for (Work w : work) {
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
				policy.actorAdam.step(policy.actor, work[0].ga, policy.rate, 0.5F);
				policy.criticAdam.step(policy.critic, work[0].gc, Math.max(3e-4F, policy.rate), 1);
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

	private static void sample(Policy policy, Batch b, int i, Work w, int k, float mean, float sd, float entropy, float weight) {
		float[] y = policy.actor.forward(b.x, i * b.obs, w.actor[k]), dy = w.dy;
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
			log += (float) (y[o + b.act[i * heads.length + h]] - top - Math.log(sum));
			o += n;
		}
		float diff = Math.clamp(log - b.logp[i], -10, 10), ratio = (float) Math.exp(diff), adv = (b.adv[i] - mean) / sd;
		boolean flat = adv > 0 ? ratio > 1 + CLIP : ratio < 1 - CLIP;
		float push = flat ? 0 : -adv * ratio * weight;
		o = 0;
		for (int h = 0; h < heads.length; h++) {
			int n = heads[h], a = b.act[i * heads.length + h];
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
		float v = policy.critic.forward(b.x, i * b.obs, w.critic[k])[0], miss = v - b.ret[i];
		w.dv[0] = Math.clamp(miss, -5, 5) * weight;
		policy.critic.backward(w.critic[k], w.dv);
		w.loss += -Math.min(ratio * adv, Math.clamp(ratio, 1 - CLIP, 1 + CLIP) * adv);
		w.valueLoss += 0.5 * miss * miss;
		w.entropy += ent;
		w.kl += ratio - 1 - diff;
	}
}
