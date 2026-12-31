package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

/** Bots against monsters that get harder and harder. */
public final class BossEnv extends Env {
	public static final int[][] STAGES = {
			{Mob.ZOMBIE}, {Mob.SPIDER}, {Mob.ZOMBIE, Mob.ZOMBIE}, {Mob.SKELETON}, {Mob.CREEPER}, {Mob.ZOMBIE, Mob.SKELETON}, {Mob.ENDERMAN},
			{Mob.BLAZE}, {Mob.ZOMBIE, Mob.SPIDER, Mob.SKELETON}, {Mob.BLAZE, Mob.BLAZE}, {Mob.RAVAGER}, {Mob.DRAGON}};
	private static final int SIZE = 36, FLOOR = 4;
	private int count;
	private final double[] last;

	public BossEnv(Grid grid, int bots, int skill, Rng rng) {
		super(grid, bots, rng);
		this.skill = skill;
		last = new double[bots];
		limit = 1200;
	}

	/** Which stage belongs to a difficulty. */
	public static int stage(float level) {
		return Math.clamp((int) (level * STAGES.length), 0, STAGES.length - 1);
	}

	@Override
	protected void setup() {
		level = (float) levels.applyAsDouble(skill);
		int stage = stage(level);
		Grid g = arena.grid;
		g.clear();
		g.fill(1, FLOOR - 1, 1, SIZE - 2, FLOOR - 1, SIZE - 2, Grid.SOLID);
		for (int y = FLOOR; y < FLOOR + 3; y++) for (int i = 0; i < SIZE; i++) {
			g.set(i, y, 0, Grid.WALL);
			g.set(i, y, SIZE - 1, Grid.WALL);
			g.set(0, y, i, Grid.WALL);
			g.set(SIZE - 1, y, i, Grid.WALL);
		}
		int tier = 1 + rng.below(4);
		if (stage > 6) tier = Math.max(3, tier);
		boolean bow = stage == STAGES.length - 1 || rng.chance(0.4);
		Kit kit = new Kit(tier, rng.chance(0.3) ? tier : 0, bow, 32, rng.chance(0.6), tier, 0, false, stage > 8 ? 2 : 0);
		for (int i = 0; i < bots.length; i++) {
			Fighter f = bots[i];
			f.team = 0;
			f.equip(kit);
			f.place(SIZE / 2.0 + i * 1.5 - 1, FLOOR, SIZE / 2.0, rng.range(-180, 180));
			goals[i].task = -1;
			last[i] = Double.NaN;
		}
		count = STAGES[stage].length;
		for (int kind : STAGES[stage]) {
			Mob m = new Mob(kind);
			double a = rng.range(0, 6.28F), r = rng.range(5, 12);
			m.place(SIZE / 2.0 + Math.cos(a) * r, kind == Mob.DRAGON ? FLOOR + 10 : FLOOR, SIZE / 2.0 + Math.sin(a) * r, 0);
			arena.fighters.add(m);
		}
	}

	@Override
	protected void hurt(Fighter who, Fighter by, float amount) {
		int i = index(who), j = by == null ? -1 : index(by);
		if (i >= 0) reward[i] -= amount * 0.04F;
		if (j >= 0) reward[j] += amount / Math.max(20, who.maxHealth);
	}

	@Override
	protected void died(Fighter who, Fighter by) {
		if (who.kind > 0) {
			count--;
			// A creeper that blew itself up counts as well, if somebody is left.
			for (int i = 0; i < bots.length; i++) if (active[i]) reward[i] += 0.5F / bots.length;
			return;
		}
		int i = index(who);
		reward[i] -= 1;
		end(i, false, false);
	}

	@Override
	protected void after() {
		boolean any = false;
		for (int i = 0; i < bots.length; i++) if (!bots[i].dead) {
			any = true;
			Fighter f = bots[i], t = null;
			double near = 1e9;
			for (Fighter o : arena.fighters) if (o.kind > 0 && !o.dead) {
				double q = (o.x - f.x) * (o.x - f.x) + (o.z - f.z) * (o.z - f.z);
				if (q < near) {
					near = q;
					t = o;
				}
			}
			if (t == null) continue;
			double dx = t.x - f.x, dz = t.z - f.z, face = (-Math.sin(f.yaw * Body.DEG) * dx + Math.cos(f.yaw * Body.DEG) * dz) / (Math.sqrt(near) + 1e-6), now = 0.25 * face;
			if (!Double.isNaN(last[i])) reward[i] += (float) (now - last[i]);
			last[i] = now;
			reward[i] -= 0.0005F;
		}
		if (any && count > 0) return;
		over = true;
		for (int i = 0; i < bots.length; i++) if (active[i]) {
			reward[i] += 1;
			end(i, true, false);
		}
	}
}
