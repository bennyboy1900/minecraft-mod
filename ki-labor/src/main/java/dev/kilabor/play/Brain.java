package dev.kilabor.play;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What the training has learned. Every part of a run is timed on its own, and for every choice there is an estimate of
 * how many minutes it costs or saves there, and of how sure that is. A bad night in the nether says nothing against a
 * good start, and one lucky run proves nothing yet: that is why this gets somewhere with a few dozen runs, when
 * copying the winner of every race would mostly copy luck.
 * <p>
 * For those who want to know: Bayesian linear regression with one weight for every value of every gene, one model for
 * each leg, and Thompson sampling to decide what is tried next.
 */
public final class Brain {
	/** One leg of one run. */
	public static final class Sample {
		int leg;
		int[] pick;
		/** Minutes. */
		float cost;
		/** Got through. */
		boolean done;

		Sample() {
		}

		Sample(Leg leg, int[] pick, float cost, boolean done) {
			this.leg = leg.ordinal();
			this.pick = pick.clone();
			this.cost = cost;
			this.done = done;
		}
	}

	/** Mostly a choice costs or saves a minute or two, and hardly ever five. */
	private static final double PRIOR = 2.2;
	private static final int KEPT = 3000;

	/** What is known about one leg. */
	private static final class Model {
		/** For each weight its gene and value. The first one is the time it takes anyway. */
		final int[][] at = new int[Gene.COUNT][];
		int size = 1, n;
		double[] mean;
		/** Lower triangle with L times L turned around = what is not known yet. */
		double[][] spread;
		double noise = 4;
	}

	private final List<Sample> samples;
	/** What others have found out before. */
	private List<Sample> given = List.of();
	private Model[] models;

	Brain(List<Sample> samples) {
		this.samples = samples;
	}

	synchronized void given(List<Sample> all) {
		given = all;
		models = null;
	}

	synchronized void add(List<Sample> more) {
		samples.addAll(more);
		while (samples.size() > KEPT) samples.removeFirst();
		models = null;
	}

	/** Cuts a run into its legs. One he was still on when the time was up counts as well, as long as that says something. */
	static List<Sample> cut(Run r, Drill drill) {
		List<Sample> all = new ArrayList<>();
		int from = 0;
		for (Leg l : Leg.values()) {
			if (drill != null && l.ordinal() < drill.first.ordinal()) continue;
			if (drill != null && l.ordinal() > drill.last.ordinal()) break;
			int to = l.end(r.at);
			if (to >= 0) {
				// Going on after a death is a favour. It must not look like a good idea to die.
				float lost = r.falls == null ? 0 : r.falls[l.ordinal()] * Run.LOST / 1200F;
				all.add(new Sample(l, r.genes.pick, Math.min(l.most * 1.2F, Math.max(0, to - from) / 1200F + lost), true));
				from = Math.max(from, to);
				continue;
			}
			float spent = (r.ticks - from) / 1200F;
			// A minute or two at the end of the time say nothing about him.
			if (spent > l.most * 0.6F) all.add(new Sample(l, r.genes.pick, fail(l, r.reach), false));
			break;
		}
		return all;
	}

	/** Not getting through is worse than being slow, but somebody who had nearly all of it was on a better way than somebody with empty hands. */
	static float fail(Leg l, float reach) {
		// It costs more than the time of that part: everything before it was for nothing, too.
		return l.most * (1.7F - reach);
	}

	private Model[] models() {
		if (models != null) return models;
		Model[] m = new Model[Leg.COUNT];
		for (Leg l : Leg.values()) m[l.ordinal()] = learn(l);
		return models = m;
	}

	private Model learn(Leg leg) {
		Model m = new Model();
		for (Gene g : Gene.values()) if (g.matters(leg)) {
			m.at[g.ordinal()] = new int[g.size()];
			for (int v = 0; v < g.size(); v++) m.at[g.ordinal()][v] = m.size++;
		}
		List<Sample> own = java.util.stream.Stream.concat(given.stream(), samples.stream()).filter(s -> s.leg == leg.ordinal()).toList();
		m.n = own.size();
		// How much two runs with the very same choices differ. Starts as a guess and is measured with the second look.
		for (int round = 0; round < 3; round++) {
			double[][] a = new double[m.size][m.size];
			double[] b = new double[m.size];
			a[0][0] = 1.0 / (leg.most * leg.most);
			b[0] = a[0][0] * leg.most * 0.6;
			for (int i = 1; i < m.size; i++) a[i][i] = 1 / (PRIOR * PRIOR);
			// The one thing he believes before he has tried it: without armour the fortress is no fun. In the test runs four of five who died there wore none.
			// Enough good runs without it, and he changes his mind.
			if (leg == Leg.NETHER) for (int v = 0; v < 2; v++) {
				int i = m.at[Gene.MAIL.ordinal()][v];
				b[i] += a[i][i] * (12 - 5 * v);
			}
			double w = 1 / (m.noise * m.noise);
			for (Sample s : own) {
				int[] on = active(m, s.pick);
				for (int i : on) {
					b[i] += w * s.cost;
					for (int k : on) a[i][k] += w;
				}
			}
			double[][] inverse = invert(a);
			m.mean = new double[m.size];
			for (int i = 0; i < m.size; i++) for (int k = 0; k < m.size; k++) m.mean[i] += inverse[i][k] * b[k];
			m.spread = cholesky(inverse);
			double sum = 16 * 3;
			for (Sample s : own) {
				double off = s.cost;
				for (int i : active(m, s.pick)) off -= m.mean[i];
				sum += off * off;
			}
			m.noise = Math.clamp(Math.sqrt(sum / (own.size() + 3)), 0.5, leg.most / 2.0);
		}
		return m;
	}

	private static int[] active(Model m, int[] pick) {
		int n = 1;
		for (int[] g : m.at) if (g != null) n++;
		int[] on = new int[n];
		int k = 1;
		for (int g = 0; g < m.at.length; g++) if (m.at[g] != null) on[k++] = m.at[g][g < pick.length ? Math.clamp(pick[g], 0, m.at[g].length - 1) : 0];
		return on;
	}

	/** What the next one should try: for every choice one of the values that could still be the best. */
	synchronized Genes dare(Random r) {
		double[][] w = new double[Leg.COUNT][];
		Model[] all = models();
		for (int l = 0; l < w.length; l++) {
			Model m = all[l];
			double[] z = new double[m.size];
			for (int i = 0; i < z.length; i++) z[i] = r.nextGaussian();
			w[l] = m.mean.clone();
			for (int i = 0; i < z.length; i++) for (int k = 0; k <= i; k++) w[l][i] += m.spread[i][k] * z[k];
		}
		return choose(w);
	}

	/** The best there is as far as anybody knows. */
	public synchronized Genes best() {
		double[][] w = new double[Leg.COUNT][];
		for (int l = 0; l < w.length; l++) w[l] = models()[l].mean;
		return choose(w);
	}

	private Genes choose(double[][] w) {
		Genes g = new Genes();
		for (Gene k : Gene.values()) {
			double least = 1e9;
			for (int v = 0; v < k.size(); v++) {
				// Where nobody knows anything yet, the way most people do it.
				double sum = v == k.usual ? -0.05 : 0;
				for (int l = 0; l < w.length; l++) if (models()[l].at[k.ordinal()] != null) sum += w[l][models()[l].at[k.ordinal()][v]];
				if (sum >= least) continue;
				least = sum;
				g.pick[k.ordinal()] = v;
			}
		}
		return g;
	}

	// ------------------------------------------------------------------ for the screens

	/** @param value the choice, @param minutes how much longer the whole run takes than with the best one, @param tries how often it has been tried, @param sure 0 to 1 */
	public record Insight(Gene gene, int best, float[] minutes, int[] tries, float sure) {
	}

	/** What has been found out about one choice. */
	public synchronized Insight insight(Gene g) {
		float[] minutes = new float[g.size()];
		int[] tries = new int[g.size()];
		for (Sample s : java.util.stream.Stream.concat(given.stream(), samples.stream()).toList()) if (g.matters(Leg.values()[s.leg])) tries[g.ordinal() < s.pick.length ? Math.clamp(s.pick[g.ordinal()], 0, g.size() - 1) : 0]++;
		double[] var = new double[g.size()];
		for (int v = 0; v < g.size(); v++) for (Model m : models()) if (m.at[g.ordinal()] != null) {
			int i = m.at[g.ordinal()][v];
			minutes[v] += (float) m.mean[i];
			for (int k = 0; k <= i; k++) var[v] += m.spread[i][k] * m.spread[i][k];
		}
		int best = 0;
		for (int v = 1; v < minutes.length; v++) if (minutes[v] < minutes[best]) best = v;
		float low = minutes[best];
		// How likely it is that none of the others is better after all.
		float sure = 1;
		for (int v = 0; v < minutes.length; v++) {
			minutes[v] -= low;
			if (v != best) sure *= (float) normal(minutes[v] / Math.sqrt(var[v] + var[best]));
		}
		return new Insight(g, best, minutes, tries, sure);
	}

	/** Minutes it would take him from the start to the dragon, every leg as it is known by now. Without data for a leg there is no number. */
	public synchronized float expected(Leg leg, Genes g) {
		Model m = models()[leg.ordinal()];
		if (m.n < 2) return -1;
		double sum = 0;
		for (int i : active(m, g.pick)) sum += m.mean[i];
		return (float) Math.clamp(sum, 0.3, leg.most);
	}

	public synchronized int samples(Leg leg) {
		return models()[leg.ordinal()].n;
	}

	public synchronized int samples() {
		return given.size() + samples.size();
	}

	// ------------------------------------------------------------------ numbers

	private static double normal(double x) {
		return 1 / (1 + Math.exp(-1.702 * x));
	}

	private static double[][] cholesky(double[][] a) {
		int n = a.length;
		double[][] l = new double[n][n];
		for (int i = 0; i < n; i++) for (int k = 0; k <= i; k++) {
			double s = a[i][k];
			for (int j = 0; j < k; j++) s -= l[i][j] * l[k][j];
			l[i][k] = i == k ? Math.sqrt(Math.max(1e-12, s)) : s / l[k][k];
		}
		return l;
	}

	private static double[][] invert(double[][] a) {
		int n = a.length;
		double[][] l = cholesky(a), inv = new double[n][n];
		for (int c = 0; c < n; c++) {
			double[] y = new double[n];
			for (int i = 0; i < n; i++) {
				double s = i == c ? 1 : 0;
				for (int k = 0; k < i; k++) s -= l[i][k] * y[k];
				y[i] = s / l[i][i];
			}
			for (int i = n - 1; i >= 0; i--) {
				double s = y[i];
				for (int k = i + 1; k < n; k++) s -= l[k][i] * inv[k][c];
				inv[i][c] = s / l[i][i];
			}
		}
		return inv;
	}
}
