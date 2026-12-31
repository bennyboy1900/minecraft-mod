package dev.kilabor.macro;

import java.util.Arrays;

/** Everything a bot owns, knows and has achieved. The simulation and the bots in a real world share it. */
public final class Survivor {
	/** What a bot can have seen somewhere. */
	public enum Sight {TREE, STONE, COAL, IRON, DIAMOND, GRAVEL, WATER, LAVA, ANIMAL, ENDERMAN, RUIN}

	public static final int SIGHTS = Sight.values().length, OVERWORLD = 0, NETHER = 1, END = 2;
	/** What the other goals need to know, at the very end so that older networks can go on. */
	private static final int EXTRA = Boost.COUNT + 11;
	public static final int OBS = Item.COUNT * 2 + 17 + SIGHTS * 2 + Milestone.COUNT + Deed.COUNT + 1 + 4 + 8 + Lore.OBS + dev.kilabor.sim.Senses.GENES + EXTRA;

	public final int[] inv = new int[Item.COUNT];
	/** Most that was ever owned, so that the same thing is not rewarded twice. */
	public final int[] most = new int[Item.COUNT];
	/** Distance in blocks, or -1 if nothing is known. */
	public final float[] near = new float[SIGHTS];
	public final boolean[] done = new boolean[Milestone.COUNT];
	/** Steps that turned out not to be needed, because it got further without them. */
	public final boolean[] skipped = new boolean[Milestone.COUNT];
	/** Ticks until each step was reached. */
	public final int[] when = new int[Milestone.COUNT];
	public float health, food;
	public int dim, enemies, time, clock, last, fails, steps, crystals;
	public float dragon;
	public boolean fortress, stronghold, portal, lastFailed, dead;
	/** A finished portal that nobody has lit yet. */
	public boolean frame;
	/** How many blocks the ruin it knows still needs, how many crying ones are in the way, and whether the chest is empty. */
	public int ruinNeed, ruinCry;
	public boolean ruinLooted;
	/** The group trains for this. */
	public Quest quest = Quest.SPEEDRUN;
	/** A bastion it knows and has not emptied yet, a base with beacon and conduit, and an open way into the End. */
	public boolean bastion, base, gate;
	/** When each source of effects runs out. */
	public final int[] until = new int[Boost.COUNT];
	/** Most effects at the same time so far. */
	public int record;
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
		Arrays.fill(skipped, false);
		Arrays.fill(when, 0);
		health = food = 20;
		dim = enemies = time = fails = steps = 0;
		clock = 1000;
		last = -1;
		crystals = 10;
		dragon = 200;
		fortress = stronghold = portal = lastFailed = dead = frame = ruinLooted = false;
		ruinNeed = ruinCry = 0;
		bastion = base = gate = false;
		Arrays.fill(until, 0);
		record = 0;
	}

	public void set(Survivor o) {
		System.arraycopy(o.inv, 0, inv, 0, inv.length);
		System.arraycopy(o.most, 0, most, 0, most.length);
		System.arraycopy(o.near, 0, near, 0, near.length);
		System.arraycopy(o.done, 0, done, 0, done.length);
		System.arraycopy(o.skipped, 0, skipped, 0, skipped.length);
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
		frame = o.frame;
		ruinNeed = o.ruinNeed;
		ruinCry = o.ruinCry;
		ruinLooted = o.ruinLooted;
		bastion = o.bastion;
		base = o.base;
		gate = o.gate;
		System.arraycopy(o.until, 0, until, 0, until.length);
		record = o.record;
	}

	public int has(Item i) {
		return inv[i.ordinal()];
	}

	/** Whether it has reached what the group trains for. */
	public boolean won() {
		return switch (quest) {
			case NETHERITE -> has(Item.NETHERITE_ARMOR) >= 4;
			case EFFECTS -> record >= Boost.ALL;
			default -> dragon <= 0;
		};
	}

	public boolean feels(Boost b) {
		return b.ticks == 0 ? base && dim == OVERWORLD : until[b.ordinal()] > time;
	}

	/** How many effects it has right now. */
	public int effects() {
		int n = 0;
		for (Boost b : Boost.values()) if (feels(b)) n += b.effects.length;
		return n;
	}

	void feel(Boost b) {
		until[b.ordinal()] = time + b.ticks;
	}

	/** All armor together, as if it was iron. */
	public float plates() {
		return Math.max(has(Item.ARMOR), Math.min(4, has(Item.DIAMOND_ARMOR) + has(Item.NETHERITE_ARMOR)) * 1.25F);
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
		// These are used up on the way and needed again, so all of them count together and not only the biggest pile.
		boolean sum = quest == Quest.NETHERITE && (item == Item.DIAMOND || i >= Item.GOLD.ordinal() && i <= Item.TEMPLATE.ordinal());
		if (sum) cap = item == Item.DIAMOND ? 48 : item == Item.TEMPLATE ? 7 : item.need;
		int before = Math.min(most[i], cap), now = Math.min(sum ? most[i] + count : inv[i], cap);
		most[i] = sum ? most[i] + count : Math.max(most[i], inv[i]);
		float worth = switch (item) {
			case ROD, PEARL, EYE -> 0.12F;
			// Little, because there are ways without them.
			case OBSIDIAN, DIAMOND -> 0.02F;
			case RAW_IRON, IRON -> 0.03F;
			case PLANK, STICK -> 0.005F;
			case ARROW, STRING, FEATHER, COBBLE, COAL, POWDER -> 0.01F;
			case IRON_SWORD, DIAMOND_SWORD, BOW -> 0.2F;
			case ARMOR -> 0.05F;
			case STONE_SWORD, WOOD_SWORD, LIGHTER -> 0.15F;
			case GOLD, SHELL, WOOL, GLOW -> 0.02F;
			case DIAMOND_ARMOR, TEMPLATE, NETHERITE -> 0.3F;
			case SKULL -> 0.5F;
			case NETHERITE_ARMOR -> 1;
			case DEBRIS, SCRAP -> 0.08F;
			case BED, WART, HERB -> 0.05F;
			case TEAR -> 0.15F;
			// All of it is needed at the same time in the end, and each took a whole collection to brew.
			case DRINK, FIRE_DRINK, WIND_DRINK -> 0.8F;
			case SMITHING, STAND, BREEZE, APPLE, PUFFER, STEW, SPECTRAL, HEART, SHULKER, ROSE -> 0.3F;
			case BOTTLE -> 0.12F;
			case STAR, BEACON, CONDUIT -> 0.6F;
			default -> 0.02F;
		};
		return Math.max(0, now - before) * worth;
	}

	public boolean can(Deed d) {
		if (d.table && has(Item.TABLE) == 0) return false;
		if (d == Deed.SMELT || d == Deed.COOK || d == Deed.SMELT_DEBRIS) if (has(Item.FURNACE) == 0 || has(Item.COAL) + has(Item.LOG) + has(Item.PLANK) == 0) return false;
		if (d.out.need == 1 && has(d.out) > 0) return false;
		if (d == Deed.UPGRADE && has(Item.SMITHING) == 0) return false;
		if (d == Deed.CRAFT_DIAMOND_ARMOR && has(Item.DIAMOND_ARMOR) + has(Item.NETHERITE_ARMOR) >= 4) return false;
		if ((d == Deed.BREW || d == Deed.BREW_FIRE || d == Deed.BREW_WIND) && has(Item.STAND) == 0) return false;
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
			if (d == Deed.CRAFT_DIAMOND_ARMOR && has(Item.DIAMOND_ARMOR) + has(Item.NETHERITE_ARMOR) >= 4) return worth;
			if ((d == Deed.SMELT || d == Deed.COOK || d == Deed.SMELT_DEBRIS) && k == 0) {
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

	/**
	 * A step is done. What it proves to be unnecessary is paid out with it, so nobody loses anything by leaving steps out,
	 * and whoever does them anyway only has the use of them.
	 */
	public float reach(Milestone m) {
		int i = m.ordinal();
		if (done[i] || quest.place(m) < 0) return 0;
		done[i] = true;
		when[i] = time;
		float worth = skipped[i] ? 0 : m.worth;
		skipped[i] = false;
		for (Milestone o : quest.path) if (m.proves(o, quest) && !done[o.ordinal()] && !skipped[o.ordinal()]) {
			skipped[o.ordinal()] = true;
			worth += o.worth;
		}
		return worth;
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
		if (quest == Quest.NETHERITE) {
			if (has(Item.GOLD) > 0) r += reach(Milestone.GOLD);
			if (has(Item.DIAMOND_ARMOR) + has(Item.NETHERITE_ARMOR) >= 4) r += reach(Milestone.DIAMOND_ARMOR);
			if (bastion) r += reach(Milestone.BASTION);
			if (has(Item.TEMPLATE) > 0) r += reach(Milestone.TEMPLATE);
			if (has(Item.DEBRIS) > 0) r += reach(Milestone.DEBRIS);
			if (has(Item.NETHERITE) > 0) r += reach(Milestone.NETHERITE);
			if (has(Item.NETHERITE_ARMOR) > 0) r += reach(Milestone.UPGRADE);
			if (has(Item.NETHERITE_ARMOR) >= 4) r += reach(Milestone.FULL_NETHERITE);
		} else if (quest == Quest.EFFECTS) {
			if (has(Item.STAND) > 0) r += reach(Milestone.STAND);
			if (most[Item.DRINK.ordinal()] > 0 && most[Item.FIRE_DRINK.ordinal()] > 0 && most[Item.WIND_DRINK.ordinal()] > 0) r += reach(Milestone.BREWED);
			if (has(Item.STAR) > 0) r += reach(Milestone.WITHER);
			if (has(Item.SHULKER) > 0) r += reach(Milestone.SHULKER);
			if (base) r += reach(Milestone.BASE);
			if (feels(Boost.HERO)) r += reach(Milestone.HERO);
			int now = effects();
			if (now > record) {
				r += 0.1F * (now - record);
				record = now;
			}
			if (record >= 10) r += reach(Milestone.TEN);
			if (record >= 20) r += reach(Milestone.TWENTY);
			if (record >= 30) r += reach(Milestone.THIRTY);
			if (record >= Boost.ALL) r += reach(Milestone.ALL_EFFECTS);
		}
		return r;
	}

	/** Everything in the pockets together. */
	public int load() {
		int n = 0;
		for (int v : inv) n += v;
		return n;
	}

	/** How many steps are behind it, done or skipped. */
	public int reached() {
		int n = 0;
		for (int i = 0; i < done.length; i++) if (done[i] || skipped[i]) n++;
		return n;
	}

	/** The furthest step it got to, counted from 1, or 0. */
	public int far() {
		for (int i = quest.path.size(); i > 0; i--) if (done[quest.path.get(i - 1).ordinal()]) return i;
		return 0;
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
		o[i++] = frame ? 1 : 0;
		o[i++] = ruinNeed / 10F;
		o[i++] = ruinCry / 5F;
		o[i++] = crystals / 10F;
		o[i++] = dragon / 200;
		o[i++] = Math.min(1, fails / 5F);
		for (float n : near) {
			o[i++] = n >= 0 ? 1 : 0;
			o[i++] = n >= 0 ? Math.max(0, 1 - n / 60) : 0;
		}
		for (int k = 0; k < done.length; k++) o[i++] = done[k] ? 1 : skipped[k] ? 0.5F : 0;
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
		if (quest == Quest.SPEEDRUN) return;
		i += dev.kilabor.sim.Senses.GENES;
		for (Boost b : Boost.values()) o[i++] = b.ticks == 0 ? feels(b) ? 1 : 0 : Math.clamp((until[b.ordinal()] - time) / 300F, 0, 1);
		o[i++] = bastion ? 1 : 0;
		o[i++] = base ? 1 : 0;
		o[i++] = gate ? 1 : 0;
		o[i++] = has(Item.DIAMOND) / 24F;
		o[i++] = has(Item.GOLD) / 16F;
		o[i++] = (has(Item.DEBRIS) + has(Item.SCRAP)) / 16F;
		o[i++] = has(Item.NETHERITE_ARMOR) / 4F;
		o[i++] = has(Item.IRON) / 32F;
		o[i++] = effects() / 35F;
		o[i++] = record / 35F;
		o[i++] = until[Boost.RAID.ordinal()] > time ? (until[Boost.RAID.ordinal()] - time) / 600F : 0;
	}
}
