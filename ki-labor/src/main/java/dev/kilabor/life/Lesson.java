package dev.kilabor.life;

import dev.kilabor.learn.Rng;

import java.util.Arrays;

/**
 * One attempt of a bot: a world, a goal and the rewards. Rewards are paid for what was reached, for getting closer and
 * for discovering something new, never for pressing a particular key.
 */
public final class Lesson {
	public final Life bot = new Life();
	public final Patch patch = new Patch();
	public Place place = patch;
	public Task task = Task.WALK;
	/** A whole run goes on with the next step after each goal. */
	public boolean run;
	public float hard;
	/** Decisions since this goal was set, and since the attempt began. */
	public int time, total;
	/** Goals reached in this attempt. */
	public int reached;
	/** How many of the wanted thing it takes. Beginners are asked for less. */
	public int need;
	/** How many times as long as in practice he may take. The real world is bigger. */
	public float patience = 1;
	public boolean over, won;
	public float reward, sum;
	/** At which tick of the run each step was done, 0 if it was not. */
	public final int[] when = new int[Task.RUN.length];
	private final int[] had = new int[Thing.COUNT];
	private final long[] been = new long[128];
	private double first, best;
	private int count;
	private float crack;

	public void begin(Task t, boolean run, float hard, Rng r) {
		this.run = run;
		this.hard = hard;
		place = patch;
		patch.make(t, run, hard, r, bot);
		enter(t);
	}

	/** A whole run in a world that exists already. The bot has to stand in it. */
	public void begin(Place where) {
		run = true;
		hard = 1;
		place = where;
		patch.ghouls.clear();
		enter(Task.WOOD);
	}

	private void enter(Task t) {
		total = reached = 0;
		over = won = false;
		sum = 0;
		Arrays.fill(when, 0);
		Arrays.fill(been, 0);
		System.arraycopy(bot.got, 0, had, 0, had.length);
		goal(t);
	}

	private void goal(Task t) {
		task = t;
		time = 0;
		crack = 0;
		count = t.thing == null ? 0 : bot.has(t.thing);
		need = run ? t.many : Math.max(1, Math.round(t.many * Math.min(1, hard * 1.25F)));
		bot.tabled = bot.stoked = false;
		first = best = t.led() ? gap() : 0;
	}

	private double gap() {
		double dx = patch.gx - bot.x, dy = patch.gy - bot.y, dz = patch.gz - bot.z;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	public void see(float[] o, int at) {
		Sight.see(bot, place, task, task.led() ? patch.gx : Double.NaN, patch.gy, patch.gz, o, at);
	}

	/** Presses the keys for one decision and lets the world go on. */
	public void act(int[] keys, int at) {
		press(keys, at);
		for (int i = 0; i < Life.HOLD && !over; i++) tick();
		settle();
	}

	public void press(int[] keys, int at) {
		reward = 0;
		bot.press(keys, at);
	}

	public void tick() {
		float health = bot.health, dealt = bot.dealt;
		int kills = bot.kills;
		bot.tick(place);
		if (place == patch) for (int i = 0; i < patch.ghouls.size(); i++) patch.ghouls.get(i).tick(patch, bot);
		if (bot.health < health) reward -= 0.03F * Math.min(health, health - bot.health);
		if (task == Task.FIGHT) {
			float full = 0;
			for (Ghoul g : patch.ghouls) full += g.full;
			reward += (bot.dealt - dealt) / Math.max(1, full);
			reward += (bot.kills - kills) * 0.3F;
		}
		if (task.wants(bot.aim) && bot.yields() && bot.crack > crack) reward += 0.3F / need * (bot.crack - crack);
		crack = bot.crack;
		if (place == patch && bot.y < patch.pit) bot.dead = true;
		if (task == Task.WATER && bot.ground && !bot.dead) done();
		if (bot.dead && !over) {
			over = true;
			reward -= 1;
		}
	}

	private boolean fulfilled() {
		if (task.thing != null) return bot.has(task.thing) >= need;
		return switch (task) {
			case TABLE -> bot.tabled;
			case FURNACE -> bot.stoked;
			case FIGHT -> patch.ghouls.stream().allMatch(Ghoul::dead);
			case WALK, JUMP, BUILD -> bot.ground && Math.abs(bot.x - patch.gx) < 0.9 && Math.abs(bot.z - patch.gz) < 0.9 && Math.abs(bot.y - patch.gy) < 0.6;
			default -> false;
		};
	}

	/** What the decision was worth. */
	public void settle() {
		time++;
		total++;
		reward -= 0.001F;
		// Something he has never had in his hands before. Good or not, it is a discovery.
		for (int i = 0; i < had.length; i++) {
			if (bot.got[i] > 0 && had[i] == 0) reward += 0.15F;
			had[i] = bot.got[i];
		}
		if (task.led()) {
			double d = gap();
			if (d < best) {
				reward += (float) ((best - d) / Math.max(1, first));
				best = d;
			}
		} else if (task.thing != null && need > 1) {
			int n = Math.min(need, bot.has(task.thing));
			if (n > count) {
				reward += (float) (n - count) / need;
				count = n;
			}
		}
		if (!task.led() && task != Task.FIGHT && task != Task.WATER) {
			// Places he has not been to yet.
			int cx = Math.floorDiv((int) bot.x, 3), cy = Math.floorDiv((int) bot.y, 3), cz = Math.floorDiv((int) bot.z, 3), c = (cx * 73856093 ^ cy * 19349663 ^ cz * 83492791) & 8191;
			if ((been[c >> 6] & 1L << c) == 0) {
				been[c >> 6] |= 1L << c;
				reward += 0.01F;
			}
		}
		if (!over && fulfilled()) done();
		if (!over && time >= task.time * patience) over = true;
		sum += reward;
	}

	private void done() {
		reward += 1;
		reached++;
		if (task.step >= 0) when[task.step] = Math.max(1, bot.age);
		if (run && task.step + 1 < Task.RUN.length) {
			Task next = Task.RUN[task.step + 1];
			goal(next);
			// Whoever did more than was asked has the next goal already.
			if (next.thing != null && fulfilled()) done();
			return;
		}
		won = over = true;
	}

	/** What became of each step: + done, a space for not yet. */
	public String way() {
		StringBuilder b = new StringBuilder();
		for (int w : when) b.append(w > 0 ? '+' : ' ');
		return b.toString();
	}

	/** How far this goal is, 0 to 1. */
	public float progress() {
		if (won) return 1;
		if (task.led()) return (float) Math.clamp(1 - best / Math.max(0.1, first), 0, 1);
		if (task == Task.FIGHT) {
			float full = 0, left = 0;
			for (Ghoul g : patch.ghouls) {
				full += g.full;
				left += Math.max(0, g.health);
			}
			return full == 0 ? 0 : 1 - left / full;
		}
		return task.thing == null ? 0 : Math.min(1, bot.has(task.thing) / (float) need);
	}

	/** Whether it ended because the time was up and not because of what he did. */
	public boolean late() {
		return over && !won && !bot.dead;
	}
}
