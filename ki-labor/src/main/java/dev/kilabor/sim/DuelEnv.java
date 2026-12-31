package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

/** Bots against bots: duels, teams or everybody against everybody. */
public final class DuelEnv extends Env {
	public static final int SIZE = 26, FLOOR = 4;
	private final int teams, size;
	public Kit.Preset preset = Kit.Preset.MIXED;
	/** The place is already there and must not be changed. */
	public boolean custom;
	public double[][] spawns;
	/** An arena somebody built, copied in before each fight. */
	public Voxels template;
	public int winner = -1;
	/** Picks the things for the next fight if the preset stands for many. Null for all of them alike. */
	public java.util.function.Function<Rng, Kit.Preset> choose;
	/** What this fight is about. */
	public Kit.Preset kind = Kit.Preset.SWORD;
	/** What everybody outside of team 0 has, null for the same. And what it was in this fight. */
	public Kit.Preset other;
	public Kit.Preset rivals = Kit.Preset.SWORD;
	/** Whether this is practice, where not every fight has to be a fair one. */
	public boolean training;
	/** How often both have little health left, how often only one of them has, and how often they have different things. */
	public float endgame, handicap, versus;
	/** How much the hints for single parts of a trick count, from 0 to 1. */
	public java.util.function.ToDoubleFunction<Kit.Preset> help = k -> 1;
	/**
	 * How often a fight starts right before the interesting moment: somebody is up in the air with a mace, or a minecart
	 * already stands next to the opponent. Nobody would find out by chance what that is good for.
	 */
	public float lift;
	/** Whether everybody started unhurt and with all things. */
	public boolean fair = true;
	/** How many times longer than usual a fight may take. */
	public int patience = 1;
	private final double[] last;
	/** What the hints were already given for: smashes, lunges, stabs, blasts, minecarts and wind charges. */
	private final int[][] seen;
	/** When somebody last flew towards the other one with Lunge. */
	private final int[] leap;
	/** When somebody was last hurt. */
	private int struck;

	/** @param teams number of teams, the bots are spread evenly */
	public DuelEnv(Grid grid, int count, int teams, int skill, Rng rng) {
		this(grid, count, teams, skill, SIZE, rng);
	}

	public DuelEnv(Grid grid, int count, int teams, int skill, int size, Rng rng) {
		super(grid, count, rng);
		this.size = size;
		this.teams = teams;
		this.skill = skill;
		last = new double[count];
		seen = new int[count][6];
		leap = new int[count];
		limit = 1200 + Math.max(0, count - 6) * 25;
	}

	public static Kit random(Rng rng) {
		int tier = 1 + rng.below(4), armor = Math.max(0, tier - rng.below(3));
		return switch (rng.below(6)) {
			case 0 -> new Kit(tier, 0, false, 0, false, armor, 0, false, 0);
			case 1 -> new Kit(0, tier, false, 0, rng.chance(0.5), armor, 0, false, 0);
			case 2 -> new Kit(tier, tier, false, 0, true, armor, 0, false, 0);
			case 3 -> new Kit(Math.min(2, tier), 0, true, 24, false, armor, 0, false, 0);
			case 4 -> new Kit(tier, tier, true, 12, true, armor, 0, false, 1);
			default -> Kit.Preset.SWORD.kit;
		};
	}

	/** All ways of fighting that are different enough to be counted separately. */
	public static final Kit.Preset[] ARTS = {Kit.Preset.MACE, Kit.Preset.SPEAR_MACE, Kit.Preset.SPEAR, Kit.Preset.CART, Kit.Preset.TOTEM, Kit.Preset.SWORD, Kit.Preset.SHIELD, Kit.Preset.AXE, Kit.Preset.BOW, Kit.Preset.FULL, Kit.Preset.FISTS};

	private Kit.Preset draw(Kit.Preset of) {
		return of == Kit.Preset.ALL ? choose != null ? choose.apply(rng) : ARTS[rng.below(ARTS.length)] : of;
	}

	private Kit pack(Kit.Preset of) {
		Kit kit = of == Kit.Preset.MIXED ? random(rng) : of.kit;
		// Without the weapon everybody already knows, only the new one is left to win with.
		if (training && kit.arms().special() && rng.chance(0.35)) {
			fair = false;
			return kit.pure(rng.below(4));
		}
		return kit;
	}

	/** Something else that is about as good. */
	private Kit.Preset match(Kit.Preset of) {
		for (int i = 0; i < 20; i++) {
			Kit.Preset p = ARTS[rng.below(ARTS.length)];
			if (p != of && p.kit.armor() == of.kit.armor()) return p;
		}
		return of;
	}

	@Override
	protected void setup() {
		winner = -1;
		struck = 0;
		fair = true;
		kind = draw(preset);
		boolean mixed = training && other == null && !kind.many() && rng.chance(versus);
		rivals = other != null ? draw(other) : mixed ? match(kind) : kind;
		Kit kit = pack(kind), second = rivals == kind ? kit : pack(rivals);
		if (rivals != kind) fair = false;
		limit = ((Math.max(kit.armor(), second.armor()) == 5 ? 2400 : 1200) + Math.max(0, bots.length - 6) * 25) * patience;
		level = (float) levels.applyAsDouble(skill);
		if (template != null) ((Voxels) arena.grid).copy(template);
		else if (!custom) {
			Grid g = arena.grid;
			g.clear();
			g.fill(1, FLOOR - 1, 1, size - 2, FLOOR - 1, size - 2, Grid.SOLID);
			for (int y = FLOOR; y < FLOOR + (kit.flies() || second.flies() ? 7 : 3); y++) for (int i = 0; i < size; i++) {
				g.set(i, y, 0, Grid.WALL);
				g.set(i, y, size - 1, Grid.WALL);
				g.set(0, y, i, Grid.WALL);
				g.set(size - 1, y, i, Grid.WALL);
			}
			ground(g);
		}
		float turn = rng.range(0, 360), out = rng.range(2.5F, 9);
		for (int i = 0; i < bots.length; i++) {
			Fighter f = bots[i];
			f.team = i % teams;
			f.equip(f.team == 0 ? kit : second);
			if (spawns != null) {
				double[] s = spawns[i % spawns.length];
				f.place(s[0], s[1], s[2], (float) s[3]);
			} else {
				double a = (turn + 360.0 * f.team / teams) * Body.DEG, r = size > SIZE ? size / 2.0 - 3 - rng.unit() * size / 4 : Math.min(10, out), side = (i / teams - (bots.length / teams - 1) / 2.0) * 1.5;
				double x = size / 2.0 + Math.cos(a) * r - Math.sin(a) * side, z = size / 2.0 + Math.sin(a) * r + Math.cos(a) * side;
				// Hills and pillars can be in the way. A real player is put there right away, so this comes first.
				double high = FLOOR;
				while (high < FLOOR + 5 && !f.free(arena.grid, x, high, z)) high++;
				f.place(x, high, z, (float) Math.toDegrees(Math.atan2(-(size / 2.0 - x), size / 2.0 - z)) + rng.range(-40, 40));
			}
			goals[i].task = -1;
			last[i] = Double.NaN;
			java.util.Arrays.fill(seen[i], 0);
			seen[i][4] = f.carts;
			leap[i] = -1000;
			seen[i][5] = f.wind;
		}
		if (training && rng.chance(kit.armor() == 5 ? endgame : endgame / 3)) {
			// Fights in netherite last for minutes. Those that start late teach how to bring them to an end.
			fair = false;
			float left = rng.unit(), health = rng.range(4, 20);
			for (Fighter f : bots) {
				f.totems = (int) (left * (f.kit.arms().totems() + 1));
				f.health = Math.min(20, health + rng.range(0, 4));
			}
		} else if (training && rng.chance(handicap)) {
			fair = false;
			int behind = rng.below(teams);
			for (Fighter f : bots) if (f.team == behind) {
				f.health = rng.range(7, 13);
				f.totems /= 2;
			}
		}
		if (training && rng.chance(lift)) {
			fair = false;
			lift();
		}
	}

	private void lift() {
		for (Fighter f : bots) {
			Fighter o = nearest(f);
			if (o == null || !rng.chance(0.6)) continue;
			Kit.Arms k = f.kit.arms();
			if (k.carts() > 0 && spawns == null) {
				double a = rng.range(0, 6.28F), r = rng.range(0.6F, 2);
				double x = Body.floor(o.x + Math.cos(a) * r) + 0.5, z = Body.floor(o.z + Math.sin(a) * r) + 0.5;
				if (arena.grid.get(Body.floor(x), Body.floor(o.y), Body.floor(z)) != Grid.AIR) continue;
				arena.rails.add(new int[]{Body.floor(x), Body.floor(o.y), Body.floor(z)});
				arena.put(f, x, o.y + 0.06, z);
				f.slot = Fighter.BOW;
			} else if (k.mace() || k.spear()) {
				// Half of the time so far away that only a leap with Lunge gets there before the ground does.
				boolean far = k.mace() && k.spear() && rng.chance(0.5);
				double a = rng.range(0, 6.28F), r = far ? rng.range(7, 13) : 0;
				double x = o.x + (far ? Math.cos(a) * r : rng.range(-1, 1) * 4), z = o.z + (far ? Math.sin(a) * r : rng.range(-1, 1) * 4);
				f.lifted = f.y;
				f.x = Math.clamp(x, 2, size - 2.0);
				f.z = Math.clamp(z, 2, size - 2.0);
				f.y += rng.range(4, 13);
				f.slot = k.mace() && !far && (!k.spear() || rng.chance(0.6)) ? Fighter.MACE : Fighter.SPEAR;
				f.yaw = (float) Math.toDegrees(Math.atan2(-(o.x - f.x), o.z - f.z)) + rng.range(-20, 20);
				f.pitch = rng.range(10, 80);
				for (int up = 1; up < 6 && !f.free(arena.grid, f.x, f.y, f.z); up++) f.y++;
			}
		}
	}

	/** Who is thrown up into the air must not come down behind the glass. */
	@Override
	protected void confine(Fighter f) {
		if (custom && spawns != null || template != null || f.y < FLOOR) return;
		double low = 1.3, high = size - 1.3, x = Math.clamp(f.x, low, high), z = Math.clamp(f.z, low, high);
		if (x != f.x) {
			f.x = x;
			f.vx = 0;
		}
		if (z != f.z) {
			f.z = z;
			f.vz = 0;
		}
	}

	/** No two fights take place on the same ground, so that nobody only learns one arena by heart. */
	private void ground(Grid g) {
		int kind = rng.below(10), many = Math.max(1, size * size / (SIZE * SIZE));
		if (kind < 4) return;
		if (kind < 6) for (int k = 0; k < 5 * many; k++) {
			int x = 4 + rng.below(size - 8), z = 4 + rng.below(size - 8), h = 1 + rng.below(2);
			g.fill(x, FLOOR, z, x, FLOOR + h - 1, z, Grid.PLACED);
		}
		else if (kind == 6) {
			// Hills that can be walked up block by block.
			float a = rng.range(0.25F, 0.5F), b = rng.range(0, 6), c = rng.range(0, 6);
			for (int x = 1; x < size - 1; x++) for (int z = 1; z < size - 1; z++) {
				int h = (int) Math.round(1 + Math.sin(x * a + b) * 0.7 + Math.sin(z * a + c) * 0.7);
				if (h > 0) g.fill(x, FLOOR, z, x, FLOOR + h - 1, z, Grid.SOLID);
			}
		} else if (kind == 7) for (int k = 0; k < 4 * many; k++) {
			int x = 3 + rng.below(size - 9), z = 3 + rng.below(size - 9), w = 1 + rng.below(3), d = 1 + rng.below(3);
			g.fill(x, FLOOR - 2, z, x + w, FLOOR - 2, z + d, Grid.SOLID);
			g.fill(x, FLOOR - 1, z, x + w, FLOOR - 1, z + d, Grid.WATER);
		}
		else if (kind == 8) for (int k = 0; k < 3 * many; k++) {
			// Walls to hide behind.
			int x = 4 + rng.below(size - 10), z = 4 + rng.below(size - 10), n = 2 + rng.below(3), along = rng.below(2);
			g.fill(x, FLOOR, z, x + n * along, FLOOR + 2, z + n * (1 - along), Grid.PLACED);
		}
		else {
			// A platform in the middle, whoever stands on it has the high ground.
			int m = size / 2, r = 3 + rng.below(2);
			g.fill(m - r - 1, FLOOR, m - r - 1, m + r + 1, FLOOR, m + r + 1, Grid.SOLID);
			g.fill(m - r, FLOOR + 1, m - r, m + r, FLOOR + 1, m + r, Grid.SOLID);
		}
	}

	@Override
	protected void hurt(Fighter who, Fighter by, float amount) {
		struck = tick;
		int i = index(who), j = by == null ? -1 : index(by);
		// Whoever has totems can be hurt much more often until it is over.
		float k = 1 / (1 + 0.45F * who.kit.arms().totems());
		if (i >= 0) reward[i] -= amount * 0.04F * k;
		if (j >= 0) reward[j] += amount * 0.05F * k;
	}

	@Override
	protected void died(Fighter who, Fighter by) {
		int i = index(who), j = by == null ? -1 : index(by);
		if (j >= 0) reward[j] += 0.5F;
		if (i < 0) return;
		reward[i] -= 0.7F;
		if (bots.length > 2 && teams > 1 && teams < bots.length) return;
		if (alive() <= 1) return;
		if (bots.length <= 12) {
			end(i, false, false);
			return;
		}
		// Among very many the last tenth has done well, and everybody gets something for each one outlived.
		int left = 0;
		for (Fighter f : bots) if (!f.dead) left++;
		reward[i] += 0.6F * (bots.length - left) / bots.length;
		end(i, left < bots.length / 10, false);
	}

	/** In netherite many fights are not decided in time. Then it counts who has clearly done more damage. */
	@Override
	protected void timeout() {
		if (bots.length == 2 && bots[0].kit.armor() == 5 && patience == 1) {
			float a = bots[0].dealt, b = bots[1].dealt;
			int best = a > b * 1.3F + 5 ? 0 : b > a * 1.3F + 5 ? 1 : -1;
			if (best >= 0) {
				winner = bots[best].team;
				for (int i = 0; i < 2; i++) {
					reward[i] += i == best ? 0.5F : -0.3F;
					end(i, i == best, false);
				}
				over = true;
				return;
			}
		}
		// Two who only wait behind their shields have both lost something.
		if (bots.length == 2) for (int i = 0; i < 2; i++) reward[i] -= 0.4F;
		super.timeout();
	}

	/**
	 * A small reward for each part of a trick that takes several steps. Damage alone says nothing about the first of
	 * them, and nobody jumps up on a wind charge by chance and then also hits with a mace.
	 */
	private void hint(int i, Fighter f, Fighter o, double dist) {
		int[] s = seen[i];
		float k = (float) help.applyAsDouble(f.team == 0 ? kind : rivals), before = reward[i];
		if (f.smashes > s[0]) reward[i] += 0.3F;
		// Forwards towards the other one, best of all from the air.
		if (f.lunges > s[1] && f.lunges <= 25 && dist > 3.5 && f.vx * (o.x - f.x) + f.vz * (o.z - f.z) > 0.7 * dist) reward[i] += f.ground ? 0.03F : 0.08F;
		if (f.stabs > s[2]) reward[i] += 0.3F;
		if (f.blasts > s[3]) reward[i] += 0.4F;
		if (f.carts < s[4] && dist < 6) for (Cart c : arena.carts) if (c.by == f && c.age <= 1) reward[i] += Math.hypot(c.x - o.x, c.z - o.z) < 2.5 ? 0.15F : 0.03F;
		if (f.wind < s[5] && f.pitch > 60 && f.wind > f.kit.arms().wind() - 30 && dist < 9) reward[i] += f.ground ? 0.02F : 0.05F;
		reward[i] = before + (reward[i] - before) * k;
		if (f.kit.arms().mace() && f.kit.arms().spear()) {
			// With both of them the leap through the air is what the kit is all about, so that never stops counting.
			if (f.lunges > s[1] && f.lunges <= 25 && !f.ground && dist > 3.5 && f.vx * (o.x - f.x) + f.vz * (o.z - f.z) > 0.7 * dist) {
				reward[i] += 0.12F;
				leap[i] = tick;
			}
			if (f.smashes > s[0] && tick - leap[i] < 50) {
				reward[i] += 0.4F;
				leap[i] = -1000;
			}
		}
		s[0] = f.smashes;
		s[1] = f.lunges;
		s[2] = f.stabs;
		s[3] = f.blasts;
		s[4] = f.carts;
		s[5] = f.wind;
	}

	private int alive() {
		int first = -1, n = 0;
		for (Fighter f : bots) if (!f.dead && f.team != first) {
			if (first < 0) first = f.team;
			n++;
		}
		// Only one, or more than one, is all that matters.
		return n;
	}

	@Override
	protected void after() {
		for (int i = 0; i < bots.length; i++) {
			Fighter f = bots[i];
			if (f.dead) continue;
			Fighter o = nearest(f);
			if (o == null) continue;
			// A tiny hint for the very first steps: looking at the enemy and coming closer is not bad.
			double dx = o.x - f.x, dz = o.z - f.z, dist = Math.sqrt(dx * dx + dz * dz) + 1e-6;
			double face = (-Math.sin(f.yaw * Body.DEG) * dx + Math.cos(f.yaw * Body.DEG) * dz) / dist;
			double now = 0.25 * face - 0.03 * Math.max(3, Math.min(20, dist));
			if (!Double.isNaN(last[i])) reward[i] += (float) (now - last[i]);
			last[i] = now;
			reward[i] -= bots.length == 2 && tick - struck > 160 ? 0.002F : 0.0004F;
			if (training && f.kit.arms().special()) hint(i, f, o, dist);
		}
		if (alive() > 1) return;
		over = true;
		for (Fighter f : bots) if (!f.dead) winner = f.team;
		for (int i = 0; i < bots.length; i++) if (active[i]) {
			boolean won = bots[i].team == winner;
			reward[i] += won ? 1 : -0.3F;
			end(i, won, false);
		}
	}

	public Fighter nearest(Fighter f) {
		Fighter best = null;
		double near = 1e9;
		for (Fighter o : bots) if (o.team != f.team && !o.dead) {
			double q = (o.x - f.x) * (o.x - f.x) + (o.z - f.z) * (o.z - f.z);
			if (q < near) {
				near = q;
				best = o;
			}
		}
		return best;
	}
}
