package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

/** One bot and one exercise of the movement academy. */
public final class MoveEnv extends Env {
	public static final int W = 40, H = 46;
	/** Number of the first exercise among all skills. */
	private final int base;
	static final float FALL = 0.5F, LATE = 0.5F;
	/** Only this one, or -1 for all in turn. */
	public int only = -1;
	public Task task = Task.RUN;
	private double[][] way;
	private int at, stable, built;
	private double last, length;

	public MoveEnv(Grid grid, int base, Rng rng) {
		super(grid, 1, rng);
		this.base = base;
	}

	@Override
	protected void setup() {
		task = Task.values()[only >= 0 ? only : rng.below(Task.COUNT)];
		skill = base + task.ordinal();
		level = (float) levels.applyAsDouble(skill);
		Fighter f = bots[0];
		Grid g = arena.grid;
		g.clear();
		f.team = 0;
		abyss = 1;
		at = stable = built = 0;
		limit = 400;
		switch (task) {
			case RUN -> run(f, g);
			case JUMP -> jump(f, g);
			case BRIDGE -> bridge(f, g);
			case MLG -> mlg(f, g);
			case CLUTCH -> clutch(f, g);
			case TOWER -> tower(f, g);
		}
		goals[0].task = task.ordinal();
		aim();
		last = distance();
	}

	private void aim() {
		double[] a = way[Math.min(at, way.length - 1)], b = way[Math.min(at + 1, way.length - 1)];
		goals[0].set(a[0], a[1], a[2], b[0], b[1], b[2]);
	}

	private double distance() {
		Fighter f = bots[0];
		double dx = goals[0].x - f.x, dy = goals[0].y - f.y, dz = goals[0].z - f.z;
		return Math.sqrt(dx * dx + dz * dz) + 0.5 * Math.abs(dy);
	}

	private void run(Fighter f, Grid g) {
		int[][] high = new int[W][W];
		float a = rng.range(0.12F, 0.3F), b = rng.range(0, 9), c = rng.range(0, 9), amp = level * 3.2F;
		for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
			high[x][z] = 6 + Math.round((float) (amp * (Math.sin(x * a + b) + Math.sin(z * a * 1.2 + c)) / 2));
			g.fill(x, Math.max(0, high[x][z] - 2), z, x, high[x][z] - 1, z, Grid.SOLID);
		}
		int things = Math.round(level * 26);
		for (int i = 0; i < things; i++) {
			int x = rng.below(W), z = rng.below(W), kind = rng.below(4), len = 2 + rng.below(4), sx = rng.below(2);
			for (int k = 0; k < len; k++) {
				int px = x + k * sx, pz = z + k * (1 - sx);
				if (px >= W || pz >= W) break;
				int y = high[px][pz];
				if (kind == 0) g.fill(px, y, pz, px, y + 2, pz, Grid.WALL);
				else if (kind == 1) g.set(px, y, pz, Grid.PLACED);
				else {
					byte liquid = kind == 2 || level < 0.4 ? Grid.WATER : Grid.LAVA;
					g.set(px, y - 1, pz, liquid);
				}
			}
		}
		way = new double[3][];
		double px = W / 2.0, pz = W / 2.0;
		for (int i = 0; i < 3; i++) for (int tries = 0; ; tries++) {
			double t = rng.range(0, 6.28F), r = rng.range(2.5F, 5 + level * 9);
			double nx = Math.floor(px + Math.cos(t) * r) + 0.5, nz = Math.floor(pz + Math.sin(t) * r) + 0.5;
			if (nx < 2 || nz < 2 || nx > W - 2 || nz > W - 2) continue;
			int ix = (int) nx, iz = (int) nz, y = high[ix][iz];
			if (tries < 40 && (g.get(ix, y, iz) != Grid.AIR || !Grid.solid(g.get(ix, y - 1, iz)))) continue;
			way[i] = new double[]{nx, y, nz};
			px = nx;
			pz = nz;
			break;
		}
		int sy = high[W / 2][W / 2];
		g.fill(W / 2 - 1, sy, W / 2 - 1, W / 2, sy + 2, W / 2, Grid.AIR);
		g.fill(W / 2 - 1, sy - 1, W / 2 - 1, W / 2, sy - 1, W / 2, Grid.SOLID);
		f.equip(Kit.BARE);
		f.place(W / 2.0, sy + 0.01, W / 2.0, rng.range(-180, 180));
	}

	private void jump(Fighter f, Grid g) {
		int n = 3 + Math.round(level * 2), half = level < 0.5 ? 1 : 0, y = 12;
		way = new double[n][];
		double t = rng.below(4) * 90;
		int x = W / 2 - (int) Math.round(Math.cos(t * Body.DEG) * 14), z = W / 2 - (int) Math.round(Math.sin(t * Body.DEG) * 14);
		g.fill(x - 1, y - 1, z - 1, x + 1, y - 1, z + 1, Grid.SOLID);
		f.equip(Kit.BARE);
		f.place(x + 0.5, y, z + 0.5, (float) (t - 90) + rng.range(-20, 20) * (1 + level * 3));
		int from = 1;
		for (int i = 0; i < n; i++) {
			int gap = 1 + rng.below(1 + Math.round(level * 2.4F));
			int step = from + gap + half + 1, side = level > 0.3 ? rng.below(3) - 1 : 0;
			if (step * (n - i) > 40) step = from + half + 2;
			x += (int) Math.round(Math.cos(t * Body.DEG)) * step + (int) Math.round(Math.sin(t * Body.DEG)) * side;
			z += (int) Math.round(Math.sin(t * Body.DEG)) * step + (int) Math.round(Math.cos(t * Body.DEG)) * side;
			if (level > 0.5 && gap < 3) y = Math.clamp(y + rng.below(3) - 1, 8, 16);
			g.fill(x - half, y - 1, z - half, x + half, y - 1, z + half, i == n - 1 ? Grid.GOAL : Grid.SOLID);
			way[i] = new double[]{x + 0.5, y, z + 0.5};
			from = half;
		}
		limit = 300;
	}

	private void bridge(Fighter f, Grid g) {
		int len = 1 + Math.round(level * 17), y = 14, turn = rng.below(4), cx = turn == 0 ? 1 : turn == 2 ? -1 : 0, cz = turn == 1 ? 1 : turn == 3 ? -1 : 0;
		int x = W / 2 - cx * 12, z = W / 2 - cz * 12;
		g.fill(x - 1, y - 1, z - 1, x + 1, y - 1, z + 1, Grid.SOLID);
		int gx = x + cx * (len + 3), gz = z + cz * (len + 3);
		g.fill(gx - 1, y - 1, gz - 1, gx + 1, y - 1, gz + 1, Grid.GOAL);
		way = new double[][]{{gx + 0.5, y, gz + 0.5}};
		length = len;
		f.equip(new Kit(0, 0, false, 0, false, 0, 64, false, 0));
		float ahead = (float) Math.toDegrees(Math.atan2(-cx, cz));
		// At first the bot stands there ready to build, later it has to turn around on its own.
		boolean ready = rng.unit() > level * 1.2F - 0.2F;
		// Sometimes right above the edge, where a single click already places the first block. That is how they get the idea.
		float out = rng.chance(0.5) ? rng.range(1.62F, 1.78F) : rng.range(0.9F, 1.62F);
		f.place(x + 0.5 + cx * (ready ? out : 0), y, z + 0.5 + cz * (ready ? out : 0), Body.wrap(ahead + (ready ? 180 + rng.range(-8, 8) : rng.range(-180, 180))));
		if (ready) f.pitch = rng.range(76, 85);
		limit = 200 + len * 25;
	}

	private void mlg(Fighter f, Grid g) {
		int high = 5 + Math.round(level * 32);
		g.fill(8, 3, 8, W - 9, 3, W - 9, Grid.SOLID);
		if (rng.chance(level * 0.5)) for (int i = 0; i < 30; i++) {
			int x = 10 + rng.below(W - 20), z = 10 + rng.below(W - 20);
			g.set(x, 4, z, Grid.SOLID);
		}
		way = new double[][]{{W / 2.0, 4, W / 2.0}};
		f.equip(new Kit(0, 0, false, 0, false, 0, 0, true, 0));
		f.place(W / 2.0 + rng.range(-3, 3), 4 + high + rng.range(-0.9F, 0.9F), W / 2.0 + rng.range(-3, 3), rng.range(-180, 180));
		f.pitch = Math.clamp(90 - rng.range(0, 25 + level * 90), -20, 90);
		f.vy = -rng.unit() * 0.5;
		f.vx = rng.gauss() * 0.08 * level;
		f.vz = rng.gauss() * 0.08 * level;
		limit = 160;
	}

	private void clutch(Fighter f, Grid g) {
		int y = 20, turn = rng.below(4), cx = turn == 0 ? 1 : turn == 2 ? -1 : 0, cz = turn == 1 ? 1 : turn == 3 ? -1 : 0, x = W / 2, z = W / 2;
		g.fill(x - 1, y - 14, z - 1, x + 1, y - 1, z + 1, Grid.SOLID);
		way = new double[][]{{x + 0.5, y, z + 0.5}};
		f.equip(new Kit(0, 0, false, 0, false, 0, 64, false, 0));
		float back = (float) Math.toDegrees(Math.atan2(cx, -cz)), wild = 10 + level * 70;
		f.place(x + 0.5 + cx * 1.6, y, z + 0.5 + cz * 1.6, Body.wrap(back + rng.range(-wild, wild)));
		f.pitch = Math.clamp(55 + rng.range(-1, 1) * (15 + level * 60), -30, 88);
		double push = 0.25 + level * 0.35 + rng.range(0, 0.1F);
		f.vx = cx * push + rng.gauss() * 0.04;
		f.vz = cz * push + rng.gauss() * 0.04;
		f.vy = 0.1 + level * 0.25;
		limit = 120;
	}

	private void tower(Fighter f, Grid g) {
		int up = 1 + Math.round(level * 9);
		g.fill(10, 3, 10, W - 11, 3, W - 11, Grid.SOLID);
		way = new double[][]{{W / 2 + 0.5, 4 + up, W / 2 + 0.5}};
		f.equip(new Kit(0, 0, false, 0, false, 0, 64, false, 0));
		f.place(W / 2 + 0.5, 4, W / 2 + 0.5, rng.range(-180, 180));
		f.pitch = Math.clamp(90 - rng.range(0, 10 + level * 90), 0, 90);
		limit = 100 + up * 30;
	}

	@Override
	protected void hurt(Fighter who, Fighter by, float amount) {
		reward[0] -= Math.min(20, amount) * 0.03F;
	}

	@Override
	protected void died(Fighter who, Fighter by) {
		// Falling has to be better than not daring to try at all.
		reward[0] -= task == Task.JUMP ? 0.35F : task == Task.BRIDGE ? FALL : 1;
		end(0, false, false);
		over = true;
	}

	@Override
	protected void built(Fighter who, int x, int y, int z) {
		if (task != Task.BRIDGE) return;
		double now = Math.abs(goals[0].x - x - 0.5) + Math.abs(goals[0].z - z - 0.5);
		// Only a block that makes the bridge longer is worth something, not one that is put on the other side from afar.
		if (y == 13 && now < stable - 0.5 && now > stable - 1.5) {
			reward[0] += 0.5F;
			built++;
			stable = (int) Math.round(now);
		}
	}

	@Override
	protected void before() {
		if (task == Task.BRIDGE && tick == 1) stable = (int) length + 2;
	}

	@Override
	protected void after() {
		if (over) return;
		Fighter f = bots[0];
		reward[0] -= 0.002F;
		if (f.fumbled) {
			f.fumbled = false;
			reward[0] -= 0.002F;
		}
		double now = distance();
		switch (task) {
			case RUN, JUMP, BRIDGE -> {
				// For a bridge only ground under the feet counts, otherwise everybody runs up and jumps into the depths.
				if (task != Task.BRIDGE || f.ground) {
					reward[0] += (float) (last - now) * (task == Task.BRIDGE ? 0.2F : 0.1F);
					last = now;
				}
				double dx = goals[0].x - f.x, dz = goals[0].z - f.z;
				boolean there = dx * dx + dz * dz < (task == Task.JUMP ? 0.8 : task == Task.BRIDGE ? 2.2 : 0.8) && Math.abs(goals[0].y - f.y) < 1.1 && (f.ground || f.water);
				if (there && task == Task.BRIDGE && built < length * 0.75) {
					// Jumping across is no bridge. Without this rule that is all they ever learn.
					reward[0] -= 1;
					end(0, false, false);
					over = true;
				} else if (there) {
					reward[0] += 1F / way.length;
					if (++at >= way.length) win(0.5F);
					else {
						aim();
						last = distance();
					}
				}
			}
			case MLG -> {
				if (f.water) win(1);
				else if (f.ground) {
					end(0, false, false);
					over = true;
				}
			}
			case CLUTCH -> {
				if (f.y < 10) f.lose(arena, null, 1000);
				else if (f.ground && tick > 6) {
					if (++stable > 6) win(1);
				} else stable = 0;
			}
			case TOWER -> {
				if (f.ground) {
					double miss = Math.abs(goals[0].y - f.y);
					reward[0] += (float) (last - miss) * 0.2F;
					last = miss;
					if (miss < 0.2) win(0.5F);
				}
			}
		}
	}

	private void win(float bonus) {
		reward[0] += bonus;
		end(0, true, false);
		over = true;
	}

	@Override
	protected void timeout() {
		reward[0] -= task == Task.JUMP ? 0.9F : task == Task.BRIDGE ? LATE : 0.3F;
		end(0, false, true);
		over = true;
	}

	/** Blocks per second for a bridge. */
	@Override
	protected float extra(int i) {
		return task == Task.BRIDGE ? (float) (length * 20 / Math.max(1, tick)) : task == Task.MLG ? 5 + level * 32 : 0;
	}
}
