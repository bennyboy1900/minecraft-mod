package dev.lockout.manhunt;

import dev.lockout.test.Sweep;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Hunts somebody who only stands there or runs in a straight line, up a tower and through both portals. gradlew runEventSweep -Ptrial=chase.txt */
public final class Chase implements ModInitializer {
	private static final int MOST = Integer.getInteger("lockout.trial.ticks", 3000);
	private static final List<String> COURSES = List.of(java.util.Objects.requireNonNullElse(System.getenv("CHASE"), "tower,flee,nether,relight,end,loot,deep").split(","));
	private final String report = System.getProperty("lockout.trial");
	private final List<One> all = new ArrayList<>();
	private int ticks = -200;

	private final class One implements Agent.Crew {
		final String course;
		final MinecraftServer server;
		final BlockPos home;
		ServerPlayer runner;
		Agent agent;
		Vec3 last, entry, hold;
		int hits, first = -1, had;
		final StringBuilder trace = new StringBuilder();
		final ArrayDeque<String> recent = new ArrayDeque<>();

		One(MinecraftServer server, String course, BlockPos home) {
			this.server = server;
			this.course = course;
			this.home = home;
		}

		public List<ServerPlayer> runners() {
			return course.equals("loot") ? List.of() : List.of(runner);
		}

		public List<ServerPlayer> watchers() {
			return List.of(runner);
		}

		public Vec3 last(ServerPlayer p, Level level) {
			return level.dimension() == Level.OVERWORLD ? last : null;
		}

		public Vec3 entry(ServerPlayer p) {
			return entry;
		}

		public Vec3 home() {
			return Vec3.atBottomCenterOf(home);
		}

		public ServerLevel world() {
			return server.overworld();
		}

		public int level() {
			return 1;
		}

		public int wait(Agent a) {
			return 100;
		}

		public void say(Agent a, String what) {
			trace.append(' ').append(ticks).append(":says ").append(what);
		}

		public void died(Agent a, LivingEntity by, Component how) {
			trace.append("\n    ").append(ticks).append(" DIED ").append(how.getString()).append("\n      ").append(String.join("\n      ", recent)).append('\n');
		}

		void stand(ServerLevel level, Vec3 at) {
			hold = at;
			runner.teleportTo(level, at.x, at.y, at.z, Set.<Relative>of(), 0, 0, true);
		}

		BlockPos ground(int dx, int dz) {
			ServerLevel w = world();
			w.getChunk(home.getX() + dx >> 4, home.getZ() + dz >> 4);
			return w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.offset(dx, 0, dz));
		}

		void frame(BlockPos at, boolean lit) {
			ServerLevel w = world();
			for (int x = -1; x <= 2; x++) for (int y = -1; y <= 3; y++) for (int z = -2; z <= 2; z++) {
				boolean edge = x == -1 || x == 2 || y == -1 || y == 3;
				w.setBlock(at.offset(x, y, z), z == 0 && edge ? Blocks.OBSIDIAN.defaultBlockState() : y == -1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
			}
			if (lit) for (int x = 0; x < 2; x++) for (int y = 0; y < 3; y++) w.setBlock(at.offset(x, y, 0), Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.X), 18);
		}

		void begin(Kind kind) {
			ServerLevel w = world();
			BlockPos start = ground(0, 0);
			agent = new Agent(this, kind, 1, w, Vec3.atBottomCenterOf(start));
			agent.logger = s -> trace.append(' ').append(ticks).append(':').append(s);
			for (var i : List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.SHIELD), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_HELMET),
					new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.COOKED_BEEF, 12), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.CRAFTING_TABLE))) agent.pack.add(i);
			had = agent.pack.count(s -> true);
			switch (course) {
				case "tower" -> {
					BlockPos b = ground(70, 0);
					for (int y = 0; y < 14; y++) w.setBlock(b.above(y), Blocks.COBBLESTONE.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(b.above(14)));
				}
				case "bare", "knock", "tnt" -> {
					// Fourteen blocks up, and nothing in his pockets to build with.
					if (course.equals("bare")) agent.pack.take(Agent::builds, 999);
					BlockPos b = ground(40, 0);
					for (int y = 0; y < 14; y++) w.setBlock(b.above(y), Blocks.COBBLESTONE.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(b.above(14)));
				}
				case "island" -> {
					agent.pack.take(Agent::builds, 999);
					BlockPos b = ground(40, 0).above(9);
					for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) w.setBlock(b.offset(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "ledge" -> {
					// At the end of his own bridge, high up, and out of blocks.
					agent.pack.take(Agent::builds, 999);
					BlockPos b = start.above(25), far = b.offset(55, 0, 0);
					for (int y = 0; y < 25; y++) w.setBlock(start.above(y), Blocks.COBBLESTONE.defaultBlockState(), 3);
					for (int x = 0; x <= 14; x++) w.setBlock(b.offset(x, -1, 0), Blocks.COBBLESTONE.defaultBlockState(), 3);
					agent.pos = Vec3.atBottomCenterOf(b.offset(14, 0, 0));
					for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) w.setBlock(far.offset(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(far));
				}
				case "gap" -> {
					// Face to face, high up, with a hole in between that is just too wide for a sword.
					BlockPos b = start.above(25), far = b.offset(4, 0, 0);
					for (int x = -6; x <= 0; x++) w.setBlock(b.offset(x, -1, 0), Blocks.COBBLESTONE.defaultBlockState(), 3);
					for (int x = 0; x <= 3; x++) w.setBlock(far.offset(x, -1, 0), Blocks.OAK_PLANKS.defaultBlockState(), 3);
					agent.pos = Vec3.atBottomCenterOf(b);
					stand(w, Vec3.atBottomCenterOf(far));
				}
				case "bow", "guard" -> stand(w, Vec3.atBottomCenterOf(ground(45, 0)));
				case "box" -> {
					BlockPos b = ground(40, 0);
					for (int x = -2; x <= 2; x++) for (int y = -1; y <= 3; y++) for (int z = -2; z <= 2; z++) w.setBlock(b.offset(x, y, z), Math.abs(x) == 2 || Math.abs(z) == 2 || y == -1 || y == 3 ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "deep" -> {
					BlockPos b = ground(40, 0).below(24);
					for (int y = 0; y < 2; y++) w.setBlock(b.above(y), Blocks.AIR.defaultBlockState(), 3);
					w.setBlock(b.below(), Blocks.STONE.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "flee" -> stand(w, Vec3.atBottomCenterOf(ground(45, 0)));
				case "loot" -> stand(w, Vec3.atBottomCenterOf(ground(20, 30)));
				case "nether", "relight" -> {
					BlockPos b = ground(50, 10);
					frame(b, course.equals("nether"));
					last = Vec3.atBottomCenterOf(b);
					ServerLevel nether = server.getLevel(Level.NETHER);
					BlockPos in = new BlockPos(b.getX() / 8, 60, b.getZ() / 8), to = null;
					for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) nether.getChunk((in.getX() >> 4) + x, (in.getZ() >> 4) + z);
					for (int far = 50; to == null && far > 10; far -= 5) to = Agent.place(nether, in, far);
					entry = Vec3.atBottomCenterOf(in);
					stand(nether, Vec3.atBottomCenterOf(to));
				}
				case "end" -> {
					BlockPos b = ground(50, 10);
					for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
						w.setBlock(b.offset(x, -1, z), Blocks.END_STONE_BRICKS.defaultBlockState(), 2);
						for (int y = 0; y < 3; y++) w.setBlock(b.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
						if (Math.abs(x) < 2 && Math.abs(z) < 2) w.setBlock(b.offset(x, 0, z), Blocks.END_PORTAL.defaultBlockState(), 2);
					}
					last = Vec3.atBottomCenterOf(b.offset(1, 0, 0));
					entry = new Vec3(100.5, 49, 0.5);
					ServerLevel end = server.getLevel(Level.END);
					for (int x = -1; x <= 4; x++) for (int z = -2; z <= 2; z++) end.getChunk(x, z);
					stand(end, Vec3.atBottomCenterOf(end.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(35, 0, 10))));
				}
			}
		}

		final java.util.TreeMap<String, Integer> did = new java.util.TreeMap<>();
		float lowest = 20;

		/** What good players do to somebody who comes for them. */
		void play() {
			if (agent.body == null) return;
			did.merge(agent.human.doing, 1, Integer::sum);
			lowest = Math.min(lowest, agent.body.getHealth());
			double far = agent.body.distanceTo(runner);
			runner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, agent.body.getEyePosition().add(0, far * far * 0.0022, 0));
			switch (course) {
				case "knock" -> {
					if (ticks % 12 == 0 && far < 3.4) {
						runner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
						runner.setSprinting(true);
						runner.attack(agent.body);
					}
				}
				case "tnt" -> {
					if (ticks % 70 == 0 && far < 16) {
						var t = new net.minecraft.world.entity.item.PrimedTnt(world(), agent.body.getX() + 1, agent.body.getY() + 3, agent.body.getZ(), runner);
						t.setFuse(45);
						world().addFreshEntity(t);
					}
				}
				case "bow" -> {
					if (ticks % 40 == 1) {
						runner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
						runner.getInventory().add(new ItemStack(Items.ARROW, 4));
						runner.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
					}
					if (ticks % 40 == 26) runner.releaseUsingItem();
				}
				case "guard" -> {
					if (!runner.isUsingItem() && !runner.getCooldowns().isOnCooldown(new ItemStack(Items.SHIELD))) {
						runner.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
						runner.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
					}
				}
				default -> {
				}
			}
		}

		void tick() {
			if (ticks == 3 || agent.deaths > 0 && !course.equals("loot") && !course.equals("bow") && ticks % 200 == 0 && agent.in()) agent.set();
			agent.tick();
			if (course.equals("loot") && ticks == 60 && agent.body != null) {
				agent.body.hurtServer(agent.level, agent.body.damageSources().genericKill(), 1000);
			}
			if (runner.getHealth() < runner.getMaxHealth() - 0.1) {
				hits++;
				if (first < 0) first = ticks;
				trace.append(' ').append(ticks).append(String.format(":HIT %.1f by %s", runner.getMaxHealth() - runner.getHealth(), runner.getLastDamageSource() == null ? "?" : runner.getLastDamageSource().getMsgId()));
			}
			if (runner.isDeadOrDying() || runner.isRemoved()) runner = server.getPlayerList().getPlayerByName(runner.getScoreboardName());
			play();
			runner.setHealth(runner.getMaxHealth());
			runner.getFoodData().setFoodLevel(20);
			runner.clearFire();
			if (course.equals("flee") && ticks < 900) {
				// Just below the speed of somebody who sprints.
				Vec3 to = hold.add(0.27, 0, 0.05);
				ServerLevel w = world();
				w.getChunk((int) to.x >> 4, (int) to.z >> 4);
				double y = w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z));
				hold = new Vec3(to.x, y, to.z);
			}
			if (runner.position().distanceTo(hold) > 0.6) runner.teleportTo(hold.x, hold.y, hold.z);
			if (agent.body == null) {
				if (ticks % 100 == 0) trace.append(' ').append(ticks).append(":away");
				return;
			}
			var b = agent.body;
			String only = System.getenv("TRACE");
			if (only != null && only.equals(course) && ticks % 10 == 0) trace.append("\n    . ").append(ticks).append(' ').append(agent.human.doing).append(' ').append(agent.human.mood()).append(' ').append(b.position()).append(" vs ").append(runner.position());
			String line = ticks + " " + agent.human.doing + " " + agent.state() + String.format(" %.1f %.1f %.1f", b.getX(), b.getY(), b.getZ()) + " hp " + b.getHealth() + " blocks " + agent.human.blocks + " lost " + agent.human.lost + " " + agent.human.mood() + " " + (agent.human.way().length() > 120 ? agent.human.way().substring(0, 120) : agent.human.way());
			if (ticks % 5 == 0) recent.add(line);
			if (recent.size() > 24) recent.removeFirst();
			if (ticks % 100 == 0) trace.append("\n    ").append(line).append(b.level() == runner.level() ? " dist " + (int) b.distanceTo(runner) : " other world");
		}
	}

	@Override
	public void onInitialize() {
		if (report != null && report.contains("chase")) ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (ticks == -200) {
			server.tickRateManager().requestGameToSprint(1000000);
			var biomes = level.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(level.getChunkSource().randomState());
			for (int i = 0; i < COURSES.size(); i++) {
				BlockPos o = new BlockPos(2000 + i * 900, 64, 1000);
				for (int t = 0; t < 80; t++, o = o.offset(70, 0, 50)) {
					var b = biomes.getNoiseBiome(o.getX() >> 2, 16, o.getZ() >> 2);
					if (!b.is(BiomeTags.IS_OCEAN) && !b.is(BiomeTags.IS_RIVER) && !b.is(BiomeTags.IS_BEACH)) break;
				}
				all.add(new One(server, COURSES.get(i), o));
				level.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(o), 6);
			}
			Sweep.company(server, COURSES.size());
		}
		if (ticks == -1 && !all.stream().allMatch(o -> level.isPositionEntityTicking(o.home.offset(50, 0, 40)) && level.isPositionEntityTicking(o.home.offset(-40, 0, -40)))) return;
		if (++ticks < 0) {
			server.getPlayerList().getPlayers().forEach(p -> p.setHealth(20));
			return;
		}
		if (ticks == 0) {
			var players = server.getPlayerList().getPlayers();
			for (int i = 0; i < all.size(); i++) {
				all.get(i).runner = players.get(i);
				players.get(i).setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				all.get(i).begin(Kind.values()[(i + all.get(i).course.length()) % 5]);
			}
			return;
		}
		for (One one : all) one.tick();
		if (ticks % 200 != 0) return;
		try {
			Files.deleteIfExists(Path.of(report));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		for (One one : all) say("== " + one.course + " " + one.agent.kind.id + " hits " + one.hits + " first " + one.first + " deaths " + one.agent.deaths + (one.course.equals("loot") ? " had " + one.had + " has " + one.agent.pack.count(s -> true) + " " + one.agent.pack.items : "") + " lowest " + one.lowest + " " + one.did + " until " + ticks + "\n  " + one.trace);
		if (ticks < MOST) return;
		ticks = Integer.MIN_VALUE;
		server.halt(false);
	}

	private void say(String line) {
		try {
			Files.writeString(Path.of(report), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
