package dev.kilabor.mc;

import dev.kilabor.lab.Group;
import dev.kilabor.lab.Lab;
import dev.kilabor.lab.Mode;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.lab.Template;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.sim.Grid;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.Voxels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What is going on in the open world. The screens of the host read from here directly. */
public final class Live {
	public static final String TAG = "kilabor";
	public static final ResourceKey<Level> ARENA = ResourceKey.create(Registries.DIMENSION, KiLabor.id("arena"));

	private static volatile MinecraftServer server;
	private static final List<Session> SESSIONS = new java.util.concurrent.CopyOnWriteArrayList<>();
	/** Copies for the screens, made on the server thread. */
	public static volatile List<Session.View> views = List.of();
	/** Those who run right now, also while somebody looks at a recording. */
	public static volatile List<Session.View> racers = List.of();
	public static volatile String title = "";
	public static volatile Group group;
	public static volatile boolean duel;
	/** The last fight against a player, until the screen has shown it. */
	public static volatile PlayerDuel finished;
	/** Milliseconds a tick takes. */
	public static volatile float load;
	private static int tick;
	/** A recording somebody looks at. The training may go on behind it. */
	private static volatile dev.kilabor.play.Replay cinema;
	/** Whether all bots shine and can be seen through walls. */
	public static volatile boolean highlight;

	private Live() {
	}

	public static Lab lab() {
		return Lab.get();
	}

	public static MinecraftServer server() {
		return server;
	}

	static void open(MinecraftServer s) {
		server = s;
		lab().playing = true;
		if (ready()) dev.kilabor.play.Scout.early(s);
	}

	static void closed() {
		stop();
		server = null;
		dev.kilabor.play.Replay.leave();
		lab().playing = false;
	}

	/** Whether the open world has the arenas of the laboratory. */
	public static boolean ready() {
		MinecraftServer s = server;
		return s != null && s.getLevel(ARENA) != null;
	}

	public static boolean busy() {
		return !SESSIONS.isEmpty() || cinema != null;
	}

	public static List<Session> sessions() {
		return SESSIONS;
	}

	static BlockState block(int color) {
		return switch (Math.floorMod(java.util.List.of(COLORS).indexOf(color), 8)) {
			case 0 -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE).defaultBlockState();
			case 1 -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.ORANGE).defaultBlockState();
			case 2 -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.CYAN).defaultBlockState();
			case 3 -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.YELLOW).defaultBlockState();
			case 4 -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.PINK).defaultBlockState();
			case 5 -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState();
			case 6 -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.PURPLE).defaultBlockState();
			default -> Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState();
		};
	}

	/** Validated against each other for colour blindness, so the order matters. */
	public static final Integer[] COLORS = {0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263};

	static void tick(MinecraftServer s) {
		tick++;
		for (Session session : SESSIONS) {
			try {
				session.tick();
			} catch (RuntimeException e) {
				KiLabor.LOGGER.error("Sitzung abgebrochen", e);
				lab().problem = session.title() + " wurde abgebrochen: " + e;
				SESSIONS.remove(session);
				session.close();
			}
		}
		dev.kilabor.play.Lane.sweep(s);
		var film = cinema;
		if (film != null) try {
			film.tick();
		} catch (RuntimeException e) {
			KiLabor.LOGGER.error("Aufnahme abgebrochen", e);
			lab().problem = "Diese Aufnahme lässt sich nicht weiter abspielen";
			leave(null);
		}
		if (tick % 5 == 0 || cinema != null) {
			List<Session.View> all = new ArrayList<>();
			if (cinema != null) all.addAll(cinema.views());
			else for (Session session : SESSIONS) all.addAll(session.views());
			views = all;
			if (tick % 5 == 0) racers = cinema == null ? all : SESSIONS.stream().flatMap(x -> x.views().stream()).toList();
			if (tick % 20 == 0) glow(s, all);
			load = s.getAverageTickTimeNanos() / 1e6F;
		}
	}

	/** What one of them carries, or null if he is gone. Only on the server thread.
	 * @param at his place in {@link #views} */
	public static Bag bag(int at) {
		if (at < 0) return null;
		if (cinema != null) return at < cinema.views().size() ? cinema.bag(at) : null;
		for (Session s : SESSIONS) {
			int n = s.views().size();
			if (at < n) return s.bag(at);
			at -= n;
		}
		return null;
	}

	/** All bots that can be watched, whoever is in first place comes first. */
	public static List<Session.View> ranking(List<Session.View> all) {
		List<Session.View> order = new ArrayList<>(all);
		order.sort((a, b) -> Float.compare(b.points(), a.points()));
		return order;
	}

	private static void glow(MinecraftServer s, List<Session.View> all) {
		List<Session.View> order = ranking(all);
		for (int i = 0; i < order.size(); i++) {
			Session.View v = order.get(i);
			if (v.entity() < 0) continue;
			for (ServerLevel l : s.getAllLevels()) {
				var body = l.getEntity(v.entity());
				if (body instanceof dev.kilabor.play.Puppet) body.setGlowingTag(highlight);
				if (!(body instanceof BotEntity e)) continue;
				e.setGlowingTag(highlight);
				e.crown(i == 0 && v.points() > 0, v.name(), v.group().config.color);
			}
		}
	}

	/** Whether this is about the way to the dragon, live or from a recording. */
	public static boolean staged() {
		return cinema != null || race() != null;
	}

	/** The next generation runs. */
	public static void race(ServerPlayer watcher) {
		race(watcher, null);
	}

	/** @param free a round that does not count for the training, or null */
	public static void race(ServerPlayer watcher, dev.kilabor.play.RunSession.Free free) {
		// Whoever watches a recording is not torn out of it by the next generation.
		end();
		begin(new dev.kilabor.play.RunSession(server, free));
		if (cinema == null) watch(watcher, SESSIONS.getFirst());
	}

	/** Shows a run that is over once more. */
	public static void replay(dev.kilabor.play.Run run, int from, ServerPlayer watcher) {
		if (race() == null) stop();
		var old = cinema;
		dev.kilabor.play.Replay r = dev.kilabor.play.Replay.of(server, run, from);
		if (r == null) {
			lab().problem = "Diese Aufnahme lässt sich nicht lesen";
			return;
		}
		if (old != null) old.close();
		cinema = r;
		title = r.title();
		views = r.views();
		watch(watcher, r);
	}

	/** Enough of the recording, back to what is going on now. */
	public static void leave(ServerPlayer watcher) {
		var old = cinema;
		cinema = null;
		if (old == null) return;
		old.close();
		views = List.of();
		title = SESSIONS.isEmpty() ? "" : SESSIONS.getFirst().title();
		if (!SESSIONS.isEmpty()) watch(watcher, SESSIONS.getFirst());
	}

	public static dev.kilabor.play.RunSession race() {
		return SESSIONS.isEmpty() || !(SESSIONS.getFirst() instanceof dev.kilabor.play.RunSession r) ? null : r;
	}

	public static dev.kilabor.play.Replay replay() {
		return cinema;
	}

	/** Whether the bots are out in the real world and not in arenas. */
	public static boolean wild() {
		return !SESSIONS.isEmpty() && SESSIONS.getFirst() instanceof WildSession;
	}

	/** The same fight once more. */
	public static void again(PlayerDuel f, ServerPlayer player) {
		duel(f.group(), f.generation, f.botIndex, f.preset, f.place, player);
	}

	private static void begin(Session s) {
		SESSIONS.add(s);
		group = s.group();
		title = s.title();
		duel = s instanceof PlayerDuel;
	}

	/** Ends everything that is going on. */
	public static void stop() {
		var film = cinema;
		cinema = null;
		if (film != null) film.close();
		end();
	}

	private static void end() {
		for (Session s : SESSIONS) s.close();
		SESSIONS.clear();
		views = List.of();
		title = "";
		group = null;
		duel = false;
	}

	// ------------------------------------------------------------------ orders from the screens, always on the server thread

	/** @param groups all practise at the same time, each on its own field, side by side */
	public static void arena(List<Group> groups, ArenaSession.Setup setup, ServerPlayer watcher) {
		ServerLevel level = server.getLevel(ARENA);
		if (level == null) return;
		stop();
		int x = 0;
		for (Group g : groups) {
			ArenaSession s = new ArenaSession(g, setup, level, new BlockPos(x, ArenaSession.HEIGHT, 0));
			begin(s);
			x += s.width() + 24;
		}
		group = groups.getFirst();
		title = SESSIONS.getFirst().title();
		watch(watcher, SESSIONS.getFirst());
	}

	/** Lets groups live in the open world, each in its own region. */
	public static void wild(List<Group> groups, int mode, int count, ServerPlayer watcher) {
		stop();
		ServerLevel level = server.overworld();
		BlockPos spawn = level.getRespawnData().pos();
		for (int i = 0; i < groups.size(); i++) begin(new WildSession(groups.get(i), mode, count, level, home(level, spawn.offset(i % 2 * 3000, 0, i / 2 * 3000))));
		watch(watcher, SESSIONS.getFirst());
	}

	/** Everybody starts where there are trees, like most players would. */
	private static BlockPos home(ServerLevel level, BlockPos near) {
		var found = level.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.FOREST) || b.is(net.minecraft.world.level.biome.Biomes.PLAINS) || b.is(net.minecraft.world.level.biome.Biomes.TAIGA), near, 2400, 32, 64);
		return found == null ? near : found.getFirst();
	}

	private static void watch(ServerPlayer p, Session s) {
		if (p == null) return;
		p.setGameMode(GameType.SPECTATOR);
		Vec3 v = s.overview();
		p.teleportTo(s.level(), v.x, v.y, v.z, Set.<Relative>of(), 0, 38, true);
	}

	public static void overview(ServerPlayer p, int session) {
		if (session < SESSIONS.size()) watch(p, SESSIONS.get(session));
	}

	/** Brings the player close to a bot, so that the world around it is loaded. */
	public static void visit(ServerPlayer p, int entity, boolean creative) {
		for (ServerLevel l : server.getAllLevels()) {
			var e = l.getEntity(entity);
			if (e == null) continue;
			p.setGameMode(creative ? GameType.CREATIVE : GameType.SPECTATOR);
			p.teleportTo(l, e.getX() - 3, e.getY() + 2, e.getZ() - 3, Set.<Relative>of(), -45, 15, true);
			return;
		}
	}

	/** Keeps up with a bot that is being followed. Its surroundings only appear once somebody is there. */
	public static void keep(ServerPlayer p, Session.View v) {
		if (staged()) {
			// Through every portal with it, each in a world of its own.
			Session on = cinema != null ? cinema : SESSIONS.getFirst();
			ServerLevel to = on.level(v.bot());
			Vec3 at = v.pos();
			if (p.level() != to || p.position().distanceToSqr(at) > 20 * 20) {
				if (!p.isSpectator()) p.setGameMode(GameType.SPECTATOR);
				if (p.level() != to) p.teleportTo(to, at.x, at.y + 3, at.z, Set.<Relative>of(), p.getYRot(), p.getXRot(), true);
				else p.teleportTo(at.x, at.y + 3, at.z);
			}
			return;
		}
		if (v.entity() >= 0) {
			var e = p.level().getEntity(v.entity());
			if (e == null) visit(p, v.entity(), false);
			else if (e.distanceToSqr(p) > 20 * 20) p.teleportTo(e.getX(), e.getY() + 3, e.getZ());
			if (e != null) return;
		}
		for (Session s : SESSIONS) if (s instanceof ArenaSession && s.group() == v.group()) {
			Vec3 at = v.pos();
			if (p.level() != s.level()) {
				p.setGameMode(GameType.SPECTATOR);
				p.teleportTo(s.level(), at.x - 3, at.y + 3, at.z - 3, Set.<Relative>of(), -45, 15, true);
			} else if (p.distanceToSqr(at) > 20 * 20) p.teleportTo(at.x, at.y + 3, at.z);
			return;
		}
	}

	public static void creative(ServerPlayer p) {
		ServerLevel arena = server.getLevel(ARENA);
		p.setGameMode(GameType.CREATIVE);
		if (arena != null && p.level() != arena) {
			BlockPos at = new BlockPos(0, 60, 1000);
			if (arena.getBlockState(at.below()).isAir()) for (BlockPos b : BlockPos.betweenClosed(at.offset(-12, -1, -12), at.offset(12, -1, 12))) arena.setBlockAndUpdate(b, Blocks.SMOOTH_STONE.defaultBlockState());
			p.teleportTo(arena, 0.5, 60, 1000.5, Set.<Relative>of(), 0, 0, true);
		}
	}

	public static void duel(Group g, Snapshot generation, int bot, Kit.Preset kit, Template place, ServerPlayer player) {
		ServerLevel level = server.getLevel(ARENA);
		if (level == null || generation.nets == null) return;
		stop();
		finished = null;
		begin(new PlayerDuel(g, generation, bot, kit, place, player, level));
	}

	static void reported(PlayerDuel d) {
		finished = d;
	}

	public static PlayerDuel playing() {
		return SESSIONS.isEmpty() || !(SESSIONS.getFirst() instanceof PlayerDuel d) ? null : d;
	}

	public static void speed(float rate) {
		server.tickRateManager().setTickRate(Math.clamp(rate, 1, 1000));
	}

	public static void shove(int bot) {
		for (Session s : SESSIONS) if (s instanceof ArenaSession a) a.shove(bot);
	}

	/** Night, or the next morning. */
	public static void night(boolean night) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + (night ? "night" : "day"));
	}

	public static void monster(ServerPlayer p, net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> type) {
		var m = type.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
		if (m == null) return;
		Vec3 at = p.position().add(p.getLookAngle().multiply(4, 0, 4));
		m.snapTo(at.x, p.getY(), at.z, 0, 0);
		WildSession.hunt(m);
		m.addTag(TAG);
		p.level().addFreshEntity(m);
	}

	/** Remembers what was built around the player as an arena. @return what went wrong, or null */
	public static String save(ServerPlayer p, String name, int size) {
		ServerLevel level = p.level();
		if (level.dimension() != ARENA) return "Baue deine Arena in der Arena-Dimension";
		int half = size / 2, below = 6, height = 26;
		BlockPos o = p.blockPosition().offset(-half, -below, -half);
		McGrid grid = new McGrid(level, o, Blocks.STONE.defaultBlockState());
		Voxels v = new Voxels(size, height, size);
		List<double[]> spawns = new ArrayList<>();
		int solid = 0;
		for (int x = 0; x < size; x++) for (int y = 0; y < height; y++) for (int z = 0; z < size; z++) {
			byte b = grid.get(x, y, z);
			v.set(x, y, z, b);
			if (Grid.solid(b)) solid++;
			if (grid.state(x, y, z).is(Blocks.GOLD_BLOCK)) spawns.add(new double[]{x + 0.5, y + 1, z + 0.5, 0});
		}
		if (solid < 20) return "Hier ist nichts gebaut";
		if (spawns.size() < 2) {
			spawns.clear();
			for (int side = -1; side <= 1; side += 2) {
				int x = half, z = half + side * Math.max(3, half / 2), y = height - 3;
				while (y > 0 && !Grid.solid(v.get(x, y - 1, z))) y--;
				if (y <= 0) return "Setze zwei Goldblöcke als Startplätze";
				spawns.add(new double[]{x + 0.5, y, z + 0.5, side < 0 ? 0 : 180});
			}
		} else {
			double mx = 0, mz = 0;
			for (double[] s : spawns) {
				mx += s[0] / spawns.size();
				mz += s[2] / spawns.size();
			}
			for (double[] s : spawns) s[3] = Math.toDegrees(Math.atan2(-(mx - s[0]), mz - s[2]));
		}
		lab().keep(new Template(name, v, spawns.toArray(new double[0][]), o.getX() + " " + o.getY() + " " + o.getZ()));
		return null;
	}

	public static int modeOf(Mode m) {
		return switch (m) {
			case SURVIVAL -> MacroSim.SURVIVE;
			case RESOURCE -> MacroSim.RESOURCE;
			case TEAM -> MacroSim.COOP;
			default -> MacroSim.PROGRESS;
		};
	}

	public static boolean safe(ServerPlayer p) {
		PlayerDuel d = playing();
		return d != null && d.safe(p);
	}
}
