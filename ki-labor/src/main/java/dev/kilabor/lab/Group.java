package dev.kilabor.lab;

import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Ppo;
import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Item;
import dev.kilabor.macro.Lore;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Quest;
import dev.kilabor.macro.Survivor;
import dev.kilabor.sim.BossEnv;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Env;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.Mirror;
import dev.kilabor.sim.Mob;
import dev.kilabor.sim.MoveEnv;
import dev.kilabor.sim.Task;
import dev.kilabor.sim.Act;
import dev.kilabor.sim.Senses;
import dev.kilabor.sim.Sparring;
import dev.kilabor.sim.Tutor;
import dev.kilabor.sim.Voxels;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;

/** Bots that share three networks and learn from each other, together with everything known about them. */
public final class Group {
	private static final int ROUND = 24576;
	/** How much the example of the best counts, compared with own experience. */
	private static final float EXAMPLE = 0.05F;
	private final Lessons lessons = new Lessons();
	/** Look for weaknesses. */
	public final Hunters hunters = new Hunters();
	private int fightRounds;

	public final String id;
	public final Config config;
	public final Policy[] policy = new Policy[Brain.values().length];
	/**
	 * What bots in a real world, opponents and exams use. The average of the last few dozen steps of learning: every
	 * single step overshoots a little here and there, and on average that cancels out. Wins clearly more fights than the
	 * original it comes from.
	 */
	public final Net[] live = new Net[3];
	public volatile Bot[] bots;
	public final Levels levels = new Levels();
	public final List<Snapshot> generations = new CopyOnWriteArrayList<>();
	/** The last exam of each skill, -1 if there was none. */
	public final float[] score = new float[Skill.COUNT];
	public float elo = 1000;
	public final long[] tries = new long[Skill.COUNT], wins = new long[Skill.COUNT];
	public long samples, milliseconds, victories, duels, duelWins, liveSamples;
	public final long[] resources = new long[Item.COUNT];
	public final long[] milestones = new long[Milestone.COUNT];
	/** How often somebody got further without that step, and the share of those who did it lately. */
	public final long[] skipped = new long[Milestone.COUNT];
	public final float[] habit = new float[Milestone.COUNT];
	public final long[] deeds = new long[Deed.COUNT];
	/** For each kit how many fights there were, and how often the bots beat opponents that follow simple rules, -1 if unknown. */
	public final long[] artFights = new long[Kit.Preset.COUNT];
	public final float[] art = new float[Kit.Preset.COUNT];
	/** How often they beat the tutor, who knows all the tricks, -1 if unknown. */
	public final float[] master = new float[Kit.Preset.COUNT];
	public int fastest;
	/** What winners and losers do differently: hits, critical hits, sprint hits, shield, combo. */
	public final float[] winner = new float[5], loser = new float[5];
	public float survival, reached, recent;
	/** Success over the attempts, one point for every {@link #every} attempts. */
	public final List<Float> curve = new CopyOnWriteArrayList<>();
	public int every = 200;
	private int curveCount;
	private float curveSum;

	public volatile boolean running;
	public volatile String doing = "";
	/** Experiences per second. */
	public volatile float throughput;
	public volatile Skill weakness;
	public final List<String> news = new CopyOnWriteArrayList<>();
	public final ConcurrentLinkedQueue<Live> inbox = new ConcurrentLinkedQueue<>();
	public volatile Ppo.Report report = new Ppo.Report(0, 0, 0, 0, 0);

	/** Experiences from a real world. */
	public record Live(Brain brain, Batch batch, int version) {
	}

	/** What the bots have found out so far. Empty at first. */
	public final Lore lore = new Lore();
	/** The best attempts, step by step. */
	public final Masters masters = new Masters();
	/** Attempts in which a bot followed an unusual idea. */
	public final java.util.concurrent.atomic.AtomicLong experiments = new java.util.concurrent.atomic.AtomicLong();
	private final Rng rng;
	private final Map<Mode, Runner> runners = new EnumMap<>(Mode.class);
	private final MacroSim.Archive archive = new MacroSim.Archive();
	private final float[] mean = new float[Skill.COUNT], spread = new float[Skill.COUNT];
	private String built = "";
	private long sinceGeneration;
	private final float[] debt = new float[Mode.COUNT];
	volatile boolean dirty;

	private interface Runner {
		Batch collect(int steps, ExecutorService pool, int threads);

		int slots();

		Brain brain();
	}

	public Group(String id, Config config, long seed) {
		this.id = id;
		this.config = config;
		rng = new Rng(seed);
		lore.told = f -> tell(f.who() + " hat herausgefunden: " + Lore.title(f.what()));
		for (Brain b : Brain.values()) {
			policy[b.ordinal()] = b.create(seed + b.ordinal());
			if (b == Brain.PLAN) Graft.close(policy[b.ordinal()].actor, config.quest);
			live[b.ordinal()] = policy[b.ordinal()].actor.copy();
		}
		lore.quest = config.quest;
		Arrays.fill(art, -1);
		Arrays.fill(master, -1);
		Arrays.fill(score, -1);
		Arrays.fill(spread, 1);
		bots = new Bot[0];
		resize();
	}

	/** The first generation knows nothing at all. It stays forever, for comparison. */
	public void begin() {
		weaken();
		lastPhase = phase();
		if (generations.isEmpty()) {
			Snapshot s = new Snapshot(0);
			Arrays.fill(s.score, -1);
			s.elo = 1000;
			s.nets = new Net[]{live[0], live[1], live[2]};
			s.kept = s.pinned = true;
			generations.add(s);
			dirty = true;
		}
	}

	public synchronized void resize() {
		int n = Math.clamp(config.bots, 1, Config.MOST);
		if (bots.length == n) return;
		Bot[] next = Arrays.copyOf(bots, n);
		for (int i = bots.length; i < n; i++) next[i] = new Bot(i, rng);
		bots = next;
	}

	public void tell(String text) {
		news.addFirst(text);
		while (news.size() > 40) news.removeLast();
	}

	public Snapshot last() {
		return generations.getLast();
	}

	public Snapshot generation(int number) {
		for (Snapshot s : generations) if (s.number == number) return s;
		return null;
	}

	public long tries() {
		return Arrays.stream(tries).sum();
	}

	public long wins() {
		return Arrays.stream(wins).sum();
	}

	private float mean(int brain) {
		float sum = 0;
		int n = 0;
		for (Skill s : Skill.values()) if (s.brain.ordinal() == brain && score[s.ordinal()] >= 0) {
			sum += score[s.ordinal()];
			n++;
		}
		return n == 0 ? 0 : sum / n;
	}

	public float fightSkill() {
		return 0.1F + 0.9F * mean(0);
	}

	public float moveSkill() {
		return 0.1F + 0.9F * mean(1);
	}

	/** Average of everything that was measured. */
	public float overall() {
		float sum = 0;
		int n = 0;
		for (float s : score) if (s >= 0) {
			sum += s;
			n++;
		}
		return n == 0 ? 0 : sum / n;
	}

	/** From 1 to 4, follows from what the bots can do and from nothing else. */
	public int phase() {
		if (config.quest == Quest.PVP) {
			float duel = at(Skill.DUEL), arts = arts();
			return duel > 0.75F && arts > 0.9F ? 4 : duel > 0.55F && arts > 0.75F ? 3 : duel > 0.25F && arts > 0.5F ? 2 : 1;
		}
		float basics = (at(Skill.RUN) + at(Skill.TOWER)) / 2, progress = at(Skill.PROGRESS), fight = Math.max(at(Skill.DUEL), at(Skill.BOSS)), moves = (at(Skill.BRIDGE) + at(Skill.MLG) + at(Skill.CLUTCH) + at(Skill.JUMP)) / 4;
		if (progress > 0.95F && fight > 0.7F && moves > 0.6F) return 4;
		if (progress > 0.7F && fight > 0.5F && basics > 0.6F && moves > 0.25F) return 3;
		if (progress > 0.4F && basics > 0.4F || basics > 0.6F && fight > 0.3F) return 2;
		return 1;
	}

	/** Average over all kits, 0 as long as one of them was not even tried. */
	public float arts() {
		float sum = 0;
		for (Kit.Preset p : DuelEnv.ARTS) sum += Math.max(0, art[p.ordinal()]);
		return sum / DuelEnv.ARTS.length;
	}

	/** What goes badly is practised more often. */
	public Kit.Preset art(Rng dice) {
		if (!config.coach) return DuelEnv.ARTS[dice.below(DuelEnv.ARTS.length)];
		float sum = 0;
		float[] w = new float[DuelEnv.ARTS.length];
		// The first five are the hard ones, they need more time than a simple sword.
		for (int i = 0; i < w.length; i++) sum += w[i] = (i < 5 ? 1.4F : 0.7F) * (1.15F - mastery(DuelEnv.ARTS[i]));
		float r = dice.unit() * sum;
		for (int i = 0; i < w.length; i++) if ((r -= w[i]) <= 0) return DuelEnv.ARTS[i];
		return DuelEnv.ARTS[0];
	}

	/** From 0 to 1. Whoever beats simple rules has only made the first half of the way. */
	public float mastery(Kit.Preset p) {
		float a = Math.max(0, art[p.ordinal()]);
		return master[p.ordinal()] < 0 ? a : (a + master[p.ordinal()]) / 2;
	}

	private void art(DuelEnv env, dev.kilabor.sim.Partner against, boolean won) {
		int k = env.kind.ordinal();
		artFights[k]++;
		float[] of = against instanceof Sparring ? art : against instanceof Tutor ? master : null;
		if (of != null && env.fair) of[k] = of[k] < 0 ? won ? 1 : 0 : of[k] + ((won ? 1 : 0) - of[k]) * 0.02F;
	}

	private float at(Skill s) {
		return Math.max(0, score[s.ordinal()]);
	}

	// ------------------------------------------------------------------ results

	/** An attempt is over, in the simulation or in a real world. */
	public synchronized void ended(int bot, Env.Result r) {
		Fighter f = r.fighter;
		Bot b = bots[bot % bots.length];
		note(b, r.skill, r.success, r.reward, r.level);
		b.hits += f.hits;
		b.swings += f.swings;
		b.crits += f.crits;
		b.sprintHits += f.sprintHits;
		b.blocks += f.shieldBlocks;
		b.dealt += f.dealt;
		b.taken += f.taken;
		b.bestCombo = Math.max(b.bestCombo, f.bestCombo);
		if (r.skill <= Skill.FFA.ordinal()) {
			duels++;
			if (r.success) {
				duelWins++;
				b.kills++;
			}
			if (!r.draw) {
				float[] to = r.success ? winner : loser, now = {f.hits / Math.max(1F, f.swings), f.crits / Math.max(1F, f.hits), f.sprintHits / Math.max(1F, f.hits), f.shieldBlocks, f.bestCombo};
				for (int i = 0; i < 5; i++) to[i] += (now[i] - to[i]) * 0.01F;
			}
		}
		if (r.skill == Skill.BRIDGE.ordinal() && r.success) b.bridge = Math.max(b.bridge, r.extra);
	}

	private void note(Bot b, int skill, boolean success, float reward, float level) {
		tries[skill]++;
		b.tries[skill]++;
		if (success) {
			wins[skill]++;
			b.wins[skill]++;
		}
		levels.note(skill, level, success);
		float d = reward - mean[skill];
		mean[skill] += d * 0.01F;
		spread[skill] += (Math.abs(d) - spread[skill]) * 0.01F;
		float z = Math.clamp(d / (spread[skill] + 0.05F), -3, 3);
		b.fitness += (z - b.fitness) * 0.04F;
		b.form[skill] += (z - b.form[skill]) * 0.05F;
		recent += ((success ? 1 : 0) - recent) * 0.002F;
		curveSum += success ? 1 : 0;
		if (++curveCount >= every) {
			curve.add(curveSum / curveCount);
			curveCount = 0;
			curveSum = 0;
			if (curve.size() >= 400) {
				// Two points become one, so that the whole story always fits.
				List<Float> half = new ArrayList<>();
				for (int i = 0; i + 1 < curve.size(); i += 2) half.add((curve.get(i) + curve.get(i + 1)) / 2);
				curve.clear();
				curve.addAll(half);
				every *= 2;
			}
		}
	}

	private static final Skill[] SKILLS = new Skill[4];

	static {
		SKILLS[MacroSim.SURVIVE] = Skill.SURVIVE;
		SKILLS[MacroSim.RESOURCE] = Skill.RESOURCE;
		SKILLS[MacroSim.COOP] = Skill.COOP;
		SKILLS[MacroSim.PROGRESS] = Skill.PROGRESS;
	}

	/** A whole life is over. */
	public synchronized void lived(int bot, int mode, Survivor s, boolean success, float points, float reward, float level, boolean fresh) {
		Skill skill = SKILLS[mode];
		Bot b = bots[bot % bots.length];
		for (int i = 0; i < resources.length; i++) resources[i] += s.most[i];
		if (!fresh) return;
		note(b, skill.ordinal(), success, reward, level);
		b.longest = Math.max(b.longest, s.time);
		b.steps = Math.max(b.steps, s.far());
		for (int i = 0; i < milestones.length; i++) if (s.done[i] || s.skipped[i]) {
			long n = milestones[i] + skipped[i];
			habit[i] += ((s.done[i] ? 1 : 0) - habit[i]) * Math.max(0.01F, 1F / (n + 1));
			if (s.done[i]) milestones[i]++;
			else skipped[i]++;
		}
		survival += (s.time - survival) * 0.02F;
		reached += (s.reached() - reached) * 0.02F;
		if (s.won()) {
			victories++;
			if (b.fastest == 0 || s.time < b.fastest) b.fastest = s.time;
			if (fastest == 0 || s.time < fastest) {
				if (fastest == 0) tell(b.name + switch (config.quest) {
					case NETHERITE -> " trägt als Erster Full Netherite";
					case EFFECTS -> " hatte als Erster alle 35 Effekte gleichzeitig";
					default -> " hat als Erster das Spiel durchgespielt";
				});
				fastest = s.time;
			}
		}
	}

	// ------------------------------------------------------------------ exercises

	private Env watch(Reflex.Match m) {
		Rng dice = new Rng(rng.next());
		m.env.levels = s -> levels.draw(s, dice);
		m.env.listener = (env, r) -> {
			boolean own = m.rival == null || env.bots[r.bot].team == 0;
			if (!own) return;
			// Unusual ideas mostly go wrong. That says nothing about how good somebody is.
			if (m.idea && r.bot == 0) experiments.incrementAndGet();
			else ended(m.bot[r.bot], r);
			if (env instanceof DuelEnv d && r.bot == 0 && !m.idea) synchronized (Group.this) {
				art(d, m.partner, r.success);
			}
			if (r.bot == 0 && m.rival != null && m.rival.told() != null && !m.idea && (!(env instanceof DuelEnv d) || d.fair)) m.rival.told().accept(r.draw ? 0.5F : r.success ? 1F : 0F);
			if (r.success) shine(m.tape[r.bot], m.bot[r.bot], r);
		};
		m.tape = new Masters.Tape[m.bot.length];
		for (int i = 0; i < m.tape.length; i++) m.tape[i] = new Masters.Tape(Senses.SIZE, Act.HEADS.length);
		m.started = () -> {
			// Rules are no opponent from whom anything is worth remembering.
			boolean want = config.copyBest && m.partner == null && worth(m.env, dice);
			for (int i = 0; i < m.tape.length; i++) {
				m.tape[i].begin(want && (m.rival == null || m.env.bots[i].team == 0));
				m.tape[i].idea = m.idea && i == 0;
			}
		};
		return m.env;
	}

	/** Whether the best possible end of this attempt would be one of the best ever. */
	public boolean worth(Env env, Rng dice) {
		return env instanceof DuelEnv ? dice.chance(0.15) && masters.wants(env.skill, 1) : masters.wants(env.skill, env.level + 0.1F);
	}

	/** Somebody succeeded. If it was one of the best attempts, the others will learn from it. */
	public void shine(Masters.Tape tape, int index, Env.Result r) {
		float well = Math.clamp(r.reward / 4, 0, 1);
		shine(tape, index, r.skill, r.skill < Skill.BOSS.ordinal() ? well : r.level + 0.1F * well, r.level);
	}

	private void shine(Masters.Tape tape, int index, int skill, float score, float level) {
		Bot[] all = bots;
		Bot b = all[index % all.length];
		Masters.Run old = masters.first(Skill.values()[skill]);
		if (!masters.offer(skill, tape, score, level, b, index % all.length, last().number)) return;
		// Only real leaps are news.
		if (old != null && score > old.score * 1.1F) tell(b.name + (tape.idea ? " hat mit einer neuen Idee Platz 1 in " : " ist auf Platz 1 in ") + Skill.values()[skill].title);
	}

	private boolean odd(Rng dice) {
		return dice.chance(config.ideas / 100F);
	}

	private void genes(Reflex.Match m) {
		Bot[] all = bots;
		for (int i = 0; i < m.bot.length; i++) m.env.bots[i].genes = all[m.bot[i] % all.length].genes;
		m.env.pace = config.pace;
	}

	private Runner fights(Mode mode, List<Template> templates) {
		int slots = Math.max(2, config.bots * config.worlds);
		List<Reflex.Match> list = new ArrayList<>();
		int used = 0, k = 0;
		while (used < slots) {
			int n;
			Env env;
			if (mode == Mode.BOSS) {
				n = k % 3 == 2 ? 2 : 1;
				env = new BossEnv(new Voxels(36, 24, 36), n, Skill.BOSS.ordinal(), new Rng(rng.next()));
			} else {
				Template t = mode == Mode.FREE && !templates.isEmpty() ? templates.get(k % templates.size()) : null;
				boolean many = mode == Mode.PVP && k % 6 == 5 && config.bots >= 4;
				n = mode == Mode.TEAM ? k % 2 == 0 ? 4 : 6 : many ? 6 : 2;
				DuelEnv d = new DuelEnv(t == null ? new Voxels(DuelEnv.SIZE, 12, DuelEnv.SIZE) : new Voxels(t.cells().w, t.cells().h, t.cells().d), n, many ? n : 2, (mode == Mode.TEAM ? Skill.TEAM : many ? Skill.FFA : Skill.DUEL).ordinal(), new Rng(rng.next()));
				d.preset = Kit.Preset.values()[config.kit];
				d.choose = this::art;
				d.training = true;
				d.lift = 0.2F * config.drill[Drill.TECHNIQUE.ordinal()];
				d.endgame = 0.25F * config.drill[Drill.ENDGAME.ordinal()];
				d.handicap = 0.1F * config.drill[Drill.HANDICAP.ordinal()];
				d.versus = n > 2 ? 0 : 0.12F * config.drill[Drill.VERSUS.ordinal()];
				// The better they get, the more only winning counts.
				d.help = p -> Math.clamp(1.2F - 1.2F * mastery(p), 0.1F, 1);
				if (t != null) {
					d.template = t.cells();
					d.spawns = t.spawns();
				}
				env = d;
			}
			int[] who = new int[n];
			for (int i = 0; i < n; i++) who[i] = (used + i) % config.bots;
			Reflex.Match m = new Reflex.Match(env, who);
			watch(m);
			list.add(m);
			used += n;
			k++;
		}
		Reflex reflex = new Reflex(list, rng.next());
		Rng dice = new Rng(rng.next());
		reflex.draw = m -> {
			synchronized (dice) {
				genes(m);
				m.rival = null;
				m.partner = null;
				m.idea = odd(dice);
				if (!(m.env instanceof DuelEnv d) || d.skill == Skill.FFA.ordinal()) return;
				float r = dice.unit(), rules = 0.1F * config.drill[Drill.RULES.ordinal()], tutor = 0.06F * config.drill[Drill.TUTOR.ordinal()];
				if (r < rules) m.partner = new Sparring(new Rng(dice.next()));
				else if (r < rules + tutor) m.partner = new Tutor(new Rng(dice.next()));
				else if (config.league && dice.chance(0.2F * config.drill[Drill.LEAGUE.ordinal()])) m.rival = rival(dice);
			}
		};
		return runner(reflex, Brain.FIGHT);
	}

	/** Whoever still beats the group is the best teacher, an old generation as well as a hunter. */
	private Reflex.Rival rival(Rng dice) {
		Hunters.Hunter h = dice.chance(0.15F * config.drill[Drill.HUNT.ordinal()]) ? hunters.pick(dice) : null;
		if (h != null) return new Reflex.Rival(-h.number, h.net, won -> h.beaten += (won - h.beaten) * 0.02F);
		List<Snapshot> ready = new ArrayList<>();
		for (Snapshot s : generations) if (s.nets != null) ready.add(s);
		if (ready.isEmpty()) return null;
		double sum = 0;
		double[] w = new double[ready.size()];
		for (int i = 0; i < w.length; i++) sum += w[i] = Hunters.weight(ready.get(i).beaten);
		double r = dice.unit() * sum;
		for (int i = 0; i < w.length; i++) if ((r -= w[i]) <= 0) return rival(ready.get(i));
		return rival(ready.getLast());
	}

	private static Reflex.Rival rival(Snapshot s) {
		return new Reflex.Rival(s.number, s.nets[0], won -> s.beaten += (won - s.beaten) * 0.02F);
	}

	private Reflex pack;

	/** Another player with its own network practises for a while against the group as it is now. */
	private void hunt(ExecutorService pool, int threads) {
		doing = "Jäger " + (hunters.count + 1) + " sucht Schwächen";
		if (hunters.policy == null) hunters.begin(live[0], policy[0].critic, last().number, rng.next());
		if (pack == null) {
			List<Reflex.Match> list = new ArrayList<>();
			for (int i = 0; i < Math.max(2, config.bots * config.worlds / 2); i++) {
				DuelEnv d = new DuelEnv(new Voxels(DuelEnv.SIZE, 12, DuelEnv.SIZE), 2, 2, Skill.DUEL.ordinal(), new Rng(rng.next()));
				d.preset = Kit.Preset.values()[config.kit];
				d.choose = this::art;
				Reflex.Match m = new Reflex.Match(d, new int[]{i % config.bots, (i * 7 + 3) % config.bots});
				d.listener = (env, r) -> {
					if (r.bot == 0 && !r.draw) hunters.note(r.success);
				};
				list.add(m);
			}
			pack = new Reflex(list, rng.next());
			pack.draw = m -> {
				Bot[] all = bots;
				for (int i = 0; i < 2; i++) m.env.bots[i].genes = all[m.bot[i] % all.length].genes;
				m.env.pace = config.pace;
				m.rival = new Reflex.Rival(-1, hunters.target);
			};
		}
		List<Batch> batches = new ArrayList<>();
		int steps = Math.clamp(ROUND / pack.slots(), 32, 256);
		for (int total = 0; total < 12288 && running; total += steps * pack.slots() / 2) batches.add(pack.collect(hunters.policy, steps, 0.99F, false, pool, threads));
		Ppo.update(hunters.policy, batches, 3, 1024, 0.004F, 0, null, 0, config.mirror ? MIRROR : null, pool, threads, rng);
		int before = hunters.count;
		Hunters.Hunter h = hunters.next();
		if (h != null) tell("Jäger " + h.number + " hat eine Schwäche gefunden und gewinnt " + Math.round(h.won * 100) + " %. Er spielt jetzt in der Liga mit");
		else if (hunters.count > before) hunters.changed = true;
	}

	private static final Ppo.Mirror MIRROR = new Ppo.Mirror() {
		@Override
		public void senses(float[] x, int at, float[] to) {
			Mirror.senses(x, at, to);
		}

		@Override
		public int act(int head, int option) {
			return Mirror.act(head, option);
		}
	};

	private Runner moves() {
		int slots = Math.max(1, config.bots * config.worlds);
		List<Reflex.Match> list = new ArrayList<>();
		for (int i = 0; i < slots; i++) {
			Reflex.Match m = new Reflex.Match(new MoveEnv(new Voxels(MoveEnv.W, MoveEnv.H, MoveEnv.W), Skill.MOVES, new Rng(rng.next())), new int[]{i % config.bots});
			watch(m);
			list.add(m);
		}
		Reflex reflex = new Reflex(list, rng.next());
		Rng dice = new Rng(rng.next());
		reflex.draw = m -> {
			synchronized (dice) {
				genes(m);
				((MoveEnv) m.env).only = task(dice);
				m.idea = odd(dice);
			}
		};
		return runner(reflex, Brain.MOVE);
	}

	/** Which movement exercise comes next. What goes badly is practised more often. */
	public int task(Rng dice) {
		return config.coach ? weak(dice) : dice.below(Task.COUNT);
	}

	private int weak(Rng dice) {
		float sum = 0;
		float[] w = new float[Task.COUNT];
		for (int i = 0; i < w.length; i++) {
			float need = levels.need(Skill.MOVES + i);
			sum += w[i] = need * need;
		}
		float r = dice.unit() * sum;
		for (int i = 0; i < w.length; i++) if ((r -= w[i]) <= 0) return i;
		return w.length - 1;
	}

	private Runner runner(Reflex reflex, Brain brain) {
		return new Runner() {
			@Override
			public Batch collect(int steps, ExecutorService pool, int threads) {
				return reflex.collect(policy[brain.ordinal()], steps, 0.99F, false, pool, threads);
			}

			@Override
			public int slots() {
				return reflex.slots();
			}

			@Override
			public Brain brain() {
				return brain;
			}
		};
	}

	private Runner lives(int mode) {
		int together = mode == MacroSim.COOP ? Math.min(4, config.bots) : mode == MacroSim.RESOURCE ? Math.min(10, config.bots) : 1, slots = Math.max(1, config.bots * config.worlds);
		List<Planning.World> list = new ArrayList<>();
		for (int used = 0; used < slots; used += together) {
			MacroSim sim = new MacroSim(together, mode, new Rng(rng.next()));
			sim.archive = archive;
			sim.lore = lore;
			sim.quest = config.quest;
			sim.names = new String[together];
			int[] who = new int[together];
			for (int i = 0; i < together; i++) who[i] = (used + i) % config.bots;
			Planning.World w = new Planning.World(sim, who);
			w.tape = new Masters.Tape[together];
			for (int i = 0; i < together; i++) w.tape[i] = new Masters.Tape(MacroSim.OBS, MacroSim.HEADS.length);
			sim.listener = (s, bot, success, points, reward) -> {
				boolean whole = !s.resumed[bot] && s.lore == lore, odd = w.idea && bot == 0;
				if (odd) experiments.incrementAndGet();
				lived(who[bot], mode, s.bots[bot], success, points, reward, s.level, whole && !odd);
				// Whoever wins is better the faster it was.
				if (whole) shine(w.tape[bot], who[bot], SKILLS[mode].ordinal(), points + (s.bots[bot].won() ? 0.5F * 72000 / (72000 + s.bots[bot].time) : 0), s.level);
			};
			list.add(w);
		}
		Planning planning = new Planning(list, rng.next());
		int skill = SKILLS[mode].ordinal();
		Rng dice = new Rng(rng.next());
		planning.curious = true;
		planning.prepare = w -> {
			Bot[] all = bots;
			w.sim().level = levels.level[skill] * 0.9F;
			w.sim().fight = fightSkill();
			w.sim().move = moveSkill();
			w.sim().pace = config.pace;
			w.sim().generation = last().number + 1;
			synchronized (dice) {
				w.sim().lore = mode == MacroSim.PROGRESS && dice.chance(0.3) ? lore.forgetful(dice) : lore;
			}
			synchronized (dice) {
				w.idea = odd(dice);
				boolean want = config.copyBest && w.sim().lore == lore && dice.chance(0.3);
				for (Masters.Tape t : w.tape) {
					t.begin(want);
					t.idea = false;
				}
				w.tape[0].idea = w.idea;
			}
			for (int i = 0; i < w.bot().length; i++) w.sim().names[i] = all[w.bot()[i] % all.length].name;
			for (int i = 0; i < w.bot().length; i++) w.sim().bots[i].genes = all[w.bot()[i] % all.length].genes;
		};
		return new Runner() {
			@Override
			public Batch collect(int steps, ExecutorService pool, int threads) {
				Batch b = planning.collect(policy[Brain.PLAN.ordinal()], steps, 0.997F, false, pool, threads);
				for (int i = 0; i < b.use.length; i++) if (b.use[i]) deeds[b.act[i]]++;
				return b;
			}

			@Override
			public int slots() {
				return planning.slots();
			}

			@Override
			public Brain brain() {
				return Brain.PLAN;
			}
		};
	}

	// ------------------------------------------------------------------ training

	/** One round: play, learn and from time to time become a new generation. */
	void round(ExecutorService pool, int threads, List<Template> templates) {
		long start = System.nanoTime();
		String now = config.bots + "/" + config.worlds + "/" + config.kit + "/" + templates.size() + Arrays.toString(config.drill);
		if (!now.equals(built)) {
			runners.clear();
			pack = null;
			resize();
			built = now;
		}
		Mode mode = next();
		if (mode == null) {
			doing = "Kein Trainingsmodus ausgewählt";
			sleep(200);
			return;
		}
		int hunt = config.drill[Drill.HUNT.ordinal()];
		if (mode == Mode.PVP && config.league && hunt > 0 && last().number > 0 && ++fightRounds % (11 - 2 * hunt) == 0) {
			hunt(pool, threads);
			milliseconds += (System.nanoTime() - start) / 1_000_000;
			return;
		}
		doing = mode.title(config.quest);
		Runner run = runners.get(mode);
		if (run == null || mode == Mode.TEAM) {
			run = switch (mode) {
				case MOVEMENT -> moves();
				case SURVIVAL -> lives(MacroSim.SURVIVE);
				case RESOURCE -> lives(MacroSim.RESOURCE);
				case SPEEDRUN -> lives(MacroSim.PROGRESS);
				case TEAM -> rng.chance(0.5) ? lives(MacroSim.COOP) : fights(mode, templates);
				default -> fights(mode, templates);
			};
			if (mode != Mode.TEAM) runners.put(mode, run);
		}
		int steps = Math.clamp(ROUND / run.slots(), 32, 256);
		List<Batch> batches = new ArrayList<>();
		int total = 0;
		long played = 0;
		while (total < Math.min(ROUND, 8192) && running) {
			long from = System.nanoTime();
			batches.add(run.collect(steps, pool, threads));
			total += steps * run.slots();
			played += steps * 100L;
			// Slower on purpose, if somebody wants that.
			if (config.speed > 0) sleep(steps * 100L / config.speed - (System.nanoTime() - from) / 1_000_000);
		}
		Brain brain = run.brain();
		take(brain, batches);
		learn(brain, batches, pool, threads);
		float seconds = (System.nanoTime() - start) / 1e9F;
		throughput += (report.samples() / seconds - throughput) * 0.2F;
		milliseconds += (long) (seconds * 1000);
		if (sinceGeneration >= config.generation * 1000L) grow(pool, threads);
	}

	private void take(Brain brain, List<Batch> batches) {
		inbox.removeIf(l -> {
			if (l.brain != brain) return false;
			if (policy[brain.ordinal()].updates - l.version <= 10) batches.add(l.batch);
			return true;
		});
	}

	/** Only learns from what bots in a real world have experienced. @return false if there was too little */
	boolean digest(ExecutorService pool, int threads) {
		for (Brain brain : Brain.values()) {
			int n = 0;
			for (Live l : inbox) if (l.brain == brain) for (boolean u : l.batch.use) if (u) n++;
			if (n < 2048) continue;
			List<Batch> batches = new ArrayList<>();
			take(brain, batches);
			learn(brain, batches, pool, threads);
			if (sinceGeneration >= config.generation * 1000L) grow(pool, threads);
			return true;
		}
		return false;
	}

	private void learn(Brain brain, List<Batch> batches, ExecutorService pool, int threads) {
		Policy p = policy[brain.ordinal()];
		int heads = p.heads.length;
		Ppo.Examples best = config.copyBest ? masters.draw(brain, p.obs, heads, 4096, levels, rng) : null;
		float weight = EXAMPLE;
		if (brain == Brain.FIGHT && config.quest == Quest.PVP && config.coach && Kit.Preset.values()[config.kit] == Kit.Preset.ALL) {
			float[] can = new float[art.length];
			for (Kit.Preset k : DuelEnv.ARTS) can[k.ordinal()] = mastery(k);
			best = lessons.mix(best, can, live[0], bots, 4096, pool, rng);
			weight += 0.25F * Lessons.need(can);
		}
		report = Ppo.update(p, batches, config.effort, 1024, config.curiosity / (brain == Brain.MOVE ? 2000F : 1000F), config.rate / 100000F, best, weight, brain != Brain.PLAN && config.mirror ? MIRROR : null, pool, threads, rng);
		live[brain.ordinal()] = calm(live[brain.ordinal()], p);
		samples += report.samples();
		sinceGeneration += report.samples();
		dirty = true;
	}

	private static Net calm(Net old, Policy p) {
		float keep = Math.min(0.975F, (1F + p.updates) / (10F + p.updates));
		float[] w = p.actor.p.clone();
		for (int i = 0; i < w.length; i++) w[i] += (old.p[i] - w[i]) * keep;
		return p.actor.copy().set(w);
	}

	private static void sleep(long ms) {
		if (ms <= 0) return;
		try {
			Thread.sleep(Math.min(ms, 5000));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private Mode next() {
		float best = 0;
		Mode pick = null;
		float sum = 0;
		float[] w = new float[Mode.COUNT];
		for (Mode m : Mode.values()) {
			w[m.ordinal()] = config.plan[m.ordinal()];
			if (config.coach && w[m.ordinal()] > 0) {
				float s = 0;
				for (Skill k : m.skills) s += Math.max(0, score[k.ordinal()]);
				w[m.ordinal()] *= 1.5F - s / m.skills.length;
			}
			sum += w[m.ordinal()];
		}
		if (sum <= 0) return null;
		for (int i = 0; i < w.length; i++) {
			debt[i] = w[i] <= 0 ? 0 : debt[i] + w[i] / sum;
			if (debt[i] > best) {
				best = debt[i];
				pick = Mode.values()[i];
			}
		}
		debt[pick.ordinal()] -= 1;
		return pick;
	}

	/** Examines what the bots can do now, keeps their networks and lets the best ones have children. */
	private void grow(ExecutorService pool, int threads) {
		sinceGeneration = 0;
		doing = "Prüfung";
		Exam.take(this, pool, threads);
		Snapshot s = new Snapshot(last().number + 1);
		s.samples = samples;
		s.tries = tries();
		s.seconds = milliseconds / 1000;
		System.arraycopy(score, 0, s.score, 0, score.length);
		System.arraycopy(levels.level, 0, s.level, 0, s.level.length);
		s.elo = elo;
		s.success = recent;
		s.survival = survival;
		s.milestones = reached;
		s.nets = new Net[]{live[0], live[1], live[2]};
		s.kept = true;
		int before = phase();
		generations.add(s);
		thin();
		for (Bot b : bots) b.remember();
		masters.age();
		if (config.evolve) evolve(s.number);
		weaken();
		if (s.number == 1 || before > lastPhase) tell("Generation " + s.number + ": Phase " + before);
		lastPhase = Math.max(lastPhase, before);
		dirty = true;
	}

	private void weaken() {
		weakness = null;
		float low = 2;
		for (Mode m : Mode.values()) if (config.plan[m.ordinal()] > 0) for (Skill k : m.skills) if (score[k.ordinal()] >= 0 && score[k.ordinal()] < low) {
			low = score[k.ordinal()];
			weakness = k;
		}
	}

	private int lastPhase = 1;

	/** Old generations are kept ever more sparsely, but some of every age stay. */
	private void thin() {
		List<Snapshot> kept = new ArrayList<>();
		for (Snapshot s : generations) if (s.kept) kept.add(s);
		if (kept.size() > 48) {
			// Whoever has the closest neighbours in relation to its age goes first.
			Snapshot out = null;
			double least = Double.MAX_VALUE;
			int now = last().number;
			for (int i = 1; i < kept.size() - 4; i++) {
				Snapshot s = kept.get(i);
				if (s.pinned) continue;
				double gap = (kept.get(i + 1).number - kept.get(i - 1).number) / (double) (now - s.number + 4);
				if (gap < least) {
					least = gap;
					out = s;
				}
			}
			if (out != null) {
				out.kept = false;
				out.nets = null;
			}
		}
		if (generations.size() > 600) {
			List<Snapshot> less = new ArrayList<>();
			for (int i = 0; i < generations.size(); i++) if (generations.get(i).kept || i % 2 == 0 || i > 560) less.add(generations.get(i));
			generations.clear();
			generations.addAll(less);
		}
	}

	/** The best pass their character on to the place of the worst. */
	private synchronized void evolve(int number) {
		if (bots.length < 5) return;
		List<Bot> order = new ArrayList<>(List.of(bots));
		order.sort((a, b) -> Float.compare(b.fitness, a.fitness));
		int n = Math.max(1, bots.length / 8);
		for (int i = 0; i < n; i++) {
			Bot from = order.get(rng.below(n)), other = order.get(rng.below(n)), to = order.get(order.size() - 1 - i);
			for (int k = 0; k < to.genes.length; k++) to.genes[k] = Math.clamp((rng.chance(0.7) ? from : other).genes[k] + rng.gauss() * 0.15F, -2, 2);
			// Now and then a child of the hall of fame, even if its owner is long gone.
			float[] fame = rng.chance(0.2) ? masters.genes(rng) : null;
			if (fame != null) for (int k = 0; k < to.genes.length; k++) to.genes[k] = Math.clamp(fame[k] + rng.gauss() * 0.1F, -2, 2);
			to.born = number;
			to.parent = index(from);
			to.fitness = from.fitness * 0.5F;
			from.children++;
		}
	}

	public int index(Bot b) {
		Bot[] all = bots;
		for (int i = 0; i < all.length; i++) if (all[i] == b) return i;
		return -1;
	}

	/** The bot with the best results in a skill, or overall. */
	public Bot best(Skill skill) {
		return Collections.max(List.of(bots), (a, b) -> Float.compare(skill == null ? a.fitness : a.form[skill.ordinal()], skill == null ? b.fitness : b.form[skill.ordinal()]));
	}

	/** Goes back to how an old generation was, without forgetting what is known about it. */
	public synchronized void restore(Snapshot s) {
		if (s.nets == null) return;
		for (int i = 0; i < 3; i++) {
			policy[i].actor.set(s.nets[i].p);
			Arrays.fill(policy[i].actorAdam.m, 0);
			policy[i].rate = 1e-4F;
			live[i] = policy[i].actor.copy();
		}
		elo = s.elo;
		System.arraycopy(s.score, 0, score, 0, score.length);
		System.arraycopy(s.level, 0, levels.level, 0, s.level.length);
		levels.restore();
		tell("Zurück zu Generation " + s.number);
		dirty = true;
	}

	/** Takes over the networks of another group. */
	public synchronized void inherit(Group o) {
		for (int i = 0; i < 3; i++) {
			// The way to one goal is of no use for another one.
			if (i == Brain.PLAN.ordinal() && o.config.quest != config.quest) continue;
			policy[i].actor.set(o.live[i].p);
			policy[i].critic.set(o.policy[i].critic.p);
			live[i] = policy[i].actor.copy();
		}
		elo = o.elo;
		if (o.config.quest == config.quest) lore.copy(o.lore);
		masters.copy(o.masters);
		System.arraycopy(o.score, 0, score, 0, score.length);
		System.arraycopy(o.levels.level, 0, levels.level, 0, score.length);
		levels.restore();
		tell("Können übernommen von " + o.config.name);
		dirty = true;
	}

	public static String mob(float level) {
		int[] stage = BossEnv.STAGES[BossEnv.stage(level)];
		return (stage.length > 1 ? stage.length + "× " : "") + Mob.NAMES[stage[0]];
	}
}
