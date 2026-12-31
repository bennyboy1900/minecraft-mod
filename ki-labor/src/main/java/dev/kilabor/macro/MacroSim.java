package dev.kilabor.macro;

import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Survivor.Sight;

import java.util.Arrays;

/**
 * A world in fast motion for the big decisions. It does not know single blocks, but how long things take, how far away
 * they are, what they cost and how dangerous they are, with the numbers of the real game. A whole run through Minecraft
 * takes a fraction of a second here.
 */
public final class MacroSim {
	public static final int OBS = Survivor.OBS;
	public static final int[] HEADS = {Deed.COUNT};
	public static final int SURVIVE = 0, RESOURCE = 1, PROGRESS = 2, COOP = 3;

	public interface Listener {
		void ended(MacroSim sim, int bot, boolean success, float score, float reward);
	}

	public final Survivor[] bots;
	public final float[] reward, sum;
	/** 0 goes on, 1 over, 2 cut off by the clock. */
	public final byte[] done;
	public final boolean[] active;
	/** Started in the middle because it began where another attempt had got to. */
	public final boolean[] resumed;
	public Listener listener;
	/** From 0 to 1. */
	public float level;
	/** How well the bots fight and move, from the exams of the other two networks. */
	public float fight = 0.2F, move = 0.2F, pace = 1;
	public int mode;
	public boolean over = true;
	public Archive archive;
	/** Sum of what was gathered in the competition. */
	public final int[] points;
	/** What the group knows, and who of it is who. */
	public Lore lore = new Lore();
	public Quest quest = Quest.SPEEDRUN;
	public String[] names;
	public int generation;
	private final Rng rng;
	private final float[] stock = new float[Survivor.SIGHTS];
	private int limit, most;
	private final int[] from, had;

	/** Remembers how attempts looked when they reached a step, so that others can go on from there. */
	public static final class Archive {
		private static final int KEEP = 12;
		private final Survivor[][] saved = new Survivor[Milestone.COUNT][KEEP];
		private final int[] count = new int[Milestone.COUNT];
		/** How often each thing worked out lately, in the whole group. */
		private final float[] used = new float[Deed.COUNT];
		private float all = 1;
		/** How often it was tried in each dimension, and how often it was possible there. */
		private final float[][] begun = new float[3][Deed.COUNT], went = new float[3][Deed.COUNT];

		void note(int dim, Deed d, boolean ok) {
			begun[dim][d.ordinal()]++;
			if (ok) went[dim][d.ordinal()]++;
		}

		/** Something worked out. @return what it is worth just because hardly anybody does it, from 0 to 1 */
		synchronized float use(Deed d) {
			float share = used[d.ordinal()] / all;
			used[d.ordinal()]++;
			if (++all > 400000) {
				all = 1;
				for (int i = 0; i < used.length; i++) all += used[i] *= 0.5F;
			}
			return all < 2000 ? 0 : Math.clamp(1 - share * 200, 0, 1);
		}

		/** How often somebody went on from there, and how many new steps came of it. */
		private final float[] tried = new float[Milestone.COUNT], fruit = new float[Milestone.COUNT];

		synchronized void add(int m, Survivor s, Rng rng) {
			int at = count[m] < KEEP ? count[m] : rng.below(KEEP);
			// Whoever arrives with better things and in better health has the better prospects. Now and then anybody will do, for variety.
			if (count[m] >= KEEP && !rng.chance(0.1) && fit(s) < fit(saved[m][at])) {
				int other = rng.below(KEEP);
				if (fit(s) < fit(saved[m][other])) return;
				at = other;
			}
			if (saved[m][at] == null) saved[m][at] = new Survivor();
			saved[m][at].set(s);
			count[m]++;
		}

		private static float fit(Survivor s) {
			float f = s.health / 20 + s.food / 20 + s.plates() * 0.3F + s.sword() * 0.25F + s.pick() * 0.1F;
			for (Item i : new Item[]{Item.SHIELD, Item.BOW, Item.WATER, Item.LIGHTER}) if (s.has(i) > 0) f += 0.2F;
			f += Math.min(8, s.has(Item.MEAT)) * 0.06F + Math.min(16, s.has(Item.ARROW)) * 0.02F + s.reached() * 0.05F;
			// Everything that is needed later counts, whatever it is.
			for (int i = 0; i < Item.COUNT; i++) if (s.inv[i] > 0) f += 0.05F;
			return f - s.time / 72000F;
		}

		/** Prefers the steps after which most attempts get stuck. */
		synchronized int pick(Rng rng, Quest quest) {
			int last = -1;
			for (int i = 0; i < quest.path.size(); i++) if (count[quest.path.get(i).ordinal()] > 0) last = i;
			if (last < 0) return -1;
			float dice = rng.unit();
			int at = 0;
			if (dice < 0.45F) at = Math.max(0, last - (int) (Math.abs(rng.gauss()) * 3));
			else if (dice < 0.6F) at = rng.below(last + 1);
			else {
				// Where most has come of it lately, and where hardly anybody has tried yet. The furthest step can be a dead end.
				float best = -1, all = 1;
				for (float t : tried) all += t;
				for (int i = 0; i <= last; i++) {
					int m = quest.path.get(i).ordinal();
					if (count[m] == 0) continue;
					float v = (fruit[m] + 0.5F) / (tried[m] + 1) + 1.2F * (float) Math.sqrt(Math.log(all + 1) / (tried[m] + 1)) + 0.1F * rng.unit();
					if (v > best) {
						best = v;
						at = i;
					}
				}
			}
			while (count[quest.path.get(at).ordinal()] == 0) at++;
			return quest.path.get(at).ordinal();
		}

		/** @param steps how many new steps somebody took who went on from there */
		synchronized void told(int m, int steps) {
			tried[m] = tried[m] * 0.998F + 1;
			fruit[m] = fruit[m] * 0.998F + Math.min(3, steps);
		}

		synchronized void load(int m, Survivor into, Rng rng) {
			into.set(saved[m][rng.below(Math.min(KEEP, count[m]))]);
		}
	}

	public MacroSim(int count, int mode, Rng rng) {
		this.rng = rng;
		this.mode = mode;
		bots = new Survivor[count];
		for (int i = 0; i < count; i++) bots[i] = new Survivor();
		reward = new float[count];
		sum = new float[count];
		done = new byte[count];
		active = new boolean[count];
		resumed = new boolean[count];
		points = new int[count];
		from = new int[count];
		had = new int[count];
	}

	public void reset() {
		over = false;
		Arrays.fill(active, true);
		Arrays.fill(sum, 0);
		Arrays.fill(points, 0);
		float rich = mode == RESOURCE ? 3 * (1.2F - level) : 1000;
		Arrays.fill(stock, rich * bots.length);
		boolean hard = mode == PROGRESS && quest == Quest.EFFECTS;
		limit = mode == SURVIVE ? 72000 : mode == RESOURCE ? 24000 : mode == COOP ? 96000 : hard ? 1200000 : 360000;
		most = mode == PROGRESS ? steps(quest) : 300;
		for (int i = 0; i < bots.length; i++) {
			Survivor s = bots[i];
			s.reset();
			s.lore = lore;
			s.quest = quest;
			s.mode = mode;
			resumed[i] = false;
			if (mode == PROGRESS && archive != null && rng.chance(0.5)) {
				int m = archive.pick(rng, quest);
				if (m >= 0) {
					archive.load(m, s, rng);
					s.steps = 0;
					s.time = Math.min(s.time, limit / 2);
					resumed[i] = true;
					from[i] = m;
					had[i] = s.reached();
				}
			}
			if (!resumed[i]) look(s, 0.6F);
		}
	}

	/** How many decisions somebody has for the whole way. */
	public static int steps(Quest q) {
		return q == Quest.EFFECTS ? 1600 : q == Quest.NETHERITE ? 900 : 700;
	}

	/** How long it may take, in ticks. */
	public int limit() {
		return limit;
	}

	/** One decision for every bot. */
	public void step(int[] act, int at, int stride) {
		Arrays.fill(reward, 0);
		Arrays.fill(done, (byte) 0);
		if (mode == COOP) share();
		for (int i = 0; i < bots.length; i++) if (active[i]) {
			Survivor s = bots[i];
			int before = s.reached();
			reward[i] += act(i, s, Deed.values()[act[at + i * stride]]);
			if (mode == PROGRESS && archive != null && s.reached() > before && !s.dead)
				for (int m = 0; m < Milestone.COUNT; m++) if (s.done[m] && s.when[m] == s.time) archive.add(m, s, rng);
		}
		if (mode == COOP) {
			// What one achieves is good for all.
			float all = 0;
			for (float r : reward) all += Math.max(0, r);
			for (int i = 0; i < bots.length; i++) if (active[i]) reward[i] = reward[i] * 0.5F + 0.5F * all / bots.length;
		}
		boolean any = false, team = false;
		for (Survivor s : bots) team |= mode == COOP && s.done[Milestone.IRON_PICK.ordinal()] && s.done[Milestone.SHIELD.ordinal()] && s.done[Milestone.BUCKET.ordinal()];
		for (int i = 0; i < bots.length; i++) if (active[i]) {
			Survivor s = bots[i];
			boolean win = s.won() || team;
			boolean late = s.time >= limit || s.steps >= most;
			if (s.dead || win || late) finish(i, s, win, late);
			else any = true;
		}
		over = !any;
	}

	/** Something known that hardly anybody does, or null. */
	public Deed rare(int i, Rng dice) {
		if (mode != PROGRESS || archive == null || !dice.chance(0.05)) return null;
		Survivor s = bots[i];
		Deed best = null;
		float most = 0;
		for (Deed d : Deed.values()) {
			if (!quest.has(d) || !lore.knows(d) || d.crafts() && !s.can(d)) continue;
			// What never works out here is no idea at all.
			float works = (archive.went[s.dim][d.ordinal()] + 1) / (archive.begun[s.dim][d.ordinal()] + 2), w = dice.unit() * works / (float) Math.sqrt(archive.used[d.ordinal()] + 20);
			if (w > most) {
				most = w;
				best = d;
			}
		}
		return best;
	}

	private void finish(int i, Survivor s, boolean win, boolean late) {
		boolean success = win;
		float score = s.reached() / (float) quest.path.size();
		if (mode == SURVIVE) {
			success = late && !s.dead;
			score = Math.min(1, s.time / (float) limit);
		} else if (mode == RESOURCE) {
			success = !s.dead && points[i] >= 14;
			score = Math.min(1, points[i] / 30F);
		}
		if (s.dead) reward[i] -= mode == SURVIVE ? 2 : 1;
		if (win) reward[i] += mode == COOP ? 2 : 3 * (1 - s.time / (float) limit);
		if (mode == SURVIVE && success) reward[i] += 1;
		sum[i] += reward[i];
		active[i] = false;
		if (resumed[i] && archive != null) archive.told(from[i], s.reached() - had[i]);
		done[i] = (byte) (s.dead || win ? 1 : 2);
		if (listener != null) listener.ended(this, i, success, score, sum[i]);
	}

	private void share() {
		for (Survivor s : bots) {
			s.mates = -1;
			Arrays.fill(s.team, 0);
			for (int i = 0; i < bots.length; i++) if (active[i]) {
				s.mates++;
				Survivor o = bots[i];
				Item[] watched = {Item.LOG, Item.COBBLE, Item.COAL, Item.RAW_IRON, Item.IRON, Item.MEAT, Item.TABLE};
				for (int k = 0; k < watched.length; k++) s.team[k] += o.has(watched[k]);
			}
		}
	}

	private float find(Survivor s, Sight what, float mean, float chance) {
		int k = what.ordinal();
		return stock[k] > 0 && rng.chance(chance) ? s.near[k] = mean * (0.3F + 1.4F * rng.unit()) : s.near[k];
	}

	/** What somebody sees who looks around in a new place. */
	private void look(Survivor s, float luck) {
		if (s.dim == Survivor.OVERWORLD) {
			find(s, Sight.TREE, 18, 0.8F * luck + 0.1F);
			find(s, Sight.STONE, 14, 0.7F * luck + 0.1F);
			find(s, Sight.ANIMAL, 22, 0.6F * luck);
			find(s, Sight.COAL, 22, 0.35F * luck);
			find(s, Sight.IRON, 26, 0.2F * luck);
			find(s, Sight.GRAVEL, 24, 0.35F * luck);
			find(s, Sight.WATER, 30, 0.45F * luck);
			find(s, Sight.LAVA, 40, 0.12F * luck);
			if (s.night()) find(s, Sight.ENDERMAN, 30, 0.3F * luck);
		} else if (s.dim == Survivor.NETHER) {
			find(s, Sight.LAVA, 15, 0.8F);
			find(s, Sight.ENDERMAN, 30, 0.2F);
		}
	}

	/** Time passes: hunger, healing, night and monsters. */
	private float pass(Survivor s, int ticks, float danger) {
		s.time += ticks;
		s.clock += ticks;
		s.food = Math.max(0, s.food - ticks / 1500F);
		float r = 0;
		if (s.food >= 17) s.health = Math.min(20, s.health + ticks / 80F * 0.5F);
		else if (s.food <= 0 && s.health > 1) s.health = Math.max(1, s.health - ticks / 80F);
		float risk = danger * ticks / 1200F * (s.dim == Survivor.NETHER ? 0.8F : s.night() ? 0.9F : 0.12F) * (mode == SURVIVE ? 0.6F + level : 0.8F);
		if (rng.chance(Math.min(0.9, risk))) {
			s.enemies = Math.min(4, s.enemies + 1);
			r -= wound(s, rng.range(1, 5));
		}
		// Monsters do not wait until somebody has finished the wood.
		if (s.enemies > 0 && ticks > 60) r -= wound(s, s.enemies * rng.range(0.5F, 3) * Math.min(3, ticks / 200F));
		return r;
	}

	private float wound(Survivor s, float damage) {
		float d = damage * (1 - 0.14F * s.plates()) * (s.has(Item.SHIELD) > 0 ? 0.75F : 1);
		s.health -= d;
		if (s.health <= 0) s.dead = true;
		return d * 0.015F;
	}

	private int walk(float blocks) {
		// 5.6 blocks per second for somebody who can sprint and jump, much less for somebody who stumbles around.
		return (int) (blocks * 20 / (1.6F + 4 * move) / pace);
	}

	private float act(int i, Survivor s, Deed d) {
		s.steps++;
		int where = s.dim;
		float r = -0.003F;
		boolean ok;
		if (!lore.knows(d)) {
			// It has no idea that this is possible.
			ok = false;
			r += pass(s, 5, 0.3F);
		} else if (d.crafts()) {
			float worth = s.craft(d);
			ok = worth >= 0;
			if (ok) r += worth;
			r += pass(s, !ok ? 20 : d == Deed.SMELT || d == Deed.COOK ? 900 : 30, 0.3F);
		} else {
			int before = s.time;
			float worth = world(i, s, d);
			ok = worth > -100;
			if (ok) r += worth;
			else if (s.time == before) r += pass(s, d.ordinal() > Deed.REPAIR.ordinal() ? 10 : 40, 1);
		}
		if (mode == PROGRESS && archive != null) archive.note(where, d, ok);
		if (!ok) r -= 0.02F;
		// What hardly anybody ever does is a little more interesting, until enough have tried it to know what it is good for.
		else if (mode == PROGRESS && archive != null && quest.has(d)) r += 0.06F * archive.use(d);
		if (s.fortress && !s.dead) r += learn(i, Deed.FIND_FORTRESS.ordinal());
		if (s.near[Sight.ENDERMAN.ordinal()] >= 0 && rng.chance(0.3)) s.near[Sight.ENDERMAN.ordinal()] = -1;
		s.fails = ok ? 0 : s.fails + 1;
		s.last = d.ordinal();
		s.lastFailed = !ok;
		if (!s.dead) r += s.check() * (mode == SURVIVE ? 0.4F : mode == RESOURCE ? 0.3F : 1);
		if (mode == SURVIVE) r += (s.dead ? 0 : 0.01F);
		return r;
	}

	private static final float NO = -1000;

	private float learn(int i, int what) {
		return lore.learn(what, names == null ? "Jemand" : names[i], generation);
	}

	/** Trying out something nobody in the group understands. The bot does not know what it will lead to, if to anything. */
	private float attempt(int i, Survivor s, Deed kind) {
		Lore.Option o = lore.pick(s, kind, rng);
		if (o == null) return NO;
		if (o.hidden() < 0) return pass(s, kind == Deed.TRY_BREAK ? 160 : 40, 0.6F) + lore.miss(o);
		if (o.hidden() == Lore.POUR) return pass(s, walk(s.near[Sight.LAVA.ordinal()]) + 60, 1) + (s.dead ? 0 : learn(i, Lore.POUR));
		Deed d = Deed.values()[o.hidden()];
		if (d.crafts()) {
			// Right idea, but without a workbench or with too little of it nothing happens, and nobody tells why.
			float worth = s.craft(d);
			return worth < 0 ? NO : worth + pass(s, d == Deed.SMELT || d == Deed.COOK ? 900 : 40, 0.3F) + learn(i, d.ordinal());
		}
		if (d == Deed.ENTER_END && s.has(Item.EYE) < 10) {
			// One eye is enough to see that they fit.
			s.inv[Item.EYE.ordinal()]--;
			return pass(s, 60, 0.6F) + (s.dead ? 0 : learn(i, d.ordinal()));
		}
		if (d.ordinal() > Deed.REPAIR.ordinal()) {
			float r = world(i, s, d);
			return r < -100 || s.dead ? r : r + learn(i, d.ordinal());
		}
		int load = s.load(), dim = s.dim, crystals = s.crystals, need = s.ruinNeed;
		float r = world(i, s, d);
		if (r < -100 || s.dead) return r;
		boolean proof = switch (d) {
			case EAT, FIND_STRONGHOLD, HIT_DRAGON -> true;
			case PORTAL, ENTER_END -> s.dim != dim;
			case FILL -> s.has(Item.WATER) > 0;
			case CAST -> s.frame;
			case REPAIR -> s.frame || s.ruinNeed < need;
			case CRYSTALS -> s.crystals < crystals;
			default -> s.load() > load;
		};
		return proof ? r + learn(i, d.ordinal()) : r;
	}

	private float gather(int i, Survivor s, Sight sight, Item item, int pick, int least, int most, int ticksEach, float search, int searchTicks, float danger) {
		if (s.dim != Survivor.OVERWORLD || s.pick() < pick) return NO;
		int k = sight.ordinal();
		float r = 0;
		if (s.near[k] < 0) {
			// Nothing known, so it has to be searched for first.
			r += pass(s, (int) (searchTicks / (0.5F + 0.7F * move)), danger);
			if (s.dead) return r;
			if (stock[k] <= 0 || !rng.chance(search)) return r - 0.01F;
			s.near[k] = 6;
		}
		int n = Math.min(least + rng.below(most - least + 1), (int) Math.ceil(stock[k]));
		if (n <= 0) {
			s.near[k] = -1;
			return NO;
		}
		int speed = Math.max(1, s.pick() - pick + 1);
		r += pass(s, walk(s.near[k]) + n * ticksEach / speed, danger);
		if (s.dead) return r;
		stock[k] -= n;
		r += s.gain(item, n);
		if (mode == RESOURCE) {
			points[i] += item == Item.DIAMOND ? n * 5 : item == Item.RAW_IRON ? n * 2 : item == Item.COBBLE ? 0 : n;
			r += (item == Item.DIAMOND ? n * 5 : item == Item.RAW_IRON ? n * 2 : item == Item.COBBLE ? 0 : n) * 0.05F;
		}
		// Sometimes there is more right next to it.
		s.near[k] = rng.chance(0.45) ? rng.range(4, 20) : -1;
		return r;
	}

	/** A fight decides itself by skill and equipment. @return worth, negative if it hurt */
	private float duel(Survivor s, float strength, int foes) {
		float power = 0.35F + fight * 1.1F + s.sword() * 0.22F;
		float hurt = strength * foes / power * rng.range(0.5F, 1.5F);
		float r = pass(s, (int) (foes * 160 / power), 0.3F);
		return r - wound(s, hurt);
	}

	private float world(int i, Survivor s, Deed d) {
		boolean home = s.dim == Survivor.OVERWORLD;
		switch (d) {
			case EXPLORE -> {
				float r = pass(s, walk(60), 1);
				look(s, 1);
				if (s.dim == Survivor.NETHER && !s.fortress && rng.chance(0.06)) s.fortress = true;
				if (!s.dead && quest.lives() && quest != Quest.SPEEDRUN) {
					if (s.dim == Survivor.NETHER && !s.bastion && rng.chance(0.05)) {
						s.bastion = true;
						r += learn(i, Deed.FIND_BASTION.ordinal());
					}
					if (home && s.near[Sight.WATER.ordinal()] >= 0 && rng.chance(0.05)) r += learn(i, rng.chance(0.5) ? Deed.SEA.ordinal() : Deed.MONUMENT.ordinal());
				}
				// Ruins of old portals stand around in both worlds.
				if (!s.dead && s.dim != Survivor.END && rng.chance(0.025)) {
					if (home && !s.frame && !s.portal && s.near[Sight.RUIN.ordinal()] < 0) ruin(s);
					r += learn(i, Lore.RING);
				}
				return r;
			}
			case DIG -> {
				if (!home) return NO;
				boolean tool = s.pick() > 0;
				float r = pass(s, tool ? 1100 : 500, tool ? 1.4F : 0.8F);
				find(s, Sight.STONE, 4, 0.95F);
				if (tool) {
					find(s, Sight.COAL, 12, 0.5F);
					find(s, Sight.IRON, 12, 0.5F);
					find(s, Sight.DIAMOND, 12, 0.18F);
					find(s, Sight.LAVA, 16, 0.3F);
					if (quest == Quest.EFFECTS && !s.dead && rng.chance(0.05)) r += learn(i, rng.chance(0.5) ? Deed.TRIALS.ordinal() : Deed.SCREAM.ordinal());
				}
				return r;
			}
			case TRY_BREAK, TRY_HIT, TRY_USE, TRY_MIX -> {
				return attempt(i, s, d);
			}
			case WOOD -> {
				return gather(i, s, Sight.TREE, Item.LOG, 0, 3, 6, 60, 0.5F, 500, 1);
			}
			case STONE -> {
				return gather(i, s, Sight.STONE, Item.COBBLE, 1, 8, 16, 22, 0.8F, 300, 0.8F);
			}
			case COAL_ORE -> {
				return gather(i, s, Sight.COAL, Item.COAL, 1, 3, 8, 45, 0.55F, 900, 1.3F);
			}
			case IRON_ORE -> {
				return gather(i, s, Sight.IRON, Item.RAW_IRON, 2, 2, 6, 45, 0.5F, 1200, 1.4F);
			}
			case DIAMOND_ORE -> {
				return gather(i, s, Sight.DIAMOND, Item.DIAMOND, 3, 1, 4, 45, 0.4F, 2600, 1.6F);
			}
			case GRAVEL -> {
				return gather(i, s, Sight.GRAVEL, Item.FLINT, 0, 1, 2, 160, 0.5F, 500, 1);
			}
			case OBSIDIAN_BLOCK -> {
				if (!home || s.pick() < 4 || s.has(Item.WATER) == 0) return NO;
				return gather(i, s, Sight.LAVA, Item.OBSIDIAN, 4, 4, 8, 190, 0.45F, 1500, 1.4F);
			}
			case FILL -> {
				if (!home || s.has(Item.BUCKET) == 0 || s.has(Item.WATER) > 0) return NO;
				float r = pass(s, s.near[Sight.WATER.ordinal()] < 0 ? 900 : walk(s.near[Sight.WATER.ordinal()]), 1);
				if (s.near[Sight.WATER.ordinal()] < 0 && !rng.chance(0.6)) return r;
				s.inv[Item.BUCKET.ordinal()]--;
				return r + s.gain(Item.WATER, 1);
			}
			case HUNT -> {
				float r = gather(i, s, Sight.ANIMAL, Item.RAW_MEAT, 0, 2, 5, 60, 0.45F, 600, 1);
				if (r > -100 && s.lastFailed == false && rng.chance(0.4)) r += s.gain(Item.FEATHER, 1 + rng.below(2));
				if (r > -100 && quest == Quest.NETHERITE && !s.lastFailed && rng.chance(0.35)) r += s.gain(Item.WOOL, 1 + rng.below(3));
				return r;
			}
			case FIGHT -> {
				if (s.enemies == 0) return NO;
				float r = duel(s, 3.2F, s.enemies);
				if (s.dead) return r;
				r += 0.04F * s.enemies;
				if (home && rng.chance(0.35 * s.enemies)) r += s.gain(Item.STRING, 1 + rng.below(2));
				if (home && rng.chance(0.25 * s.enemies)) r += s.gain(Item.ARROW, 1 + rng.below(3));
				s.enemies = 0;
				return r;
			}
			case FLEE -> {
				if (s.enemies == 0) return NO;
				float r = pass(s, walk(40), 0.5F);
				if (rng.chance(0.4 + 0.5 * move)) s.enemies = 0;
				return r;
			}
			case SHELTER -> {
				if (s.dim == Survivor.END || s.pick() == 0 && s.has(Item.COBBLE) + s.has(Item.PLANK) < 6) return NO;
				s.enemies = 0;
				int left = 24000 - s.clock % 24000;
				return pass(s, s.night() ? Math.min(left, 6000) : 600, 0.03F);
			}
			case EAT -> {
				float w = s.eat();
				if (w < 0) return NO;
				return w + pass(s, 32, 0.5F);
			}
			case PORTAL -> {
				if (s.dim == Survivor.END) {
					// The way home opens when the dragon is dead.
					if (s.dragon > 0) return NO;
					float r = pass(s, 200, 0);
					s.dim = Survivor.OVERWORLD;
					Arrays.fill(s.near, -1);
					look(s, 0.6F);
					return r;
				}
				if (!s.portal) {
					if (!home || !s.frame && s.has(Item.OBSIDIAN) < 10 || s.has(Item.LIGHTER) == 0) return NO;
					if (!s.frame) s.inv[Item.OBSIDIAN.ordinal()] -= 10;
					s.portal = true;
				}
				float r = pass(s, 200 + walk(30), 0.6F);
				s.dim = 1 - s.dim;
				s.enemies = 0;
				Arrays.fill(s.near, -1);
				look(s, 0.6F);
				return r;
			}
			case CAST -> {
				if (!home || s.frame || s.portal || s.has(Item.WATER) == 0 || s.has(Item.COBBLE) < 8) return NO;
				int k = Sight.LAVA.ordinal();
				float r = 0;
				if (s.near[k] < 0) {
					r += pass(s, (int) (1500 / (0.5F + 0.7F * move)), 1.4F);
					if (s.dead || !rng.chance(0.45)) return r;
					s.near[k] = 6;
				}
				// Ten times to the lava and back, with a mold of stone and one bucket.
				r += pass(s, walk(s.near[k]) + 10 * (90 + walk(10)), 1);
				if (!s.dead && rng.chance(0.3 * (1.2 - move))) r -= wound(s, rng.range(3, 9));
				if (s.dead) return r;
				s.inv[Item.COBBLE.ordinal()] -= 2;
				s.near[k] = -1;
				// Some puddles are too small.
				if (!rng.chance(0.75)) return r;
				s.frame = true;
				return r + s.reach(Milestone.CAST);
			}
			case REPAIR -> {
				return home ? repair(s) : NO;
			}
			case FIND_FORTRESS -> {
				if (s.dim != Survivor.NETHER || s.fortress) return NO;
				float r = pass(s, walk(220), 1.2F);
				if (!s.dead && rng.chance(0.4)) s.fortress = true;
				return r;
			}
			case BLAZES -> {
				if (s.dim != Survivor.NETHER || !s.fortress) return NO;
				float r = duel(s, 5.5F, 2);
				if (s.dead) return r;
				return r + s.gain(Item.ROD, rng.below(3));
			}
			case ENDERMEN -> {
				if (s.dim == Survivor.OVERWORLD && !s.night()) return NO;
				float r = pass(s, s.dim == Survivor.END ? 40 : walk(90), 1);
				if (s.dead) return r;
				if (s.dim != Survivor.END && !rng.chance(0.6)) return r;
				r += duel(s, 5, 1);
				return s.dead ? r : r + s.gain(Item.PEARL, rng.below(3));
			}
			case FIND_STRONGHOLD -> {
				if (!home || s.stronghold || s.has(Item.EYE) < 1) return NO;
				if (rng.chance(0.3)) s.inv[Item.EYE.ordinal()]--;
				float r = pass(s, walk(700), 0.8F);
				if (!s.dead && rng.chance(0.55)) s.stronghold = true;
				return r;
			}
			case ENTER_END -> {
				if (!home || !s.stronghold || s.has(Item.EYE) < 10 && !s.gate) return NO;
				float r = pass(s, 500, 0.8F);
				if (s.dead) return r;
				if (!s.gate) s.inv[Item.EYE.ordinal()] = 0;
				s.gate = true;
				s.dim = Survivor.END;
				s.enemies = 0;
				Arrays.fill(s.near, -1);
				return r;
			}
			case CRYSTALS -> {
				if (s.dim != Survivor.END || s.crystals == 0) return NO;
				boolean bow = s.has(Item.BOW) > 0 && s.has(Item.ARROW) > 2;
				float r = pass(s, bow ? 160 : 600, 0) - wound(s, rng.range(0, bow ? 4 : 9) * (1.3F - fight * 0.6F));
				if (bow) s.inv[Item.ARROW.ordinal()] -= 2 + rng.below(2);
				if (!s.dead && rng.chance(bow ? 0.5 + 0.4 * fight : 0.35 + 0.4 * move)) {
					s.crystals--;
					r += 0.12F;
				}
				return r;
			}
			case HIT_DRAGON -> {
				if (s.dim != Survivor.END || s.dragon <= 0) return NO;
				float r = pass(s, 400, 0) - wound(s, rng.range(2, 11) * (1.3F - fight * 0.7F));
				if (s.dead) return r;
				float hit = Math.min(s.dragon, (4 + s.sword() * 3) * (0.6F + 2 * fight) * rng.range(0.5F, 1.5F));
				s.dragon = Math.min(200, s.dragon - hit + (s.dragon - hit > 0 ? s.crystals * 3 : 0));
				return r + (s.crystals < 3 ? hit * 0.008F : 0);
			}
			case GIVE -> {
				if (mode != COOP) return NO;
				return give(s) ? 0.02F : NO;
			}
			default -> {
				return quest == Quest.NETHERITE || quest == Quest.EFFECTS ? further(s, d) : NO;
			}
		}
	}

	/** The things that only matter for the other goals. Times and chances are rough, taken from how long good players need. */
	private float further(Survivor s, Deed d) {
		boolean home = s.dim == Survivor.OVERWORLD, nether = s.dim == Survivor.NETHER;
		float quick = 1 / (0.5F + 0.7F * move);
		switch (d) {
			case GOLD_ORE -> {
				if (nether ? s.pick() < 1 : !home || s.pick() < 3) return NO;
				float r = pass(s, (int) ((nether ? 700 : 1500) * quick), nether ? 1.2F : 1.4F);
				return s.dead || !rng.chance(nether ? 0.75 : 0.5) ? r : r + s.gain(Item.GOLD, 1 + rng.below(nether ? 3 : 5));
			}
			case FIND_BASTION -> {
				if (!nether || s.bastion) return NO;
				float r = pass(s, walk(260), 1.2F);
				if (!s.dead && rng.chance(0.4)) s.bastion = true;
				return r;
			}
			case LOOT_BASTION -> {
				if (!nether || !s.bastion) return NO;
				float r = duel(s, 7, 2) + (s.dead ? 0 : pass(s, 900, 1));
				if (s.dead) return r;
				s.bastion = false;
				r += s.reach(Milestone.BASTION) + s.gain(Item.GOLD, 2 + rng.below(12));
				if (rng.chance(0.4)) r += s.gain(Item.TEMPLATE, 1);
				if (quest == Quest.NETHERITE && rng.chance(0.15) && s.has(Item.DIAMOND_ARMOR) + s.has(Item.NETHERITE_ARMOR) < 4) r += s.gain(Item.DIAMOND_ARMOR, 1);
				if (rng.chance(0.15)) r += s.gain(Item.SCRAP, 1);
				if (quest == Quest.EFFECTS && rng.chance(0.3)) r += s.gain(Item.SPECTRAL, 2 + rng.below(4));
				return r;
			}
			case DEBRIS -> {
				if (!nether || s.pick() < 4) return NO;
				// Two long tunnels at the bottom of the Nether.
				float r = pass(s, 2600, 0.7F);
				return s.dead ? r : r + s.gain(Item.DEBRIS, rng.below(3));
			}
			case BLAST_DEBRIS -> {
				if (!nether || s.pick() < 4 || s.has(Item.BED) == 0) return NO;
				s.inv[Item.BED.ordinal()]--;
				float r = pass(s, 700, 0.7F) - wound(s, rng.range(0, 7) * (1.3F - move * 0.6F));
				return s.dead ? r : r + s.gain(Item.DEBRIS, rng.below(3));
			}
			case WARTS -> {
				if (!nether || !s.fortress) return NO;
				float r = pass(s, 700, 1.4F);
				return s.dead || !rng.chance(0.6) ? r : r + s.gain(Item.WART, 3 + rng.below(6));
			}
			case HERBS -> {
				if (!home) return NO;
				float r = pass(s, (int) (1800 * quick), 1);
				return s.dead || !rng.chance(0.7) ? r : r + s.gain(Item.HERB, 2 + rng.below(4));
			}
			case NETHER_HERBS -> {
				if (!nether) return NO;
				float r = duel(s, 4.5F, 1) + (s.dead ? 0 : pass(s, 700, 1));
				return s.dead || !rng.chance(0.5) ? r : r + s.gain(Item.TEAR, 1);
			}
			case TRIALS -> {
				if (!home || s.pick() < 2) return NO;
				float r = pass(s, (int) (3000 * quick), 1) + (s.dead ? 0 : duel(s, 5.5F, 2));
				if (s.dead) return r;
				if (rng.chance(0.7)) r += s.gain(Item.BREEZE, 1);
				if (rng.chance(0.6)) r += s.gain(Item.BOTTLE, 1 + rng.below(2));
				if (rng.chance(0.25)) r += s.gain(Item.APPLE, 1);
				return r;
			}
			case FISH -> {
				if (!home) return NO;
				float r = pass(s, (int) (1500 * quick), 0.7F);
				return s.dead || !rng.chance(0.6) ? r : r + s.gain(Item.PUFFER, 1 + rng.below(2));
			}
			case FLOWERS -> {
				if (!home) return NO;
				float r = pass(s, (int) (1100 * quick), 0.8F);
				return s.dead || !rng.chance(0.7) ? r : r + s.gain(Item.STEW, 1);
			}
			case GLOWSTONE -> {
				if (!nether) return NO;
				float r = pass(s, 700, 1.1F) - (rng.chance(0.3 * (1.2 - move)) ? wound(s, rng.range(2, 8)) : 0);
				return s.dead ? r : r + s.gain(Item.GLOW, 2 + rng.below(6));
			}
			case SKULLS -> {
				if (!nether || !s.fortress) return NO;
				float r = duel(s, 5.5F, 2) + (s.dead ? 0 : pass(s, 900, 0.8F));
				return s.dead || !rng.chance(0.22) ? r : r + s.gain(Item.SKULL, 1);
			}
			case WITHER -> {
				if (s.dim == Survivor.END || s.has(Item.SKULL) < 3) return NO;
				s.inv[Item.SKULL.ordinal()] -= 3;
				float r = duel(s, 17, 1) + (s.dead ? 0 : pass(s, 1800, 0));
				return s.dead ? r : r + s.gain(Item.STAR, 1) + s.gain(Item.ROSE, 2);
			}
			case SEA -> {
				if (!home) return NO;
				float r = pass(s, (int) (3600 * quick), 0.8F);
				if (s.dead) return r;
				if (rng.chance(0.3)) r += s.gain(Item.HEART, 1);
				return r + s.gain(Item.SHELL, rng.below(4));
			}
			case SHULKERS -> {
				if (s.dim != Survivor.END || s.dragon > 0) return NO;
				float r = pass(s, (int) (4000 * quick), 0) + (s.dead ? 0 : duel(s, 6, 2));
				return s.dead || !rng.chance(0.55) ? r : r + s.gain(Item.SHULKER, 1);
			}
			case BASE -> {
				if (!home || s.base || s.has(Item.BEACON) == 0 || s.has(Item.CONDUIT) == 0 || s.has(Item.IRON) < 32) return NO;
				s.inv[Item.BEACON.ordinal()] = s.inv[Item.CONDUIT.ordinal()] = 0;
				s.inv[Item.IRON.ordinal()] -= 32;
				float r = pass(s, 5000, 0.6F);
				if (!s.dead) s.base = true;
				return r;
			}
			case MONUMENT -> {
				return visit(s, Boost.FATIGUE, null, home && s.base, 1800, 3);
			}
			case OMEN -> {
				return visit(s, Boost.OMEN, Item.BOTTLE, true, 32, 0);
			}
			case VILLAGE -> {
				if (!s.feels(Boost.OMEN)) return NO;
				float r = visit(s, Boost.RAID, null, home, 500, 0);
				if (r > -100) s.until[Boost.OMEN.ordinal()] = 0;
				return r;
			}
			case CHAMBER -> {
				if (!s.feels(Boost.OMEN)) return NO;
				float r = visit(s, Boost.TRIAL, null, home, 1200, 1);
				if (r > -100) s.until[Boost.OMEN.ordinal()] = 0;
				return r;
			}
			case RAID -> {
				if (!home || !s.feels(Boost.RAID)) return NO;
				float r = pass(s, 5000, 0) + duel(s, 6, 3);
				if (s.dead || !rng.chance(0.8)) return r;
				s.feel(Boost.HERO);
				return r;
			}
			case DRINK_ALL -> {
				return visit(s, Boost.DRINKS, Item.DRINK, true, 60, 0);
			}
			case DRINK_FIRE -> {
				return visit(s, Boost.FIRE, Item.FIRE_DRINK, true, 40, 0);
			}
			case DRINK_WIND -> {
				return visit(s, Boost.WIND, Item.WIND_DRINK, true, 50, 0);
			}
			case EAT_APPLE -> {
				float r = visit(s, Boost.APPLE, Item.APPLE, true, 32, 0);
				if (r > -100) s.health = Math.min(20, s.health + 4);
				return r;
			}
			case EAT_PUFFER -> {
				return visit(s, Boost.PUFFER, Item.PUFFER, true, 32, 3);
			}
			case EAT_STEW -> {
				return visit(s, Boost.BLIND, Item.STEW, true, 32, 0);
			}
			case GLOW_ARROW -> {
				return s.has(Item.BOW) == 0 ? NO : visit(s, Boost.GLOW, Item.SPECTRAL, true, 30, 2);
			}
			case OPEN_SHULKER -> {
				return visit(s, Boost.FLOAT, null, home && s.has(Item.SHULKER) > 0, 25, 2);
			}
			case SCREAM -> {
				// The base stands above an ancient city, otherwise it would be much too far.
				return visit(s, Boost.DARK, null, home && s.base, 30, 0);
			}
			case SMELL_ROSE -> {
				return visit(s, Boost.WITHER, null, s.has(Item.ROSE) > 0, 20, 2);
			}
			default -> {
				return NO;
			}
		}
	}

	private float visit(Survivor s, Boost b, Item uses, boolean can, int ticks, float hurt) {
		if (!can || uses != null && s.has(uses) == 0) return NO;
		if (uses != null) s.inv[uses.ordinal()]--;
		float r = pass(s, ticks, 0.3F) - (hurt > 0 ? wound(s, hurt * rng.range(0.5F, 1.5F)) : 0);
		if (!s.dead) s.feel(b);
		return r;
	}

	/** What is left of an old portal: a few blocks are missing, some are crying and of no use, and there is a chest. */
	private void ruin(Survivor s) {
		s.near[Sight.RUIN.ordinal()] = rng.range(8, 40);
		s.ruinCry = rng.below(4);
		s.ruinNeed = Math.min(9, s.ruinCry + rng.below(6) + (s.ruinCry == 0 ? 1 : 0));
		s.ruinLooted = false;
	}

	private float repair(Survivor s) {
		int k = Sight.RUIN.ordinal();
		if (s.near[k] < 0 || s.frame || s.portal) return NO;
		boolean dig = s.ruinCry > 0 && s.pick() > 0, water = s.has(Item.WATER) > 0;
		if (s.ruinLooted && !dig && s.has(Item.OBSIDIAN) == 0 && !water) return NO;
		float r = pass(s, walk(s.near[k]) + 60, 1);
		s.near[k] = 4;
		if (s.dead) return r;
		if (!s.ruinLooted) {
			s.ruinLooted = true;
			if (rng.chance(0.5)) r += s.gain(Item.OBSIDIAN, 1 + rng.below(2));
			if (rng.chance(0.5)) r += s.gain(Item.FLINT, 1 + rng.below(4));
			if (rng.chance(0.6)) r += s.gain(Item.LIGHTER, 1);
			if (rng.chance(0.5)) r += s.gain(Item.IRON, 1);
		}
		// Seconds with an iron pickaxe: 42. It yields nothing, but then it is out of the way.
		int[] each = {0, 2500, 1250, 833, 188};
		while (s.ruinCry > 0 && s.pick() > 0) {
			r += pass(s, each[s.pick()], 0.8F);
			if (s.dead) return r;
			s.ruinCry--;
		}
		if (s.ruinCry > 0) return r;
		int own = Math.min(s.ruinNeed, s.has(Item.OBSIDIAN));
		s.inv[Item.OBSIDIAN.ordinal()] -= own;
		s.ruinNeed -= own;
		r += pass(s, own * 10, 1);
		// Most of them stand in a puddle of lava.
		if (!s.dead && s.ruinNeed > 0 && water && (s.near[Sight.LAVA.ordinal()] >= 0 || rng.chance(0.6))) {
			r += pass(s, s.ruinNeed * (90 + walk(10)), 1);
			s.ruinNeed = 0;
		}
		if (s.dead || s.ruinNeed > 0) return r;
		s.frame = true;
		s.near[k] = -1;
		return r + s.reach(Milestone.RUIN);
	}

	/** Hands what is left over to whoever has the least of it. */
	private boolean give(Survivor s) {
		boolean any = false;
		for (Item item : new Item[]{Item.LOG, Item.COBBLE, Item.COAL, Item.RAW_IRON, Item.IRON, Item.MEAT, Item.RAW_MEAT, Item.PLANK}) {
			int spare = s.has(item) - item.need / 2;
			if (spare <= 1) continue;
			Survivor poor = null;
			for (int i = 0; i < bots.length; i++) if (active[i] && bots[i] != s && (poor == null || bots[i].has(item) < poor.has(item))) poor = bots[i];
			if (poor == null || poor.has(item) >= s.has(item) - 1) continue;
			int n = Math.min(spare, (s.has(item) - poor.has(item)) / 2);
			if (n <= 0) continue;
			s.inv[item.ordinal()] -= n;
			poor.gain(item, n);
			any = true;
		}
		if (any) s.time += 100;
		return any;
	}
}
