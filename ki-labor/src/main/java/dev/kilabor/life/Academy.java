package dev.kilabor.life;

import dev.kilabor.learn.Policy;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The one brain of this laboratory: trains it in the background, counts its generations and keeps some of them to look back at. */
public final class Academy {
	/** Rounds of learning that make a generation. */
	public static final int ROUNDS = 8;
	private static final int FORMAT = 1, SEED_SLOTS = 256;

	/** One generation in numbers, all of them measured. */
	public record Gen(int number, long steps, int seconds, float[] level, float[] rate, float[] lately, long runs) {
		/** How much of everything there is to learn they can do, 0 to 1. */
		public float skill() {
			float sum = 0;
			for (Task t : Task.ALL) sum += Academy.skill(level[t.ordinal()], rate[t.ordinal()]);
			return sum / Task.COUNT;
		}
	}

	private static Path folder;
	private static Consumer<String> log = s -> {};
	private static Policy policy;
	private static School.Report report = new School.Report();
	private static final List<Gen> HISTORY = new java.util.concurrent.CopyOnWriteArrayList<>();
	private static volatile Thread worker;
	private static volatile boolean wanted;
	/** Decisions a second lately. */
	private static volatile double speed;
	private static double seconds;
	private static int cores = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);
	/** What somebody who watches plays with. Never changed once it is here. */
	private static volatile Brain now;
	public static volatile String problem = "";
	/** Raised whenever a task has become clearly harder than before, for the screens. */
	public static volatile Rise rise;
	private static final int[] TOLD = new int[Task.COUNT];

	public record Rise(Task task, int percent, long when) {
	}

	private Academy() {
	}

	/** How hard it may be, and less if that does not work out most of the time. */
	public static float skill(float level, float rate) {
		return Math.max(level, 0.03F) * Math.min(1, 0.4F + rate);
	}

	public static synchronized void open(Path where, Consumer<String> to) {
		folder = where.resolve("lernen");
		log = to;
		fresh();
		try {
			if (Files.exists(folder.resolve("gehirn.bin"))) load();
		} catch (IOException | RuntimeException e) {
			fresh();
			try {
				// Nothing is thrown away only because this version cannot read it.
				Files.move(folder.resolve("gehirn.bin"), folder.resolve("gehirn-unlesbar-" + System.currentTimeMillis() + ".bin"));
			} catch (IOException ignored) {
			}
			problem = "Das gespeicherte Training ließ sich nicht lesen, es geht bei null los";
			log.accept(problem + ": " + e);
		}
	}

	private static void fresh() {
		policy = School.empty(System.nanoTime());
		report = new School.Report();
		HISTORY.clear();
		seconds = 0;
		rise = null;
		java.util.Arrays.fill(TOLD, 0);
		now = new Brain(0, policy.actor.copy());
	}

	// ------------------------------------------------------------------ training

	public static boolean running() {
		return wanted;
	}

	public static synchronized void start() {
		wanted = true;
		if (worker != null) return;
		Thread t = new Thread(Academy::work, "KI-Labor Lernen");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		worker = t;
		t.start();
	}

	/** Lets the round finish and saves. */
	public static void pause() {
		wanted = false;
	}

	/** Pauses and waits for it. */
	private static void halt() {
		wanted = false;
		Thread t = worker;
		if (t == null || t == Thread.currentThread()) return;
		try {
			t.join(20_000);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/** Before the game goes away. */
	public static void close() {
		halt();
	}

	private static void work() {
		School school = null;
		int with = 0;
		long saved = System.nanoTime();
		try {
			while (wanted) {
				if (school == null || with != cores) {
					if (school != null) school.close();
					with = cores;
					school = new School(policy, report, SEED_SLOTS, with, System.nanoTime());
				}
				long from = System.nanoTime(), before = report.steps;
				school.update();
				double took = (System.nanoTime() - from) / 1e9;
				seconds += took;
				double v = (report.steps - before) / took;
				speed = speed == 0 ? v : speed * 0.9 + v * 0.1;
				if (report.updates % ROUNDS != 0) continue;
				born();
				if (System.nanoTime() - saved > 60e9) {
					save();
					saved = System.nanoTime();
				}
			}
		} catch (Throwable e) {
			problem = "Das Training wurde unterbrochen: " + e;
			log.accept(problem);
			wanted = false;
		} finally {
			if (school != null) school.close();
			save();
			speed = 0;
			synchronized (Academy.class) {
				worker = null;
				// Somebody may have pressed start again meanwhile.
				if (wanted) start();
			}
		}
	}

	private static void born() {
		int n = report.updates / ROUNDS;
		HISTORY.add(new Gen(n, report.steps, (int) seconds, report.level.clone(), report.rate.clone(), report.lately.clone(), report.runs));
		if (HISTORY.size() > 1200) thin();
		now = new Brain(n, policy.actor.copy());
		if (worth(n)) keep(now);
		for (Task t : Task.ALL) {
			int i = t.ordinal(), p = (int) (report.level[i] * 4);
			if (p > TOLD[i]) {
				TOLD[i] = p;
				rise = new Rise(t, p * 25, System.currentTimeMillis());
			}
		}
	}

	/** The older, the fewer are needed to draw a curve. */
	private static void thin() {
		List<Gen> less = new ArrayList<>();
		for (int i = 0; i < HISTORY.size(); i++) if (i > HISTORY.size() - 300 || i % 2 == 0) less.add(HISTORY.get(i));
		HISTORY.clear();
		HISTORY.addAll(less);
	}

	/** In the beginning everything changes quickly, later only slowly. */
	private static boolean worth(int n) {
		int step = 1;
		while (step * 8 <= n) step *= 2;
		return n % step == 0;
	}

	// ------------------------------------------------------------------ what the screens ask for

	public static Brain now() {
		return now;
	}

	public static int generation() {
		return now.generation();
	}

	public static School.Report report() {
		return report;
	}

	public static List<Gen> history() {
		return HISTORY;
	}

	public static double speed() {
		return speed;
	}

	public static long seconds() {
		return (long) seconds;
	}

	/** Seconds that all bots together have played, in the time of the game. */
	public static long played() {
		return report.steps * Life.HOLD / 20;
	}

	public static int cores() {
		return cores;
	}

	public static void cores(int n) {
		cores = Math.clamp(n, 1, Math.max(1, Runtime.getRuntime().availableProcessors()));
		save();
	}

	/** The generations that can still be watched, oldest first. Number 0 cannot do anything at all. */
	public static List<Integer> kept() {
		List<Integer> all = new ArrayList<>();
		all.add(0);
		if (folder != null && Files.isDirectory(folder)) try (var files = Files.list(folder)) {
			files.map(p -> p.getFileName().toString()).filter(s -> s.matches("gen-\\d+\\.bin")).forEach(s -> all.add(Integer.parseInt(s.substring(4, s.length() - 4))));
		} catch (IOException e) {
			log.accept("Alte Generationen nicht lesbar: " + e);
		}
		all.sort(null);
		return all;
	}

	/** @return that generation, or null if it is gone */
	public static Brain old(int n) {
		if (n == now.generation()) return now;
		if (n == 0) return new Brain(0, School.empty(1).actor);
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(folder.resolve("gen-" + n + ".bin"))))) {
			if (in.readInt() != FORMAT || in.readInt() != Sight.SIZE) return null;
			Policy p = School.empty(1);
			if (in.readInt() != p.actor.p.length) return null;
			for (int i = 0; i < p.actor.p.length; i++) p.actor.p[i] = Float.float16ToFloat(in.readShort());
			p.actor.turn();
			return new Brain(n, p.actor);
		} catch (IOException e) {
			return null;
		}
	}

	// ------------------------------------------------------------------ the disk

	private static void keep(Brain b) {
		write(folder.resolve("gen-" + b.generation() + ".bin"), out -> {
			out.writeInt(FORMAT);
			out.writeInt(Sight.SIZE);
			out.writeInt(b.net().p.length);
			for (float f : b.net().p) out.writeShort(Float.floatToFloat16(f));
		});
		List<Integer> all = kept();
		// Keeps the first ones and lets go of those that lie closest to their neighbours, seen from today.
		while (all.size() > 26) {
			int worst = 2;
			double least = Double.MAX_VALUE;
			for (int i = 2; i < all.size() - 2; i++) {
				double gap = Math.log((all.get(i + 1) + 1.0) / (all.get(i - 1) + 1.0));
				if (gap < least) {
					least = gap;
					worst = i;
				}
			}
			try {
				Files.deleteIfExists(folder.resolve("gen-" + all.remove(worst) + ".bin"));
			} catch (IOException e) {
				log.accept("Alte Generation bleibt liegen: " + e);
			}
		}
	}

	private interface Writer {
		void to(DataOutputStream out) throws IOException;
	}

	private static void write(Path to, Writer what) {
		try {
			Files.createDirectories(folder);
			Path part = to.resolveSibling(to.getFileName() + ".neu");
			try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(part), 1 << 16))) {
				what.to(out);
			}
			try {
				Files.move(part, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			problem = "Speichern ging nicht: " + e.getMessage();
			log.accept(problem);
		}
	}

	private static void floats(DataOutputStream out, float[] f) throws IOException {
		out.writeInt(f.length);
		for (float v : f) out.writeFloat(v);
	}

	private static void floats(DataInputStream in, float[] f) throws IOException {
		if (in.readInt() != f.length) throw new IOException("andere Größe");
		for (int i = 0; i < f.length; i++) {
			f[i] = in.readFloat();
			if (!Float.isFinite(f[i])) throw new IOException("kaputte Zahl");
		}
	}

	public static synchronized void save() {
		if (folder == null) return;
		write(folder.resolve("gehirn.bin"), out -> {
			out.writeInt(FORMAT);
			out.writeInt(Sight.SIZE);
			out.writeInt(cores);
			out.writeDouble(seconds);
			floats(out, policy.actor.p);
			floats(out, policy.critic.p);
			out.writeFloat(policy.rate);
			School.Report r = report;
			out.writeLong(r.steps);
			out.writeInt(r.updates);
			out.writeLong(r.runs);
			floats(out, r.level);
			floats(out, r.rate);
			floats(out, r.lately);
			for (int i = 0; i < Task.COUNT; i++) {
				out.writeBoolean(r.open[i]);
				out.writeLong(r.tries[i]);
				out.writeLong(r.wins[i]);
				out.writeInt(TOLD[i]);
			}
			for (int i = 0; i < Task.RUN.length; i++) {
				out.writeLong(r.passed[i]);
				out.writeInt(r.fastest[i]);
			}
			List<Gen> all = List.copyOf(HISTORY);
			out.writeInt(all.size());
			for (Gen g : all) {
				out.writeInt(g.number);
				out.writeLong(g.steps);
				out.writeInt(g.seconds);
				out.writeLong(g.runs);
				floats(out, g.level);
				floats(out, g.rate);
				floats(out, g.lately);
			}
		});
	}

	private static void load() throws IOException {
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(folder.resolve("gehirn.bin")), 1 << 16))) {
			if (in.readInt() != FORMAT || in.readInt() != Sight.SIZE) throw new IOException("andere Version");
			cores = Math.clamp(in.readInt(), 1, Runtime.getRuntime().availableProcessors());
			seconds = in.readDouble();
			floats(in, policy.actor.p);
			floats(in, policy.critic.p);
			policy.actor.turn();
			policy.critic.turn();
			policy.rate = in.readFloat();
			School.Report r = report;
			r.steps = in.readLong();
			r.updates = in.readInt();
			r.runs = in.readLong();
			floats(in, r.level);
			floats(in, r.rate);
			floats(in, r.lately);
			for (int i = 0; i < Task.COUNT; i++) {
				r.open[i] = in.readBoolean();
				r.tries[i] = in.readLong();
				r.wins[i] = in.readLong();
				TOLD[i] = in.readInt();
			}
			for (int i = 0; i < Task.RUN.length; i++) {
				r.passed[i] = in.readLong();
				r.fastest[i] = in.readInt();
			}
			int n = in.readInt();
			for (int i = 0; i < n; i++) {
				int number = in.readInt();
				long steps = in.readLong();
				int s = in.readInt();
				long runs = in.readLong();
				float[] a = new float[Task.COUNT], b = new float[Task.COUNT], c = new float[Task.RUN.length];
				floats(in, a);
				floats(in, b);
				floats(in, c);
				HISTORY.add(new Gen(number, steps, s, a, b, c, runs));
			}
		}
		now = new Brain(report.updates / ROUNDS, policy.actor.copy());
	}

	/** Everything they have learned is gone afterwards. */
	public static boolean wipe() {
		halt();
		boolean gone = true;
		synchronized (Academy.class) {
			fresh();
			if (folder == null) return true;
			// Earlier versions kept their runs next to it.
			for (Path top : List.of(folder, folder.resolveSibling("speedrun"))) {
				if (!Files.isDirectory(top, java.nio.file.LinkOption.NOFOLLOW_LINKS)) continue;
				try (var files = Files.walk(top)) {
					for (Path p : files.sorted(java.util.Comparator.reverseOrder()).toList()) try {
						Files.deleteIfExists(p);
					} catch (IOException e) {
						gone = false;
					}
				} catch (IOException e) {
					gone = false;
				}
			}
		}
		return gone;
	}
}
