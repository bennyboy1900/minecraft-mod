package dev.kilabor.play;

import dev.kilabor.lab.Group;
import dev.kilabor.mc.Session;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** One generation on its way to the dragon. Everybody is alone in his own copy of the same world. */
public final class RunSession implements Session {
	private final MinecraftServer server;
	private final List<One> all = new ArrayList<>();
	/** The worlds that have been made for this. */
	private final List<Integer> own = new ArrayList<>();
	public final long seed;
	/** Of each world they are in at the same time. */
	private final List<Long> seeds = new ArrayList<>();
	private final int most;
	private int ticks;
	private boolean started;
	private int waited;
	/** How many have a world to stand on. */
	public volatile int loaded;
	/** Everybody is through, or the time is up. */
	public volatile boolean over;
	private boolean kept;

	/** A round somebody has put together himself, or null. */
	public final Free free;
	private final Drill drill;
	/** What thinking costs, in nanoseconds. */
	public long cost;

	/**
	 * Any number of bots, put together by hand. It is training like any other, as long as nobody sets how good they are.
	 * @param crowd all in one world, everybody at a place of his own, instead of a world for each
	 * @param drill only that part of the way, or null for all of it
	 * @param skill 0 to 3, or -1 for what the training has come up with
	 */
	public record Free(int bots, boolean crowd, int skill, int minutes, Drill drill) {
	}

	/** Everything they think of ends up in the log. */
	private static final boolean LOUD = Boolean.getBoolean("kilabor.log");
	/** Blocks between two of them in the same world. */
	private static final int APART = 64;

	public RunSession(MinecraftServer server) {
		this(server, null);
	}

	public RunSession(MinecraftServer server, Free free) {
		long t0 = System.nanoTime();
		this.server = server;
		this.free = free;
		most = (free == null ? School.minutes() : free.minutes) * 1200;
		drill = free == null ? null : free.drill;
		Anew.clear();
		Tape.fresh();
		boolean crowd = free != null && free.crowd;
		// Rounds somebody puts together himself stay in any world.
		List<Scout.Site> picked = List.of();
		if (free == null && School.scouts()) try {
			picked = Scout.take(server, School.worlds());
			if (!picked.isEmpty()) School.settle(picked);
		} catch (RuntimeException e) {
			dev.kilabor.mc.KiLabor.LOGGER.warn("Keine gute Welt gefunden", e);
		}
		seed = free == null ? School.seed() : Long.getLong("kilabor.seed", new java.util.Random().nextLong());
		int room = crowd ? free.bots : free == null ? School.MOST : Lane.MOST, lanes = free == null ? School.lanes() : Math.min(room, free.bots);
		// So many neighbours share each of the worlds.
		int each = free == null ? School.bots() : Math.max(1, lanes);
		for (int w = 0; w * each < lanes || w == 0; w++) seeds.add(w == 0 ? seed : w < picked.size() ? picked.get(w).seed() : new java.util.Random(seed + 7919L * w).nextLong());
		long t1 = System.nanoTime();
		List<Run> runs = free == null ? new ArrayList<>() : School.crowd(seed, free.bots, free.skill);
		for (int i = 0; free == null && i < lanes; i++) runs.add(School.attempt(seeds.get(i / each), i, lanes, 0, false));
		for (int i = 0; i < (crowd ? 1 : lanes); i++) own.add(Lane.open(server, seeds.get(crowd ? 0 : i / each), false));
		long t2 = System.nanoTime();
		if (drill != null) for (Run r : runs) r.drill = drill;
		List<BlockPos> homes = new ArrayList<>();
		for (int w = 0; w < seeds.size(); w++) {
			ServerLevel ground = Lane.level(server, own.get(Math.min(w * each, own.size() - 1)), Level.OVERWORLD);
			BlockPos home = Lane.home(ground);
			for (int i = 1; i < 200 && wet(ground, home); i++) home = spiral(Lane.home(ground), i, 48);
			homes.add(home);
		}
		ServerLevel ground = Lane.level(server, own.getFirst(), Level.OVERWORLD);
		int step = 0;
		for (int i = 0; i < runs.size() && i < room; i++) {
			BlockPos home = homes.get(crowd ? 0 : i / each), at = home;
			// In circles around the start, on dry land.
			if (crowd) do at = spiral(home, step++); while (step < runs.size() * 6 && wet(ground, at));
			all.add(new One(own.get(crowd ? 0 : i), i, runs.get(i), at));
		}
		if (free == null && School.scouts()) Scout.prepare(server, School.worlds());
		dev.kilabor.mc.KiLabor.LOGGER.info("Start: {} ms Welten suchen, {} ms Welten öffnen, {} ms Startplatz", (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (System.nanoTime() - t2) / 1_000_000);
	}

	private static BlockPos spiral(BlockPos home, int n) {
		return spiral(home, n, APART);
	}

	private static BlockPos spiral(BlockPos home, int n, int apart) {
		int x = 0, z = 0, dx = 0, dz = -1;
		for (int i = 0; i < n; i++) {
			if (x == z || x < 0 && x == -z || x > 0 && x == 1 - z) {
				int t = dx;
				dx = -dz;
				dz = t;
			}
			x += dx;
			z += dz;
		}
		return home.offset(x * apart, 0, z * apart);
	}

	private static boolean wet(ServerLevel ground, BlockPos at) {
		var biome = ground.getUncachedBiome(at.getX() >> 2, 16, at.getZ() >> 2);
		return biome.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || biome.is(net.minecraft.tags.BiomeTags.IS_RIVER);
	}

	private final class One implements Agent.Crew {
		final int lane, number;
		Run run;
		ServerLevel world;
		BlockPos home;
		/** What he has behind him already in this generation. */
		final List<Run> past = new ArrayList<>();
		private final BlockPos first;
		/** Ticks since the last one was over, or -1 while somebody runs. */
		private int pause = -1;
		private boolean fresh;
		final Memo memo = new Memo();
		Runner agent;
		Tape tape;
		boolean done;
		/** There is no land where he is, so this tick does not count for him. */
		boolean stuck;
		/** For the log, when he dies: what he was up to and what he had on him. */
		String last = "";

		One(int lane, int number, Run run, BlockPos home) {
			this.lane = lane;
			this.number = number;
			this.run = run;
			first = home;
			settle(home);
		}

		private void settle(BlockPos at) {
			world = Lane.level(server, lane, run.drill == null ? Level.OVERWORLD : run.drill.world());
			home = run.drill == null ? at : run.drill.home(at);
			fresh = true;
			world.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(this.home), wide());
		}

		/** His hands are as good as the training has made them, and not as somebody has set them. */
		private boolean learns() {
			return counts();
		}

		/** Three hundred of them are not done learning after a minute. */
		private float share() {
			return Math.min(1, (float) School.MOST / all.size());
		}

		boolean ready(int r) {
			return RunSession.ready(agent.level, ChunkPos.containing(agent.body.blockPosition()), r);
		}

		private int wide() {
			return free != null && free.crowd ? 3 : 5;
		}

		void begin() {
			fresh = false;
			if (run.drill != null) run.drill.prepare(world);
			if (learns()) {
				run.hands = new int[Leg.COUNT];
				java.util.Arrays.fill(run.hands, -1);
				Leg first = run.drill == null ? Leg.IRON : run.drill.first;
				run.genes.skill = run.hands[first.ordinal()] = School.level(first);
			}
			int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.getX(), home.getZ());
			agent = new Runner(this, Kind.values()[run.genes.skill], 1, world, Vec3.atBottomCenterOf(home.atY(y)));
			agent.teach(run.genes, past.isEmpty() && run.seed == School.seed() ? School.memo().copy() : new Memo());
			agent.alias = Component.literal(run.name);
			if (LOUD) agent.logger = what -> dev.kilabor.mc.KiLabor.LOGGER.info("LOG {} {} {}", run.name, Stage.time(run.ticks), what);
			agent.look = Faces.skin("run_" + number % 5);
			agent.arrive(agent.pos, 40);
			if (run.drill != null) agent.drill(run.drill);
			if (learns() && run.drill == null && !(free != null && free.crowd)) tape = new Tape(School.tape(run.id), server, lane);
			world.getChunkSource().removeTicketWithRadius(TicketType.FORCED, ChunkPos.containing(home), wide());
		}

		void tick() {
			if (pause >= 0 && free == null) again();
			if (agent == null || done || stuck) return;
			if (agent.body != null && agent.age % 5 == 0) last = agent.gist();
			try {
				agent.tick();
			} catch (RuntimeException e) {
				// One of them may trip over something nobody has thought of. That must never take the whole game with it.
				dev.kilabor.mc.KiLabor.LOGGER.error("{} ist gestolpert und fängt neu an", run.name, e);
				run.quit = run.broken = true;
				stop();
				return;
			}
			if (LOUD && agent.body != null && agent.age % 60 == 0) agent.log("@ " + agent.body.blockPosition().toShortString() + " " + agent.state() + " " + agent.human.mood() + " to " + agent.human.goal() + " hp " + (int) agent.body.getHealth() + " food " + agent.survivor.meals() + "/" + agent.human.hungry);
			if (tape != null) tape.tick(agent.level, agent.pos, agent.body, agent.health(), doing());
			run.ticks++;
			if (run.ticks % 20 == 0 && agent.body != null) reach();
			if (ticks >= most && !(run.drill == null ? promising() : extra()) || run.drill != null && run.ticks >= run.drill.minutes * 1200) stop();
			else if (free == null && run.ticks % 200 == 0 && hopeless()) {
				run.quit = true;
				stop();
			}
		}

		/** On his way to the dragon. Nobody takes that from him because the time is up. */
		boolean promising() {
			return free == null && !done && agent != null && run.drill == null && run.at[Stage.NETHER.ordinal()] >= 0 && ticks < most + EXTRA;
		}

		private void reach() {
			for (Leg l : Leg.values()) if (l.end(run.at) < 0 && (run.drill == null || l.ordinal() >= run.drill.first.ordinal())) {
				run.reach(l, agent.reach(l));
				if (learns()) {
					int i = l.ordinal();
					if (run.hands[i] < 0) {
						run.hands[i] = School.level(l);
						if (run.hands[i] != agent.skill()) agent.rise(run.hands[i]);
						if (i > 0 && run.drill == null) School.practise(Leg.values()[i - 1], true, share());
					}
					if (run.ticks % 1200 == 0) School.practise(l, false, share());
				}
				return;
			}
		}

		/** Like everybody who runs against the clock: when it has gone wrong he does not play it to the end, he starts over. */
		private boolean hopeless() {
			// The third time with empty hands from the start. Somewhere else he is faster.
			if (run.drill == null && agent.deaths > (mercy() ? 24 : 2) && (mercy() || run.at[Stage.RODS.ordinal()] < 0)) return true;
			int from = 0;
			for (Leg l : Leg.values()) {
				int to = l.end(run.at);
				if (to < 0) {
					// With the rods in his bag the rest is always nearer than a new start.
					boolean far = run.at[Stage.RODS.ordinal()] >= 0;
					return run.drill == null && run.ticks - from > l.most * (mercy() ? 1900 : 1200) * (far ? 2 : 1);
				}
				from = Math.max(from, to);
			}
			return false;
		}

		/** The next one on this lane, somewhere nobody has been yet. */
		private void again() {
			if (over) return;
			if (fresh) {
				if (!world.isPositionEntityTicking(home)) return;
				pause = -1;
				done = false;
				begin();
				return;
			}
			// A moment to look at what he has done.
			if (++pause < 100) return;
			if (agent.body != null) agent.body.discard();
			agent = null;
			tape = null;
			past.add(run);
			run = School.attempt(run.seed, number, all.size(), past.size(), ticks > most - 20 * 1200);
			ServerLevel end = Lane.level(server, lane, Level.END), land = Lane.level(server, lane, Level.OVERWORLD);
			Anew.reset(end);
			BlockPos at = first;
			for (int i = 0, n = 0; i < 400 && n < past.size(); i++) {
				BlockPos p = spiral(first, (i + 1) * 3, 400);
				if (wet(land, p)) continue;
				at = p;
				n++;
			}
			settle(at);
		}

		void stop() {
			if (done) return;
			done = true;
			if (learns()) {
				School.note(run);
				if (run.drill != null && run.drill.done(run)) School.practise(run.drill.first, true, share());
				if (run.won() && run.drill == null) School.practise(Leg.DRAGON, true, share());
			}
			if (free == null && (ticks < most - 5 * 1200 || School.drills() && extra()) && !over) pause = 0;
			if (tape != null) {
				tape.close();
				School.keep(run);
			}
		}

		String doing() {
			if (done && agent != null) return run.drill != null ? run.drill.done(run) ? "Übung geschafft!" : "Übung vorbei" : run.won() ? "hat es geschafft!" : run.quit ? "gibt auf und startet neu" : "Zeit ist um";
			return agent == null ? "wartet auf seine Welt" : agent.body == null && run.deaths == 0 ? "legt gleich los" : Words.of(agent.state(), agent.human == null ? "" : agent.human.doing, agent.human == null || agent.human.target == null || agent.state().equals("dragon") ? null : agent.human.target.getType().getDescription().getString());
		}

		public List<ServerPlayer> runners() {
			return List.of();
		}

		public List<ServerPlayer> watchers() {
			return List.of();
		}

		public Vec3 last(LivingEntity runner, Level level) {
			return null;
		}

		public Vec3 entry(LivingEntity runner) {
			return null;
		}

		public Vec3 home() {
			return Vec3.atBottomCenterOf(home.atY(world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.getX(), home.getZ())));
		}

		public ServerLevel world() {
			return world;
		}

		public int level() {
			return run.genes.skill;
		}

		public int wait(Agent a) {
			return mercy() ? 20 * 20 : 60;
		}

		public boolean mercy() {
			return free == null && run.drill == null && School.mercy() && run.level() > 0;
		}

		public void say(Agent a, String what) {
		}

		public void died(Agent a, LivingEntity by, Component how) {
			run.deaths++;
			if (mercy()) run.fell();
			dev.kilabor.mc.KiLabor.LOGGER.info("{} nach {}: {} [{}]", run.name, Stage.time(run.ticks), how.getString(), last);
		}

		public void split(Agent a, String name, int t) {
			Stage s = Stage.of(name);
			if (s == null || run.at[s.ordinal()] >= 0) return;
			run.at[s.ordinal()] = t;
			if (tape != null) {
				run.mark[s.ordinal()] = tape.ticks();
				tape.reached(s);
			}
			switch (s) {
				case PORTAL -> memo.pool = a.body == null ? null : a.body.blockPosition();
				case FORTRESS -> memo.fortress = agent.place("fortress");
				case PEARLS -> memo.warped = agent.place("warped");
				case STRONGHOLD -> memo.stronghold = agent.place("stronghold");
				default -> {
				}
			}
			dev.kilabor.mc.KiLabor.LOGGER.info("{}: {} nach {}", run.name, s.title, Stage.time(t));
			if (run.drill != null && run.drill.done(run)) stop();
		}

		public void finished(Agent a) {
			split(a, "dragon", run.ticks);
			stop();
		}
	}

	@Override
	public void tick() {
		if (!started) {
			// Everybody at the same moment, on the first morning.
			if (!all.stream().allMatch(o -> o.world.isPositionEntityTicking(o.home))) {
				if (++waited % 20 == 0) loaded = (int) all.stream().filter(o -> o.world.isPositionEntityTicking(o.home)).count();
				return;
			}
			started = true;
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + (School.night() ? 0 : 3000));
			server.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, School.night(), server);
			server.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
			all.forEach(One::begin);
		}
		if (all.stream().noneMatch(o -> o.agent != null && !o.done) && all.stream().anyMatch(o -> o.pause >= 0)) {
			// Nobody is running because all of them wait for their next world. The clock waits as well, and the worlds get the computer.
			for (One o : all) o.tick();
			java.util.concurrent.locks.LockSupport.parkNanos(3_000_000);
			return;
		}
		ticks++;
		if (Human.PROF != null && ticks % 6000 == 0) {
			double sum = Human.PROF.values().stream().mapToDouble(v -> v[0]).sum();
			Human.PROF.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue()[0], a.getValue()[0])).limit(30).forEach(e -> dev.kilabor.mc.KiLabor.LOGGER.info(String.format("PROF %d %-44s %5.1f%% %.1f m/s", ticks, e.getKey(), e.getValue()[0] / sum * 100, e.getValue()[1] / e.getValue()[0] * 20)));
		}
		ground();
		if (ticks % 10 == 1) Near.update(all.stream().map(o -> (Agent) o.agent).toList(), server.getPlayerList().getPlayers());
		long t = System.nanoTime();
		for (One o : all) o.tick();
		cost += System.nanoTime() - t;
		if (!over && all.stream().allMatch(o -> o.done && o.pause < 0 || ticks >= most && !extra())) {
			all.forEach(One::stop);
			learn();
		}
	}

	/**
	 * With the time turned up they walk faster than the world can be made. Then the clock waits for the world and not
	 * they, so that nobody stands around in front of land that is not there yet. It waits once for all of them, because
	 * the land of everybody is made at the same time. Whoever still has nothing below his feet sits this tick out, and
	 * so does his own clock.
	 */
	private void ground() {
		int r = all.size() > 8 ? 0 : 2;
		List<One> open = new ArrayList<>();
		for (One o : all) {
			o.stuck = false;
			if (o.done || o.agent == null || o.agent.body == null || o.ready(r)) continue;
			o.agent.level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(o.agent.body.blockPosition()), 4);
			open.add(o);
		}
		if (open.isEmpty()) return;
		boolean fast = server.tickRateManager().isSprinting() || server.tickRateManager().tickrate() > 30;
		long until = System.nanoTime() + (fast ? r == 0 ? 250 : 1500 : 25) * 1_000_000L;
		while (!open.isEmpty() && System.nanoTime() < until) {
			boolean busy = false;
			for (One o : open) busy |= o.agent.level.getChunkSource().pollTask();
			open.removeIf(o -> o.ready(r));
			if (!busy && !open.isEmpty()) java.util.concurrent.locks.LockSupport.parkNanos(100_000);
		}
		for (One o : open) if (!o.ready(0)) {
			o.stuck = true;
			frozen++;
		}
	}

	/** Ticks somebody had to sit out, for the test log. */
	public long frozen;

	private static boolean ready(ServerLevel at, ChunkPos c, int r) {
		for (int x = -r; x <= r; x += Math.max(1, r)) for (int z = -r; z <= r; z += Math.max(1, r)) if (!at.isPositionEntityTicking(new BlockPos(c.getMiddleBlockX() + x * 16, 64, c.getMiddleBlockZ() + z * 16))) return false;
		return true;
	}

	private void learn() {
		Near.clear();
		over = true;
		if (kept || !counts()) return;
		kept = true;
		List<Run> runs = new ArrayList<>();
		for (One o : all) {
			runs.addAll(o.past);
			if (o.run.ticks > 0) runs.add(o.run);
		}
		School.learn(runs, all.stream().filter(o -> o.run.seed == School.seed()).map(o -> o.memo).toList(), free != null);
	}

	/** Whether they learn from it. */
	public boolean counts() {
		return free == null || free.skill < 0;
	}

	/** Enough of it. What they have done until now counts. */
	public void end() {
		if (all.stream().anyMatch(o -> o.run.ticks > 1200 || !o.past.isEmpty())) {
			all.forEach(One::stop);
			learn();
		} else all.forEach(o -> {
			o.done = true;
			if (o.tape != null) o.tape.close();
		});
	}

	@Override
	public void close() {
		Near.clear();
		if (!over) end();
		for (One o : all) if (o.agent != null && o.agent.body != null) o.agent.body.discard();
		for (int lane : own) Lane.close(server, lane);
		for (long one : seeds) if (School.seed() != one) Terrain.forget(one);
	}

	/** What his head and his hands are at, for the test log. */
	public String busy(int i) {
		Runner a = all.get(i).agent;
		return a == null || a.body == null ? "away" : (Lane.kind(a.level) == Level.NETHER ? "N " : "") + a.state() + "/" + a.human.doing;
	}

	/** Where he is and where he goes next, for the test log. */
	public String mind(int i) {
		Runner a = all.get(i).agent;
		return a == null || a.body == null ? "" : String.format("%.1f %.1f %.1f ", a.body.getX(), a.body.getY(), a.body.getZ()) + a.human.way().replaceAll("Step.pos=BlockPos.", "").replaceAll("[xyzmove]+=|[{}\\[\\]]", "") + " " + a.human.mood().replaceAll("gasped.*dodge", "dodge");
	}

	/** Him in person, or null. */
	public net.minecraft.world.entity.LivingEntity body(int i) {
		Runner a = all.get(i).agent;
		return a == null ? null : a.body;
	}

	/** What has been run to the end already in this generation. */
	public List<Run> past() {
		List<Run> list = new ArrayList<>();
		for (One o : all) list.addAll(o.past);
		return list;
	}

	public List<Run> runs() {
		return all.stream().map(o -> o.run).toList();
	}

	/** In how many different worlds they are. */
	public int worlds() {
		return seeds.size();
	}

	/** The number of the world that one is in, from 1. */
	public int world(int bot) {
		return bot < all.size() ? seeds.indexOf(all.get(bot).run.seed) + 1 : 1;
	}

	public boolean started() {
		return started;
	}

	/** As long as somebody is on his way to the dragon, the others go on practising. */
	public boolean extra() {
		return free == null && !over && all.stream().anyMatch(One::promising);
	}

	/** So many ticks more than planned at most. */
	private static final int EXTRA = 70 * 1200;

	/** Ticks the time still lasts. */
	public int left() {
		return Math.max(0, most - ticks);
	}

	@Override
	public Group group() {
		return null;
	}

	@Override
	public String title() {
		return free != null ? counts() ? "Eigene Runde, Generation " + all.getFirst().run.generation : "Eigene Runde" : "Speedrun, Generation " + all.getFirst().run.generation;
	}

	@Override
	public dev.kilabor.mc.Bag bag(int at) {
		One o = all.get(at);
		Agent a = o.agent;
		List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
		if (a != null) for (var s : a.pack.items) items.add(s.copy());
		return dev.kilabor.mc.Bag.of(a == null ? null : a.body, views().get(at), items, a == null || a.human == null ? -1 : a.human.hungry, o.run.level());
	}

	@Override
	public List<View> views() {
		List<View> list = new ArrayList<>();
		for (One o : all) {
			Agent a = o.agent;
			boolean in = a != null && a.body != null && !a.body.isRemoved();
			list.add(new View(o.number, o.run.name, in ? a.body.getId() : -1, a == null ? 1 : a.health() / 20, o.doing(), 0, a != null && !in && o.run.deaths > 0, o.run.drill == null ? o.run.score() : -1, a == null ? Vec3.atBottomCenterOf(o.home) : a.pos, null, way(o.run.at)));
		}
		return list;
	}

	static String way(int[] at) {
		StringBuilder s = new StringBuilder();
		for (int t : at) s.append(t >= 0 ? '+' : ' ');
		return s.toString();
	}

	@Override
	public ServerLevel level() {
		return level(0);
	}

	@Override
	public ServerLevel level(int bot) {
		One o = all.get(Math.clamp(bot, 0, all.size() - 1));
		return o.agent == null ? o.world : o.agent.level;
	}

	@Override
	public Vec3 overview() {
		One o = all.getFirst();
		return (o.agent == null ? Vec3.atBottomCenterOf(o.home) : o.agent.pos).add(0, 12, -12);
	}
}
