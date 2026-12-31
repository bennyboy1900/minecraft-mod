package dev.lockout.manhunt;

import dev.lockout.test.Sweep;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Lets somebody play the whole game. gradlew runEventSweep -Ptrial=sprint.txt, LEVELS=0,3 for how good they are and
 * STAGE=fresh, portal, nether, tall, strong or end for where they begin.
 */
public final class Sprint implements ModInitializer {
	private static final int MOST = Integer.getInteger("lockout.trial.ticks", 24000);
	private static final String STAGE = Objects.requireNonNullElse(System.getenv("STAGE"), "fresh");
	private static final int SHIFT = Integer.parseInt(Objects.requireNonNullElse(System.getenv("SHIFT"), "0"));
	private final String report = System.getProperty("lockout.trial");
	private final List<One> all = new ArrayList<>();
	private int ticks = -200;
	private long cost;

	private final class One implements Agent.Crew {
		final MinecraftServer server;
		final BlockPos home;
		final int rank;
		Runner agent;
		boolean done;
		final java.util.Map<String, Integer> busy = new java.util.TreeMap<>();
		final StringBuilder trace = new StringBuilder(), splits = new StringBuilder();
		final ArrayDeque<String> recent = new ArrayDeque<>();

		One(MinecraftServer server, BlockPos home, int rank) {
			this.server = server;
			this.home = home;
			this.rank = rank;
		}

		public List<ServerPlayer> runners() {
			return List.of();
		}

		public List<ServerPlayer> watchers() {
			return List.of();
		}

		public Vec3 last(LivingEntity p, Level level) {
			return null;
		}

		public Vec3 entry(LivingEntity p) {
			return null;
		}

		public Vec3 home() {
			return Vec3.atBottomCenterOf(home);
		}

		public ServerLevel world() {
			return server.overworld();
		}

		public int level() {
			return rank;
		}

		public int wait(Agent a) {
			return 100;
		}

		public void say(Agent a, String what) {
		}

		public void split(Agent a, String name, int t) {
			splits.append(name).append(' ').append(String.format("%d:%02d", t / 1200, t / 20 % 60)).append("  ");
		}

		public void finished(Agent a) {
			done = true;
		}

		public void died(Agent a, LivingEntity by, Component how) {
			splits.append("(died) ");
			trace.append("\n    ").append(ticks).append(" DIED ").append(how.getString()).append("\n      ").append(String.join("\n      ", recent)).append('\n');
		}

		void begin() {
			Start start = start(server, home, STAGE);
			agent = new Runner(this, Kind.values()[rank], 1, start.level, start.at);
			agent.logger = s -> trace.append(' ').append(ticks).append(':').append(s);
			if (STAGE.equals("fresh")) return;
			kit(agent, STAGE);
		}

		void tick() {
			if (done) return;
			agent.tick();
			if (agent.body == null) return;
			if (agent.level.dimension() == Level.END) {
				// She only shows up when somebody looks.
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				if (p.gameMode() != GameType.SPECTATOR) p.setGameMode(GameType.SPECTATOR);
				if (p.level() != agent.level || p.distanceTo(agent.body) > 30) p.teleportTo(agent.level, agent.pos.x, agent.pos.y + 12, agent.pos.z, Set.<Relative>of(), 0, 0, true);
			}
			busy.merge(agent.human.doing, 1, Integer::sum);
			if (ticks % 5 != 0) return;
			var b = agent.body;
			String way = agent.human.way();
			recent.add(ticks + " " + agent.human.doing + " " + agent.state() + String.format(" %.1f %.1f %.1f", b.getX(), b.getY(), b.getZ()) + " hp " + (int) b.getHealth() + " blocks " + agent.human.blocks + " " + (way.length() > 120 ? way.substring(0, 120) : way));
			if (recent.size() > 24) recent.removeFirst();
			if (ticks % 400 == 0) trace.append("\n      ").append(recent.peekLast()).append(' ').append(agent.human.mood()).append("\n      BUSY ").append(busy).append("\n      ");
			if (ticks % 400 == 0) busy.clear();
		}
	}

	private record Start(ServerLevel level, Vec3 at) {
	}

	/** Where somebody begins who wants to run only that part of it. */
	private static Start start(MinecraftServer server, BlockPos home, String stage) {
		ServerLevel w = server.overworld();
		BlockPos p = Agent.place(w, home, 6);
		Vec3 at = Vec3.atBottomCenterOf(p == null ? w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, home) : p);
		if (stage.equals("nether") || stage.equals("fort") || stage.equals("tall") || stage.equals("end") || stage.equals("bare")) {
			w = server.getLevel(stage.equals("end") || stage.equals("bare") ? Level.END : Level.NETHER);
			at = stage.equals("end") || stage.equals("bare") ? new Vec3(100.5, 49, 0.5) : new Vec3(home.getX() / 8, 70, home.getZ() / 8);
		}
		if (stage.equals("fort")) {
			BlockPos f = Runner.structure(w, BlockPos.containing(at), net.minecraft.world.level.levelgen.structure.BuiltinStructures.FORTRESS, 20);
			w.getChunk(f);
			for (var piece : Runner.pieces(w, net.minecraft.world.level.levelgen.structure.BuiltinStructures.FORTRESS, f)) if (piece instanceof net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces.MonsterThrone) {
				BlockPos c = piece.getBoundingBox().getCenter();
				for (int x = -2; x < 3; x++) for (int z = -2; z < 3; z++) w.getChunk((c.getX() >> 4) + x, (c.getZ() >> 4) + z);
				for (BlockPos q : BlockPos.betweenClosed(c.offset(-4, -5, -4), c.offset(4, 5, 4))) if (w.getBlockState(q).is(net.minecraft.world.level.block.Blocks.SPAWNER)) {
					for (BlockPos o : BlockPos.betweenClosed(q.offset(-3, -2, -3), q.offset(3, 0, 3))) if (w.getBlockState(o).isAir() && w.getBlockState(o.above()).isAir() && w.getBlockState(o.below()).isSolidRender()) at = Vec3.atBottomCenterOf(o);
				}
			}
		} else if (w.dimension() == Level.NETHER) {
			// Somewhere with ground.
			BlockPos o = BlockPos.containing(at);
			if (stage.equals("tall")) {
				var blue = w.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.WARPED_FOREST), o, 1600, 32, 64);
				if (blue != null) o = blue.getFirst();
			}
			for (int i = 0; i < 400; i++) {
				BlockPos q = o.offset(w.getRandom().nextInt(120) - 60, w.getRandom().nextInt(50) - 25, w.getRandom().nextInt(120) - 60);
				w.getChunk(q);
				if (!w.getBlockState(q).isAir() || !w.getBlockState(q.above()).isAir() || !w.getBlockState(q.below()).isSolidRender()) continue;
				at = Vec3.atBottomCenterOf(q);
				break;
			}
		}
		return new Start(w, at);
	}

	/** And what he would have in his bag by then. */
	private static void kit(Agent agent, String part) {
		// bare: the end without a single bed.
		String stage = part.equals("bare") ? "end" : part;
		for (ItemStack s : List.of(new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.STONE_AXE), new ItemStack(Items.SHIELD), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.BUCKET), new ItemStack(Items.FLINT_AND_STEEL), new ItemStack(Items.OAK_BOAT), new ItemStack(Items.OAK_BOAT),
				new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 12), new ItemStack(Items.OAK_BOAT), bed(), bed(), bed(), bed(), bed(), bed(), bed(), bed())) agent.pack.add(s);
		if (stage.equals("end")) for (int i = 0; i < 2; i++) agent.pack.add(new ItemStack(Items.COBBLESTONE, 48));
		if (part.equals("bare")) agent.pack.items.removeIf(i -> i.is(net.minecraft.tags.ItemTags.BEDS));
		if (stage.equals("tall") || stage.equals("strong")) agent.pack.add(new ItemStack(Items.BLAZE_ROD, 7));
		if (stage.equals("strong")) agent.pack.add(new ItemStack(Items.ENDER_PEARL, 14));
	}

	/** For films: puts whoever is in front in the running race where that part begins. */
	public static void leg(MinecraftServer server, String stage) {
		if (!(dev.lockout.game.Match.of(server).mode() instanceof Race race)) return;
		Agent a = race.first();
		BlockPos home = BlockPos.containing(a.pos);
		if (a.level.dimension() != Level.OVERWORLD) home = new BlockPos(home.getX() * 8, 64, home.getZ() * 8);
		Start start = start(server, home, stage);
		if (a.body != null) a.body.discard();
		a.body = null;
		a.human = null;
		a.pack.items.clear();
		a.survivor.drop();
		a.level = start.level;
		a.arrive(start.at, 4);
		kit(a, stage);
	}

	private static ItemStack bed() {
		return new ItemStack(Survivor.block("minecraft:red_bed"));
	}

	@Override
	public void onInitialize() {
		if (report != null && report.contains("sprint")) ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (ticks == -200) {
			server.tickRateManager().requestGameToSprint(1000000);
			var biomes = level.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(level.getChunkSource().randomState());
			String[] levels = Objects.requireNonNullElse(System.getenv("LEVELS"), "3").split(",");
			for (int i = 0; i < levels.length; i++) {
				BlockPos o = new BlockPos(200 + (i + SHIFT) * 500, 64, 300 - (i + SHIFT) * 250);
				for (int t = 0; t < 80; t++, o = o.offset(40, 0, 30)) {
					var b = biomes.getNoiseBiome(o.getX() >> 2, 16, o.getZ() >> 2);
					if (!b.is(BiomeTags.IS_OCEAN) && !b.is(BiomeTags.IS_RIVER) && !b.is(BiomeTags.IS_BEACH)) break;
				}
				if (STAGE.equals("fresh")) o = Race.roll(level, o);
				all.add(new One(server, o, Integer.parseInt(levels[i])));
				level.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(o), 5);
			}
			Sweep.company(server, 1);
		}
		if (ticks == -1 && !all.stream().allMatch(o -> level.isPositionEntityTicking(o.home))) return;
		if (++ticks < 0) {
			server.getPlayerList().getPlayers().forEach(p -> p.setHealth(20));
			return;
		}
		if (ticks == 0) for (One one : all) one.begin();
		long t = System.nanoTime();
		for (One one : all) one.tick();
		cost += System.nanoTime() - t;
		boolean end = ticks >= MOST || all.stream().allMatch(o -> o.done);
		if (ticks % 1000 != 0 && !end) return;
		StringBuilder out = new StringBuilder();
		for (One one : all) out.append("== level ").append(one.rank).append(" from ").append(one.home.toShortString()).append(one.done ? " FINISHED " : " ").append(one.splits).append(" deaths ").append(one.agent.deaths).append(" at ").append(BlockPos.containing(one.agent.pos).toShortString()).append(' ').append(one.agent.level.dimension().identifier().getPath()).append(' ').append(one.agent.pack.items).append("\n  ").append(one.trace).append('\n');
		out.append("TICKS ").append(ticks).append(' ').append(cost / Math.max(1, ticks) / 1000).append(" us a tick\n");
		try {
			Files.writeString(Path.of(report), out);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		if (!end) return;
		ticks = Integer.MIN_VALUE;
		server.halt(false);
	}
}
