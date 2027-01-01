package dev.kilabor.lab;

import dev.kilabor.sim.Kit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** All groups and the threads that train them. Runs independently of any world, even on the title screen. */
public final class Lab {
	public static final int CORES = Runtime.getRuntime().availableProcessors();
	private static Lab instance;

	public final Path folder;
	public final List<Group> groups = new CopyOnWriteArrayList<>();
	public final List<Template> templates = new CopyOnWriteArrayList<>();
	/** How many processor cores may be used. */
	public volatile int threads = Math.max(1, CORES / 2);
	/** Whether a world is open. Without one nobody needs the processor but the training. */
	public volatile boolean playing;
	/** Take almost all cores while no world is open. */
	public volatile boolean full = true;
	/** Whether the menu shows every setting and number, or only what everybody needs. */
	public volatile boolean all;
	public volatile Tournament tournament;
	public volatile String problem = "";
	private final Map<Group, Thread> workers = new ConcurrentHashMap<>();
	private ExecutorService pool;
	private int poolSize;
	private volatile boolean closed;

	/** @param consumer told about problems, for the log */
	public static synchronized Lab open(Path folder, Consumer<String> consumer) {
		if (instance == null) {
			instance = new Lab(folder);
			instance.load(consumer);
			Runtime.getRuntime().addShutdownHook(new Thread(instance::close, "KI-Labor speichern"));
		}
		return instance;
	}

	public static Lab get() {
		return instance;
	}

	public Lab(Path folder) {
		this.folder = folder;
	}

	private void load(Consumer<String> log) {
		try {
			Files.createDirectories(folder);
			Store.settings(this);
			Store.templates(this);
			try (var all = Files.list(folder.resolve("gruppen"))) {
				for (Path p : all.sorted().toList()) {
					if (!Files.isDirectory(p)) continue;
					try {
						groups.add(Store.read(p));
					} catch (IOException | RuntimeException e) {
						// Never throw away what can not be read, somebody may have trained for days.
						problem = "Gruppe " + p.getFileName() + " ließ sich nicht laden, die Dateien bleiben liegen";
						log.accept(problem + ": " + e);
					}
				}
			}
			groups.sort(java.util.Comparator.comparing(g -> g.config.quest));
		} catch (IOException e) {
			if (!(e instanceof java.nio.file.NoSuchFileException)) log.accept("Labor: " + e);
		}
	}

	/** How many cores the training takes right now. */
	public int cores() {
		return Math.clamp(full && !playing ? Math.max(threads, CORES - 1) : threads, 1, CORES);
	}

	public synchronized ExecutorService pool() {
		int want = cores();
		if (pool == null || poolSize != want) {
			if (pool != null) pool.shutdown();
			poolSize = want;
			pool = Executors.newFixedThreadPool(want, r -> {
				Thread t = new Thread(r, "KI-Labor Rechner");
				t.setDaemon(true);
				// The game itself always goes first.
				t.setPriority(Thread.MIN_PRIORITY);
				return t;
			});
		}
		return pool;
	}

	public Group create(Config config) {
		return create(config, false);
	}

	/** @param skilled whether they can fight already or have to find out everything on their own */
	public Group create(Config config, boolean skilled) {
		// Every group has its own folder, and its name says what is trained there.
		String id = config.quest.name().toLowerCase(java.util.Locale.ROOT) + "-" + Long.toString(System.currentTimeMillis(), 36);
		while (exists(id)) id += "x";
		Group g = new Group(id, config, System.nanoTime());
		if (skilled) Primer.teach(g);
		g.begin();
		groups.add(g);
		save(g);
		return g;
	}

	private boolean exists(String id) {
		return groups.stream().anyMatch(g -> g.id.equals(id)) || Files.exists(folder.resolve("gruppen").resolve(id));
	}

	/** Nothing is deleted for good, the folder only moves aside. */
	public void remove(Group g) {
		stop(g);
		groups.remove(g);
		Thread t = workers.remove(g);
		if (t != null) t.interrupt();
		Store.discard(this, g);
	}

	/**
	 * Everything that has been trained for the fights is gone for good, and so are the arenas and the settings.
	 * Only what the laboratory has made itself is touched.
	 * @return whether nothing is left
	 */
	public boolean wipe() {
		List<Thread> busy = new ArrayList<>(workers.values());
		for (Group g : groups) g.running = false;
		groups.clear();
		workers.clear();
		// Somebody may be writing right now.
		for (Thread t : busy) t.interrupt();
		long end = System.currentTimeMillis() + 5000;
		for (Thread t : busy) try {
			t.join(Math.max(1, end - System.currentTimeMillis()));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			break;
		}
		templates.clear();
		tournament = null;
		threads = Math.max(1, CORES / 2);
		full = true;
		all = false;
		problem = "";
		boolean gone = true;
		for (String name : List.of("gruppen", "papierkorb", "arenen", "labor.txt")) gone &= delete(folder.resolve(name));
		return gone;
	}

	/** That file or folder with everything in it. Links are removed, but never followed. */
	public static boolean delete(Path what) {
		if (!Files.exists(what, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return true;
		boolean gone = true;
		try (var all = Files.walk(what)) {
			for (Path p : all.sorted(java.util.Comparator.reverseOrder()).toList()) try {
				Files.deleteIfExists(p);
			} catch (IOException e) {
				gone = false;
			}
		} catch (IOException | java.io.UncheckedIOException e) {
			return false;
		}
		return gone;
	}

	public void start(Group g) {
		g.running = true;
		work(g);
	}

	public void stop(Group g) {
		g.running = false;
	}

	public boolean any() {
		for (Group g : groups) if (g.running) return true;
		return false;
	}

	/** Makes sure that somebody takes care of the group, also if it only learns from a real world. */
	public synchronized void work(Group g) {
		Thread old = workers.get(g);
		if (old != null && old.isAlive() || closed) return;
		Thread t = new Thread(() -> loop(g), "KI-Labor " + g.config.name);
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY + 1);
		workers.put(g, t);
		t.start();
	}

	private void loop(Group g) {
		long saved = System.currentTimeMillis(), idle = 0;
		while (!closed && groups.contains(g)) {
			try {
				int n = cores();
				boolean busy;
				if (g.running) {
					g.round(pool(), n, templates);
					busy = true;
				} else {
					g.throughput = 0;
					g.doing = "";
					busy = g.digest(pool(), n);
				}
				if (busy) idle = 0;
				else {
					if (g.dirty && idle == 0) save(g);
					idle++;
					Thread.sleep(100);
					if (idle > 600) return;
				}
				if (System.currentTimeMillis() - saved > 60_000 && g.dirty) {
					saved = System.currentTimeMillis();
					save(g);
				}
			} catch (InterruptedException e) {
				return;
			} catch (java.util.concurrent.RejectedExecutionException e) {
				// The number of threads was just changed, the next round has a new pool.
				if (closed) return;
			} catch (RuntimeException e) {
				if (closed) return;
				g.running = false;
				problem = g.config.name + ": " + e;
				e.printStackTrace();
			}
		}
	}

	public void save(Group g) {
		// Somebody may still be at work for a group that has just been thrown away.
		if (!groups.contains(g)) return;
		try {
			g.dirty = false;
			Store.write(folder.resolve("gruppen").resolve(g.id), g);
		} catch (IOException e) {
			g.dirty = true;
			problem = "Speichern fehlgeschlagen: " + e.getMessage();
		}
	}

	public void saveAll() {
		for (Group g : groups) save(g);
		Store.keep(this);
	}

	void close() {
		closed = true;
		// Whoever is in the middle of learning finishes that first, so that the files fit together.
		long end = System.currentTimeMillis() + 5000;
		for (Group g : groups) g.running = false;
		for (Thread t : workers.values()) {
			try {
				t.join(Math.max(1, end - System.currentTimeMillis()));
			} catch (InterruptedException e) {
				break;
			}
		}
		saveAll();
	}

	public void tournament(List<Exam.Side> sides, Kit.Preset kit, int fights) {
		Tournament t = new Tournament(sides, kit, fights);
		tournament = t;
		Thread.ofPlatform().daemon().name("KI-Labor Turnier").start(() -> t.run(this));
	}

	/** Every group against every other, all with their best bot. */
	public List<Exam.Side> champions() {
		List<Exam.Side> out = new ArrayList<>();
		for (Group g : groups) for (int i = g.generations.size() - 1; i >= 0; i--) if (g.generations.get(i).nets != null) {
			out.add(new Exam.Side(g, g.generations.get(i), g.best(Skill.DUEL)));
			break;
		}
		return out;
	}

	public void keep(Template t) {
		try {
			Store.template(this, t);
		} catch (IOException e) {
			problem = "Speichern fehlgeschlagen: " + e.getMessage();
		}
	}
}
