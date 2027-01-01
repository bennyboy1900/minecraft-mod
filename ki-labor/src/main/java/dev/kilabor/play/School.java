package dev.kilabor.play;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import dev.kilabor.mc.KiLabor;
import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The training for the speedrun. A generation is a handful of real runs in real worlds, everybody alone in a copy of
 * the same one. The best pass on how they play and what they have found. Every number comes from such a run.
 */
public final class School {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
			.registerTypeAdapter(BlockPos.class, (JsonSerializer<BlockPos>) (p, t, c) -> new JsonPrimitive(p.asLong()))
			.registerTypeAdapter(BlockPos.class, (JsonDeserializer<BlockPos>) (j, t, c) -> BlockPos.of(j.getAsLong())).create();
	private static final String[] NAMES = {"Rudi", "Hilde", "Kalle", "Uschi", "Günni", "Gerda", "Manni", "Trude", "Horst", "Elke", "Bernd", "Moni", "Detlef", "Renate", "Jürgen", "Biggi", "Olaf", "Heidi", "Klausi", "Inge", "Ralle", "Sigi", "Wolle", "Gitti"};

	/** One generation that is over. */
	public static final class Class {
		public int number;
		public long seed;
		public List<Run> runs = new ArrayList<>();
		/** Minutes from the start to the dragon as far as anybody can say after that generation, or -1. */
		public float expected = -1;

		/** Only whoever went all the way. */
		public List<Run> full() {
			return runs.stream().filter(r -> r.drill == null).toList();
		}

		public Run best() {
			return runs.stream().filter(r -> r.drill == null).max(Comparator.comparingLong(Run::score)).orElse(runs.isEmpty() ? null : runs.getFirst());
		}
	}

	/** What goes into the file. */
	private static final class State {
		long seed = new Random().nextLong();
		int bots = 4, minutes = 60, runs;
		boolean auto = true, wander = true, night, drills = true, know = true, easy = true, mercy = true;
		Memo memo = new Memo();
		List<Run> best = new ArrayList<>();
		List<Class> classes = new ArrayList<>();
		List<Brain.Sample> samples = new ArrayList<>();
	}

	private static Path folder;
	private static State s = new State();
	private static Brain brain = new Brain(s.samples);
	/** What comes with the mod: parts of runs that were timed before. */
	private static List<Brain.Sample> start = List.of();
	/** Everything there is a recording of. */
	private static final List<Run> TAPES = new java.util.concurrent.CopyOnWriteArrayList<>();
	private static final Random RANDOM = new Random();

	private School() {
	}

	public static void open(Path lab) {
		folder = lab.resolve("speedrun");
		try (InputStream in = School.class.getResourceAsStream("/kilabor/runs/start.json")) {
			if (in != null) start = List.of(GSON.fromJson(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), Brain.Sample[].class));
		} catch (IOException | RuntimeException e) {
			KiLabor.LOGGER.warn("Das Vorwissen fehlt", e);
		}
		think();
		Path file = folder.resolve("training.json");
		try {
			Files.createDirectories(folder.resolve("runs"));
			if (Files.exists(file)) try (Reader r = Files.newBufferedReader(file)) {
				State old = GSON.fromJson(r, State.class);
				if (old != null) s = old;
				if (s.samples == null) s.samples = new ArrayList<>();
				for (Run o : s.best) mend(o);
				for (Class c : s.classes) for (Run o : c.runs) mend(o);
				think();
			}
			try (var all = Files.list(folder.resolve("runs"))) {
				for (Path p : all.filter(p -> p.toString().endsWith(".json")).toList()) try (Reader r = Files.newBufferedReader(p)) {
					Run run = GSON.fromJson(r, Run.class);
					if (run != null && Files.exists(tape(run.id))) {
						mend(run);
						TAPES.add(run);
					}
				} catch (RuntimeException e) {
					KiLabor.LOGGER.warn("Unlesbarer Lauf {}", p);
				}
			}
		} catch (IOException | RuntimeException e) {
			KiLabor.LOGGER.warn("Der Stand des Speedrun-Trainings ist nicht lesbar", e);
		}
		try (InputStream in = School.class.getResourceAsStream("/kilabor/runs/sample.json")) {
			if (in != null) {
				Run run = GSON.fromJson(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), Run.class);
				run.sample = true;
				TAPES.add(run);
			}
		} catch (IOException | RuntimeException e) {
			KiLabor.LOGGER.warn("Der mitgelieferte Lauf fehlt", e);
		}
	}

	/** Written by an older version of this mod. */
	private static void mend(Run r) {
		if (r.genes == null) r.genes = new Genes();
		if (r.genes.pick == null) r.genes.pick = new int[Gene.COUNT];
	}

	static Path tape(String id) {
		return folder.resolve("runs").resolve(id + ".gz");
	}

	/** The recording itself. */
	static InputStream read(Run run) throws IOException {
		if (!run.sample) return Files.newInputStream(tape(run.id));
		InputStream in = School.class.getResourceAsStream("/kilabor/runs/sample.gz");
		if (in == null) throw new IOException("Aufnahme fehlt");
		return in;
	}

	private static void write(Path to, Object what) {
		try {
			Path part = to.resolveSibling(to.getFileName() + ".tmp");
			Files.writeString(part, GSON.toJson(what));
			Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			KiLabor.LOGGER.warn("Nicht gespeichert: {}", to, e);
		}
	}

	private static void save() {
		write(folder.resolve("training.json"), s);
	}

	// ------------------------------------------------------------------ settings

	public static int bots() {
		return Math.clamp(s.bots, 1, Lane.MOST);
	}

	public static void bots(int n) {
		s.bots = n;
		save();
	}

	public static int minutes() {
		return s.minutes;
	}

	public static void minutes(int n) {
		s.minutes = n;
		save();
	}

	public static boolean auto() {
		return s.auto;
	}

	public static void auto(boolean on) {
		s.auto = on;
		save();
	}

	/** Whether it ever gets dark. */
	public static boolean night() {
		return s.night;
	}

	public static void night(boolean on) {
		s.night = on;
		save();
	}

	/** Whether every generation gets a map of its own. */
	public static boolean wander() {
		return s.wander;
	}

	public static void wander(boolean on) {
		s.wander = on;
		save();
	}

	/** Whether blows hurt only as much as they do on easy. */
	public static boolean easy() {
		return s.easy;
	}

	public static void easy(boolean on) {
		s.easy = on;
		save();
	}

	/** Whether somebody who dies goes on from the last safe place instead of starting over with nothing. */
	public static boolean mercy() {
		return s.mercy;
	}

	public static void mercy(boolean on) {
		s.mercy = on;
		save();
	}

	/** Whether some of them only practise one part of the way. */
	public static boolean drills() {
		return s.drills;
	}

	public static void drills(boolean on) {
		s.drills = on;
		save();
	}

	public static long seed() {
		return s.seed;
	}

	// ------------------------------------------------------------------ what has been learned

	public static List<Class> classes() {
		return s.classes;
	}

	private static void think() {
		brain = new Brain(s.samples);
		if (s.know) brain.given(start);
	}

	/** Whether what came with the mod counts as well. */
	public static boolean know() {
		return s.know && !start.isEmpty();
	}

	public static synchronized void know(boolean on) {
		s.know = on;
		think();
		save();
	}

	public static int given() {
		return start.size();
	}

	public static Brain brain() {
		return brain;
	}

	public static Memo memo() {
		return s.memo;
	}

	/** The best run there has been in this world, or anywhere. */
	public static Run champion() {
		return s.best.isEmpty() ? null : s.best.getFirst();
	}

	/** The number of the generation that is next. */
	public static int next() {
		return s.classes.isEmpty() ? 1 : s.classes.getLast().number + 1;
	}

	/** Another world. What they can do stays, where things are does not. */
	public static synchronized void move() {
		s.seed = RANDOM.nextLong();
		s.memo = new Memo();
		save();
	}

	/** All over again. The recordings stay. */
	public static synchronized void forget() {
		State n = new State();
		n.bots = s.bots;
		n.minutes = s.minutes;
		n.auto = s.auto;
		n.wander = s.wander;
		n.night = s.night;
		n.runs = s.runs;
		n.drills = s.drills;
		n.know = s.know;
		n.easy = s.easy;
		n.mercy = s.mercy;
		s = n;
		think();
		save();
	}

	/** Everything is gone for good, the recordings and the settings as well. @return whether nothing is left */
	public static synchronized boolean wipe() {
		s = new State();
		java.util.Arrays.fill(TRIED, 0);
		TAPES.removeIf(r -> !r.sample);
		think();
		boolean gone = dev.kilabor.lab.Lab.delete(folder);
		try {
			Files.createDirectories(folder.resolve("runs"));
		} catch (IOException e) {
			KiLabor.LOGGER.warn("Der Ordner für die Läufe fehlt", e);
		}
		return gone;
	}

	/**
	 * The next one on that lane. The first lane always shows the best there is right now, from the start to the dragon.
	 * On the others they try what could be even better, and every second one only practises the part that is known least.
	 */
	static synchronized Run attempt(long seed, int lane, int lanes, int again, boolean late) {
		Run r = new Run();
		r.number = ++s.runs;
		r.generation = next();
		r.seed = seed;
		r.when = System.currentTimeMillis();
		r.name = NAMES[(r.number * 7 + 3) % NAMES.length];
		r.id = "lauf-" + r.number;
		boolean shows = lane == 0 && (lanes > 1 || again % 2 == 0);
		r.genes = shows && brain.samples() > 0 ? brain.best() : brain.dare(RANDOM);
		// Not enough time left for a whole run.
		if (s.drills && (late || !shows && (lane % 2 == 1 || lanes == 1))) r.drill = least();
		save();
		return r;
	}

	/** Practised the least, compared to how long it takes. */
	private static Drill least() {
		Drill best = Drill.DRAGON;
		double least = 1e9;
		for (Drill d : Drill.values()) {
			int n = TRIED[d.ordinal()] + brain.samples(d.first);
			double now = (n + RANDOM.nextDouble()) / (d == Drill.NETHER ? 2.5 : 1);
			if (now >= least) continue;
			least = now;
			best = d;
		}
		TRIED[best.ordinal()]++;
		return best;
	}

	/** Started, but not in the books yet. */
	private static final int[] TRIED = new int[Drill.values().length];

	/** Runners for a round that does not count. */
	static synchronized List<Run> crowd(long seed, int n, int skill) {
		List<Run> all = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			Run r = new Run();
			r.number = i + 1;
			r.seed = seed;
			r.when = System.currentTimeMillis();
			r.name = NAMES[i % NAMES.length] + (i < NAMES.length ? "" : " " + (i / NAMES.length + 1));
			r.id = "frei-" + i;
			r.genes = i == 0 ? brain.best() : brain.dare(RANDOM);
			if (skill >= 0) r.genes.skill = skill;
			all.add(r);
		}
		return all;
	}

	/** What a run has shown counts from the moment it is over: the very next one starts with it. */
	static synchronized void note(Run r) {
		if (r.noted || r.ticks <= 0) return;
		r.noted = true;
		if (r.genes.skill == 3 && !r.broken) brain.add(Brain.cut(r, r.drill));
		if (r.drill != null) TRIED[r.drill.ordinal()] = Math.max(0, TRIED[r.drill.ordinal()] - 1);
	}

	/** A generation is over. */
	static synchronized void learn(List<Run> runs, List<Memo> memos) {
		java.util.Arrays.fill(TRIED, 0);
		if (runs.isEmpty()) return;
		Class c = new Class();
		c.number = next();
		c.seed = runs.getFirst().seed;
		c.runs.addAll(runs);
		s.classes.add(c);
		runs.forEach(School::note);
		c.expected = expected();
		for (Memo m : memos) s.memo.add(m);
		s.best.addAll(c.full());
		s.best.sort(Comparator.comparingLong(Run::score).reversed());
		while (s.best.size() > 4) s.best.removeLast();
		if (s.wander) move();
		else save();
	}

	/** From the start to the dragon the way they would do it now, or -1 as long as some part of it is unknown. */
	public static float expected() {
		Genes g = brain.best();
		float sum = 0;
		for (Leg l : Leg.values()) {
			float own = brain.expected(l, g);
			if (own < 0) return -1;
			sum += own;
		}
		return sum;
	}

	// ------------------------------------------------------------------ recordings

	/** Keeps the recording if anybody could want to see it, and throws away what has been beaten. */
	static synchronized void keep(Run run) {
		TAPES.add(run);
		write(folder.resolve("runs").resolve(run.id + ".json"), run);
		Set<Run> worth = new HashSet<>();
		for (Stage g : Stage.values()) {
			worth.add(fastest(g));
			worth.add(first(g));
		}
		TAPES.stream().sorted(Comparator.comparingLong((Run r) -> r.when).reversed()).limit(8).forEach(worth::add);
		for (Run r : List.copyOf(TAPES)) if (!r.sample && !worth.contains(r)) {
			TAPES.remove(r);
			try {
				Files.deleteIfExists(tape(r.id));
				Files.deleteIfExists(folder.resolve("runs").resolve(r.id + ".json"));
			} catch (IOException e) {
				KiLabor.LOGGER.warn("Alte Aufnahme bleibt liegen", e);
			}
		}
	}

	/** Who got there in the shortest time. */
	public static Run fastest(Stage g) {
		return TAPES.stream().filter(r -> r.at[g.ordinal()] >= 0 && !r.sample).min(Comparator.comparingInt(r -> r.fair(g))).orElse(null);
	}

	/** The best one there is a recording of, in all generations. It may be from a minute ago. */
	public static Run watchable() {
		return TAPES.stream().filter(r -> !r.sample && r.far() != null).max(Comparator.comparingLong(Run::score)).orElse(null);
	}

	/** Who was the first ever to get there. */
	public static Run first(Stage g) {
		return TAPES.stream().filter(r -> r.at[g.ordinal()] >= 0 && !r.sample).min(Comparator.comparingLong(r -> r.when + r.at[g.ordinal()])).orElse(null);
	}

	public static Run sample() {
		return TAPES.stream().filter(r -> r.sample).findFirst().orElse(null);
	}

	/** The newest first. */
	public static List<Run> tapes() {
		return TAPES.stream().filter(r -> !r.sample).sorted(Comparator.comparingLong((Run r) -> r.when * 10 - r.number).reversed()).toList();
	}

	public static boolean kept(Run r) {
		return TAPES.stream().anyMatch(t -> t.id.equals(r.id) && t.sample == r.sample);
	}
}
