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
	/** 0 to 3, from easy to brutal. */
	private static final int LEVEL = Integer.parseInt(java.util.Objects.requireNonNullElse(System.getenv("LEVEL"), "1"));
	private final String report = System.getProperty("lockout.trial");
	private final List<One> all = new ArrayList<>();
	private int ticks = -200;

	// ------------------------------------------------------------------ for films, see Console "scene"

	private static Chase film;
	private static boolean listens, filming;
	public static boolean still;

	/** Puts one of the courses into a running game. */
	public static void film(MinecraftServer server, String course, String kind, ServerPlayer runner, BlockPos spot) {
		cut();
		filming = true;
		Chase c = new Chase();
		One one = c.new One(server, course, spot);
		one.runner = runner;
		runner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		runner.getInventory().clearContent();
		// He has to be there until the last scene.
		runner.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
		runner.setHealth(1000);
		runner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		runner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
		server.overworld().getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(spot), 7);
		c.all.add(one);
		c.ticks = 0;
		one.begin(Kind.of(kind));
		film = c;
		if (listens) return;
		listens = true;
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (film == null || still) return;
			film.ticks++;
			film.all.getFirst().tick();
		});
	}

	public static void cut() {
		if (film == null) return;
		One one = film.all.getFirst();
		film = null;
		one.agent.remove();
		one.others.forEach(Agent::remove);
		one.runner.stopRiding();
		one.runner.stopUsingItem();
	}

	/** tick, id of the bot, id of the runner, distance, what he does, what he wants, x, y, z */
	public static String[] now() {
		One one = film.all.getFirst();
		var b = one.agent.body;
		Vec3 at = b == null ? one.agent.pos : b.position();
		boolean same = one.agent.level == one.runner.level();
		return new String[]{"" + film.ticks, "" + (b == null ? -1 : b.getId()), "" + one.runner.getId(), "" + (same ? at.distanceTo(one.runner.position()) : 1e6), b == null ? "away" : one.agent.human.doing, one.agent.state(),
				"" + at.x, "" + at.y, "" + at.z, one.agent.level.dimension().identifier().toString(), "" + one.hits, "" + one.agent.deaths, "" + (one.last == null ? 1e6 : at.distanceTo(one.last))};
	}

	private final class One implements Agent.Crew {
		final String course;
		final MinecraftServer server;
		final BlockPos home;
		ServerPlayer runner;
		Agent agent;
		final List<Agent> others = new ArrayList<>();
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

		public List<Agent> mates() {
			List<Agent> all = new ArrayList<>(others);
			all.add(agent);
			return all;
		}

		public Vec3 last(LivingEntity p, Level level) {
			return level.dimension() == Level.OVERWORLD ? last : null;
		}

		public Vec3 entry(LivingEntity p) {
			return entry;
		}

		public Vec3 home() {
			return Vec3.atBottomCenterOf(home);
		}

		public ServerLevel world() {
			return server.overworld();
		}

		public int level() {
			return LEVEL;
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
			if (!course.equals("fresh") && !course.startsWith("start")) equip(agent);
			if (filming && course.equals("relight")) agent.pack.add(new ItemStack(Items.FLINT_AND_STEEL));
			had = agent.pack.count(s -> true);
			scene(w, start);
		}

		void equip(Agent agent) {
			for (var i : List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.SHIELD), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_HELMET),
					new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.COOKED_BEEF, 12), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.CRAFTING_TABLE))) {
				// The faces are the best part of a film.
				if (!filming || !i.is(Items.IRON_HELMET)) agent.pack.add(i);
			}
		}

		/** A flat place with nothing on it. */
		BlockPos flat(ServerLevel w, int dx, int half) {
			BlockPos b = ground(dx, 0);
			for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) for (int y = -5; y < 12; y++) w.setBlock(b.offset(x, y, z), y < 0 ? (!filming ? Blocks.STONE : y == -1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
			return b;
		}

		void give(net.minecraft.world.item.Item item, int n) {
			agent.pack.add(new ItemStack(item, n));
		}

		void scene(ServerLevel w, BlockPos start) {
			if (course.startsWith("c-")) {
				// One kind of clutch at a time, and no bucket.
				agent.pack.take(s -> s.is(Items.WATER_BUCKET), 9);
				switch (course) {
					case "c-boat" -> give(Items.OAK_BOAT, 1);
					case "c-slime" -> give(Items.SLIME_BLOCK, 1);
					case "c-hay" -> give(Items.HAY_BLOCK, 1);
					case "c-ladder" -> give(Items.LADDER, 3);
					case "c-pearl", "c-void" -> give(Items.ENDER_PEARL, 16);
				}
				BlockPos b = flat(w, 40, 14);
				if (course.equals("c-ladder")) for (int y = 0; y < 12; y++) for (int z = -3; z <= 3; z++) w.setBlock(b.offset(-7, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
				stand(w, Vec3.atBottomCenterOf(b));
				return;
			}
			switch (course) {
				case "start", "startnether", "startsea" -> {
					stand(w, Vec3.atBottomCenterOf(ground(35, 0)));
					if (course.equals("startsea")) sea(w, 80);
					agent.arrive(Vec3.atBottomCenterOf(start), 60);
				}
				case "sail", "row" -> {
					sea(w, 60);
					give(Items.OAK_BOAT, 1);
					stand(w, new Vec3(home.getX() + 45.5, sea, home.getZ() + 0.5));
				}
				case "rod" -> {
					give(Items.FISHING_ROD, 1);
					stand(w, Vec3.atBottomCenterOf(flat(w, 40, 14)));
				}
				case "rodup" -> {
					give(Items.FISHING_ROD, 1);
					BlockPos b = flat(w, 14, 14);
					for (int y = 0; y < 7; y++) w.setBlock(b.above(y), Blocks.COBBLESTONE.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(b.above(7)));
				}
				case "spear", "lance" -> {
					give(Items.IRON_SPEAR, 1);
					stand(w, Vec3.atBottomCenterOf(flat(w, 40, 14)));
				}
				case "dive" -> {
					give(Items.IRON_SPEAR, 1);
					stand(w, Vec3.atBottomCenterOf(flat(w, 40, 14)));
				}
				case "pearls" -> {
					give(Items.ENDER_PEARL, 8);
					stand(w, Vec3.atBottomCenterOf(flat(w, 40, 22)));
				}
				case "baiter" -> {
					agent.pack.take(s -> s.is(Items.IRON_AXE), 9);
					stand(w, Vec3.atBottomCenterOf(flat(w, 40, 14)));
				}
				case "bomb" -> {
					ServerLevel nether = server.getLevel(Level.NETHER);
					BlockPos b = new BlockPos(home.getX() / 8, 70, home.getZ() / 8);
					for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) nether.getChunk((b.getX() >> 4) + x, (b.getZ() >> 4) + z);
					for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) for (int y = -6; y < 12; y++) nether.setBlock(b.offset(x, y, z), y < 0 ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
					for (int i = 0; i < 8; i++) give(Items.BED.pick(net.minecraft.world.item.DyeColor.RED), 1);
					agent.level = nether;
					agent.pos = Vec3.atBottomCenterOf(b.offset(-10, 0, 0));
					stand(nether, Vec3.atBottomCenterOf(b));
				}
				case "house" -> {
					BlockPos b = flat(w, 40, 8);
					for (int x = -3; x <= 3; x++) for (int y = 0; y <= 3; y++) for (int z = -3; z <= 3; z++) if (Math.abs(x) == 3 || Math.abs(z) == 3 || y == 3) w.setBlock(b.offset(x, y, z), (filming && y == 3 && Math.max(Math.abs(x), Math.abs(z)) < 3 ? Blocks.GLASS : Blocks.OAK_PLANKS).defaultBlockState(), 3);
					var door = Blocks.OAK_DOOR.defaultBlockState();
					w.setBlock(b.offset(3, 0, 0), door, 18);
					w.setBlock(b.offset(3, 1, 0), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 18);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "fresh" -> stand(w, Vec3.atBottomCenterOf(ground(100, 0)));
				case "boat", "sea" -> {
					BlockPos b = flat(w, 40, 16);
					for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) for (int y = -4; y < 0; y++) w.setBlock(b.offset(x, y, z), Blocks.WATER.defaultBlockState(), 2);
					if (course.equals("sea")) w.setBlock(b.above(2), Blocks.OAK_PLANKS.defaultBlockState(), 3);
					stand(w, Vec3.atBottomCenterOf(course.equals("sea") ? b.above(3) : b));
				}
				case "moat" -> {
					BlockPos b = flat(w, 40, 8);
					for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.max(Math.abs(x), Math.abs(z)) > 2) w.setBlock(b.offset(x, -1, z), Blocks.LAVA.defaultBlockState(), 2);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "web" -> {
					BlockPos b = flat(w, 40, 8);
					for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y < 2; y++) if (Math.max(Math.abs(x), Math.abs(z)) > 1) w.setBlock(b.offset(x, y, z), Blocks.COBWEB.defaultBlockState(), 2);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "crawl" -> {
					BlockPos b = flat(w, 40, 8);
					for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y < 3; y++) if (z != 0 || y > 0) w.setBlock(b.offset(x, y, z), Blocks.STONE.defaultBlockState(), 2);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "pit" -> {
					BlockPos b = flat(w, 0, 6), deep = b.below(12);
					for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = -1; y < 12; y++) w.setBlock(deep.offset(x, y, z), x == 0 && z == 0 && y >= 0 ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(), 2);
					agent.pack.take(Agent::builds, 999);
					agent.pos = Vec3.atBottomCenterOf(deep);
					stand(w, Vec3.atBottomCenterOf(b.offset(4, 0, 0)));
				}
				case "beasts", "creeper" -> {
					BlockPos b = flat(w, 40, 14);
					stand(w, Vec3.atBottomCenterOf(b));
				}
				case "gang" -> {
					for (int i = 1; i < 4; i++) {
						Agent a = new Agent(this, Kind.values()[i], i + 1, w, Vec3.atBottomCenterOf(ground(-5, i * 6)));
						a.logger = t -> {
						};
						equip(a);
						others.add(a);
					}
					stand(w, Vec3.atBottomCenterOf(ground(45, 0)));
				}
				case "kite", "circle", "reload", "drop", "toss", "fail", "sneak" -> stand(w, Vec3.atBottomCenterOf(flat(w, 40, 14)));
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
				case "slip" -> {
					BlockPos b = ground(0, 0), top = b.above(14);
					for (int y = 0; y < 14; y++) {
						w.setBlock(b.above(y), Blocks.STONE_BRICKS.defaultBlockState(), 3);
						w.setBlock(b.offset(18, y, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
					}
					agent.pos = Vec3.atBottomCenterOf(top);
					stand(w, Vec3.atBottomCenterOf(top.offset(18, 0, 0)));
				}
				case "god" -> {
					// Two posts far apart: nothing but bridging.
					BlockPos b = ground(0, 0);
					for (int y = 0; y < 14; y++) for (int x = 0; x <= 34; x += 34) w.setBlock(b.offset(x, y, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
					agent.pos = Vec3.atBottomCenterOf(b.above(14));
					stand(w, Vec3.atBottomCenterOf(b.offset(34, 14, 0)));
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

		int sea;

		/** A lake that begins some steps in front of him. */
		void sea(ServerLevel w, int half) {
			BlockPos b = ground(12, 0);
			sea = b.getY();
			for (int cx = b.getX() >> 4; cx <= b.getX() + half * 2 >> 4; cx++) for (int cz = b.getZ() - half >> 4; cz <= b.getZ() + half >> 4; cz++) w.getChunk(cx, cz);
			for (int x = -12; x <= half * 2; x++) for (int z = -half; z <= half; z++) for (int y = -3; y < 20; y++) w.setBlock(b.offset(x, y, z), (y >= 0 ? Blocks.AIR : x < 0 || y == -3 ? Blocks.DIRT : Blocks.WATER).defaultBlockState(), 2);
		}

		final java.util.TreeMap<String, Integer> did = new java.util.TreeMap<>();
		float lowest = 20, was = 20;

		/** What good players do to somebody who comes for them. */
		void play() {
			if (agent.body == null) return;
			did.merge(agent.human.doing, 1, Integer::sum);
			if (agent.body.getHealth() < was - 0.1) trace.append(' ').append(ticks).append(String.format(":ow %.1f %s", was - agent.body.getHealth(), agent.body.getLastDamageSource() == null ? "?" : agent.body.getLastDamageSource().getMsgId()));
			was = agent.body.getHealth();
			lowest = Math.min(lowest, agent.body.getHealth());
			double far = agent.body.distanceTo(runner);
			if (course.equals("sneak")) runner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, runner.getEyePosition().add(runner.position().subtract(home.getX(), runner.getY(), home.getZ())));
			else runner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, agent.body.getEyePosition().add(0, far * far * 0.0022, 0));
			if (course.startsWith("c-") && !course.equals("c-void") && ticks % 160 == 20) {
				trace.append(' ').append(ticks).append(":drop from hp ").append(agent.body.getHealth()).append(" pack ").append(agent.pack.items.stream().filter(s -> Agent.trick(s) || s.is(Items.ENDER_PEARL)).toList());
				agent.body.setHealth(20);
				agent.body.teleportTo(course.equals("c-ladder") ? hold.x - 5.5 : hold.x - 5, hold.y + (ticks % 320 == 20 ? 14 : 30), hold.z);
			}
			switch (course) {
				case "c-void" -> {
					if (ticks % 200 == 20 && agent.level.dimension() == Level.OVERWORLD) {
						BlockPos p = BlockPos.containing(hold);
						if (ticks == 20) for (int x = -12; x <= -4; x++) for (int z = -4; z <= 4; z++) for (int y = p.getY() + 11; y >= world().getMinY(); y--) world().setBlock(new BlockPos(p.getX() + x, y, p.getZ() + z), Blocks.AIR.defaultBlockState(), 2);
						agent.body.setHealth(20);
						agent.body.teleportTo(hold.x - 8, hold.y + 8, hold.z);
						trace.append(' ').append(ticks).append(":void");
					}
				}
				case "sail", "row" -> {
					if (!runner.isPassenger() && ticks % 40 == 5) {
						var boat = net.minecraft.world.entity.EntityTypes.OAK_BOAT.create(world(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
						boat.setPos(hold.x, hold.y - 0.1, hold.z);
						world().addFreshEntity(boat);
						runner.startRiding(boat);
					}
					if (course.equals("row") && runner.getVehicle() != null) {
						var v = runner.getVehicle();
						v.setPos(home.getX() + 65 + Math.cos(ticks * 0.008) * 32, v.getY(), home.getZ() + Math.sin(ticks * 0.008) * 32);
						hold = v.position();
					}
				}
				case "lance", "rod" -> {
					if (far < 10) move(new Vec3(Math.cos(ticks * 0.04), 0, Math.sin(ticks * 0.04)).scale(0.2));
				}
				case "spear" -> {
					if (ticks % 110 == 50) {
						falls = 13;
						fall = 0;
					}
					if (falls > 0) {
						fall = (fall - 0.08) * 0.98;
						falls = Math.max(0, falls + fall);
						runner.teleportTo(hold.x, hold.y + falls, hold.z);
						runner.setKnownMovement(new Vec3(0, fall, 0));
						runner.setOnGround(falls == 0);
					}
				}
				case "dive" -> {
					if (ticks % 160 == 50) agent.body.teleportTo(hold.x - 2.5, hold.y + 20, hold.z);
				}
				case "pearls" -> {
					if (ticks % 140 == 60) {
						double angle = ticks * 0.9;
						Vec3 aim = new Vec3(home.getX() + 40.5 - hold.x + Math.cos(angle) * 14, 9, home.getZ() + 0.5 - hold.z + Math.sin(angle) * 14).normalize();
						var pearl = new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl(world(), runner, new ItemStack(Items.ENDER_PEARL));
						pearl.shoot(aim.x, aim.y, aim.z, 1.0F, 0);
						world().addFreshEntity(pearl);
						threw = pearl;
						trace.append(' ').append(ticks).append(":pearl");
					}
					if (threw != null) {
						if (threw.isAlive()) at = threw.position();
						else {
							hold = new Vec3(at.x, hold.y, at.z);
							trace.append(' ').append(ticks).append(":lands ").append((int) hold.distanceTo(agent.body.position())).append(" away");
							threw = null;
						}
					}
				}
				case "baiter" -> {
					if (!runner.isUsingItem() && ticks % 60 > 12) {
						runner.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
						runner.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
					} else if (ticks % 60 <= 12) runner.stopUsingItem();
				}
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
				case "boat" -> {
					if (!runner.isPassenger() && ticks % 40 == 5) {
						var boat = net.minecraft.world.entity.EntityTypes.OAK_BOAT.create(world(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
						boat.setPos(hold.x, hold.y - 0.1, hold.z);
						world().addFreshEntity(boat);
						runner.startRiding(boat);
					}
				}
				case "beasts" -> {
					if (ticks == 60) {
						world().getServer().getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set midnight");
						for (int i = 0; i < 5; i++) {
							var type = i < 3 ? net.minecraft.world.entity.EntityTypes.ZOMBIE : net.minecraft.world.entity.EntityTypes.SKELETON;
							type.spawn(world(), BlockPos.containing(hold).offset(-8 + i, 0, i * 3 - 6), net.minecraft.world.entity.EntitySpawnReason.EVENT);
						}
					}
				}
				case "creeper" -> {
					if (ticks % 160 == 60 && far < 30) {
						var c = net.minecraft.world.entity.EntityTypes.CREEPER.spawn(world(), agent.body.blockPosition().offset(4, 0, 2), net.minecraft.world.entity.EntitySpawnReason.EVENT);
						if (c != null) c.setTarget(agent.body);
					}
				}
				case "kite" -> {
					// Runs backwards in front of him and shoots.
					if (far < 9) {
						Vec3 d = runner.position().subtract(agent.body.position()).multiply(1, 0, 1).normalize().scale(0.22);
						move(d);
					}
					if (ticks % 30 == 1) {
						runner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
						runner.getInventory().add(new ItemStack(Items.ARROW, 4));
						runner.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
					}
					if (ticks % 30 == 24) runner.releaseUsingItem();
				}
				case "fail" -> {
					agent.human.slips = 100;
					if (ticks == 90) agent.body.teleportTo(hold.x - 5, hold.y + 26, hold.z);
				}
				case "toss" -> {
					if (ticks == 60) agent.body.teleportTo(hold.x - 5, hold.y + 42, hold.z);
				}
				case "slip" -> agent.human.slips = agent.human.doing.equals("bridge") && far < 14 ? 40 : 0;
				case "drop" -> {
					if (ticks % 140 == 20) {
						trace.append(' ').append(ticks).append(":drop from hp ").append(agent.body.getHealth());
						agent.body.teleportTo(hold.x - 5, hold.y + 16, hold.z);
					}
				}
				case "circle" -> {
					if (far < 12) move(new Vec3(Math.cos(ticks * 0.05), 0, Math.sin(ticks * 0.05)).scale(0.27));
				}
				default -> {
				}
			}
		}

		double falls, fall;
		net.minecraft.world.entity.Entity threw;
		Vec3 at;

		private void move(Vec3 by) {
			Vec3 to = hold.add(by);
			ServerLevel w = world();
			w.getChunk((int) Math.floor(to.x) >> 4, (int) Math.floor(to.z) >> 4);
			hold = new Vec3(to.x, w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z)), to.z);
		}

		void tick() {
			if (ticks == 3 && !course.equals("fresh") && !course.startsWith("start") || agent.deaths > 0 && !course.equals("loot") && !course.equals("bow") && !course.startsWith("start") && ticks % 200 == 0 && agent.in()) agent.set();
			if (course.equals("reload") && ticks % 150 == 149) {
				// Out of the world and back in, as after closing it.
				var tag = agent.save(server.registryAccess());
				var logger = agent.logger;
				agent.remove();
				agent = Agent.load(this, tag, server);
				agent.logger = logger;
			}
			agent.tick();
			for (Agent a : others) {
				if (ticks == 3) a.set();
				a.tick();
			}
			if (course.equals("loot") && ticks == 60 && agent.body != null) {
				agent.body.hurtServer(agent.level, agent.body.damageSources().genericKill(), 1000);
			}
			if (runner.getHealth() < runner.getMaxHealth() - 0.1) {
				hits++;
				if (first < 0) first = ticks;
				trace.append(' ').append(ticks).append(agent.human == null ? "" : agent.human.doing.equals("fight") ? "" : "(" + agent.human.doing + ")").append(String.format(":HIT %.1f by %s", runner.getMaxHealth() - runner.getHealth(), runner.getLastDamageSource() == null ? "?" : runner.getLastDamageSource().getMsgId()));
			}
			if (runner.isDeadOrDying() || runner.isRemoved()) runner = server.getPlayerList().getPlayerByName(runner.getScoreboardName());
			play();
			runner.setHealth(runner.getMaxHealth());
			runner.getFoodData().setFoodLevel(20);
			runner.clearFire();
			if (course.equals("startsea") && ticks == 500) {
				hold = new Vec3(home.getX() + 80.5, sea, home.getZ() + 0.5);
				trace.append(" 500:AT SEA");
			}
			if (course.equals("startnether") && ticks == 1400) {
				trace.append(" 1400:NETHER");
				BlockPos b = BlockPos.containing(hold);
				frame(b, true);
				last = Vec3.atBottomCenterOf(b);
				ServerLevel nether = server.getLevel(Level.NETHER);
				BlockPos in = new BlockPos(b.getX() / 8, 60, b.getZ() / 8), to = null;
				for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) nether.getChunk((in.getX() >> 4) + x, (in.getZ() >> 4) + z);
				for (int d = 50; to == null && d > 10; d -= 5) to = Agent.place(nether, in, d);
				entry = Vec3.atBottomCenterOf(in);
				stand(nether, Vec3.atBottomCenterOf(to));
			}
			if ((course.equals("start") || course.equals("startnether") && ticks < 1400) && ticks > 40 && ticks % 700 < 420) {
				// Runs for a while, then does something else for a while.
				Vec3 to = hold.add(0.28, 0, 0.04);
				ServerLevel w = world();
				w.getChunk((int) to.x >> 4, (int) to.z >> 4);
				hold = new Vec3(to.x, w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z)), to.z);
			}
			if (course.equals("flee") && ticks < 900) {
				// Just below the speed of somebody who sprints.
				Vec3 to = hold.add(0.27, 0, 0.05);
				ServerLevel w = world();
				w.getChunk((int) to.x >> 4, (int) to.z >> 4);
				double y = w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z));
				hold = new Vec3(to.x, y, to.z);
			}
			if (!runner.isPassenger() && falls <= 0 && runner.position().distanceTo(hold) > (filming || course.equals("kite") || course.equals("circle") || course.equals("lance") || course.equals("rod") ? 0.05 : 0.6)) runner.teleportTo(hold.x, hold.y, hold.z);
			if (agent.body == null) {
				if (ticks % 100 == 0) trace.append(' ').append(ticks).append(":away");
				return;
			}
			var b = agent.body;
			String only = System.getenv("TRACE");
			if (only != null && only.contains(course) && ticks % 10 == 0) trace.append("\n    . ").append(ticks).append(' ').append(agent.human.doing).append(' ').append(agent.human.mood()).append(b.isSprinting() ? " SPRINT" : "").append(b.isShiftKeyDown() ? " SNEAK" : "").append(String.format(" v %.2f", b.getKnownSpeed().horizontalDistance())).append(" ").append(agent.human.way()).append(' ').append(b.position()).append(" in ").append(b.level().getBlockState(b.blockPosition())).append(" on ").append(b.level().getBlockState(b.blockPosition().below())).append(" over ").append(b.level().getBlockState(b.blockPosition().above(2))).append(b.onGround()).append(" vs ").append(runner.position());
			if (only != null && only.contains(course) && ticks == 150) {
				for (var v : b.level().getCollisions(b, b.getBoundingBox().inflate(0.2, 1, 0.2))) trace.append("\n    # ").append(v.bounds());
				for (int y = -1; y < 5; y++) trace.append("\n    # ").append(b.blockPosition().above(y).toShortString()).append(b.level().getBlockState(b.blockPosition().above(y)));
				trace.append("\n    # box ").append(b.getBoundingBox()).append(" ").append(b.level().getBlockState(net.minecraft.core.BlockPos.containing(b.position())));
			}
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
