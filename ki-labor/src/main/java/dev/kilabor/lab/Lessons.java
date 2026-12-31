package dev.kilabor.lab;

import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Ppo;
import dev.kilabor.learn.Rng;
import dev.kilabor.sim.Act;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.Senses;
import dev.kilabor.sim.Tutor;
import dev.kilabor.sim.Voxels;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/**
 * Shows beginners the basic idea of maces, spears and minecarts with TNT. Such a trick has several steps, none of which
 * is worth anything alone, and by trying at random nobody finds it. The lessons become fewer with every fight that is
 * won with a kit and stop altogether once somebody can do it.
 */
final class Lessons {
	static final Kit.Preset[] KITS = {Kit.Preset.MACE, Kit.Preset.SPEAR_MACE, Kit.Preset.SPEAR, Kit.Preset.CART};
	/** From this share of won fights on nobody has to show anything any more. */
	private static final float ENOUGH = 0.85F;
	private static final int KEEP = 40, FIGHTS = 6;

	private record Scene(float[] x, int[] act, int steps) {
	}

	@SuppressWarnings("unchecked")
	private final Deque<Scene>[] scenes = new Deque[KITS.length];

	Lessons() {
		for (int i = 0; i < scenes.length; i++) scenes[i] = new ArrayDeque<>();
	}

	private static float need(float[] art, int k) {
		return Math.clamp(1 - art[KITS[k].ordinal()] / ENOUGH, 0, 1);
	}

	/** From 0 to 1. */
	static float need(float[] art) {
		float sum = 0;
		for (int k = 0; k < KITS.length; k++) sum += need(art, k);
		return sum / KITS.length;
	}

	/** Mixes what is shown into what the best have done. @param best may be null */
	Ppo.Examples mix(Ppo.Examples best, float[] art, Net net, Bot[] bots, int count, ExecutorService pool, Rng rng) {
		float need = need(art);
		if (need < 0.02F) return best;
		play(art, net, bots, pool, rng);
		int obs = Senses.SIZE, heads = Act.HEADS.length;
		float share = best == null ? 1 : 0.35F + 0.6F * need;
		float[] x = new float[count * obs];
		int[] act = new int[count * heads];
		for (int i = 0; i < count; i++) {
			if (best != null && !rng.chance(share)) {
				System.arraycopy(best.x(), i * obs, x, i * obs, obs);
				System.arraycopy(best.act(), i * heads, act, i * heads, heads);
				continue;
			}
			Deque<Scene> all = scenes[pick(art, rng)];
			int at = rng.below(all.size());
			Scene s = null;
			for (Scene o : all) if (at-- == 0) s = o;
			int t = rng.below(s.steps);
			System.arraycopy(s.x, t * obs, x, i * obs, obs);
			System.arraycopy(s.act, t * heads, act, i * heads, heads);
		}
		return new Ppo.Examples(x, act, count);
	}

	private static int pick(float[] art, Rng rng) {
		float r = rng.unit() * need(art) * KITS.length;
		int k = 0;
		while (k < KITS.length - 1 && (r -= need(art, k)) > 0) k++;
		while (need(art, k) == 0) k = (k + 1) % KITS.length;
		return k;
	}

	private void play(float[] art, Net net, Bot[] bots, ExecutorService pool, Rng rng) {
		List<Future<Scene>> open = new ArrayList<>();
		List<Integer> kit = new ArrayList<>();
		for (int k = 0; k < KITS.length; k++) {
			if (need(art, k) == 0) continue;
			for (int i = scenes[k].isEmpty() ? -FIGHTS : 0; i < FIGHTS / 3; i++) {
				int which = k;
				long seed = rng.next();
				float[] genes = bots[rng.below(bots.length)].genes, other = bots[rng.below(bots.length)].genes;
				open.add(pool.submit(() -> scene(KITS[which], net, genes, other, new Rng(seed))));
				kit.add(k);
			}
		}
		try {
			for (int i = 0; i < open.size(); i++) {
				Deque<Scene> all = scenes[kit.get(i)];
				all.addLast(open.get(i).get());
				if (all.size() > KEEP) all.removeFirst();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		} catch (ExecutionException e) {
			throw new IllegalStateException(e.getCause());
		}
	}

	/** Somebody shows it against a bot of the group. Now and then the bot itself has a go, and hears what would be right. */
	private static Scene scene(Kit.Preset kit, Net net, float[] genes, float[] other, Rng rng) {
		DuelEnv e = new DuelEnv(new Voxels(DuelEnv.SIZE, 12, DuelEnv.SIZE), 2, 2, Skill.DUEL.ordinal(), new Rng(rng.next()));
		e.preset = kit;
		e.bots[0].genes = genes;
		e.bots[1].genes = other;
		e.reset();
		Tutor tutor = new Tutor(new Rng(rng.next()));
		Net.Pass pass = net.pass();
		int obs = Senses.SIZE, heads = Act.HEADS.length, n = 0, most = 400;
		float[] x = new float[most * obs], scratch = new float[obs];
		int[] act = new int[most * heads], a = new int[heads];
		int alone = 0;
		while (!e.over && n < most) {
			Fighter f = e.bots[0];
			tutor.act(e.arena, f, e.bots[1], a);
			Senses.fill(x, n * obs, f, e.arena, e.goals[0]);
			System.arraycopy(a, 0, act, n * heads, heads);
			if (alone == 0 && rng.chance(0.02)) alone = 5 + rng.below(15);
			if (alone > 0) {
				alone--;
				Policy.sample(Act.HEADS, net.forward(x, n * obs, pass), rng, false, a, 0);
			}
			Act.apply(f, a, 0);
			n++;
			Senses.fill(scratch, 0, e.bots[1], e.arena, e.goals[1]);
			Policy.sample(Act.HEADS, net.forward(scratch, 0, pass), rng, false, a, 0);
			Act.apply(e.bots[1], a, 0);
			e.step();
		}
		return new Scene(java.util.Arrays.copyOf(x, n * obs), java.util.Arrays.copyOf(act, n * heads), n);
	}
}
