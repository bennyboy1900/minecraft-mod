package dev.kilabor.lab;

import dev.kilabor.learn.Net;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Item;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Quest;
import dev.kilabor.macro.Survivor;
import dev.kilabor.sim.Senses;

/**
 * Lets networks go on after the bots got new senses and new things to do. Everything old keeps its weights and only moves
 * to its new place, everything new starts at zero. Nobody has to begin anew because of an update.
 */
final class Graft {
	/** How much there was in version 5 of the files. */
	private static final int ITEMS = 35, STEPS = 26, DEEDS = Deed.REPAIR.ordinal() + 1, SLOTS = 6;
	/** So unlikely that it never happens, but no trouble for calculating. */
	private static final float NEVER = -20;

	private Graft() {
	}

	/** For each input of today where it was in version 5, or -1. */
	static int[] inputs(Brain b) {
		if (b != Brain.PLAN) {
			int[] map = new int[Senses.SIZE];
			for (int i = 0; i < map.length; i++) map[i] = i < Senses.SIZE - Senses.EXTRA ? i : -1;
			return map;
		}
		int[] map = new int[Survivor.OBS];
		java.util.Arrays.fill(map, -1);
		int[] now = {Item.COUNT * 2, 17 + Survivor.SIGHTS * 2, Milestone.COUNT, Deed.COUNT, 13, Deed.COUNT, 2 + 3 + Senses.GENES}, old = {ITEMS * 2, 17 + Survivor.SIGHTS * 2, STEPS, DEEDS, 13, DEEDS, 2 + 3 + Senses.GENES};
		int n = 0, o = 0;
		for (int k = 0; k < now.length; k++) {
			for (int i = 0; i < old[k]; i++) map[n + i] = o + i;
			n += now[k];
			o += old[k];
		}
		return map;
	}

	static int width(int[] map) {
		int n = 0;
		for (int i : map) n = Math.max(n, i + 1);
		return n;
	}

	/** How many outputs the network had in version 5. */
	private static int outputs(Brain b, Net now) {
		return b == Brain.PLAN ? DEEDS : now.out - (dev.kilabor.sim.Fighter.SLOTS - SLOTS);
	}

	/**
	 * @param v weights of version 5, or what the learning remembers about them
	 * @param fresh first value for the readiness to do something new
	 * @return null if they are from somewhere else
	 */
	static float[] weights(float[] v, Brain b, Net to, boolean acts, float fresh) {
		int[] map = inputs(b);
		int in = width(map), out = acts ? outputs(b, to) : to.out, h1 = to.h1, h2 = to.h2;
		if (v.length != in * h1 + h1 + h1 * h2 + h2 + h2 * out + out) return null;
		float[] n = new float[to.p.length];
		for (int i = 0; i < to.in; i++) if (map[i] >= 0) System.arraycopy(v, map[i] * h1, n, i * h1, h1);
		int from = in * h1, at = to.in * h1, middle = h1 + h1 * h2 + h2;
		System.arraycopy(v, from, n, at, middle);
		from += middle;
		at += middle;
		for (int i = 0; i <= h2; i++) System.arraycopy(v, from + i * out, n, at + i * to.out, out);
		for (int k = out; k < to.out; k++) n[at + h2 * to.out + k] = fresh;
		return n;
	}

	/** The weights of a network of today, or those of version 5 in their new places. */
	static float[] fit(float[] v, Brain b, Net to, boolean acts, float fresh) {
		return v.length == to.p.length ? v : weights(v, b, to, acts, fresh);
	}

	/** What a new thing to do starts with in an old network. */
	static float fresh(Brain b) {
		return b == Brain.PLAN ? NEVER : -2;
	}

	/** What does not belong to the goal is out of the question from the beginning. */
	static void close(Net plan, Quest q) {
		for (Deed d : Deed.values()) if (!q.has(d)) plan.p[plan.p.length - plan.out + d.ordinal()] = NEVER;
		plan.turn();
	}

	/** Puts what was written down in version 5 into the new places. */
	static short[] tape(short[] x, int steps, int[] map) {
		int old = width(map);
		if (x.length != steps * old) return null;
		short[] n = new short[steps * map.length];
		for (int t = 0; t < steps; t++) for (int i = 0; i < map.length; i++) if (map[i] >= 0) n[t * map.length + i] = x[t * old + map[i]];
		return n;
	}
}
