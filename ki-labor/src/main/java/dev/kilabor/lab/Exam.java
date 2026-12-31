package dev.kilabor.lab;

import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Lore;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.macro.Quest;
import dev.kilabor.sim.BossEnv;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Env;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.MoveEnv;
import dev.kilabor.sim.Task;
import dev.kilabor.sim.Voxels;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/** The same questions for every generation, from easy to as hard as it gets. Only this makes them comparable. */
public final class Exam {
	private static final int EACH = 32;

	private Exam() {
	}

	/** What the bots really play with, see {@link Group#live}. */
	private static Policy calm(Group g, Brain brain) {
		Policy p = brain.create(1);
		p.actor.set(g.live[brain.ordinal()].p);
		return p;
	}

	static void take(Group g, ExecutorService pool, int threads) {
		int[] plan = g.config.plan;
		if (plan[Mode.MOVEMENT.ordinal()] > 0) moves(g, pool, threads);
		if (plan[Mode.BOSS.ordinal()] > 0) boss(g, pool, threads);
		// The rating against the own past says how good somebody fights.
		if (plan[Mode.PVP.ordinal()] + plan[Mode.FREE.ordinal()] + plan[Mode.TEAM.ordinal()] > 0) rating(g, pool, threads);
		float duel = (float) (1 - Math.exp(-Math.max(0, g.elo - 1000) / 1000));
		if (plan[Mode.PVP.ordinal()] > 0 || plan[Mode.FREE.ordinal()] > 0) {
			g.score[Skill.DUEL.ordinal()] = duel;
			if (g.config.bots >= 4) g.score[Skill.FFA.ordinal()] = duel * rate(g, Skill.FFA, 1 / 6F);
		}
		if (plan[Mode.TEAM.ordinal()] > 0) {
			g.score[Skill.TEAM.ordinal()] = duel;
			lives(g, MacroSim.COOP, Skill.COOP, pool, threads);
		}
		if (plan[Mode.SURVIVAL.ordinal()] > 0) lives(g, MacroSim.SURVIVE, Skill.SURVIVE, pool, threads);
		if (plan[Mode.RESOURCE.ordinal()] > 0) lives(g, MacroSim.RESOURCE, Skill.RESOURCE, pool, threads);
		if (plan[Mode.SPEEDRUN.ordinal()] > 0) lives(g, MacroSim.PROGRESS, Skill.PROGRESS, pool, threads);
	}

	/** Fights old generations of known strength and works out from the results how strong this one is. */
	private static void rating(Group g, ExecutorService pool, int threads) {
		List<Snapshot> old = new ArrayList<>();
		for (Snapshot s : g.generations) if (s.nets != null) old.add(s);
		if (old.isEmpty()) return;
		dev.kilabor.learn.Net now = g.live[Brain.FIGHT.ordinal()].copy();
		Snapshot self = new Snapshot(-1);
		self.nets = new dev.kilabor.learn.Net[]{now, null, null};
		double sum = 0, weight = 0;
		int n = old.size();
		for (int at : new java.util.TreeSet<>(List.of(n - 1, Math.max(0, n - 4), n / 2))) {
			Snapshot s = old.get(at);
			Score r = compare(new Side(g, self, g.bots[0]), new Side(g, s, g.bots[g.bots.length / 2]), g.config.quest == Quest.PVP ? Kit.Preset.ALL : Kit.Preset.MIXED, 48, pool, threads);
			double won = Math.clamp((r.a + r.draws * 0.5) / 48, 0.03, 0.97), w = won * (1 - won);
			sum += (s.elo + 400 * Math.log10(won / (1 - won))) * w;
			weight += w;
		}
		g.elo += (float) (sum / weight - g.elo) * 0.6F;
	}

	private static float rate(Group g, Skill s, float full) {
		return Math.min(1, g.wins[s.ordinal()] / (float) Math.max(1, g.tries[s.ordinal()]) / full);
	}

	private static void moves(Group g, ExecutorService pool, int threads) {
		float[] sum = new float[Task.COUNT];
		List<Reflex.Match> list = new ArrayList<>();
		for (int t = 0; t < Task.COUNT; t++) for (int i = 0; i < EACH; i++) {
			MoveEnv env = new MoveEnv(new Voxels(MoveEnv.W, MoveEnv.H, MoveEnv.W), Skill.MOVES, new Rng(1000 + i * 31L + t));
			env.only = t;
			float level = (i + 0.5F) / EACH;
			env.levels = s -> level;
			int task = t;
			boolean[] once = new boolean[1];
			env.listener = (e, r) -> {
				if (once[0]) return;
				once[0] = true;
				if (r.success) synchronized (sum) {
					sum[task] += 1F / EACH;
				}
			};
			list.add(new Reflex.Match(env, new int[]{i}));
		}
		sit(list, g, Brain.MOVE, 300, pool, threads);
		for (int t = 0; t < Task.COUNT; t++) g.score[Skill.MOVES + t] = Math.min(1, sum[t]);
	}

	private static void boss(Group g, ExecutorService pool, int threads) {
		float[] sum = new float[1];
		List<Reflex.Match> list = new ArrayList<>();
		int n = BossEnv.STAGES.length * 6;
		for (int i = 0; i < n; i++) {
			BossEnv env = new BossEnv(new Voxels(36, 24, 36), 1, Skill.BOSS.ordinal(), new Rng(5000 + i));
			float level = (i / 6 + 0.5F) / BossEnv.STAGES.length;
			env.levels = s -> level;
			boolean[] once = new boolean[1];
			env.listener = (e, r) -> {
				if (once[0]) return;
				once[0] = true;
				if (r.success) synchronized (sum) {
					sum[0] += 1F / n;
				}
			};
			list.add(new Reflex.Match(env, new int[]{i}));
		}
		sit(list, g, Brain.FIGHT, 600, pool, threads);
		g.score[Skill.BOSS.ordinal()] = Math.min(1, sum[0]);
	}

	private static void sit(List<Reflex.Match> list, Group g, Brain brain, int steps, ExecutorService pool, int threads) {
		Bot[] bots = g.bots;
		for (Reflex.Match m : list) {
			m.once = true;
			m.env.bots[0].genes = bots[m.bot[0] % bots.length].genes;
		}
		Reflex r = new Reflex(list, 77);
		Policy p = calm(g, brain);
		for (int done = 0; done < steps; done += 100) r.collect(p, 100, 0.99F, false, pool, threads);
	}

	private static void lives(Group g, int mode, Skill skill, ExecutorService pool, int threads) {
		float[] sum = new float[2];
		int together = mode == MacroSim.COOP ? 4 : mode == MacroSim.RESOURCE ? 8 : 1;
		// Discoveries only count when they happen in training.
		Lore lore = new Lore();
		lore.copy(g.lore);
		List<Planning.World> list = new ArrayList<>();
		for (int i = 0; i < 32 / together; i++) {
			MacroSim sim = new MacroSim(together, mode, new Rng(9000 + i));
			boolean[] once = new boolean[together];
			sim.level = 0.5F;
			sim.lore = lore;
			sim.quest = g.config.quest;
			sim.fight = g.fightSkill();
			sim.move = g.moveSkill();
			sim.listener = (s, bot, success, score, reward) -> {
				if (once[bot]) return;
				once[bot] = true;
				synchronized (sum) {
					sum[0] += score;
					sum[1]++;
				}
			};
			for (int k = 0; k < together; k++) sim.bots[k].genes = g.bots[(i * together + k) % g.bots.length].genes;
			list.add(new Planning.World(sim, new int[together]));
		}
		Planning p = new Planning(list, 55);
		Policy now = calm(g, Brain.PLAN);
		for (int i = 0; i < MacroSim.steps(mode == MacroSim.PROGRESS ? g.config.quest : Quest.SPEEDRUN) / 100; i++) p.collect(now, 100, 0.997F, false, pool, threads);
		g.score[skill.ordinal()] = sum[1] == 0 ? 0 : sum[0] / sum[1];
	}

	/** Who takes part in a comparison. */
	public record Side(Group group, Snapshot generation, Bot bot) {
		public String name() {
			return group.config.name + " G" + generation.number;
		}
	}

	/** Result of several fights. The numbers belong to the first and the second side. */
	public static final class Score {
		public int a, b, draws;
		public final float[] hits = new float[2], dealt = new float[2], crits = new float[2], combo = new float[2];
		public int time;
	}

	public static Score compare(Side a, Side b, Kit.Preset kit, int fights, ExecutorService pool, int threads) {
		return compare(a, b, kit, null, fights, pool, threads);
	}

	/** @param other what the second side has, null for the same */
	public static Score compare(Side a, Side b, Kit.Preset kit, Kit.Preset other, int fights, ExecutorService pool, int threads) {
		Score out = new Score();
		List<Reflex.Match> list = new ArrayList<>();
		for (int i = 0; i < fights; i++) {
			DuelEnv env = new DuelEnv(new Voxels(DuelEnv.SIZE, 12, DuelEnv.SIZE), 2, 2, Skill.DUEL.ordinal(), new Rng(System.nanoTime() + i));
			env.preset = kit;
			env.other = other;
			env.bots[0].genes = a.bot.genes;
			env.bots[1].genes = b.bot.genes;
			boolean[] once = new boolean[2];
			env.listener = (e, r) -> {
				if (once[r.bot]) return;
				once[r.bot] = true;
				synchronized (out) {
					Fighter f = r.fighter;
					out.hits[r.bot] += f.hits / Math.max(1F, f.swings) / fights;
					out.dealt[r.bot] += f.dealt / fights;
					out.crits[r.bot] += f.crits / Math.max(1F, f.hits) / fights;
					out.combo[r.bot] += (float) f.bestCombo / fights;
					if (r.bot == 1) return;
					out.time += r.time / fights;
					if (r.draw) out.draws++;
					else if (r.success) out.a++;
					else out.b++;
				}
			};
			Reflex.Match m = new Reflex.Match(env, new int[]{0, 1});
			m.once = true;
			m.rival = new Reflex.Rival(b.generation.number, b.generation.nets[0]);
			list.add(m);
		}
		dev.kilabor.learn.Policy p = Brain.FIGHT.create(1);
		p.actor.set(a.generation.nets[0].p);
		Reflex r = new Reflex(list, System.nanoTime());
		for (int i = 0; i < 13; i++) r.collect(p, 100, 0.99F, false, pool, threads);
		return out;
	}
}
