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

		public Run best() {
			return runs.stream().max(Comparator.comparingLong(Run::score)).orElse(null);
		}
	}

	/** What goes into the file. */
	private static final class State {
		long seed = new Random().nextLong();
		int bots = 4, minutes = 30, runs;
		boolean auto = true, wander = true, night;
		Memo memo = new Memo();
		/** Learned the hard way: the least everybody takes along from now on, and why. */
		int meals, mail, boats;
		List<String> lessons = new ArrayList<>();
		List<Run> best = new ArrayList<>();
		List<Class> classes = new ArrayList<>();
	}

	private static Path folder;
	private static State s = new State();
	/** Everything there is a recording of. */
	private static final List<Run> TAPES = new java.util.concurrent.CopyOnWriteArrayList<>();
	private static final Random RANDOM = new Random();

	private School() {
	}

	public static void open(Path lab) {
		folder = lab.resolve("speedrun");
		Path file = folder.resolve("training.json");
		try {
			Files.createDirectories(folder.resolve("runs"));
			if (Files.exists(file)) try (Reader r = Files.newBufferedReader(file)) {
				State old = GSON.fromJson(r, State.class);
				if (old != null) s = old;
			}
			try (var all = Files.list(folder.resolve("runs"))) {
				for (Path p : all.filter(p -> p.toString().endsWith(".json")).toList()) try (Reader r = Files.newBufferedReader(p)) {
					Run run = GSON.fromJson(r, Run.class);
					if (run != null && Files.exists(tape(run.id))) TAPES.add(run);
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

	public static long seed() {
		return s.seed;
	}

	// ------------------------------------------------------------------ what has been learned

	public static List<Class> classes() {
		return s.classes;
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
		return s.classes.isEmpty() ? 0 : s.classes.getLast().number + 1;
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
		s = n;
		save();
	}

	/** Everybody who runs in the next generation. */
	static synchronized List<Run> draft(long seed) {
		List<Run> all = new ArrayList<>();
		for (int i = 0; i < bots(); i++) {
			Run r = new Run();
			r.number = ++s.runs;
			r.generation = next();
			r.seed = seed;
			r.when = System.currentTimeMillis();
			r.name = NAMES[(r.number * 7 + 3) % NAMES.length];
			r.id = "lauf-" + r.number;
			if (s.best.isEmpty()) r.genes = Genes.first(RANDOM);
			else if (i == 0) {
				// The champion has to show it again.
				r.genes = s.best.getFirst().genes.copy();
				r.name = s.best.getFirst().name;
			} else r.genes = Genes.child(s.best.get(RANDOM.nextInt(Math.min(2, s.best.size()))).genes, s.best.get(RANDOM.nextInt(s.best.size())).genes, RANDOM);
			taught(r.genes);
			all.add(r);
		}
		if (Drill.PART != null) Drill.tactics(all);
		save();
		return all;
	}

	private static void taught(Genes g) {
		g.meals = Math.max(g.meals, s.meals);
		g.mail = Math.max(g.mail, s.mail);
		g.boats = Math.max(g.boats, s.boats);
	}

	/** What went wrong and what they do about it, the newest first. */
	public static List<String> lessons() {
		return s.lessons;
	}

	/** Whatever killed some of them does not get them the same way again. */
	private static void regret(List<Run> runs, int number) {
		int hungry = 0, bare = 0, tall = 0, meals = 0;
		for (Run r : runs) {
			if (r.hungry > 0) hungry++;
			if (r.bare > 0) bare++;
			if (r.tall > 0) tall++;
			meals += r.genes.meals;
		}
		int few = Math.max(1, runs.size() / 4);
		if (hungry >= few && s.meals < 14) {
			s.meals = Math.min(14, Math.max(s.meals, meals / runs.size()) + 3);
			lesson(number, hungry + "× im Nether ohne Essen gestorben. Ab jetzt mindestens " + s.meals + " Mahlzeiten.");
		}
		if (bare >= few && s.mail < 4) lesson(number, bare + "× ohne gute Rüstung gestorben. Ab jetzt " + (++s.mail == 1 ? "mit Brustplatte." : s.mail == 2 ? "auch mit Hose." : s.mail == 3 ? "auch mit Helm und Eisenschwert." : "mit voller Eisenrüstung."));
		if (tall >= few && s.boats < 3) lesson(number, tall + "× von Endermen erwischt. Ab jetzt mit " + (++s.boats == 1 ? "einem Boot." : s.boats + " Booten."));
	}

	private static void lesson(int number, String what) {
		s.lessons.addFirst("Gen " + number + ": " + what);
		while (s.lessons.size() > 12) s.lessons.removeLast();
		KiLabor.LOGGER.info("GELERNT {}", s.lessons.getFirst());
	}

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
			r.genes = skill < 0 && !s.best.isEmpty() ? i == 0 ? s.best.getFirst().genes.copy() : Genes.child(s.best.getFirst().genes, s.best.get(RANDOM.nextInt(s.best.size())).genes, RANDOM) : Genes.first(RANDOM);
			if (skill >= 0) r.genes.skill = skill;
			taught(r.genes);
			all.add(r);
		}
		return all;
	}

	/** A generation is over. */
	static synchronized void learn(List<Run> runs, List<Memo> memos) {
		Class c = new Class();
		c.number = runs.getFirst().generation;
		c.seed = runs.getFirst().seed;
		c.runs.addAll(runs);
		s.classes.add(c);
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < runs.size(); i++) order.add(i);
		order.sort(Comparator.comparingLong(i -> runs.get(i).score()));
		for (int i : order) s.memo.add(memos.get(i));
		s.best.addAll(runs);
		s.best.sort(Comparator.comparingLong(Run::score).reversed());
		while (s.best.size() > 4) s.best.removeLast();
		regret(runs, c.number);
		if (s.wander) move();
		else save();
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
		return TAPES.stream().filter(r -> r.at[g.ordinal()] >= 0 && !r.sample).min(Comparator.comparingInt(r -> r.at[g.ordinal()])).orElse(null);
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
