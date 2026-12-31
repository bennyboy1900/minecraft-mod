package dev.kilabor.macro;

import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Survivor.Sight;

import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * What a group has found out about the world. It starts empty: nobody knows that trees give wood, how a pickaxe is made
 * or what has to be hit for an ender pearl. A bot can only try things out. What works is remembered for everybody in the
 * group, and so is what did not, because nobody makes the same useless attempt a second time on purpose.
 */
public final class Lore {
	/** Two things that are no deed of their own: water turns lava into obsidian, and what a portal looks like. */
	public static final int POUR = Deed.COUNT, RING = Deed.COUNT + 1, COUNT = Deed.COUNT + 2;
	/** Ways to lay out things on a workbench that a bot can tell apart. The last one is putting it into a furnace. */
	public static final int PATTERNS = 7, FURNACE = 6;

	/** Things an item can be used on. */
	public enum Target {
		AIR("in der Luft"), GROUND("am Boden"), WATER("am Wasser"), LAVA("an Lava"), ANIMAL("an einem Tier"), RING("an einem Obsidianrahmen"), FRAME("am Portalrahmen in der Festung"),
		MOLD("in einer Form aus Stein an der Lava"), RUIN("an einer Portalruine");

		final String title;

		Target(String title) {
			this.title = title;
		}
	}

	/** @param generation when it was found out, and by whom */
	public record Find(int what, String who, int generation, long attempts) {
	}

	/** One thing to try. {@code hidden} is what will come of it, which the bot only learns by doing it, or -1 for nothing. */
	public record Option(Deed kind, int hidden, String text, int key) {
	}

	private final boolean[] known = new boolean[COUNT];
	private final BitSet breaks = new BitSet(), uses = new BitSet(), mixes = new BitSet();
	public final List<Find> finds = new CopyOnWriteArrayList<>();
	/** The last things that did not work, newest first. */
	public final List<String> misses = new CopyOnWriteArrayList<>();
	public volatile long attempts, failures;
	/** Told about every discovery. */
	public volatile java.util.function.Consumer<Find> told = f -> {
	};

	/** What everybody is able to do from birth. Everything else has to be discovered. */
	public static boolean innate(Deed d) {
		return switch (d) {
			case EXPLORE, DIG, FIGHT, FLEE, SHELTER, GIVE, TRY_BREAK, TRY_HIT, TRY_USE, TRY_MIX -> true;
			default -> false;
		};
	}

	public static int secrets() {
		int n = 2;
		for (Deed d : Deed.values()) if (!innate(d)) n++;
		return n;
	}

	public boolean knows(Deed d) {
		return innate(d) || known[d.ordinal()];
	}

	public boolean knows(int what) {
		return known[what];
	}

	/** @return what the discovery is worth, 0 if it was known before */
	public synchronized float learn(int what, String who, int generation) {
		if (known[what]) return 0;
		known[what] = true;
		Find f = new Find(what, who, generation, attempts);
		finds.add(f);
		told.accept(f);
		return 0.5F;
	}

	/** Remembers that nothing came of it. @return a little something for having found out at least that */
	public synchronized float miss(Option o) {
		BitSet in = o.kind == Deed.TRY_BREAK ? breaks : o.kind == Deed.TRY_USE ? uses : mixes;
		if (in.get(o.key)) return 0;
		in.set(o.key);
		failures++;
		misses.addFirst(o.text);
		while (misses.size() > 30) misses.removeLast();
		return 0.01F;
	}

	// ------------------------------------------------------------------ what there is to try

	private static final Object[][] BLOCKS = {{Sight.TREE, Deed.WOOD, 0, "Baumstamm"}, {Sight.STONE, Deed.STONE, 1, "graues Gestein"}, {Sight.COAL, Deed.COAL_ORE, 1, "Gestein mit schwarzen Punkten"},
			{Sight.IRON, Deed.IRON_ORE, 2, "Gestein mit hellen Punkten"}, {Sight.DIAMOND, Deed.DIAMOND_ORE, 3, "Gestein mit blauen Punkten"}, {Sight.GRAVEL, Deed.GRAVEL, 0, "lockeres Geröll"}};
	private static final String[] TOOLS = {"mit der Hand", "mit der Holzspitzhacke", "mit der Steinspitzhacke", "mit der Eisenspitzhacke", "mit der Diamantspitzhacke"};

	/** Something in reach that this bot does not understand yet. Only depends on what it sees and carries. */
	public Option pick(Survivor s, Deed kind, Rng rng) {
		attempts++;
		return switch (kind) {
			case TRY_BREAK -> block(s, rng);
			case TRY_HIT -> creature(s, rng);
			case TRY_USE -> use(s, rng);
			default -> mix(s, rng);
		};
	}

	/** Keys of the two blocks that are not in the list. They are written into files. */
	private static final int BLACK = 50, CRYING = 100;

	private Option block(Survivor s, Rng rng) {
		Option best = null;
		int n = 0, tool = s.pick();
		for (Object[] b : BLOCKS) {
			Sight sight = (Sight) b[0];
			Deed d = (Deed) b[1];
			int key = sight.ordinal() * 5 + tool;
			if (s.near[sight.ordinal()] < 0 || knows(d) || breaks.get(key) || rng.below(++n) > 0) continue;
			best = new Option(Deed.TRY_BREAK, tool >= (Integer) b[2] ? d.ordinal() : -1, b[3] + " " + TOOLS[tool], key);
		}
		if (s.near[Sight.RUIN.ordinal()] >= 0 && s.ruinCry > 0 && !knows(Deed.REPAIR) && !breaks.get(CRYING + tool) && rng.below(++n) == 0)
			best = new Option(Deed.TRY_BREAK, tool >= 1 ? Deed.REPAIR.ordinal() : -1, "weinender Block " + TOOLS[tool], CRYING + tool);
		int key = BLACK + tool;
		// The black block that appears where water met lava.
		if (known[POUR] && !knows(Deed.OBSIDIAN_BLOCK) && s.near[Sight.LAVA.ordinal()] >= 0 && s.has(Item.WATER) > 0 && !breaks.get(key) && rng.below(++n) == 0)
			best = new Option(Deed.TRY_BREAK, tool >= 4 ? Deed.OBSIDIAN_BLOCK.ordinal() : -1, "schwarzer Block " + TOOLS[tool], key);
		return best;
	}

	private Option creature(Survivor s, Rng rng) {
		Option best = null;
		int n = 0;
		if (s.near[Sight.ANIMAL.ordinal()] >= 0 && !knows(Deed.HUNT) && rng.below(++n) == 0) best = new Option(Deed.TRY_HIT, Deed.HUNT.ordinal(), "Tier", 0);
		if (s.near[Sight.ENDERMAN.ordinal()] >= 0 && !knows(Deed.ENDERMEN) && rng.below(++n) == 0) best = new Option(Deed.TRY_HIT, Deed.ENDERMEN.ordinal(), "großes schwarzes Wesen", 0);
		if (s.dim == Survivor.NETHER && s.fortress && !knows(Deed.BLAZES) && rng.below(++n) == 0) best = new Option(Deed.TRY_HIT, Deed.BLAZES.ordinal(), "brennendes Wesen", 0);
		if (s.dim == Survivor.END && s.crystals > 0 && !knows(Deed.CRYSTALS) && rng.below(++n) == 0) best = new Option(Deed.TRY_HIT, Deed.CRYSTALS.ordinal(), "leuchtender Kristall", 0);
		if (s.dim == Survivor.END && !knows(Deed.HIT_DRAGON) && rng.below(++n) == 0) best = new Option(Deed.TRY_HIT, Deed.HIT_DRAGON.ordinal(), "Drache", 0);
		return best;
	}

	/**
	 * Now and then curiosity wins, whatever the network would rather do: something right here that nobody understands yet, or
	 * something that was only found out lately. Without it a group that has settled for a comfortable life never finds the rest.
	 * @return null most of the time
	 */
	public Deed urge(Survivor s, Rng rng) {
		float r = rng.unit();
		if (r < 0.03F) {
			int kind = rng.below(3);
			for (int i = 0; i < 3; i++) switch ((kind + i) % 3) {
				case 0 -> {
					if (block(s, rng) != null) return Deed.TRY_BREAK;
				}
				case 1 -> {
					if (creature(s, rng) != null) return Deed.TRY_HIT;
				}
				default -> {
					Option o = use(s, rng);
					if (o != null && rng.chance(0.5)) return Deed.TRY_USE;
				}
			}
			return null;
		}
		int n = finds.size();
		if (r > 0.04F || n == 0) return null;
		int what = finds.get(Math.max(0, n - 1 - rng.below(8))).what;
		return what < Deed.COUNT ? Deed.values()[what] : null;
	}

	private boolean there(Survivor s, Target t) {
		return switch (t) {
			case AIR, GROUND -> true;
			case WATER -> s.near[Sight.WATER.ordinal()] >= 0;
			case LAVA -> s.near[Sight.LAVA.ordinal()] >= 0;
			case ANIMAL -> s.near[Sight.ANIMAL.ordinal()] >= 0;
			case RING -> known[RING] && (s.has(Item.OBSIDIAN) >= 10 || s.frame);
			case FRAME -> s.stronghold && s.dim == Survivor.OVERWORLD;
			// Only somebody who has seen a portal and what water does to lava can come up with that.
			case MOLD -> known[RING] && known[POUR] && s.near[Sight.LAVA.ordinal()] >= 0 && s.has(Item.COBBLE) >= 8 && !s.frame && !s.portal && s.dim == Survivor.OVERWORLD;
			case RUIN -> s.near[Sight.RUIN.ordinal()] >= 0;
		};
	}

	/** What really happens. -1 for nothing. */
	private static int effect(Item i, Target t) {
		if (i == Item.BUCKET && t == Target.WATER) return Deed.FILL.ordinal();
		if (i == Item.WATER && t == Target.LAVA) return POUR;
		if ((i == Item.MEAT || i == Item.RAW_MEAT) && t == Target.AIR) return Deed.EAT.ordinal();
		if (i == Item.LIGHTER && t == Target.RING) return Deed.PORTAL.ordinal();
		if (i == Item.WATER && t == Target.MOLD) return Deed.CAST.ordinal();
		if ((i == Item.WATER || i == Item.OBSIDIAN) && t == Target.RUIN) return Deed.REPAIR.ordinal();
		if (i == Item.EYE && t == Target.AIR) return Deed.FIND_STRONGHOLD.ordinal();
		if (i == Item.EYE && t == Target.FRAME) return Deed.ENTER_END.ordinal();
		return -1;
	}

	private Option use(Survivor s, Rng rng) {
		int n = 0, item = -1;
		Target at = null;
		for (Target t : Target.values()) if (there(s, t)) for (int i = 0; i < Item.COUNT; i++) {
			if (s.inv[i] == 0 || uses.get(t.ordinal() * Item.COUNT + i)) continue;
			int e = effect(Item.values()[i], t);
			if (e >= 0 && known[e] || rng.below(++n) > 0) continue;
			item = i;
			at = t;
		}
		if (at == null) return null;
		return new Option(Deed.TRY_USE, effect(Item.values()[item], at), Item.values()[item].title + " " + at.title, at.ordinal() * Item.COUNT + item);
	}

	private Option mix(Survivor s, Rng rng) {
		int[] own = new int[Item.COUNT];
		int n = 0;
		for (int i = 0; i < Item.COUNT; i++) if (s.inv[i] > 0) own[n++] = i;
		if (n == 0) return null;
		for (int k = 0; k < 24; k++) {
			float r = rng.unit();
			int many = Math.min(n, r < 0.35F ? 1 : r < 0.85F ? 2 : 3), a = own[rng.below(n)], b = many > 1 ? own[rng.below(n)] : a, c = many > 2 ? own[rng.below(n)] : b;
			int pattern = rng.below(s.has(Item.FURNACE) > 0 ? PATTERNS : PATTERNS - 1);
			int key = key(a, b, c, pattern);
			if (mixes.get(key)) continue;
			int hidden = -1;
			for (Deed d : Deed.values()) if (d.crafts() && RECIPES[d.ordinal()] == key) hidden = d.ordinal();
			if (hidden >= 0 && known[hidden]) continue;
			java.util.TreeSet<Integer> set = new java.util.TreeSet<>(List.of(a, b, c));
			StringBuilder text = new StringBuilder();
			for (int i : set) text.append(text.isEmpty() ? "" : " + ").append(Item.values()[i].title);
			return new Option(Deed.TRY_MIX, hidden, text + (pattern == FURNACE ? " im Ofen" : ", Muster " + (pattern + 1)), key);
		}
		return null;
	}

	/** The same for every order and for doubles. */
	private static int key(int a, int b, int c, int pattern) {
		int low = Math.min(a, Math.min(b, c)), high = Math.max(a, Math.max(b, c)), mid = a != low && a != high ? a : b != low && b != high ? b : c != low && c != high ? c : high;
		return ((low * Item.COUNT + mid) * Item.COUNT + high) * PATTERNS + pattern;
	}

	private static final int[] RECIPES = new int[Deed.COUNT];

	static {
		for (Deed d : Deed.values()) if (d.crafts()) {
			int a = d.from[0].ordinal(), b = d.from.length > 1 ? d.from[1].ordinal() : a, c = d.from.length > 2 ? d.from[2].ordinal() : b;
			RECIPES[d.ordinal()] = key(a, b, c, d == Deed.SMELT || d == Deed.COOK ? FURNACE : d.ordinal() % (PATTERNS - 1));
		}
	}

	// ------------------------------------------------------------------ for the networks, the screens and the files

	/** How much there is to try right now, so that nobody has to guess whether it is worth it. */
	void observe(Survivor s, float[] o, int at) {
		for (int i = 0; i < COUNT; i++) o[at + i] = known[i] || i < Deed.COUNT && innate(Deed.values()[i]) ? 1 : 0;
		int tool = s.pick(), n = 0;
		for (Object[] b : BLOCKS) {
			int sight = ((Sight) b[0]).ordinal();
			if (s.near[sight] >= 0 && !known[((Deed) b[1]).ordinal()] && !breaks.get(sight * 5 + tool)) n++;
		}
		if (known[POUR] && !known[Deed.OBSIDIAN_BLOCK.ordinal()] && s.near[Sight.LAVA.ordinal()] >= 0 && s.has(Item.WATER) > 0 && !breaks.get(BLACK + tool)) n++;
		if (s.near[Sight.RUIN.ordinal()] >= 0 && s.ruinCry > 0 && !known[Deed.REPAIR.ordinal()] && !breaks.get(CRYING + tool)) n++;
		o[at + COUNT] = Math.min(1, n / 2F);
		n = 0;
		if (s.near[Sight.ANIMAL.ordinal()] >= 0 && !known[Deed.HUNT.ordinal()]) n++;
		if (s.near[Sight.ENDERMAN.ordinal()] >= 0 && !known[Deed.ENDERMEN.ordinal()]) n++;
		if (s.dim == Survivor.NETHER && s.fortress && !known[Deed.BLAZES.ordinal()]) n++;
		if (s.dim == Survivor.END && (!known[Deed.HIT_DRAGON.ordinal()] || !known[Deed.CRYSTALS.ordinal()])) n++;
		o[at + COUNT + 1] = Math.min(1, n);
		n = 0;
		for (Target t : Target.values()) if (there(s, t)) for (int i = 0; i < Item.COUNT; i++) if (s.inv[i] > 0 && !uses.get(t.ordinal() * Item.COUNT + i)) {
			int e = effect(Item.values()[i], t);
			if (e < 0 || !known[e]) n++;
		}
		o[at + COUNT + 2] = Math.min(1, n / 8F);
	}

	static final int OBS = COUNT + 3;

	public static String title(int what) {
		if (what == POUR) return "Wasser macht aus Lava Obsidian";
		if (what == RING) return "So sieht ein Portal aus";
		return switch (Deed.values()[what]) {
			case WOOD -> "Bäume geben Holz";
			case STONE -> "Gestein gibt Bruchstein";
			case COAL_ORE -> "Schwarze Punkte sind Kohle";
			case IRON_ORE -> "Helle Punkte sind Eisen";
			case DIAMOND_ORE -> "Blaue Punkte sind Diamanten";
			case GRAVEL -> "In Kies steckt Feuerstein";
			case OBSIDIAN_BLOCK -> "Obsidian braucht Diamant";
			case CAST -> "Portale kann man gießen";
			case REPAIR -> "Ruinen kann man reparieren";
			case FILL -> "Eimer nehmen Wasser auf";
			case HUNT -> "Tiere geben Fleisch";
			case EAT -> "Fleisch macht satt";
			case PORTAL -> "Ein Portal führt in den Nether";
			case FIND_FORTRESS -> "Im Nether stehen Festungen";
			case BLAZES -> "Lohen geben Lohenruten";
			case ENDERMEN -> "Endermen geben Enderperlen";
			case FIND_STRONGHOLD -> "Enderaugen zeigen einen Weg";
			case ENTER_END -> "Enderaugen öffnen das Ende";
			case CRYSTALS -> "Kristalle lassen sich zerstören";
			case HIT_DRAGON -> "Der Drache ist verwundbar";
			default -> "Rezept: " + Deed.values()[what].title;
		};
	}

	/** The item that stands for it. */
	public static String icon(int what) {
		if (what == POUR) return "water_bucket";
		if (what == RING) return "crying_obsidian";
		Deed d = Deed.values()[what];
		return d.crafts() ? d.out.id : switch (d) {
			case WOOD -> "oak_log";
			case STONE -> "cobblestone";
			case COAL_ORE -> "coal";
			case IRON_ORE -> "raw_iron";
			case DIAMOND_ORE -> "diamond";
			case GRAVEL -> "flint";
			case OBSIDIAN_BLOCK -> "obsidian";
			case CAST -> "lava_bucket";
			case REPAIR -> "gold_block";
			case FILL -> "bucket";
			case HUNT -> "beef";
			case EAT -> "cooked_beef";
			case PORTAL -> "flint_and_steel";
			case FIND_FORTRESS -> "nether_bricks";
			case BLAZES -> "blaze_rod";
			case ENDERMEN -> "ender_pearl";
			case CRYSTALS -> "end_crystal";
			case HIT_DRAGON -> "dragon_breath";
			case ENTER_END -> "end_stone";
			default -> "ender_eye";
		};
	}

	/** Forgets everything. */
	public synchronized void clear() {
		java.util.Arrays.fill(known, false);
		for (BitSet b : List.of(breaks, uses, mixes)) b.clear();
		finds.clear();
		misses.clear();
		attempts = failures = 0;
	}

	/**
	 * Knows only the beginning of what the others found out, or nothing. Bots practise with it now and then, so that they
	 * learn how to find things out and do not only repeat what is known.
	 */
	public synchronized Lore forgetful(Rng rng) {
		Lore l = new Lore();
		int keep = rng.below(finds.size() + 1);
		for (int i = 0; i < keep; i++) {
			l.finds.add(finds.get(i));
			l.known[finds.get(i).what] = true;
		}
		return l;
	}

	/** Takes over what others know. */
	public void copy(Lore o) {
		try {
			var bytes = new java.io.ByteArrayOutputStream();
			o.write(new java.io.DataOutputStream(bytes));
			read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	public synchronized void write(java.io.DataOutputStream out) throws java.io.IOException {
		out.writeLong(attempts);
		out.writeLong(failures);
		out.writeInt(finds.size());
		for (Find f : finds) {
			out.writeUTF(f.what == POUR ? "POUR" : f.what == RING ? "RING" : Deed.values()[f.what].name());
			out.writeUTF(f.who);
			out.writeInt(f.generation);
			out.writeLong(f.attempts);
		}
		out.writeInt(Item.COUNT);
		for (BitSet b : List.of(breaks, uses, mixes)) {
			out.writeInt(b.cardinality());
			for (int i = b.nextSetBit(0); i >= 0; i = b.nextSetBit(i + 1)) out.writeInt(i);
		}
	}

	public synchronized void read(java.io.DataInputStream in) throws java.io.IOException {
		clear();
		attempts = in.readLong();
		failures = in.readLong();
		for (int n = in.readInt(); n > 0; n--) {
			String name = in.readUTF();
			Find f = new Find(name.equals("POUR") ? POUR : name.equals("RING") ? RING : Deed.valueOf(name).ordinal(), in.readUTF(), in.readInt(), in.readLong());
			finds.add(f);
			known[f.what] = true;
		}
		boolean same = in.readInt() == Item.COUNT;
		for (BitSet b : List.of(breaks, uses, mixes)) {
			for (int n = in.readInt(); n > 0; n--) {
				int i = in.readInt();
				if (same) b.set(i);
			}
		}
	}
}
