package dev.kilabor.lab;

import dev.kilabor.learn.Ppo;
import dev.kilabor.learn.Rng;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The best attempts of the group, step by step: what the bot saw and what it did. Whoever comes first in a skill stays
 * here, and the others learn from it. Nothing is played back, they still have to be able to do it themselves.
 */
public final class Masters {
	private static final int KEEP = 16, LONGEST = 1700;
	private static final float FINE = 16000;

	/** One attempt from start to end. */
	public static final class Run {
		public String who = "";
		public int bot, generation, steps;
		public float score, level;
		/** Whether the bot was deliberately trying something unusual. */
		public boolean idea;
		public float[] genes = new float[0];
		private short[] x = new short[0];
		private byte[] act = new byte[0];
	}

	/** Writes down an attempt while it is going on. */
	public static final class Tape {
		private final int obs, heads;
		private short[] x;
		private byte[] act;
		private int n;
		private boolean on;
		/** Whether this attempt was one with unusual ideas. */
		public boolean idea;

		public Tape(int obs, int heads) {
			this.obs = obs;
			this.heads = heads;
		}

		/** @param want false if nothing that can happen here would be good enough */
		public void begin(boolean want) {
			n = 0;
			on = want;
			if (!want) x = null;
			else if (x == null) {
				x = new short[obs * 64];
				act = new byte[heads * 64];
			}
		}

		public void note(float[] from, int at, int[] did, int da) {
			if (!on) return;
			if (n >= LONGEST) {
				begin(false);
				return;
			}
			if (x.length < (n + 1) * obs) {
				x = Arrays.copyOf(x, x.length * 2);
				act = Arrays.copyOf(act, act.length * 2);
			}
			int o = n * obs;
			for (int i = 0; i < obs; i++) x[o + i] = (short) (Math.max(-2, Math.min(2, from[at + i])) * FINE);
			for (int i = 0; i < heads; i++) act[n * heads + i] = (byte) did[da + i];
			n++;
		}

		/** @return null if nothing was written down */
		Run cut() {
			if (!on || n < 3) return null;
			Run r = new Run();
			r.steps = n;
			r.idea = idea;
			r.x = Arrays.copyOf(x, n * obs);
			r.act = Arrays.copyOf(act, n * heads);
			on = false;
			return r;
		}
	}

	/** Best first. */
	@SuppressWarnings("unchecked")
	private final List<Run>[] best = new List[Skill.COUNT];
	/** What has to be beaten to get in. */
	private final float[] bar = new float[Skill.COUNT];
	volatile boolean changed;
	/** How many ideas made it into the collection. */
	public int ideas;

	public Masters() {
		for (int i = 0; i < best.length; i++) best[i] = new ArrayList<>();
	}

	/** Whether an attempt that ends with at most this score would be worth keeping. */
	public boolean wants(int skill, float score) {
		return score > bar[skill];
	}

	/** @return true if this is the new first place */
	public synchronized boolean offer(int skill, Tape tape, float score, float level, Bot bot, int index, int generation) {
		if (!wants(skill, score)) return false;
		Run r = tape.cut();
		if (r == null) return false;
		r.score = score;
		r.level = level;
		r.who = bot.name;
		r.bot = index;
		r.generation = generation;
		r.genes = bot.genes.clone();
		List<Run> all = best[skill];
		int k = 0;
		while (k < all.size() && all.get(k).score >= score) k++;
		all.add(k, r);
		changed = true;
		if (r.idea) ideas++;
		if (all.size() > KEEP) all.removeLast();
		bar[skill] = all.size() < KEEP ? 0 : all.getLast().score;
		return k == 0;
	}

	/** Old records slowly lose their weight, so that what the bots can do by now takes their place. */
	synchronized void age() {
		for (int s = 0; s < best.length; s++) {
			float by = Skill.values()[s].brain == Brain.FIGHT ? 0.97F : 0.995F;
			for (Run r : best[s]) r.score *= by;
			if (best[s].size() >= KEEP) bar[s] = best[s].getLast().score;
		}
	}

	public synchronized Run first(Skill s) {
		return best[s.ordinal()].isEmpty() ? null : best[s.ordinal()].getFirst();
	}

	public synchronized int count(Skill s) {
		return best[s.ordinal()].size();
	}

	/** A mix of situations from the best attempts, mostly of the skills that need it most. @return null if there are too few */
	synchronized Ppo.Examples draw(Brain brain, int obs, int heads, int count, Levels levels, Rng rng) {
		float sum = 0;
		float[] w = new float[best.length];
		for (Skill s : Skill.values()) {
			int i = s.ordinal();
			if (s.brain != brain || best[i].size() < 3) continue;
			float open = brain == Brain.MOVE || s == Skill.BOSS ? Math.max(0, 0.97F - levels.level[i]) : 0.4F;
			sum += w[i] = open * open;
		}
		if (sum <= 0) return null;
		float[] x = new float[count * obs];
		int[] act = new int[count * heads];
		for (int k = 0; k < count; k++) {
			float r = rng.unit() * sum;
			int s = 0;
			while (s < w.length - 1 && (r -= w[s]) > 0) s++;
			while (w[s] == 0) s = (s + 1) % w.length;
			Run run = best[s].get(rng.below(best[s].size()));
			int t = rng.below(run.steps);
			for (int i = 0; i < obs; i++) x[k * obs + i] = run.x[t * obs + i] / FINE;
			for (int i = 0; i < heads; i++) act[k * heads + i] = run.act[t * heads + i];
		}
		return new Ppo.Examples(x, act, count);
	}

	/** The character of somebody who came first in something, or null. */
	synchronized float[] genes(Rng rng) {
		List<Run> firsts = new ArrayList<>();
		for (List<Run> l : best) if (!l.isEmpty()) firsts.add(l.getFirst());
		return firsts.isEmpty() ? null : firsts.get(rng.below(firsts.size())).genes;
	}

	synchronized void copy(Masters o) {
		synchronized (o) {
			for (int i = 0; i < best.length; i++) {
				best[i].clear();
				best[i].addAll(o.best[i]);
				bar[i] = o.bar[i];
				changed = true;
			}
		}
	}

	synchronized void write(DataOutputStream out) throws IOException {
		out.writeInt(best.length);
		out.writeInt(ideas);
		for (List<Run> l : best) {
			out.writeInt(l.size());
			for (Run r : l) {
				out.writeUTF(r.who);
				out.writeInt(r.bot);
				out.writeInt(r.generation);
				out.writeInt(r.steps);
				out.writeFloat(r.score);
				out.writeFloat(r.level);
				out.writeBoolean(r.idea);
				out.writeInt(r.genes.length);
				for (float g : r.genes) out.writeFloat(g);
				out.writeInt(r.x.length);
				for (short v : r.x) out.writeShort(v);
				out.writeInt(r.act.length);
				out.write(r.act);
			}
		}
	}

	private static int size(DataInputStream in, int most) throws IOException {
		int n = in.readInt();
		if (n < 0 || n > most) throw new IOException("Beschädigte Datei");
		return n;
	}

	/** Attempts that do not fit the networks of this version are left out, those of version 5 get their new shape. */
	synchronized void read(DataInputStream in, int[] obs, int[] heads) throws IOException {
		int skills = size(in, 100);
		ideas = in.readInt();
		for (int s = 0; s < skills; s++) for (int k = size(in, 1000); k > 0; k--) {
			Run r = new Run();
			r.who = in.readUTF();
			r.bot = in.readInt();
			r.generation = in.readInt();
			r.steps = in.readInt();
			r.score = in.readFloat();
			r.level = in.readFloat();
			r.idea = in.readBoolean();
			r.genes = new float[size(in, 1000)];
			for (int i = 0; i < r.genes.length; i++) r.genes[i] = in.readFloat();
			r.x = new short[size(in, 5_000_000)];
			for (int i = 0; i < r.x.length; i++) r.x[i] = in.readShort();
			r.act = in.readNBytes(size(in, 1_000_000));
			if (s >= best.length) continue;
			int b = Skill.values()[s].brain.ordinal();
			if (r.x.length != r.steps * obs[b]) {
				short[] x = Graft.tape(r.x, r.steps, Graft.inputs(Brain.values()[b]));
				if (x != null) r.x = x;
			}
			if (r.x.length == r.steps * obs[b] && r.act.length == r.steps * heads[b]) best[s].add(r);
		}
		for (int s = 0; s < best.length; s++) bar[s] = best[s].size() < KEEP ? 0 : best[s].getLast().score;
	}
}
