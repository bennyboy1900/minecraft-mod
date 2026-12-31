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
	private final int most;
	private int ticks;
	private boolean started;
	private int waited;
	/** How many have a world to stand on. */
	public volatile int loaded;
	/** Everybody is through, or the time is up. */
	public volatile boolean over;
	private boolean kept;

	/** A run that is only for fun, or null. */
	public final Free free;
	/** What thinking costs, in nanoseconds. */
	public long cost;

	/**
	 * Any number of bots, just to look at them. Nothing of it goes into the training.
	 * @param crowd all in one world, everybody at a place of his own, instead of a world for each
	 * @param skill 0 to 3, or -1 for what the training has come up with
	 */
	public record Free(int bots, boolean crowd, int skill, int minutes) {
	}

	/** Blocks between two of them in the same world. */
	private static final int APART = 64;

	public RunSession(MinecraftServer server) {
		this(server, null);
	}

	public RunSession(MinecraftServer server, Free free) {
		this.server = server;
		this.free = free;
		most = (free == null ? School.minutes() : free.minutes) * 1200;
		List<Run> runs = free == null ? School.draft(server.overworld().getSeed()) : School.crowd(server.overworld().getSeed(), free.bots, free.skill);
		boolean crowd = free != null && free.crowd;
		int room = crowd ? runs.size() : Lane.count(server);
		BlockPos home = server.overworld().getRespawnData().pos();
		int step = 0;
		for (int i = 0; i < runs.size() && i < room; i++) {
			BlockPos at = home;
			// In circles around the start, on dry land.
			if (crowd) do at = spiral(home, step++); while (step < runs.size() * 6 && wet(at));
			all.add(new One(crowd ? 0 : i, i, runs.get(i), at));
		}
	}

	private static BlockPos spiral(BlockPos home, int n) {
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
		return home.offset(x * APART, 0, z * APART);
	}

	private boolean wet(BlockPos at) {
		var biome = server.overworld().getUncachedBiome(at.getX() >> 2, 16, at.getZ() >> 2);
		return biome.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || biome.is(net.minecraft.tags.BiomeTags.IS_RIVER);
	}

	private final class One implements Agent.Crew {
		final int lane, number;
		final Run run;
		final ServerLevel world;
		final BlockPos home;
		final Memo memo = new Memo();
		Runner agent;
		Tape tape;
		boolean done;
		/** For the log, when he dies: what he was up to and what he had on him. */
		String last = "";
		private int food, plates;

		One(int lane, int number, Run run, BlockPos home) {
			this.lane = lane;
			this.number = number;
			this.run = run;
			world = Lane.level(server, lane, Level.OVERWORLD);
			this.home = home;
			world.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(home), wide());
		}

		private int wide() {
			return free != null && free.crowd ? 3 : 5;
		}

		void begin() {
			int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.getX(), home.getZ());
			agent = new Runner(this, Kind.values()[run.genes.skill], 1, world, Vec3.atBottomCenterOf(home.atY(y)));
			agent.teach(run.genes, free == null ? School.memo().copy() : new Memo());
			agent.alias = Component.literal(run.name);
			agent.look = Faces.skin("run_" + number % 5);
			agent.arrive(agent.pos, 40);
			if (Drill.PART != null) Drill.start(server, lane, agent, home);
			if (free == null) tape = new Tape(School.tape(run.id));
			world.getChunkSource().removeTicketWithRadius(TicketType.FORCED, ChunkPos.containing(home), wide());
		}

		void tick() {
			if (agent == null) return;
			if (done) return;
			if (agent.body != null && agent.age % 5 == 0) {
				last = agent.gist();
				food = agent.survivor.meals();
				plates = agent.body.getArmorValue();
			}
			agent.tick();
			if (tape != null) tape.tick(agent.level, agent.pos, agent.body, agent.health(), doing());
			run.ticks++;
			if (run.ticks >= most) stop();
		}

		void stop() {
			if (done) return;
			done = true;
			if (Drill.PART != null) dev.kilabor.mc.KiLabor.LOGGER.info("NOTE {} {} {} {}", runs().indexOf(run), run.name, run.ticks, run.deaths);
			if (tape != null) {
				// A moment to look at what he has done.
				tape.close();
				School.keep(run);
			}
		}

		String doing() {
			if (done) return run.at[Stage.DRAGON.ordinal()] >= 0 ? "hat es geschafft!" : "Zeit ist um";
			return agent == null ? "wartet auf seine Welt" : agent.body == null && run.deaths == 0 ? "legt gleich los" : Words.of(agent.state());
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
			return 60;
		}

		public void say(Agent a, String what) {
		}

		public void died(Agent a, LivingEntity by, Component how) {
			run.deaths++;
			if (Drill.PART != null) stop();
			if (run.at[Stage.NETHER.ordinal()] >= 0) {
				if (food == 0) run.hungry++;
				if (plates < 15) run.bare++;
				if (how.getString().contains("Enderman")) run.tall++;
			}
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
			dev.kilabor.mc.KiLabor.LOGGER.info("{}: {} nach {} [{}]", run.name, s.title, Stage.time(t), agent == null || agent.body == null ? "" : agent.gist());
			if (Drill.PART != null && s == (Drill.PART.equals("fort") ? Stage.RODS : Stage.PEARLS)) stop();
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
		ticks++;
		for (One o : all) if (!o.done) ground(o);
		if (ticks % 10 == 1) Near.update(all.stream().map(o -> (Agent) o.agent).toList(), server.getPlayerList().getPlayers());
		long t = System.nanoTime();
		for (One o : all) o.tick();
		cost += System.nanoTime() - t;
		if (!over && all.stream().allMatch(o -> o.done)) learn();
	}

	/**
	 * With the time turned up he walks faster than the world can be made. Then the clock waits for the world and not he,
	 * so that nobody stands around in front of land that is not there yet.
	 */
	private void ground(One o) {
		if (o.agent.body == null) return;
		ServerLevel at = o.agent.level;
		ChunkPos c = ChunkPos.containing(o.agent.body.blockPosition());
		if (ready(at, c, all.size() > 8 ? 0 : 2)) return;
		boolean fast = server.tickRateManager().isSprinting() || server.tickRateManager().tickrate() > 30;
		long until = System.nanoTime() + (all.size() > 8 ? 5 : fast ? 1500 : 25) * 1_000_000L;
		at.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, c, 4);
		while (!ready(at, c, all.size() > 8 ? 0 : 2) && System.nanoTime() < until) if (!at.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(100_000);
	}

	private static boolean ready(ServerLevel at, ChunkPos c, int r) {
		for (int x = -r; x <= r; x += Math.max(1, r)) for (int z = -r; z <= r; z += Math.max(1, r)) if (!at.isPositionEntityTicking(new BlockPos(c.getMiddleBlockX() + x * 16, 64, c.getMiddleBlockZ() + z * 16))) return false;
		return true;
	}

	private void learn() {
		Near.clear();
		over = true;
		if (kept || free != null) return;
		kept = true;
		School.learn(all.stream().map(o -> o.run).toList(), all.stream().map(o -> o.memo).toList());
	}

	/** Enough of it. What they have done until now counts. */
	public void end() {
		if (all.stream().anyMatch(o -> o.run.ticks > 1200)) {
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
	}

	/** What his head and his hands are at, for the test log. */
	public String busy(int i) {
		Runner a = all.get(i).agent;
		return a == null || a.body == null ? "away" : (Lane.kind(a.level) == Level.NETHER ? "N " : "") + a.state() + "/" + a.human.doing;
	}

	public List<Run> runs() {
		return all.stream().map(o -> o.run).toList();
	}

	public boolean started() {
		return started;
	}

	/** Ticks the time still lasts. */
	public int left() {
		int far = 0;
		for (One o : all) if (!o.done) far = Math.max(far, o.run.ticks);
		return most - far;
	}

	@Override
	public Group group() {
		return null;
	}

	@Override
	public String title() {
		return free != null ? "Eigene Runde" : "Speedrun, Generation " + all.getFirst().run.generation;
	}

	@Override
	public List<View> views() {
		List<View> list = new ArrayList<>();
		for (One o : all) {
			Agent a = o.agent;
			boolean in = a != null && a.body != null && !a.body.isRemoved();
			list.add(new View(o.number, o.run.name, in ? a.body.getId() : -1, a == null ? 1 : a.health() / 20, o.doing(), 0, a != null && !in, o.run.score(), a == null ? Vec3.atBottomCenterOf(o.home) : a.pos, null, way(o.run.at)));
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
