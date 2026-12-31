package dev.kilabor.macro;

import java.util.Arrays;

/** Everything a bot owns, knows and has achieved. The simulation and the bots in a real world share it. */
public final class Survivor {
	/** What a bot can have seen somewhere. */
	public enum Sight {TREE, STONE, COAL, IRON, DIAMOND, GRAVEL, WATER, LAVA, ANIMAL, ENDERMAN}

	public static final int SIGHTS = Sight.values().length, OVERWORLD = 0, NETHER = 1, END = 2;
	public static final int OBS = Item.COUNT * 2 + 14 + SIGHTS * 2 + Milestone.COUNT + Deed.COUNT + 1 + 4 + 8 + Lore.OBS + dev.kilabor.sim.Senses.GENES;

	public final int[] inv = new int[Item.COUNT];
	/** Most that was ever owned, so that the same thing is not rewarded twice. */
	public final int[] most = new int[Item.COUNT];
	/** Distance in blocks, or -1 if nothing is known. */
	public final float[] near = new float[SIGHTS];
	public final boolean[] done = new boolean[Milestone.COUNT];
	/** Ticks until each step was reached. */
	public final int[] when = new int[Milestone.COUNT];
	public float health, food;
	public int dim, enemies, time, clock, last, fails, steps, crystals;
	public float dragon;
	public boolean fortress, stronghold, portal, lastFailed, dead;
	/** 0 survival, 1 competition, 2 playing through, 3 together. */
	public int mode;
	public int mates;
	public final int[] team = new int[7];
	public float[] genes;
	/** What the group knows. */
	public Lore lore = new Lore();

	public Survivor() {
		reset();
	}

	public void reset() {
		Arrays.fill(inv, 0);
		Arrays.fill(most, 0);
		Arrays.fill(near, -1);
		Arrays.fill(done, false);
		Arrays.fill(when, 0);
		health = food = 20;
		dim = enemies = time = fails = steps = 0;
		clock = 1000;
		last = -1;
		crystals = 10;
		dragon = 200;
		fortress = stronghold = portal = lastFailed = dead = false;
	}

	public void set(Survivor o) {
		System.arraycopy(o.inv, 0, inv, 0, inv.length);
		System.arraycopy(o.most, 0, most, 0, most.length);
		System.arraycopy(o.near, 0, near, 0, near.length);
		System.arraycopy(o.done, 0, done, 0, done.length);
		System.arraycopy(o.when, 0, when, 0, when.length);
		health = o.health;
		food = o.food;
		dim = o.dim;
		enemies = o.enemies;
		time = o.time;
		clock = o.clock;
		last = o.last;
		lastFailed = o.lastFailed;
		fails = o.fails;
		steps = o.steps;
		crystals = o.crystals;
		dragon = o.dragon;
		fortress = o.fortress;
		stronghold = o.stronghold;
		portal = o.portal;
		dead = o.dead;
	}

	public int has(Item i) {
		return inv[i.ordinal()];
	}

	public boolean night() {
		return clock % 24000 > 13000;
	}

	public int pick() {
		return has(Item.DIAMOND_PICK) > 0 ? 4 : has(Item.IRON_PICK) > 0 ? 3 : has(Item.STONE_PICK) > 0 ? 2 : has(Item.WOOD_PICK) > 0 ? 1 : 0;
	}

	public int sword() {
		return has(Item.DIAMOND_SWORD) > 0 ? 4 : has(Item.IRON_SWORD) > 0 ? 3 : has(Item.STONE_SWORD) > 0 ? 2 : has(Item.WOOD_SWORD) > 0 ? 1 : 0;
	}

	/** Puts something in the pockets. @return what it is worth for learning, only what is still needed counts */
	public float gain(Item item, int count) {
		int i = item.ordinal(), cap = item.need * 3;
		inv[i] = Math.min(64, inv[i] + count);
		int before = Math.min(most[i], cap), now = Math.min(inv[i], cap);
		most[i] = Math.max(most[i], inv[i]);
		float worth = switch (item) {
			case ROD, PEARL, EYE -> 0.12F;
			case OBSIDIAN, DIAMOND -> 0.1F;
			case RAW_IRON, IRON -> 0.03F;
			case PLANK, STICK -> 0.005F;
			case ARROW, STRING, FEATHER, COBBLE, COAL, POWDER -> 0.01F;
			case IRON_SWORD, DIAMOND_SWORD, ARMOR, BOW -> 0.2F;
			case STONE_SWORD, WOOD_SWORD, LIGHTER -> 0.15F;
			default -> 0.02F;
		};
		return Math.max(0, now - before) * worth;
	}

	public boolean can(Deed d) {
		if (d.table && has(Item.TABLE) == 0) return false;
		if (d == Deed.SMELT || d == Deed.COOK) if (has(Item.FURNACE) == 0 || has(Item.COAL) + has(Item.LOG) + has(Item.PLANK) == 0) return false;
		if (d.out.need == 1 && has(d.out) > 0) return false;
		if (d.out == Item.ARMOR && has(Item.ARMOR) >= 4) return false;
		for (int i = 0; i < d.from.length; i++) if (has(d.from[i]) < d.cost[i]) return false;
		return true;
	}

	/** @return worth of it for learning, or -1 if the recipe does not work out */
	public float craft(Deed d) {
		if (!can(d)) return -1;
		float worth = 0;
		for (int k = 0; k < d.times; k++) {
			for (int i = 0; i < d.from.length; i++) if (has(d.from[i]) < d.cost[i]) return worth;
			if ((d == Deed.SMELT || d == Deed.COOK) && k == 0) {
				Item fuel = has(Item.COAL) > 0 ? Item.COAL : has(Item.PLANK) > 0 ? Item.PLANK : has(Item.LOG) > 0 ? Item.LOG : null;
				if (fuel == null) return worth;
				inv[fuel.ordinal()]--;
			}
			for (int i = 0; i < d.from.length; i++) inv[d.from[i].ordinal()] -= d.cost[i];
			worth += gain(d.out, d.amount);
		}
		return worth;
	}

	public float eat() {
		Item i = has(Item.MEAT) > 0 ? Item.MEAT : has(Item.RAW_MEAT) > 0 ? Item.RAW_MEAT : null;
		if (i == null || food > 19) return -1;
		inv[i.ordinal()]--;
		float before = food;
		food = Math.min(20, food + (i == Item.MEAT ? 8 : 3));
		float worth = (food - before) * 0.004F;
		return worth + reach(Milestone.FOOD);
	}

	public float reach(Milestone m) {
		if (done[m.ordinal()]) return 0;
		done[m.ordinal()] = true;
		when[m.ordinal()] = time;
		return m.worth;
	}

	/** Looks at what is there and marks the steps it proves. @return their worth */
	public float check() {
		float r = 0;
		if (most[Item.LOG.ordinal()] > 0) r += reach(Milestone.WOOD);
		if (has(Item.TABLE) > 0) r += reach(Milestone.TABLE);
		if (has(Item.WOOD_PICK) > 0) r += reach(Milestone.WOOD_PICK);
		if (has(Item.COBBLE) > 0) r += reach(Milestone.STONE);
		if (has(Item.STONE_PICK) > 0) r += reach(Milestone.STONE_PICK);
		if (has(Item.COAL) > 0) r += reach(Milestone.COAL);
		if (has(Item.FURNACE) > 0) r += reach(Milestone.FURNACE);
		if (has(Item.IRON) > 0) r += reach(Milestone.IRON);
		if (has(Item.SHIELD) > 0) r += reach(Milestone.SHIELD);
		if (has(Item.IRON_PICK) > 0) r += reach(Milestone.IRON_PICK);
		if (has(Item.ARMOR) >= 4) r += reach(Milestone.ARMOR);
		if (has(Item.WATER) > 0) r += reach(Milestone.BUCKET);
		if (has(Item.DIAMOND) > 0) r += reach(Milestone.DIAMOND);
		if (has(Item.DIAMOND_PICK) > 0) r += reach(Milestone.DIAMOND_PICK);
		if (has(Item.OBSIDIAN) >= 10) r += reach(Milestone.OBSIDIAN);
		if (dim == NETHER) r += reach(Milestone.NETHER);
		if (fortress) r += reach(Milestone.FORTRESS);
		if (has(Item.ROD) > 0) r += reach(Milestone.ROD);
		if (has(Item.PEARL) > 0) r += reach(Milestone.PEARL);
		if (has(Item.EYE) >= 12) r += reach(Milestone.EYES);
		if (stronghold) r += reach(Milestone.STRONGHOLD);
		if (dim == END) r += reach(Milestone.END);
		if (dragon <= 0) r += reach(Milestone.DRAGON);
		return r;
	}

	/** Everything in the pockets together. */
	public int load() {
		int n = 0;
		for (int v : inv) n += v;
		return n;
	}

	public int reached() {
		int n = 0;
		for (boolean b : done) if (b) n++;
		return n;
	}

	public void observe(float[] o, int at) {
		Arrays.fill(o, at, at + OBS, 0);
		int i = at;
		for (Item item : Item.values()) {
			int n = inv[item.ordinal()];
			o[i++] = n > 0 ? 1 : 0;
			o[i++] = Math.min(1.5F, (float) n / item.need);
		}
		o[i++] = health / 20;
		o[i++] = food / 20;
		o[i + dim] = 1;
		i += 3;
		o[i++] = night() ? 1 : 0;
		o[i++] = clock % 24000 / 24000F;
		o[i++] = Math.min(1, enemies / 3F);
		o[i++] = fortress ? 1 : 0;
		o[i++] = stronghold ? 1 : 0;
		o[i++] = portal ? 1 : 0;
		o[i++] = crystals / 10F;
		o[i++] = dragon / 200;
		o[i++] = Math.min(1, fails / 5F);
		for (float n : near) {
			o[i++] = n >= 0 ? 1 : 0;
			o[i++] = n >= 0 ? Math.max(0, 1 - n / 60) : 0;
		}
		for (boolean b : done) o[i++] = b ? 1 : 0;
		if (last >= 0) o[i + last] = 1;
		i += Deed.COUNT;
		o[i++] = lastFailed ? 1 : 0;
		o[i + mode] = 1;
		i += 4;
		o[i++] = Math.min(1, mates / 4F);
		for (int t : team) o[i++] = Math.min(1.5F, t / 10F);
		lore.observe(this, o, i);
		i += Lore.OBS;
		if (genes != null) System.arraycopy(genes, 0, o, i, genes.length);
	}
}
