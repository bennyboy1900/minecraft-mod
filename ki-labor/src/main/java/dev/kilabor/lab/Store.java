package dev.kilabor.lab;

import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Quest;
import dev.kilabor.sim.Voxels;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** Reads and writes groups. A file is only replaced once the new one is complete, so a crash never costs more than a minute. */
final class Store {
	private static final int MAGIC = 0x4B494C42, VERSION = 7;

	private Store() {
	}

	private interface Writer {
		void to(DataOutputStream out) throws IOException;
	}

	private static void file(Path path, Writer w) throws IOException {
		Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
		try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp), 1 << 16))) {
			w.to(out);
		}
		if (Files.exists(path) && path.getFileName().toString().equals("gruppe.bin")) Files.copy(path, path.resolveSibling("gruppe.bak"), StandardCopyOption.REPLACE_EXISTING);
		Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
	}

	private static void floats(DataOutputStream out, float[] v) throws IOException {
		out.writeInt(v.length);
		ByteBuffer b = ByteBuffer.allocate(v.length * 4);
		b.asFloatBuffer().put(v);
		out.write(b.array());
	}

	private static float[] floats(DataInputStream in) throws IOException {
		int n = in.readInt();
		if (n < 0 || n > 50_000_000) throw new IOException("Beschädigte Datei");
		byte[] raw = in.readNBytes(n * 4);
		if (raw.length != n * 4) throw new IOException("Datei ist zu kurz");
		float[] v = new float[n];
		ByteBuffer.wrap(raw).asFloatBuffer().get(v);
		return v;
	}

	/** Fills as much as fits, so that a later version with more skills still reads old files. */
	private static void into(DataInputStream in, float[] to) throws IOException {
		float[] v = floats(in);
		System.arraycopy(v, 0, to, 0, Math.min(v.length, to.length));
	}

	private static void longs(DataOutputStream out, long[] v) throws IOException {
		out.writeInt(v.length);
		for (long l : v) out.writeLong(l);
	}

	private static void into(DataInputStream in, long[] to) throws IOException {
		int n = in.readInt();
		for (int i = 0; i < n; i++) {
			long l = in.readLong();
			if (i < to.length) to[i] = l;
		}
	}

	static void write(Path dir, Group g) throws IOException {
		synchronized (g) {
			Files.createDirectories(dir);
			for (Snapshot s : g.generations) {
				Path p = dir.resolve("gen_" + s.number + ".bin");
				if (s.kept && s.nets != null && !Files.exists(p)) file(p, out -> {
					for (Net n : s.nets) floats(out, n.p);
				});
				else if (!s.kept) Files.deleteIfExists(p);
			}
			if (g.masters.changed) {
				g.masters.changed = false;
				file(dir.resolve("meister.bin"), out -> {
					var zip = new java.util.zip.GZIPOutputStream(out, 1 << 16);
					DataOutputStream packed = new DataOutputStream(new BufferedOutputStream(zip, 1 << 16));
					g.masters.write(packed);
					packed.flush();
					zip.finish();
				});
			}
			if (g.hunters.changed) {
				g.hunters.changed = false;
				List<Hunters.Hunter> hunters = List.copyOf(g.hunters.league);
				file(dir.resolve("jaeger.bin"), out -> {
					out.writeInt(hunters.size());
					for (Hunters.Hunter h : hunters) {
						out.writeInt(h.number);
						out.writeInt(h.prey);
						out.writeFloat(h.won);
						out.writeFloat(h.beaten);
						floats(out, h.net.p);
					}
				});
			}
			file(dir.resolve("gruppe.bin"), out -> group(out, g));
		}
	}

	private static void group(DataOutputStream out, Group g) throws IOException {
		out.writeInt(MAGIC);
		out.writeInt(VERSION);
		Config c = g.config;
		out.writeUTF(c.name);
		out.writeInt(c.color);
		out.writeInt(c.bots);
		out.writeInt(c.worlds);
		out.writeInt(c.plan.length);
		for (int p : c.plan) out.writeInt(p);
		out.writeInt(c.speed);
		out.writeInt(c.effort);
		out.writeFloat(c.pace);
		out.writeInt(c.kit);
		out.writeInt(c.rate);
		out.writeInt(c.curiosity);
		out.writeBoolean(c.evolve);
		out.writeBoolean(c.coach);
		out.writeBoolean(c.league);
		out.writeBoolean(c.learnLive);
		out.writeInt(c.generation);
		out.writeUTF(c.quest.name());
		for (Policy p : g.policy) {
			floats(out, p.actor.p);
			floats(out, p.critic.p);
			floats(out, p.actorAdam.m);
			floats(out, p.actorAdam.v);
			floats(out, p.criticAdam.m);
			floats(out, p.criticAdam.v);
			out.writeInt(p.actorAdam.t);
			out.writeInt(p.criticAdam.t);
			out.writeFloat(p.rate);
			out.writeLong(p.samples);
			out.writeInt(p.updates);
		}
		Bot[] bots = g.bots;
		out.writeInt(bots.length);
		for (Bot b : bots) {
			out.writeUTF(b.name);
			floats(out, b.genes);
			out.writeInt(b.born);
			out.writeInt(b.parent);
			out.writeInt(b.children);
			longs(out, b.tries);
			longs(out, b.wins);
			out.writeFloat(b.fitness);
			floats(out, b.form);
			longs(out, new long[]{b.hits, b.swings, b.crits, b.sprintHits, b.blocks, b.kills, b.bestCombo, b.longest, b.fastest, b.steps});
			floats(out, new float[]{b.dealt, b.taken, b.bridge});
			floats(out, b.past);
		}
		floats(out, g.levels.level);
		floats(out, g.levels.rate);
		floats(out, g.score);
		out.writeFloat(g.elo);
		longs(out, g.tries);
		longs(out, g.wins);
		longs(out, new long[]{g.samples, g.milliseconds, g.victories, g.duels, g.duelWins, g.liveSamples, g.fastest, g.every});
		longs(out, g.resources);
		longs(out, g.milestones);
		longs(out, g.deeds);
		floats(out, g.winner);
		floats(out, g.loser);
		floats(out, new float[]{g.survival, g.reached, g.recent});
		float[] curve = new float[g.curve.size()];
		for (int i = 0; i < curve.length; i++) curve[i] = g.curve.get(i);
		floats(out, curve);
		List<Snapshot> all = List.copyOf(g.generations);
		out.writeInt(all.size());
		for (Snapshot s : all) {
			out.writeInt(s.number);
			longs(out, new long[]{s.samples, s.tries, s.seconds});
			floats(out, s.score);
			floats(out, s.level);
			floats(out, new float[]{s.elo, s.success, s.survival, s.milestones});
			out.writeBoolean(s.kept);
			out.writeBoolean(s.pinned);
		}
		List<String> news = List.copyOf(g.news);
		out.writeInt(news.size());
		for (String n : news) out.writeUTF(n);
		g.lore.write(out);
		List<String> misses = List.copyOf(g.lore.misses);
		out.writeInt(misses.size());
		for (String m : misses) out.writeUTF(m);
		out.writeBoolean(c.copyBest);
		out.writeInt(c.ideas);
		out.writeLong(g.experiments.get());
		longs(out, g.skipped);
		floats(out, g.habit);
		longs(out, g.artFights);
		floats(out, g.art);
		out.writeInt(c.drill.length);
		for (int d : c.drill) out.writeInt(d);
		// Not used any more.
		out.writeBoolean(false);
		floats(out, g.master);
		out.writeInt(g.hunters.count);
		float[] beaten = new float[all.size()];
		for (int i = 0; i < beaten.length; i++) beaten[i] = all.get(i).beaten;
		floats(out, beaten);
		for (Net n : g.live) floats(out, n.p);
	}

	static Group read(Path dir) throws IOException {
		Path main = dir.resolve("gruppe.bin"), spare = dir.resolve("gruppe.bak");
		try {
			return read(dir, main);
		} catch (IOException | RuntimeException e) {
			if (!Files.exists(spare)) throw e;
			return read(dir, spare);
		}
	}

	private static Group read(Path dir, Path from) throws IOException {
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(from), 1 << 16))) {
			if (in.readInt() != MAGIC) throw new IOException("Keine Datei des KI-Labors");
			int version = in.readInt();
			if (version > VERSION) throw new IOException("Von einer neueren Version");
			Config c = new Config();
			c.name = in.readUTF();
			c.color = in.readInt();
			c.bots = in.readInt();
			c.worlds = in.readInt();
			int n = in.readInt();
			for (int i = 0; i < n; i++) {
				int p = in.readInt();
				if (i < c.plan.length) c.plan[i] = p;
			}
			c.speed = in.readInt();
			c.effort = in.readInt();
			c.pace = in.readFloat();
			c.kit = in.readInt();
			c.rate = in.readInt();
			c.curiosity = in.readInt();
			c.evolve = in.readBoolean();
			c.coach = in.readBoolean();
			c.league = in.readBoolean();
			c.learnLive = in.readBoolean();
			c.generation = in.readInt();
			if (version > 5) c.quest = Quest.valueOf(in.readUTF());
			Group g = new Group(dir.getFileName().toString(), c, System.nanoTime());
			for (int i = 0; i < g.policy.length; i++) {
				Policy p = g.policy[i];
				float[][] v = new float[6][];
				Brain b = Brain.values()[i];
				for (int k = 0; k < 6; k++) {
					v[k] = floats(in);
					boolean acts = k == 0 || k == 2 || k == 3;
					float[] fit = version > 5 ? null : Graft.fit(v[k], b, acts ? p.actor : p.critic, acts, k == 0 ? Graft.fresh(b) : 0);
					if (fit != null) v[k] = fit;
				}
				if (v[0].length != p.actor.p.length || v[1].length != p.critic.p.length) {
					// There are new decisions to choose from. The strategy begins anew, fighting, moving and what is known stay.
					if (version > 4 || i != Brain.PLAN.ordinal()) throw new IOException("Netze passen nicht zu dieser Version");
					in.readInt();
					in.readInt();
					in.readFloat();
					in.readLong();
					in.readInt();
					continue;
				}
				p.actor.set(v[0]);
				p.critic.set(v[1]);
				System.arraycopy(v[2], 0, p.actorAdam.m, 0, v[2].length);
				System.arraycopy(v[3], 0, p.actorAdam.v, 0, v[3].length);
				System.arraycopy(v[4], 0, p.criticAdam.m, 0, v[4].length);
				System.arraycopy(v[5], 0, p.criticAdam.v, 0, v[5].length);
				p.actorAdam.t = in.readInt();
				p.criticAdam.t = in.readInt();
				p.rate = in.readFloat();
				p.samples = in.readLong();
				p.updates = in.readInt();
				g.live[i] = p.actor.copy();
			}
			Bot[] bots = new Bot[in.readInt()];
			dev.kilabor.learn.Rng rng = new dev.kilabor.learn.Rng(1);
			for (int i = 0; i < bots.length; i++) {
				Bot b = bots[i] = new Bot(i, rng);
				b.name = in.readUTF();
				into(in, b.genes);
				b.born = in.readInt();
				b.parent = in.readInt();
				b.children = in.readInt();
				into(in, b.tries);
				into(in, b.wins);
				b.fitness = in.readFloat();
				into(in, b.form);
				long[] l = new long[10];
				into(in, l);
				b.hits = l[0];
				b.swings = l[1];
				b.crits = l[2];
				b.sprintHits = l[3];
				b.blocks = l[4];
				b.kills = l[5];
				b.bestCombo = (int) l[6];
				b.longest = (int) l[7];
				b.fastest = (int) l[8];
				b.steps = (int) l[9];
				float[] f = floats(in);
				b.dealt = f[0];
				b.taken = f[1];
				b.bridge = f[2];
				b.past = floats(in);
			}
			g.bots = bots;
			into(in, g.levels.level);
			into(in, g.levels.rate);
			g.levels.restore();
			into(in, g.score);
			g.elo = in.readFloat();
			into(in, g.tries);
			into(in, g.wins);
			long[] l = new long[8];
			into(in, l);
			g.samples = l[0];
			g.milliseconds = l[1];
			g.victories = l[2];
			g.duels = l[3];
			g.duelWins = l[4];
			g.liveSamples = l[5];
			g.fastest = (int) l[6];
			g.every = (int) l[7];
			into(in, g.resources);
			into(in, g.milestones);
			into(in, g.deeds);
			into(in, g.winner);
			into(in, g.loser);
			float[] f = floats(in);
			g.survival = f[0];
			g.reached = f[1];
			g.recent = f[2];
			for (float v : floats(in)) g.curve.add(v);
			int count = in.readInt();
			for (int i = 0; i < count; i++) {
				Snapshot s = new Snapshot(in.readInt());
				long[] t = new long[3];
				into(in, t);
				s.samples = t[0];
				s.tries = t[1];
				s.seconds = t[2];
				into(in, s.score);
				into(in, s.level);
				float[] v = floats(in);
				s.elo = v[0];
				s.success = v[1];
				s.survival = v[2];
				s.milestones = v[3];
				s.kept = in.readBoolean();
				s.pinned = in.readBoolean();
				if (s.kept) s.nets = nets(dir.resolve("gen_" + s.number + ".bin"), g);
				g.generations.add(s);
			}
			int news = in.readInt();
			for (int i = 0; i < news; i++) g.news.add(in.readUTF());
			if (version > 1) g.lore.read(in);
			if (version > 2) for (int i = in.readInt(); i > 0; i--) g.lore.misses.add(in.readUTF());
			if (version > 3) {
				c.copyBest = in.readBoolean();
				c.ideas = in.readInt();
				g.experiments.set(in.readLong());
			}
			if (version > 4) {
				into(in, g.skipped);
				into(in, g.habit);
			} else {
				// Two more ways to a portal came in between.
				int at = Milestone.CAST.ordinal();
				System.arraycopy(g.milestones, at, g.milestones, at + 2, Milestone.DRAGON.ordinal() + 1 - at - 2);
				g.milestones[at] = g.milestones[at + 1] = 0;
				for (int i = 0; i < Milestone.COUNT; i++) g.habit[i] = g.milestones[i] > 0 ? 1 : 0;
				for (Bot b : g.bots) if (b.steps > at) b.steps += 2;
			}
			if (version > 5) {
				into(in, g.artFights);
				into(in, g.art);
			}
			if (version > 6) {
				int many = in.readInt();
				for (int i = 0; i < many; i++) {
					int d = in.readInt();
					if (i < c.drill.length) c.drill[i] = Math.clamp(d, 0, 3);
				}
				in.readBoolean();
				into(in, g.master);
				g.hunters.count = in.readInt();
				float[] beaten = floats(in);
				for (int i = 0; i < Math.min(beaten.length, g.generations.size()); i++) g.generations.get(i).beaten = beaten[i];
				for (int i = 0; i < g.live.length; i++) {
					float[] v = floats(in);
					if (v.length == g.live[i].p.length) g.live[i] = g.live[i].copy().set(v);
				}
			}
			masters(dir.resolve("meister.bin"), g);
			hunters(dir.resolve("jaeger.bin"), g);
			g.begin();
			return g;
		}
	}

	private static void hunters(Path p, Group g) {
		if (!Files.exists(p)) return;
		Net like = g.policy[Brain.FIGHT.ordinal()].actor;
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(p), 1 << 16))) {
			for (int n = Math.min(100, in.readInt()); n > 0; n--) {
				int number = in.readInt(), prey = in.readInt();
				float won = in.readFloat(), beaten = in.readFloat();
				float[] v = floats(in);
				if (v.length == like.p.length) g.hunters.league.add(new Hunters.Hunter(like.copy().set(v), number, prey, won, beaten));
			}
		} catch (IOException | RuntimeException e) {
			g.tell("Die gespeicherten Jäger ließen sich nicht lesen und entstehen neu");
		}
	}

	/** Without them the group simply collects new ones. */
	private static void masters(Path p, Group g) {
		if (!Files.exists(p)) return;
		int[] obs = new int[g.policy.length], heads = new int[obs.length];
		for (int i = 0; i < obs.length; i++) {
			obs[i] = g.policy[i].obs;
			heads[i] = g.policy[i].heads.length;
		}
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(new java.util.zip.GZIPInputStream(Files.newInputStream(p), 1 << 16), 1 << 16))) {
			g.masters.read(in, obs, heads);
		} catch (IOException | RuntimeException e) {
			g.tell("Die gespeicherten Bestleistungen ließen sich nicht lesen und entstehen neu");
		}
	}

	private static Net[] nets(Path p, Group g) {
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(p), 1 << 16))) {
			Net[] nets = new Net[3];
			for (int i = 0; i < 3; i++) {
				float[] v = floats(in);
				Net a = g.policy[i].actor;
				if (v.length != a.p.length) {
					float[] fit = Graft.fit(v, Brain.values()[i], a, true, Graft.fresh(Brain.values()[i]));
					if (fit != null) v = fit;
				}
				if (v.length != a.p.length) {
					if (i != Brain.PLAN.ordinal()) return null;
					nets[i] = a.copy();
					continue;
				}
				nets[i] = new Net(a.in, a.h1, a.h2, a.out).set(v);
			}
			return nets;
		} catch (IOException e) {
			return null;
		}
	}

	static void discard(Lab lab, Group g) {
		try {
			Path from = lab.folder.resolve("gruppen").resolve(g.id), to = lab.folder.resolve("papierkorb");
			Files.createDirectories(to);
			if (Files.exists(from)) Files.move(from, to.resolve(g.id + "_" + System.currentTimeMillis()));
		} catch (IOException e) {
			lab.problem = "Löschen fehlgeschlagen: " + e.getMessage();
		}
	}

	static void settings(Lab lab) throws IOException {
		Path p = lab.folder.resolve("labor.txt");
		if (!Files.exists(p)) return;
		for (String line : Files.readAllLines(p)) if (line.startsWith("full=")) lab.full = line.endsWith("true");
		else if (line.startsWith("all=")) lab.all = line.endsWith("true");
		else if (line.startsWith("threads=")) try {
			lab.threads = Math.clamp(Integer.parseInt(line.substring(8).strip()), 1, Lab.CORES);
		} catch (NumberFormatException e) {
			lab.problem = "labor.txt ist beschädigt";
		}
	}

	static void keep(Lab lab) {
		try {
			Files.createDirectories(lab.folder);
			Files.writeString(lab.folder.resolve("labor.txt"), "threads=" + lab.threads + "\nfull=" + lab.full + "\nall=" + lab.all + "\n");
		} catch (IOException e) {
			lab.problem = "Speichern fehlgeschlagen: " + e.getMessage();
		}
	}

	static void template(Lab lab, Template t) throws IOException {
		Path dir = lab.folder.resolve("arenen");
		Files.createDirectories(dir);
		file(dir.resolve(Long.toString(System.currentTimeMillis(), 36) + ".bin"), out -> {
			out.writeUTF(t.name());
			out.writeInt(t.cells().w);
			out.writeInt(t.cells().h);
			out.writeInt(t.cells().d);
			out.write(t.cells().cells());
			out.writeInt(t.spawns().length);
			for (double[] s : t.spawns()) for (double v : s) out.writeDouble(v);
			out.writeUTF(t.place());
		});
		lab.templates.add(t);
	}

	static void templates(Lab lab) throws IOException {
		Path dir = lab.folder.resolve("arenen");
		if (!Files.isDirectory(dir)) return;
		try (var all = Files.list(dir)) {
			for (Path p : all.filter(f -> f.toString().endsWith(".bin")).sorted().toList()) {
				try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(p)))) {
					String name = in.readUTF();
					int w = in.readInt(), h = in.readInt(), d = in.readInt();
					if (w < 1 || h < 1 || d < 1 || (long) w * h * d > 2_000_000) continue;
					Voxels v = new Voxels(w, h, d);
					if (in.readNBytes(v.cells(), 0, v.cells().length) != v.cells().length) continue;
					double[][] spawns = new double[Math.clamp(in.readInt(), 0, 200)][4];
					for (double[] s : spawns) for (int i = 0; i < 4; i++) s[i] = in.readDouble();
					lab.templates.add(new Template(name, v, spawns, in.readUTF()));
				} catch (IOException e) {
					lab.problem = "Arena " + p.getFileName() + " ließ sich nicht laden";
				}
			}
		}
	}
}
