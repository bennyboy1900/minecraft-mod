package dev.kilabor.lab;

import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.MacroSim;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/** Lets many bots live through whole games in fast motion and writes down what they experience. */
public final class Planning {
	public static final class World {
		private final MacroSim sim;
		private final int[] bot;
		/** Like in {@link Reflex.Match}. */
		public Masters.Tape[] tape;
		public boolean idea;
		final Whim whim = new Whim(4);

		public World(MacroSim sim, int[] bot) {
			this.sim = sim;
			this.bot = bot;
		}

		public MacroSim sim() {
			return sim;
		}

		public int[] bot() {
			return bot;
		}
	}

	private final List<World> worlds;
	private final Rng[] rngs;
	private final int[] first;
	private final int slots;
	/** Whether curiosity may interfere, see {@link dev.kilabor.macro.Lore#urge}. Not in exams. */
	public boolean curious;
	/** Called before a world starts again. */
	public java.util.function.Consumer<World> prepare = w -> {
	};

	public Planning(List<World> worlds, long seed) {
		this.worlds = List.copyOf(worlds);
		rngs = new Rng[worlds.size()];
		first = new int[worlds.size()];
		int n = 0;
		for (int i = 0; i < rngs.length; i++) {
			rngs[i] = new Rng(seed + i * 6271L);
			first[i] = n;
			n += worlds.get(i).bot.length;
		}
		slots = n;
	}

	public int slots() {
		return slots;
	}

	public Batch collect(Policy policy, int steps, float gamma, boolean best, ExecutorService pool, int threads) {
		Batch b = new Batch(slots, steps, MacroSim.OBS, 1);
		List<Future<?>> all = new ArrayList<>();
		var next = new java.util.concurrent.atomic.AtomicInteger();
		for (int p = 0; p < threads; p++) {
			all.add(pool.submit(() -> {
				Net.Pass pass = policy.actor.pass();
				for (int i; (i = next.getAndIncrement()) < rngs.length; ) play(policy, worlds.get(i), first[i], rngs[i], b, steps, gamma, best, pass);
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

	private static float likely(float[] y, int which) {
		float top = Float.NEGATIVE_INFINITY;
		for (int i = 0; i < Deed.COUNT; i++) top = Math.max(top, y[i]);
		double sum = 0;
		for (int i = 0; i < Deed.COUNT; i++) sum += Math.exp(y[i] - top);
		return (float) (y[which] - top - Math.log(sum));
	}

	private void play(Policy policy, World w, int first, Rng rng, Batch b, int steps, float gamma, boolean best, Net.Pass pass) {
		MacroSim sim = w.sim;
		int n = sim.bots.length;
		for (int t = 0; t < steps; t++) {
			if (sim.over) {
				prepare.accept(w);
				sim.reset();
			}
			for (int i = 0; i < n; i++) if (sim.active[i]) {
				int k = b.index(first + i, t);
				sim.bots[i].observe(b.x, k * b.obs);
				float[] y = policy.actor.forward(b.x, k * b.obs, pass);
				boolean odd = w.idea && i == 0;
				if (odd) w.whim.bend(y, MacroSim.HEADS, rng);
				b.logp[k] = Policy.sample(MacroSim.HEADS, y, rng, best, b.act, k);
				b.use[k] = !odd;
				Deed urge = !curious ? null : sim.lore.urge(sim.bots[i], rng);
				if (urge != null) {
					// Not its own decision, so there is nothing to learn from it for that decision.
					b.act[k] = urge.ordinal();
					b.use[k] = false;
				} else if (curious && !odd) {
					Deed rare = sim.rare(i, rng);
					if (rare != null) {
						// This one it does learn from. It may be good, only nobody would ever notice.
						b.act[k] = rare.ordinal();
						b.logp[k] = likely(y, rare.ordinal());
					}
				}
				if (w.tape != null) w.tape[i].note(b.x, k * b.obs, b.act, k);
				b.gamma[k] = gamma;
			}
			sim.step(b.act, b.index(first, t), steps);
			for (int i = 0; i < n; i++) {
				int k = b.index(first + i, t);
				b.reward[k] = sim.reward[i];
				b.done[k] = sim.done[i];
			}
		}
		for (int i = 0; i < n; i++) if (sim.active[i] && !sim.over) sim.bots[i].observe(b.tail, (first + i) * b.obs);
	}
}
