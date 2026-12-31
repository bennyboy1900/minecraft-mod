package dev.kilabor.sim;

import dev.kilabor.learn.Rng;

import java.util.Arrays;

/** One exercise for one or more bots, from the start until it is decided. Then it starts again. */
public abstract class Env {
	/** How an attempt ended. */
	public static final class Result {
		public int skill;
		/** Index of the bot in its {@link Env}. */
		public int bot;
		public boolean success;
		public boolean draw;
		public float level, reward;
		/** In ticks. */
		public int time;
		public float extra;
		public Fighter fighter;
	}

	public interface Listener {
		void ended(Env env, Result result);
	}

	public final Arena arena;
	public final Fighter[] bots;
	public final Goal[] goals;
	public final float[] reward, sum;
	/** 0 goes on, 1 over, 2 cut off by the clock. */
	public final byte[] done;
	public final boolean[] active;
	public Listener listener;
	/** How hard it is, from 0 to 1. */
	public float level;
	/** Asked for the difficulty before each start. */
	public java.util.function.IntToDoubleFunction levels = s -> 0;
	protected final Rng rng;
	public int tick;
	protected int limit = 600;
	public boolean over = true;
	public int skill;
	/** Falling below this is the end. */
	protected double abyss = 1;
	public float pace = 1;

	protected Env(Grid grid, int count, Rng rng) {
		this.rng = rng;
		arena = new Arena(grid, rng);
		arena.env = this;
		bots = new Fighter[count];
		goals = new Goal[count];
		for (int i = 0; i < count; i++) {
			bots[i] = new Fighter();
			goals[i] = new Goal();
		}
		reward = new float[count];
		sum = new float[count];
		done = new byte[count];
		active = new boolean[count];
	}

	protected abstract void setup();

	public final void reset() {
		arena.fighters.clear();
		arena.arrows.clear();
		arena.carts.clear();
		arena.rails.clear();
		Arrays.fill(sum, 0);
		Arrays.fill(done, (byte) 0);
		Arrays.fill(active, true);
		tick = 0;
		over = false;
		for (Fighter f : bots) f.pace = pace;
		setup();
		for (Fighter f : bots) if (!arena.fighters.contains(f)) arena.fighters.add(f);
	}

	/** One decision. The keys of all bots are already set. */
	public final void step() {
		Arrays.fill(reward, 0);
		Arrays.fill(done, (byte) 0);
		for (int i = 0; i < Act.TICKS && !over; i++) tick();
		for (int i = 0; i < bots.length; i++) sum[i] += reward[i];
	}

	/** One tick of the game. */
	public final void tick() {
		tick++;
		before();
		for (Fighter f : arena.fighters) {
			if (f.dead) continue;
			if (f instanceof Mob m) m.think(arena);
			else {
				f.turn(f.turnYaw, f.turnPitch);
				f.hands(arena);
				f.habits();
			}
		}
		for (Fighter f : arena.fighters) {
			if (f.dead) continue;
			f.physics(arena.grid);
			confine(f);
			if (f.kind == 0) {
				if (f.landed > 3) f.lose(arena, null, (float) Math.ceil(f.landed - 3));
				if (f.lava && tick % 10 == 0) f.lose(arena, null, 4);
			}
			if (!f.dead && f.y < abyss) f.lose(arena, null, 1000);
		}
		arena.arrows();
		arena.carts();
		after();
		if (!over && tick >= limit) timeout();
	}

	protected void before() {
	}

	/** Keeps somebody inside who could fly over the walls. */
	protected void confine(Fighter f) {
	}

	protected abstract void after();

	protected void timeout() {
		for (int i = 0; i < bots.length; i++) if (active[i]) end(i, false, true);
		over = true;
	}

	protected void hurt(Fighter who, Fighter by, float amount) {
	}

	protected void died(Fighter who, Fighter by) {
	}

	protected void built(Fighter who, int x, int y, int z) {
	}

	public final int index(Fighter f) {
		for (int i = 0; i < bots.length; i++) if (bots[i] == f) return i;
		return -1;
	}

	protected final void end(int i, boolean success, boolean cut) {
		if (!active[i]) return;
		active[i] = false;
		done[i] = (byte) (cut ? 2 : 1);
		if (listener == null) return;
		Result r = new Result();
		r.skill = skill;
		r.bot = i;
		r.success = success;
		r.draw = cut && !success;
		r.level = level;
		r.reward = sum[i] + reward[i];
		r.time = tick;
		r.extra = extra(i);
		r.fighter = bots[i];
		listener.ended(this, r);
	}

	protected float extra(int i) {
		return 0;
	}
}
