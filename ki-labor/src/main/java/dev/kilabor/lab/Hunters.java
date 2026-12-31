package dev.kilabor.lab;

import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Bots that only want one thing: to beat the group as it is right now. Whatever they find is a weakness the group did
 * not know about, because against itself it never shows. Afterwards they join the league, and the group learns to
 * defend itself. Then the next hunter starts.
 */
public final class Hunters {
	static final int MOST = 8;
	private static final int LONGEST = 24, SHORTEST = 6;

	/** One that is done hunting. */
	public static final class Hunter {
		public final Net net;
		/** Which one it was, and which generation it was after. */
		public final int number, prey;
		/** How often it won in the end, and how often the group beats it by now. */
		public final float won;
		public volatile float beaten;

		Hunter(Net net, int number, int prey, float won, float beaten) {
			this.net = net;
			this.number = number;
			this.prey = prey;
			this.won = won;
			this.beaten = beaten;
		}
	}

	public final List<Hunter> league = new CopyOnWriteArrayList<>();
	/** The one that is learning right now, null if there is none. */
	Policy policy;
	/** Who is hunted. Stays the same for one hunt, otherwise it would be chasing a shadow. */
	Net target;
	int prey;
	public volatile int rounds, count;
	public volatile float won = 0.5F;
	volatile boolean changed;

	/** Starts from what the group can do. */
	void begin(Net from, Net critic, int generation, long seed) {
		policy = Brain.FIGHT.create(seed);
		policy.actor.set(from.p);
		policy.critic.set(critic.p);
		target = from.copy();
		prey = generation;
		rounds = 0;
		won = 0.5F;
	}

	synchronized void note(boolean success) {
		won += ((success ? 1 : 0) - won) * 0.01F;
	}

	/** @return whoever just finished, or null */
	Hunter next() {
		if (++rounds < SHORTEST || rounds < LONGEST && won < 0.72F) return null;
		Hunter h = new Hunter(policy.actor.copy(), ++count, prey, won, 1 - won);
		policy = null;
		// Somebody who found nothing is of no use.
		if (h.won < 0.53F) return null;
		league.add(h);
		changed = true;
		if (league.size() > MOST) {
			Hunter out = league.getFirst();
			for (Hunter o : league) if (o != h && o.beaten > out.beaten) out = o;
			league.remove(out);
		}
		return h;
	}

	/** Those that are still hard to beat come first. */
	Hunter pick(Rng rng) {
		List<Hunter> all = List.copyOf(league);
		if (all.isEmpty()) return null;
		float sum = 0;
		for (Hunter h : all) sum += weight(h.beaten);
		float r = rng.unit() * sum;
		for (Hunter h : all) if ((r -= weight(h.beaten)) <= 0) return h;
		return all.getLast();
	}

	/** @param beaten share of fights that were won against somebody */
	static float weight(float beaten) {
		return (float) Math.pow(1 - beaten, 1.5) + 0.03F;
	}
}
