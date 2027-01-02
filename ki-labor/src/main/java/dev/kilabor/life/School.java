package dev.kilabor.life;

import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Ppo;
import dev.kilabor.learn.Rng;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** Where they practise: many bots at the same time, each in its own small world, all sharing one brain that starts empty. */
public final class School implements AutoCloseable {
	public static final int WIDTH = 256, STEPS = 64;
	private static final float GAMMA = 0.993F;
	public final Policy policy;
	private final int slots, threads;
	private final Lesson[] lessons;
	private final boolean[] counts;
	private final Rng[] rngs;
	private final Batch batch;
	private final ExecutorService pool;
	private final Rng rng;
	public final Report report;

	public School(Policy policy, Report report, int slots, int threads, long seed) {
		this.policy = policy;
		this.report = report;
		this.slots = slots;
		this.threads = threads;
		lessons = new Lesson[slots];
		counts = new boolean[slots];
		rngs = new Rng[slots];
		rng = new Rng(seed);
		for (int i = 0; i < slots; i++) {
			lessons[i] = new Lesson();
			rngs[i] = new Rng(seed * 1000 + i);
			begin(i);
		}
		batch = new Batch(slots, STEPS, Sight.SIZE, Life.KEYS.length);
		batch.curious = new float[slots * STEPS];
		pool = Executors.newFixedThreadPool(threads, r -> {
			Thread t = new Thread(r, "KI-Labor Training");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY);
			return t;
		});
	}

	public static Policy empty(long seed) {
		return new Policy(Sight.SIZE, WIDTH, WIDTH / 2, Life.KEYS, seed);
	}

	private void begin(int i) {
		Rng r = rngs[i];
		boolean run = report.open(Task.TABLE) && r.chance(0.3);
		Task t = run ? Task.WOOD : report.pick(r);
		float d = report.level(t);
		// Half of the whole runs are the real thing and only those are counted.
		counts[i] = r.chance(run ? 0.5 : 0.7);
		lessons[i].begin(t, run, counts[i] ? run ? 1 : d : d * r.unit(), r);
	}

	/** Collects experience and learns from it once. */
	public Ppo.Report update() {
		AtomicInteger next = new AtomicInteger();
		List<Future<?>> all = new ArrayList<>();
		for (int p = 0; p < threads; p++) all.add(pool.submit(() -> {
			Net.Pass pass = policy.actor.pass();
			for (int s; (s = next.getAndIncrement()) < slots; ) play(s, pass);
		}));
		try {
			for (Future<?> f : all) f.get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		} catch (java.util.concurrent.ExecutionException e) {
			throw new IllegalStateException(e.getCause());
		}
		Ppo.Report r = Ppo.update(policy, List.of(batch), 1, 1024, 0.001F, 0, pool, threads, rng);
		report.steps += r.samples();
		report.updates++;
		return r;
	}

	private void play(int s, Net.Pass pass) {
		Batch b = batch;
		Lesson l = lessons[s];
		for (int t = 0; t < STEPS; t++) {
			int i = b.index(s, t), a = i * b.heads;
			l.see(b.x, i * b.obs);
			b.curious[i] = report.stuck(l.task) ? 8 : 1;
			b.logp[i] = Policy.sample(policy.heads, policy.actor.forward(b.x, i * b.obs, pass), rngs[s], false, b.act, a);
			l.act(b.act, a);
			b.reward[i] = l.reward;
			b.gamma[i] = GAMMA;
			b.use[i] = true;
			b.done[i] = (byte) (!l.over ? 0 : l.late() ? 2 : 1);
			if (l.over) {
				report.note(l, counts[s]);
				begin(s);
			}
		}
		l.see(b.tail, s * b.obs);
	}

	@Override
	public void close() {
		pool.shutdownNow();
	}

	/** How far they have come. Everything here was measured while they practised. */
	public static final class Report {
		public long steps;
		public int updates;
		/** How hard each task is by now, 0 to 1. */
		public final float[] level = new float[Task.COUNT];
		/** Share of attempts at that level that work out, lately. */
		public final float[] rate = new float[Task.COUNT];
		public final boolean[] open = new boolean[Task.COUNT];
		public final long[] tries = new long[Task.COUNT], wins = new long[Task.COUNT];
		/** How many whole runs there were, and how many got past each step. */
		public long runs;
		public final long[] passed = new long[Task.RUN.length];
		/** The same, but only lately. */
		public final float[] lately = new float[Task.RUN.length];
		/** Fewest ticks to each step so far. */
		public final int[] fastest = new int[Task.RUN.length];

		public synchronized boolean open(Task t) {
			int i = t.ordinal();
			return open[i] |= t.after() == null || level[t.after().ordinal()] >= 0.3F;
		}

		public synchronized float level(Task t) {
			return level[t.ordinal()];
		}

		/** Whether nobody has found out yet how that works. Then they try out more. */
		boolean stuck(Task t) {
			int i = t.ordinal();
			return level[i] < 0.1F && rate[i] < 0.4F;
		}

		/** What they still cannot do is practised most. */
		synchronized Task pick(Rng r) {
			float sum = 0;
			float[] w = new float[Task.COUNT];
			for (Task t : Task.ALL) sum += w[t.ordinal()] = open(t) ? 1.15F - Math.min(1, level(t) * (0.5F + rate[t.ordinal()] / 2)) : 0;
			float x = r.unit() * sum;
			for (Task t : Task.ALL) if (w[t.ordinal()] > 0 && (x -= w[t.ordinal()]) <= 0) return t;
			return Task.WALK;
		}

		synchronized void note(Lesson l, boolean counts) {
			if (l.run) {
				if (!counts) return;
				runs++;
				for (int i = 0; i < passed.length; i++) {
					boolean yes = l.when[i] > 0;
					if (yes) {
						passed[i]++;
						if (fastest[i] == 0 || l.when[i] < fastest[i]) fastest[i] = l.when[i];
					}
					lately[i] += ((yes ? 1 : 0) - lately[i]) * 0.005F;
				}
				return;
			}
			int t = l.task.ordinal();
			tries[t]++;
			if (l.won) wins[t]++;
			if (!counts) return;
			rate[t] += ((l.won ? 1 : 0) - rate[t]) * 0.02F;
			if (rate[t] > 0.62F) {
				level[t] = Math.min(1, level[t] + 0.01F);
				if (level[t] < 1) rate[t] -= 0.04F;
			} else if (rate[t] < 0.3F) level[t] = Math.max(0, level[t] - 0.001F);
		}
	}

	public static String line(Report r) {
		StringBuilder b = new StringBuilder();
		for (Task t : Task.ALL) if (r.open(t)) b.append(String.format("%s %.2f/%.0f%%  ", t.name().toLowerCase(), r.level[t.ordinal()], 100 * r.rate[t.ordinal()]));
		b.append("| run ");
		for (float f : r.lately) b.append(String.format("%.0f ", 100 * f));
		return b.toString();
	}
}
