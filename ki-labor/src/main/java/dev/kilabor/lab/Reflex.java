package dev.kilabor.lab;

import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;
import dev.kilabor.sim.Act;
import dev.kilabor.sim.Env;
import dev.kilabor.sim.Senses;
import dev.kilabor.sim.Partner;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/** Lets many bots fight and move at the same time and writes down what they experience. */
public final class Reflex {
	/** One exercise with the bots that take part. */
	public static final class Match {
		public final Env env;
		/** Which bot of the group each fighter is. */
		public final int[] bot;
		/** An old generation that controls everybody outside of team 0, or null if everybody learns. */
		public Rival rival;
		/** Controls everybody outside of team 0 by simple rules. Goes before the old generation. */
		public Partner partner;

		/** Only until the first decision, for exams. */
		public boolean once;
		/** Called when everything is in place. */
		public Runnable started;

		/** Writes down what each bot does, null if nobody wants to know. */
		public Masters.Tape[] tape;
		/** The first bot follows unusual ideas in this match. Only good results of that are learned from. */
		public boolean idea;
		final Whim whim = new Whim(25);

		public Match(Env env, int[] bot) {
			this.env = env;
			this.bot = bot;
		}
	}

	/** @param generation where the network comes from
	 * @param told hears how the group did, 1 for a victory, half of it for a draw */
	public record Rival(int generation, Net net, java.util.function.Consumer<Float> told) {
		public Rival(int generation, Net net) {
			this(generation, net, null);
		}
	}

	public final List<Match> matches = new ArrayList<>();
	private final Rng[] rngs;
	private final int slots;
	private final int[] first;
	/** Called before a match starts, to choose the opponent. */
	public java.util.function.Consumer<Match> draw = m -> {
	};

	public Reflex(List<Match> matches, long seed) {
		this.matches.addAll(matches);
		rngs = new Rng[matches.size()];
		first = new int[matches.size()];
		int n = 0;
		for (int i = 0; i < rngs.length; i++) {
			rngs[i] = new Rng(seed + i * 7919L);
			first[i] = n;
			n += matches.get(i).bot.length;
		}
		slots = n;
	}

	public int slots() {
		return slots;
	}

	/** @param best always take the best action, for exams */
	public Batch collect(Policy policy, int steps, float gamma, boolean best, ExecutorService pool, int threads) {
		Batch b = new Batch(slots, steps, Senses.SIZE, Act.HEADS.length);
		List<Future<?>> all = new ArrayList<>();
		var next = new java.util.concurrent.atomic.AtomicInteger();
		for (int p = 0; p < threads; p++) {
			all.add(pool.submit(() -> {
				Net.Pass pass = policy.actor.pass();
				float[] scratch = new float[Senses.SIZE];
				int[] act = new int[Act.HEADS.length];
				for (int i; (i = next.getAndIncrement()) < matches.size(); ) play(policy, matches.get(i), first[i], rngs[i], b, steps, gamma, best, pass, scratch, act);
			}));
		}
		try {
			for (Future<?> f : all) f.get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		} catch (java.util.concurrent.ExecutionException e) {
			throw new IllegalStateException(e.getCause());
		}
		return b;
	}

	private void play(Policy policy, Match m, int first, Rng rng, Batch b, int steps, float gamma, boolean best, Net.Pass pass, float[] scratch, int[] act) {
		Env env = m.env;
		int n = env.bots.length;
		for (int t = 0; t < steps; t++) {
			if (env.over) {
				if (m.once && env.tick > 0) return;
				draw.accept(m);
				env.reset();
				if (m.started != null) m.started.run();
			}
			for (int i = 0; i < n; i++) {
				if (!env.active[i]) continue;
				int k = b.index(first + i, t);
				boolean learns = m.rival == null && m.partner == null || env.bots[i].team == 0;
				if (learns) {
					Senses.fill(b.x, k * b.obs, env.bots[i], env.arena, env.goals[i]);
					float[] y = policy.actor.forward(b.x, k * b.obs, pass);
					boolean odd = m.idea && i == 0;
					if (odd) m.whim.bend(y, Act.HEADS, rng);
					b.logp[k] = Policy.sample(Act.HEADS, y, rng, best, b.act, k * b.heads);
					b.use[k] = !odd;
					if (m.tape != null) m.tape[i].note(b.x, k * b.obs, b.act, k * b.heads);
					b.gamma[k] = gamma;
					Act.apply(env.bots[i], b.act, k * b.heads);
				} else if (m.partner != null) {
					m.partner.act(env.arena, env.bots[i], env instanceof dev.kilabor.sim.DuelEnv d ? d.nearest(env.bots[i]) : null, act);
					Act.apply(env.bots[i], act, 0);
				} else {
					Senses.fill(scratch, 0, env.bots[i], env.arena, env.goals[i]);
					Policy.sample(Act.HEADS, m.rival.net.forward(scratch, 0, pass), rng, best, act, 0);
					Act.apply(env.bots[i], act, 0);
				}
			}
			env.step();
			for (int i = 0; i < n; i++) {
				int k = b.index(first + i, t);
				b.reward[k] = env.reward[i];
				b.done[k] = env.done[i];
			}
		}
		for (int i = 0; i < n; i++) if (env.active[i] && !env.over) Senses.fill(b.tail, (first + i) * b.obs, env.bots[i], env.arena, env.goals[i]);
	}
}
