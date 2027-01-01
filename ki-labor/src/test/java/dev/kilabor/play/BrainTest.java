package dev.kilabor.play;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Both ways of learning on the same made-up game, where the truth is known: what every choice really costs in every
 * leg, with as much luck in it as in real runs. Both get the same time on the same four lanes.
 */
class BrainTest {
	private static final double[] BASE = {6, 5, 13, 7, 5};
	private static final int LANES = 4, MINUTES = 60;

	/** One such game. */
	private static final class World {
		final double[][][] cost = new double[Leg.COUNT][Gene.COUNT][];
		final Random r;

		World(long seed) {
			r = new Random(seed);
			for (Leg l : Leg.values()) for (Gene g : Gene.values()) {
				double[] c = cost[l.ordinal()][g.ordinal()] = new double[g.size()];
				if (g.matters(l)) for (int v = 0; v < c.length; v++) c[v] = r.nextGaussian() * 0.11 * BASE[l.ordinal()];
			}
		}

		double leg(int l, Genes g) {
			double t = BASE[l];
			for (Gene k : Gene.values()) t += cost[l][k.ordinal()][g.choice(k)];
			return Math.max(1, t);
		}

		double truth(Genes g) {
			double t = 0;
			for (int l = 0; l < Leg.COUNT; l++) t += leg(l, g);
			return t;
		}

		double best() {
			double t = 0;
			for (double b : BASE) t += b;
			for (Gene k : Gene.values()) {
				double least = 1e9;
				for (int v = 0; v < k.size(); v++) {
					double s = 0;
					for (int l = 0; l < Leg.COUNT; l++) s += cost[l][k.ordinal()][v];
					least = Math.min(least, s);
				}
				t += least;
			}
			return t;
		}

		/** @return the minutes it took */
		double play(Run run, double left) {
			double t = 0;
			for (Leg l : Leg.values()) {
				if (run.drill != null && run.drill.first != l) continue;
				double own = leg(l.ordinal(), run.genes) * Math.exp(r.nextGaussian() * 0.45 - 0.1);
				if (r.nextInt(8) == 0) own *= 3;
				double most = run.drill != null ? run.drill.minutes : l.most;
				if (own > most || own > left - t) {
					run.quit = true;
					t += Math.min(most, left - t);
					break;
				}
				t += own;
				int now = (int) (t * 1200);
				switch (l) {
					case IRON -> run.at[Stage.IRON.ordinal()] = now;
					case PORTAL -> run.at[Stage.NETHER.ordinal()] = now;
					case NETHER -> run.at[Stage.RODS.ordinal()] = run.at[Stage.PEARLS.ordinal()] = now;
					case SEARCH -> run.at[Stage.END.ordinal()] = now;
					case DRAGON -> run.at[Stage.DRAGON.ordinal()] = now;
				}
			}
			run.ticks = (int) (t * 1200);
			return t;
		}
	}

	/** How it was before: the best four runs ever pass on what they do, with small changes. */
	private static double[] copying(World w, int generations) {
		List<Run> best = new ArrayList<>();
		double[] now = new double[generations];
		for (int n = 0; n < generations; n++) {
			List<Run> all = new ArrayList<>();
			for (int i = 0; i < LANES; i++) {
				Run r = new Run();
				if (best.isEmpty()) r.genes = Genes.random(w.r);
				else if (i == 0) r.genes = best.getFirst().genes.copy();
				else {
					Genes a = best.get(w.r.nextInt(Math.min(2, best.size()))).genes, b = best.get(w.r.nextInt(best.size())).genes;
					r.genes = a.copy();
					for (Gene g : Gene.values()) {
						if (w.r.nextBoolean()) r.genes.pick[g.ordinal()] = b.pick[g.ordinal()];
						if (w.r.nextInt(5) == 0) r.genes.pick[g.ordinal()] = Math.clamp(r.genes.pick[g.ordinal()] + w.r.nextInt(3) - 1, 0, g.size() - 1);
					}
				}
				w.play(r, MINUTES);
				all.add(r);
			}
			best.addAll(all);
			best.sort(Comparator.comparingLong(Run::score).reversed());
			while (best.size() > 4) best.removeLast();
			now[n] = w.truth(best.getFirst().genes);
		}
		return now;
	}

	/** How it is now. */
	private static double[] learning(World w, int generations) {
		Brain brain = new Brain(new ArrayList<>());
		double[] now = new double[generations];
		for (int n = 0; n < generations; n++) {
			double[] clock = new double[LANES];
			while (true) {
				int lane = 0;
				for (int i = 1; i < LANES; i++) if (clock[i] < clock[lane]) lane = i;
				if (clock[lane] > MINUTES - 5) break;
				Run r = new Run();
				r.genes = lane == 0 && brain.samples() > 0 ? brain.best() : brain.dare(w.r);
				if (lane % 2 == 1) {
					double least = 1e9;
					for (Drill d : Drill.values()) {
						double has = (brain.samples(d.first) + w.r.nextDouble()) / (d == Drill.NETHER ? 2.5 : 1);
						if (has < least) {
							least = has;
							r.drill = d;
						}
					}
				}
				clock[lane] += w.play(r, MINUTES - clock[lane]) + 0.1;
				brain.add(Brain.cut(r, r.drill));
			}
			now[n] = w.truth(brain.best());
		}
		return now;
	}

	@Test
	void learnsFasterThanCopyingTheWinner() {
		int worlds = 40, generations = 20;
		double[] before = new double[generations], after = new double[generations];
		double start = 0, best = 0;
		for (int i = 0; i < worlds; i++) {
			double[] a = copying(new World(i), generations), b = learning(new World(i), generations);
			for (int n = 0; n < generations; n++) {
				before[n] += a[n] / worlds;
				after[n] += b[n] / worlds;
			}
			World w = new World(i);
			for (int k = 0; k < 20; k++) start += w.truth(Genes.random(w.r)) / worlds / 20;
			best += w.best() / worlds;
		}
		StringBuilder s = new StringBuilder(String.format("Zufall %.1f min, bestes %.1f min%n", start, best));
		for (int n : new int[]{0, 1, 2, 4, 9, 19}) s.append(String.format("nach %2d Generationen: kopieren %.1f, lernen %.1f%n", n + 1, before[n], after[n]));
		System.out.println(s);
		assertTrue(after[1] < before[1] && after[9] < before[9] && after[19] < before[19], s.toString());
		assertTrue(start - after[4] > 1.5 * (start - before[4]), s.toString());
		assertTrue(after[19] - best < 0.35 * (start - best), s.toString());
	}
}
