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
	private final double[] last;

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

	@Override
	protected void setup() {
		winner = -1;
		level = (float) levels.applyAsDouble(skill);
		if (template != null) ((Voxels) arena.grid).copy(template);
		else if (!custom) {
			Grid g = arena.grid;
			g.clear();
			g.fill(1, FLOOR - 1, 1, size - 2, FLOOR - 1, size - 2, Grid.SOLID);
			for (int y = FLOOR; y < FLOOR + 3; y++) for (int i = 0; i < size; i++) {
				g.set(i, y, 0, Grid.WALL);
				g.set(i, y, size - 1, Grid.WALL);
				g.set(0, y, i, Grid.WALL);
				g.set(size - 1, y, i, Grid.WALL);
			}
			ground(g);
		}
		Kit kit = preset == Kit.Preset.MIXED ? random(rng) : preset.kit;
		float turn = rng.range(0, 360), out = rng.range(2.5F, 9);
		for (int i = 0; i < bots.length; i++) {
			Fighter f = bots[i];
			f.team = i % teams;
			f.equip(kit);
			if (spawns != null) {
				double[] s = spawns[i % spawns.length];
				f.place(s[0], s[1], s[2], (float) s[3]);
			} else {
				double a = (turn + 360.0 * f.team / teams) * Body.DEG, r = size > SIZE ? size / 2.0 - 3 - rng.unit() * size / 4 : Math.min(10, out), side = (i / teams - (bots.length / teams - 1) / 2.0) * 1.5;
				double x = size / 2.0 + Math.cos(a) * r - Math.sin(a) * side, z = size / 2.0 + Math.sin(a) * r + Math.cos(a) * side;
				f.place(x, FLOOR, z, (float) Math.toDegrees(Math.atan2(-(size / 2.0 - x), size / 2.0 - z)) + rng.range(-40, 40));
				for (int up = 1; up < 6 && !f.free(arena.grid, x, f.y, z); up++) f.y = FLOOR + up;
			}
			goals[i].task = -1;
			last[i] = Double.NaN;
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
		int i = index(who), j = by == null ? -1 : index(by);
		if (i >= 0) reward[i] -= amount * 0.04F;
		if (j >= 0) reward[j] += amount * 0.05F;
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
			reward[i] -= 0.0004F;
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
