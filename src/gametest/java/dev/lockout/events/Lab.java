package dev.lockout.events;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** Courses for {@link Human}, high up in the air. gradlew runEventSweep -Plab=report.txt writes down how he gets through them. */
public final class Lab implements ModInitializer {
	private static final int Y = 180, SIZE = 64;
	private static final java.util.Map<Integer, BlockPos> WILD = new java.util.HashMap<>();

	/** @param start and goal relative to the corner of the course */
	private record Course(String name, Vec3 start, Vec3 goal, int most, Level dimension, BiConsumer<ServerLevel, BlockPos> build, java.util.function.Consumer<Human> setup) {
	}

	private final String report = System.getProperty("lockout.lab");
	private final List<Course> courses = new ArrayList<>();
	private int index = -1, ticks, hits;
	private Human human, foe;
	private Puppet mark;
	private String doing = "";
	private StringBuilder trace = new StringBuilder();
	private float lowest;
	private double run, fastest;
	private Vec3 last;
	private boolean done;
	private long cost, most;

	@Override
	public void onInitialize() {
		if (report != null) ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private static void fill(ServerLevel level, BlockPos o, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
		for (BlockPos p : BlockPos.betweenClosed(o.offset(x1, y1, z1), o.offset(x2, y2, z2))) level.setBlock(p, block.defaultBlockState(), 18);
	}

	private void add(String name, Vec3 start, Vec3 goal, int most, BiConsumer<ServerLevel, BlockPos> build) {
		courses.add(new Course(name, start, goal, most, null, build, h -> {
		}));
	}

	private void plan() {
		Vec3 a = new Vec3(5.5, 1, 10.5);
		add("flat", a, new Vec3(45.5, 1, 14.5), 260, (l, o) -> fill(l, o, 0, 0, 0, 50, 0, 20, Blocks.STONE));
		add("wall", a, new Vec3(25.5, 1, 10.5), 500, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 14, 1, 0, 15, 4, 20, Blocks.STONE_BRICKS);
		});
		add("bridge", a, new Vec3(25.5, 1, 10.5), 700, (l, o) -> {
			fill(l, o, 0, 0, 0, 10, 0, 20, Blocks.STONE);
			fill(l, o, 21, 0, 0, 30, 0, 20, Blocks.STONE);
		});
		add("bridge_bent", a, new Vec3(23.5, 1, 18.5), 900, (l, o) -> {
			fill(l, o, 0, 0, 0, 10, 0, 12, Blocks.STONE);
			fill(l, o, 20, 0, 16, 30, 0, 20, Blocks.STONE);
		});
		add("tower", a, new Vec3(20.5, 13, 10.5), 900, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 20, 1, 10, 20, 12, 10, Blocks.OBSIDIAN);
		});
		add("fall", new Vec3(5.5, 26, 10.5), new Vec3(25.5, 1, 10.5), 500, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 2, 1, 7, 8, 25, 13, Blocks.OBSIDIAN);
		});
		add("thrown", new Vec3(12.5, 45, 10.5), new Vec3(25.5, 1, 10.5), 500, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 12, 1, 0, 12, 4, 20, Blocks.STONE);
		});
		add("leaps", a, new Vec3(26.5, 1, 10.5), 500, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 10, 0, 0, 10, 0, 20, Blocks.AIR);
			fill(l, o, 16, 0, 0, 17, 0, 20, Blocks.AIR);
			fill(l, o, 21, 0, 0, 21, 0, 20, Blocks.AIR);
		});
		add("water", a, new Vec3(35.5, 1, 10.5), 700, (l, o) -> {
			fill(l, o, 0, -5, 0, 40, 0, 20, Blocks.STONE);
			fill(l, o, 12, -4, 1, 27, 0, 19, Blocks.WATER);
		});
		add("lava", a, new Vec3(25.5, 1, 10.5), 700, (l, o) -> {
			fill(l, o, 0, -3, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 12, -1, 0, 17, 0, 20, Blocks.LAVA);
		});
		add("in_lava", new Vec3(14.5, 1, 10.5), new Vec3(25.5, 1, 10.5), 500, (l, o) -> {
			fill(l, o, 0, -3, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 12, -1, 8, 16, 0, 12, Blocks.LAVA);
		});
		add("box", a, new Vec3(25.5, 1, 10.5), 700, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 24, 1, 9, 26, 3, 11, Blocks.STONE);
			fill(l, o, 25, 1, 10, 25, 2, 10, Blocks.AIR);
		});
		add("door", a, new Vec3(25.5, 1, 10.5), 500, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 20, 1, 5, 28, 5, 15, Blocks.OBSIDIAN);
			fill(l, o, 21, 1, 6, 27, 4, 14, Blocks.AIR);
			BlockState d = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
			l.setBlock(o.offset(20, 1, 12), d, 18);
			l.setBlock(o.offset(20, 2, 12), d.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
		});
		add("steps", a, new Vec3(35.5, 11, 10.5), 500, (l, o) -> {
			fill(l, o, 0, 0, 0, 14, 0, 20, Blocks.STONE);
			for (int i = 1; i <= 10; i++) fill(l, o, 13 + i * 2, 0, 0, 40, i, 20, Blocks.STONE);
		});
		add("zigzag", new Vec3(1.5, 1, 1.5), new Vec3(21.5, 1, 21.5), 700, (l, o) -> {
			for (int i = 0; i < 4; i++) {
				fill(l, o, i * 5 + 1, 0, i * 5 + 1, i * 5 + 6, 0, i * 5 + 1, Blocks.STONE);
				fill(l, o, i * 5 + 6, 0, i * 5 + 1, i * 5 + 6, 0, i * 5 + 6, Blocks.STONE);
			}
		});
		add("ladder", a, new Vec3(23.5, 9, 10.5), 600, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 20, 1, 0, 30, 8, 20, Blocks.OBSIDIAN);
			for (int y = 1; y <= 8; y++) l.setBlock(o.offset(19, y, 10), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST), 18);
		});
		add("pit", new Vec3(10.5, -5, 10.5), new Vec3(25.5, 1, 10.5), 600, (l, o) -> {
			fill(l, o, 0, -6, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 9, -5, 9, 11, 0, 11, Blocks.AIR);
		});
		add("down", a, new Vec3(10.5, -11, 12.5), 900, (l, o) -> {
			fill(l, o, 0, -14, 0, 30, 0, 20, Blocks.STONE);
			fill(l, o, 8, -11, 10, 12, -9, 14, Blocks.AIR);
		});
		courses.add(new Course("no_blocks", a, new Vec3(25.5, 1, 10.5), 900, null, (l, o) -> {
			fill(l, o, 0, -2, 0, 10, 0, 20, Blocks.DIRT);
			fill(l, o, 17, 0, 0, 30, 0, 20, Blocks.STONE);
		}, h -> h.blocks = 0));
		for (int i = 0; i < 4; i++) courses.add(new Course("thin" + i, new Vec3(2.5, 1, 6.5), new Vec3(30.5, 5, 6.5), 1200, null, (l, o) -> {
			fill(l, o, 0, -1, 0, 12, 0, 12, Blocks.GRASS_BLOCK);
			fill(l, o, 21, -1, 0, 36, 0, 12, Blocks.GRASS_BLOCK);
			fill(l, o, 28, 1, 3, 33, 4, 9, Blocks.STONE_BRICKS);
		}, h -> h.blocks = 0));
		courses.add(new Course("hedge", new Vec3(10.5, 1, 10.5), new Vec3(11.8, 4, 10.6), 500, null, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.DIRT);
			for (BlockPos p : BlockPos.betweenClosed(o.offset(8, 1, 8), o.offset(14, 3, 13))) l.setBlock(p, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 18);
			fill(l, o, 10, 1, 10, 10, 2, 10, Blocks.AIR);
		}, h -> h.dig = !Boolean.getBoolean("x")));
		// Two up to somebody who stands back from the edge: only his arms get there.
		add("ledge", new Vec3(5.5, 1, 10.5), new Vec3(8.9, 3, 10.5), 400, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.DIRT);
			fill(l, o, 7, 1, 6, 14, 2, 14, Blocks.STONE_BRICKS);
		});
		add("hill", new Vec3(5.5, 1, 10.5), new Vec3(7.2, 4, 10.6), 500, (l, o) -> {
			fill(l, o, 0, 0, 0, 30, 0, 20, Blocks.DIRT);
			fill(l, o, 7, 1, 6, 14, 3, 14, Blocks.DIRT);
		});
		for (int i = 0; i < (System.getenv("DUEL") == null ? 10 : 24); i++) add("duel" + i, a, new Vec3(18.5, 1, 10.5), 2400, (l, o) -> fill(l, o, 0, 0, 0, 40, 0, 20, Blocks.STONE));
		add("duel_edge", a, new Vec3(12.5, 1, 10.5), 2400, (l, o) -> {
			fill(l, o, 0, -20, 0, 20, -20, 20, Blocks.STONE);
			fill(l, o, 3, 0, 6, 15, 0, 15, Blocks.STONE);
		});
		// A hundred blocks through the world as it is: over land, down into the ground and through the nether.
		for (int i = 0; i < 8; i++) add("wild" + i, a, new Vec3(0, 0, 0), 1800, null);
		for (int i = 0; i < 3; i++) add("deep" + i, a, new Vec3(0, 0, 0), 2400, null);
		for (int i = 0; i < 5; i++) add("nether" + i, a, new Vec3(0, 0, 0), 3000, null);
		String only = System.getProperty("lockout.lab.only", "");
		if (!only.isEmpty()) courses.removeIf(c -> java.util.Arrays.stream(only.split(",")).noneMatch(o -> o.endsWith("*") ? c.name.startsWith(o.substring(0, o.length() - 1)) : c.name.equals(o)));
	}

	private Human make(ServerLevel level, Vec3 at, net.minecraft.world.item.Item... gear) {
		Puppet body = new Puppet(level);
		body.snapTo(at.x, at.y, at.z, 0, 0);
		body.addTag(Run.TAG);
		Run.guard(body);
		level.addFreshEntity(body);
		Human h = new Human(body, Hunter.REAL, level.getRandom());
		h.blocks = 64;
		h.bucket = true;
		h.weapon = new ItemStack(Items.IRON_SWORD);
		h.pickaxe = new ItemStack(Items.IRON_PICKAXE);
		h.axe = new ItemStack(Items.IRON_AXE);
		h.shovel = new ItemStack(Items.IRON_SHOVEL);
		h.food.add(new ItemStack(Items.COOKED_BEEF, 4));
		body.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		return h;
	}

	private void tick(MinecraftServer server) {
		if (done) return;
		try {
			var f = MinecraftServer.class.getDeclaredField("nextTickTimeNanos");
			f.setAccessible(true);
			f.set(server, Util.getNanos());
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		ServerLevel level = server.overworld();
		if (index < 0) {
			plan();
			index = 0;
			ticks = -100;
			cost = 0;
			for (int i = 0; i < courses.size(); i++) if (courses.get(i).build == null) {
				for (int far = 0; far <= 6; far++) world(server, courses.get(i)).getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(wild(world(server, courses.get(i)), courses.get(i).name).offset(far * 16, 0, 0)), 4);
			} else level.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(corner(i).offset(24, 0, 10)), 5);
			return;
		}
		if (index >= courses.size()) {
			done = true;
			say("DONE");
			server.halt(false);
			return;
		}
		Course c = courses.get(index);
		boolean wild = c.build == null;
		if (wild) level = world(server, c);
		BlockPos o = wild ? wild(level, c.name) : corner(index);
		if (ticks < 0) {
			// Nothing moves before the chunks are there.
			if (ticks < -1 || level.isPositionEntityTicking(o.offset(5, 1, 10)) && level.isPositionEntityTicking(o.offset(wild ? 100 : 45, 1, wild ? 0 : 10))) ticks++;
			if (ticks == 0) begin(level, c, o);
			return;
		}
		ticks++;
		boolean fight = c.name.startsWith("duel");
		long before = System.nanoTime();
		human.tick();
		long took = System.nanoTime() - before;
		cost += took;
		most = Math.max(most, took);
		if (foe != null) foe.tick();
		Puppet body = (Puppet) human.body;
		lowest = Math.min(lowest, body.getHealth());
		if (!human.doing.equals(doing)) trace.append(ticks).append(':').append(doing = human.doing).append(' ');
		double moved = body.position().subtract(last).horizontalDistance();
		run += moved;
		fastest = Math.max(fastest, moved);
		last = body.position();
		if (path()) say(String.format("    %d %s pos %.2f %.2f %.2f yaw %.0f pitch %.0f %s%s ground %s v %.2f foe %.1f", ticks, human.doing, last.x - o.getX(), last.y - o.getY(), last.z - o.getZ(), net.minecraft.util.Mth.wrapDegrees(body.getYRot()), body.getXRot(), body.isShiftKeyDown() ? "S" : "", body.isSprinting() ? "R" : "", body.onGround(), moved, body.distanceTo(mark)));
		if (path() && ticks % 150 == 0) for (int y = 3; y >= -2; y--) {
			StringBuilder row = new StringBuilder("      y " + y + ":");
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) row.append(' ').append(x).append(',').append(z).append('=').append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(body.blockPosition().offset(x, y, z)).getBlock()).getPath());
			say(row.toString());
		}
		if (path() && ticks % 10 == 0) say("      " + human.way());
		boolean over = fight ? !body.isAlive() || !mark.isAlive() : body.distanceTo(mark) < 2.4 && (!c.name.equals("ledge") || body.getY() > o.getY() + 2.9 && body.onGround()) || !body.isAlive();
		if (!wild && (body.getY() < o.getY() - 40 || mark.getY() < o.getY() - 40)) over = true;
		if (!over && ticks < c.most) return;
		boolean ok = over && (fight || body.isAlive() && (wild || body.getY() > o.getY() - 40));
		say(String.format("%s %s after %d ticks, health %.1f lowest %.1f, other %.1f, %.0f blocks, fastest %.2f, blocks %d, %d us a tick, longest %d ms, at %.1f %.1f %.1f goal %.0f %.0f %.0f | %s", ok ? "ok  " : "FAIL", c.name, ticks, body.getHealth(), lowest, mark.getHealth(), run, fastest, human.blocks, cost / ticks / 1000, most / 1000000,
				last.x - o.getX(), last.y - o.getY(), last.z - o.getZ(), mark.getX() - o.getX(), mark.getY() - o.getY(), mark.getZ() - o.getZ(), trace));
		body.discard();
		mark.discard();
		index++;
		ticks = -5;
	}

	/** LAB_PATH=1 writes down every tick. */
	private static boolean path() {
		return System.getenv("LAB_PATH") != null;
	}

	private static ServerLevel world(MinecraftServer server, Course c) {
		return c.name.startsWith("nether") ? server.getLevel(Level.NETHER) : server.overworld();
	}

	/** Dry land from one end to the other, as far as the biomes tell. */
	private static BlockPos wild(ServerLevel level, String name) {
		int i = name.charAt(name.length() - 1) - '0' + (name.startsWith("deep") ? 8 : name.startsWith("nether") ? 11 : 0);
		var biomes = level.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(level.getChunkSource().randomState());
		return WILD.computeIfAbsent(i, k -> {
			BlockPos o = new BlockPos(3000 + i % 4 * 700, 64, -2000 - i / 4 * 700);
			for (int t = 0; t < 60; t++, o = o.offset(130, 0, 90)) {
				boolean dry = true;
				for (int x = 0; x <= 100 && dry; x += 10) {
					var biome = biomes.getNoiseBiome(o.getX() + x >> 2, 16, o.getZ() >> 2);
					dry = !biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_RIVER) && !biome.is(BiomeTags.IS_BEACH);
				}
				if (dry) break;
			}
			return o;
		});
	}

	/** Solid ground with room for somebody, from the top or below a height. */
	private static Vec3 ground(ServerLevel level, BlockPos at, boolean deep) {
		int high = level.dimension() == Level.NETHER ? 110 : deep ? 40 : level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) + 1;
		for (int r = 0; r < 12; r++) {
			BlockPos p = Run.ground(level, at.getX() + r, at.getZ(), high, 0, 90);
			if (p != null) return Vec3.atBottomCenterOf(p);
		}
		return Vec3.atBottomCenterOf(at.atY(high));
	}

	private void begin(ServerLevel level, Course course, BlockPos o) {
		Course c = course;
		if (c.build == null) {
			Vec3 zero = Vec3.atLowerCornerOf(o);
			c = new Course(c.name, ground(level, o, false).subtract(zero), ground(level, o.offset(100, 0, 0), c.name.startsWith("deep")).subtract(zero), c.most, null, (l, p) -> {
			}, c.setup);
		} else
		// What an earlier run has left there.
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-3, -22, -3), o.offset(53, 46, 24))) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
		c.build.accept(level, o);
		Vec3 zero = Vec3.atLowerCornerOf(o);
		human = make(level, zero.add(c.start));
		Human other = make(level, zero.add(c.goal));
		mark = (Puppet) other.body;
		// Only the way counts here.
		if (course.build == null) mark.setPermanentlyInvulnerable(true);
		((Puppet) human.body).tough = c.name.equals("in_lava");
		c.setup.accept(human);
		foe = c.name.startsWith("duel") ? other : null;
		if (foe != null && System.getenv("DUEL") != null) {
			// DUEL=3,1: brutal against normal.
			String[] levels = System.getenv("DUEL").split(",");
			human.level(Integer.parseInt(levels[0]), 1);
			other.level(Integer.parseInt(levels[1]), 1);
			// The way they fight in manhunt. PLAIN=0 leaves out the first one's habits, PLAIN=1 the other one's.
			for (Human h : List.of(human, other)) h.purse = new Human.Purse() {
				@Override
				public void use(net.minecraft.world.item.Item item, int amount) {
				}

				@Override
				public void wear(ItemStack tool, int amount) {
				}
			};
			if (System.getenv("PLAIN") != null) (System.getenv("PLAIN").equals("0") ? human : other).habits.plain = true;
			for (Human h : List.of(human, other)) h.body.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		}
		if (foe == null && System.getenv("LEVEL") != null) human.level(Integer.parseInt(System.getenv("LEVEL")), 1);
		human.target = mark;
		other.target = human.body;
		trace = new StringBuilder();
		doing = "";
		lowest = 20;
		run = fastest = 0;
		cost = most = 0;
		last = human.body.position();
	}

	private static BlockPos corner(int i) {
		return new BlockPos(1000 + i % 6 * 160, Y, 1000 + i / 6 * 160);
	}

	private void say(String line) {
		try {
			Files.writeString(Path.of(report), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
