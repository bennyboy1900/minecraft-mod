package dev.lockout.manhunt;

import dev.lockout.world.Chunks;
import dev.lockout.world.Painter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Where two armies of bots meet. Most of these places are built far away in the stage dimension, in small steps, and
 * every block that is worth something is written down while it is put there. In the real world the same list comes from
 * a look at the chunks.
 */
final class Field {
	/** What there is to get. */
	enum Good {
		WOOD, COAL, IRON, GOLD, DIAMOND, LAPIS, WEB, CHEST, TABLE
	}

	static final List<String> MAPS = List.of("ant", "island", "canyon", "sky", "colosseum", "world", "fort");
	/** Far behind the lobby, where nothing else is. */
	private static final int Z = -8000;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
	static final int GROUND = 120;

	/** What a world is made of. */
	record Look(String id, String biome, String top, String soil, String rock, String deep, String log, String leaf, String plant, String pool) {
	}

	private static final List<Look> LOOKS = List.of(
			new Look("meadow", "pillars_classic", "grass_block", "dirt", "stone*6 andesite tuff", "deepslate*5 tuff", "oak_log", "oak_leaves[persistent=true]", "short_grass poppy dandelion short_grass", "water"),
			new Look("desert", "pillars_classic", "smooth_sandstone", "sandstone", "stone*4 sandstone*2 granite", "deepslate*5 granite", "acacia_log", "acacia_leaves[persistent=true]", "dead_bush", "water"),
			new Look("snow", "pillars_frozen_peaks", "snow_block", "dirt", "stone*5 packed_ice diorite", "deepslate*5 blue_ice", "spruce_log", "spruce_leaves[persistent=true]", "fern", "water"),
			new Look("nether", "pillars_inferno", "crimson_nylium", "netherrack", "netherrack*6 blackstone magma_block*0.3", "blackstone*4 basalt gilded_blackstone*0.4", "crimson_stem", "nether_wart_block", "crimson_roots crimson_fungus", "lava"),
			new Look("mushroom", "pillars_classic", "mycelium", "dirt", "stone*5 calcite tuff", "deepslate*5 calcite", "mangrove_log", "red_mushroom_block", "red_mushroom brown_mushroom", "water"));

	final ServerLevel level;
	final String map;
	final Random random;
	/** Only one block thick, between two walls nobody sees. */
	final boolean flat;
	/** Half the way between the two armies. */
	final int half;
	/** From the middle to the edge. */
	final int reach;
	final BlockPos mid;
	/** Every block of ore gives that many times what it usually does, so that there is enough for everybody. */
	final int rich;
	/** Nothing in the ground at all. */
	final boolean poor;
	final Map<Good, List<BlockPos>> goods = new EnumMap<>(Good.class);
	private final Painter painter;
	private final ArrayDeque<Runnable> steps = new ArrayDeque<>();
	private final int[] perm = new int[512];
	private int total;
	Look look;
	/** Height of the ground everywhere the battle takes place. */
	int[] heights;
	/** Where feet can go in a place made by hand, or null. 0 is nowhere. */
	int[] walk;
	/** What people have built there, no bot digs through it. */
	final it.unimi.dsi.fastutil.longs.LongOpenHashSet firm = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

	/** A banner at a wall that changes its colour */
	record Cloth(BlockPos at, String way) {
	}

	/** Comes back whatever happens to it. */
	final Map<BlockPos, BlockState> kept = new java.util.HashMap<>();

	/** The three places to hold in a fortress: where they are, and everything there that shows whose they are. */
	final List<BlockPos> spots = new ArrayList<>(), lights = new ArrayList<>();
	final List<List<Cloth>> banners = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
	final List<List<BlockPos>> trims = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
	/** The machine that throws stones, or null. */
	BlockPos engine;
	/** Whoever has built it by hand, or null. */
	final Fort fort;
	int low, high;

	Field(ServerLevel stage, ServerLevel world, String map, long seed, int fighters, int distance, BlockPos home, String theme, double extent, String wealth) {
		this.map = map;
		random = new Random(seed);
		level = map.equals("world") ? world : stage;
		flat = map.equals("ant");
		boolean made = map.equals("fort");
		half = Math.max(4, distance / 2) + (made ? 10 : 0);
		// In a world without a second way everybody stands behind somebody, so it has to be longer.
		int most = flat ? 260 : 130, usual = flat ? Math.clamp(half + 36 + fighters / 4, 60, most) : Math.clamp(half + 26 + (int) (Math.sqrt(fighters) * 2.2), 44, most);
		reach = made ? half + 35 : map.equals("world") ? half + 64 : Math.clamp((int) (usual * extent), half + 20, Math.max(half + 20, flat ? 400 : 200));
		poor = wealth.equals("none");
		rich = Math.clamp(1 + fighters / 40, 1, 6) * (wealth.equals("rich") ? 3 : wealth.equals("absurd") ? 10 : 1);
		mid = map.equals("world") ? home : new BlockPos(0, GROUND, Z);
		painter = new Painter(level, BlockPos.ZERO);
		low = map.equals("world") ? level.getMinY() : flat ? GROUND - 62 : 20;
		high = GROUND + 60;
		for (Good g : Good.values()) goods.put(g, new ArrayList<>());
		List<Integer> numbers = new ArrayList<>();
		for (int i = 0; i < 256; i++) numbers.add(i);
		java.util.Collections.shuffle(numbers, random);
		for (int i = 0; i < 512; i++) perm[i] = numbers.get(i & 255);
		look = LOOKS.get(random.nextInt(LOOKS.size()));
		for (Look l : LOOKS) if (l.id.equals(theme)) look = l;
		fort = made ? new Fort(this) : null;
		if (map.equals("world")) scan();
		else {
			wipe(look.biome);
			switch (map) {
				case "ant" -> ant();
				case "colosseum" -> colosseum();
				case "fort" -> fort.build();
				default -> land();
			}
		}
	}

	/** Puts something up, described the way commands describe it. */
	void paint(BlockPos at, String block) {
		BlockState s = painter.state(block);
		if (level.getBlockState(at) != s) level.setBlock(at, s, FLAGS);
	}

	String look() {
		return map.equals("world") || map.equals("colosseum") ? "" : look.id;
	}

	// ------------------------------------------------------------------ steps

	void step(Runnable step) {
		steps.add(step);
		total++;
	}

	/** Works for a few milliseconds. @return true when everything is done */
	boolean work(long budget) {
		long end = System.nanoTime() + budget;
		while (!steps.isEmpty() && System.nanoTime() < end) steps.poll().run();
		return steps.isEmpty();
	}

	float progress() {
		return total == 0 ? 1 : 1 - steps.size() / (float) total;
	}

	private List<ChunkPos> chunks(int margin) {
		List<ChunkPos> list = new ArrayList<>();
		int r = reach + margin, deep = flat ? 12 : r;
		for (int x = mid.getX() - r >> 4; x <= mid.getX() + r >> 4; x++) for (int z = mid.getZ() - deep >> 4; z <= mid.getZ() + deep >> 4; z++) list.add(new ChunkPos(x, z));
		return list;
	}

	/** Leaves nothing behind. */
	void wipe(String biome) {
		if (map.equals("world")) return;
		for (ChunkPos pos : chunks(20)) step(() -> {
			LevelChunk chunk = level.getChunk(pos.x(), pos.z());
			level.getEntities((Entity) null, new AABB(pos.getMinBlockX(), level.getMinY() - 64, pos.getMinBlockZ(), pos.getMinBlockX() + 16, level.getMaxY() + 200, pos.getMinBlockZ() + 16), e -> !(e instanceof Player)).forEach(Entity::discard);
			for (LevelChunkSection s : chunk.getSections()) if (!s.hasOnlyAir()) {
				Chunks.erase(level, pos);
				break;
			}
			if (biome != null) Chunks.biome(chunk, biome);
		});
		if (biome == null) return;
		// Whoever watches from further away sees the same sky.
		List<ChunkPos> built = chunks(20);
		int r = reach + 70, deep = flat ? 90 : r;
		for (int x = mid.getX() - r >> 4; x <= mid.getX() + r >> 4; x++) for (int z = mid.getZ() - deep >> 4; z <= mid.getZ() + deep >> 4; z++) {
			ChunkPos pos = new ChunkPos(x, z);
			if (!built.contains(pos)) step(() -> Chunks.biome(level.getChunk(pos.x(), pos.z()), biome));
		}
	}

	// ------------------------------------------------------------------ brushes, all relative to the middle, heights are real

	BlockPos at(int x, int y, int z) {
		return new BlockPos(mid.getX() + x, y, mid.getZ() + z);
	}

	void set(int x, int y, int z, String palette) {
		if (y <= level.getMinY() || y >= level.getMaxY()) return;
		level.setBlock(at(x, y, z), painter.state(pick(palette, x, y, z)), FLAGS);
	}

	void note(Good good, int x, int y, int z, String block) {
		set(x, y, z, block);
		goods.get(good).add(at(x, y, z));
	}

	boolean air(int x, int y, int z) {
		return level.getBlockState(at(x, y, z)).isAir();
	}

	private String pick(String palette, int x, int y, int z) {
		if (palette.indexOf(' ') < 0) return palette;
		String[] parts = palette.split(" ");
		double sum = 0;
		double[] weights = new double[parts.length];
		for (int i = 0; i < parts.length; i++) {
			int star = parts[i].indexOf('*');
			weights[i] = star < 0 ? 1 : Double.parseDouble(parts[i].substring(star + 1));
			if (star >= 0) parts[i] = parts[i].substring(0, star);
			sum += weights[i];
		}
		double value = Math.clamp((noise(x * 0.21, y * 0.33, z * 0.21) * 0.62 + 0.5) * 0.75 + hash(x, y, z) * 0.25, 0, 0.9999) * sum;
		for (int i = 0; i < parts.length; i++) if ((value -= weights[i]) < 0) return parts[i];
		return parts[parts.length - 1];
	}

	double hash(int x, int y, int z) {
		return perm[(perm[(perm[x & 255] + y) & 255] + z) & 255] / 256.0;
	}

	/** Smooth noise, about -1 to 1. */
	double noise(double x, double y, double z) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
		double u = fade(x - xi), v = fade(y - yi), w = fade(z - zi), value = 0;
		for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++) for (int dz = 0; dz < 2; dz++)
			value += (dx == 0 ? 1 - u : u) * (dy == 0 ? 1 - v : v) * (dz == 0 ? 1 - w : w) * hash(xi + dx, yi + dy, zi + dz);
		return value * 2 - 1;
	}

	private static double fade(double t) {
		return t * t * (3 - 2 * t);
	}

	/** What lies in the rock at that depth, or null. In lumps, not as salt and pepper. */
	private Good ore(int x, int y, int z, int below) {
		if (poor) return null;
		double lump = noise(x * 0.42 + 40, y * 0.42, z * 0.42 + 9), kind = noise(x * 0.17 - 60, y * 0.17, z * 0.17);
		if (lump < 0.4) return null;
		if (below > 34 && kind > 0.12) return Good.DIAMOND;
		if (below > 22 && kind < -0.36) return Good.GOLD;
		if (below > 16 && kind > 0.4) return Good.LAPIS;
		if (kind < -0.06 || below > 26) return Good.IRON;
		return kind < 0.16 ? Good.COAL : Good.IRON;
	}

	String ore(Good good, boolean deep) {
		if (look.id.equals("nether")) return switch (good) {
			case GOLD -> "nether_gold_ore";
			case DIAMOND -> "deepslate_diamond_ore";
			case IRON -> "deepslate_iron_ore";
			case COAL -> "deepslate_coal_ore";
			default -> "deepslate_lapis_ore";
		};
		return (deep ? "deepslate_" : "") + good.name().toLowerCase(java.util.Locale.ROOT) + "_ore";
	}

	void chest(int x, int y, int z, int tier) {
		if (poor) return;
		set(x, y, z, "chest");
		goods.get(Good.CHEST).add(at(x, y, z));
		if (level.getBlockEntity(at(x, y, z)) instanceof Container c) fill(c, random, tier);
	}

	/** 0 for a snack, 1 for something decent, 2 for something that wins battles. */
	static void fill(Container c, Random random, int tier) {
		List<ItemStack> loot = new ArrayList<>();
		loot.add(new ItemStack(random.nextBoolean() ? Items.BREAD : Items.COOKED_BEEF, 3 + random.nextInt(4)));
		if (tier == 0) {
			loot.add(new ItemStack(Items.IRON_INGOT, 3 + random.nextInt(6)));
			loot.add(random.nextBoolean() ? new ItemStack(Items.ARROW, 12 + random.nextInt(12)) : new ItemStack(Items.TNT, 3));
			if (random.nextBoolean()) loot.add(new ItemStack(Items.BOW));
			if (random.nextInt(3) == 0) loot.add(new ItemStack(Items.APPLE, 2));
		} else {
			loot.add(new ItemStack(Items.IRON_INGOT, 6 + random.nextInt(10)));
			loot.add(new ItemStack(Items.ENDER_PEARL, 2 + random.nextInt(3)));
			loot.add(new ItemStack(Items.GOLDEN_APPLE, 1 + random.nextInt(2 + tier)));
			loot.add(new ItemStack(Items.DIAMOND, 1 + random.nextInt(2 + tier * 3)));
			if (random.nextBoolean()) loot.add(new ItemStack(Items.BREEZE_ROD, 1 + random.nextInt(3)));
			if (random.nextInt(3) == 0) loot.add(new ItemStack(Items.WIND_CHARGE, 6 + random.nextInt(8)));
		}
		if (tier > 1) {
			loot.add(new ItemStack(Items.HEAVY_CORE));
			loot.add(new ItemStack(Items.BREEZE_ROD, 4));
			loot.add(new ItemStack(Items.WIND_CHARGE, 16));
			loot.add(new ItemStack(Items.TOTEM_OF_UNDYING));
			if (random.nextInt(3) == 0) loot.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
		}
		for (ItemStack s : loot) {
			int slot = random.nextInt(c.getContainerSize());
			while (!c.getItem(slot).isEmpty()) slot = (slot + 1) % c.getContainerSize();
			c.setItem(slot, s);
		}
	}

	// ------------------------------------------------------------------ the glass box

	private void ant() {
		int w = reach, bottom = low;
		heights = new int[w * 2 + 1];
		for (int x = -w; x <= w; x++) heights[x + w] = GROUND + (int) Math.round(noise(x * 0.045, 3, 7) * 9 + noise(x * 0.16, 9, 1) * 2.4);
		for (int x0 = -w; x0 <= w; x0 += 8) {
			int from = x0;
			step(() -> {
				for (int x = from; x < Math.min(from + 8, w + 1); x++) column(x, bottom);
			});
		}
		step(() -> lakes(w));
		// Old mines: a way through, wood for whoever needs some, and something in a chest.
		for (int i = 0; i < 3 + w / 26; i++) {
			int x = -w + 14 + random.nextInt(w * 2 - 28), y = GROUND - 12 - random.nextInt(38), length = 9 + random.nextInt(12);
			step(() -> gallery(x, y, length));
		}
		for (int x = -w + 5; x < w - 4; x += 5 + random.nextInt(5)) {
			int at = x;
			step(() -> tree(at, 0));
		}
		step(this::vault);
		// The frame. It is an ant farm, after all.
		for (int x0 = -w - 3; x0 <= w + 3; x0 += 12) {
			int from = x0;
			step(() -> {
				for (int x = from; x < Math.min(from + 12, w + 4); x++) {
					boolean side = Math.abs(x) > w;
					for (int y = bottom - 3; y <= (side ? GROUND + 34 : bottom - 1); y++) for (int z = -1; z <= 1; z++) set(x, y, z, Math.abs(x) == w + 1 || y == bottom - 1 && !side ? "polished_blackstone" : "stripped_dark_oak_log[axis=" + (side ? "y" : "x") + "]");
					if (side) continue;
					set(x, bottom, 0, "bedrock");
					for (int y = bottom; y <= GROUND + 60; y++) {
						set(x, y, -1, "barrier");
						set(x, y, 1, "barrier");
					}
				}
			});
		}
	}

	private void column(int x, int bottom) {
		int top = heights[x + reach];
		for (int y = bottom + 1; y <= top; y++) {
			int below = top - y;
			boolean deep = y < GROUND - 34;
			// Caves, more of them further down.
			if (below > 5 && Math.abs(noise(x * 0.075, y * 0.11, 2)) < 0.1 + below * 0.0012 || below > 14 && noise(x * 0.06, y * 0.1, 30) > 0.52) continue;
			if (below > 4) {
				Good good = ore(x, y, 0, below);
				if (good != null) {
					note(good, x, y, 0, ore(good, deep));
					continue;
				}
			}
			set(x, y, 0, below == 0 ? look.top : below < 4 ? look.soil : deep ? look.deep : look.rock);
		}
		if (hash(x, 5, 5) < 0.4) set(x, top + 1, 0, look.plant);
	}

	/** Water where it is deep enough on top, lava where it is hot. */
	private void lakes(int w) {
		for (int x = -w + 1; x < w; x++) {
			for (int y = low + 1; y < low + 7; y++) if (air(x, y, 0)) set(x, y, 0, "lava");
			for (int y = low + 8; y < GROUND - 8; y++) {
				if (!air(x, y, 0) || air(x, y + 1, 0)) continue;
				// Things that hang from the ceiling.
				double h = hash(x, y, 8);
				if (h < 0.2 && air(x, y - 1, 0) && !look.id.equals("nether")) {
					set(x, y + 1, 0, "dripstone_block");
					set(x, y, 0, "pointed_dripstone[vertical_direction=down,thickness=tip]");
				} else if (h > 0.93) {
					note(Good.WEB, x, y, 0, "cobweb");
				} else if (h > 0.86) set(x, y, 0, look.id.equals("nether") ? "shroomlight" : "glow_lichen[up=true,down=false]");
			}
		}
	}

	private void gallery(int x0, int y, int length) {
		for (int x = x0; x < x0 + length && x < reach - 2; x++) {
			for (int h = 0; h < 3; h++) set(x, y + h, 0, "air");
			set(x, y - 1, 0, "oak_planks");
			if ((x - x0) % 4 == 0) {
				note(Good.WOOD, x, y + 2, 0, "oak_log[axis=x]");
			} else if ((x - x0) % 4 == 2) set(x, y + 2, 0, "lantern[hanging=true]");
		}
		goods.values().forEach(l -> l.removeIf(p -> p.getZ() == mid.getZ() && p.getX() >= x0 && p.getX() < x0 + length && (p.getY() == y || p.getY() == y + 1 || p.getY() == y - 1)));
		chest(x0 + length / 2, y, 0, random.nextInt(3) == 0 ? 1 : 0);
	}

	/** What everybody wants: deep down, right between the two. */
	private void vault() {
		int y = flat ? GROUND - 36 : top(0, 0) + 1;
		int r = flat ? 6 : 5;
		for (int x = -r; x <= r; x++) for (int z = flat ? 0 : -r; z <= (flat ? 0 : r); z++) for (int h = -1; h <= 5; h++) {
			boolean shell = h == -1 || h == 5 || Math.abs(x) == r || !flat && Math.abs(z) == r;
			boolean door = h >= 0 && h < 3 && (Math.abs(x) == r && Math.abs(z) < 2 || Math.abs(z) == r && Math.abs(x) < 2);
			if (!shell || door) set(x, y + h, z, "air");
			else set(x, y + h, z, "tuff_bricks*3 chiseled_tuff_bricks waxed_cut_copper waxed_oxidized_cut_copper");
		}
		goods.values().forEach(l -> l.removeIf(p -> Math.abs(p.getX() - mid.getX()) <= r && Math.abs(p.getZ() - mid.getZ()) <= r && p.getY() >= y - 1 && p.getY() <= y + 5));
		set(-2, y + 4, 0, "waxed_copper_bulb[lit=true]");
		set(2, y + 4, 0, "waxed_copper_bulb[lit=true]");
		set(-3, y, 0, "chiseled_tuff");
		chest(-3, y + 1, 0, 2);
		set(3, y, 0, "chiseled_tuff");
		chest(3, y + 1, 0, 2);
		note(Good.TABLE, 0, y, 0, "enchanting_table");
	}

	private void tree(int x, int z) {
		int y = top(x, z) + 1;
		if (y < 8 || !level.getFluidState(at(x, y - 1, z)).isEmpty() || Math.abs(x) < 9 && Math.abs(z) < 9 && !flat) return;
		int tall = 4 + random.nextInt(4);
		for (int h = tall - 2; h <= tall + 1; h++) {
			int r = h > tall ? 1 : 2;
			for (int dx = -r; dx <= r; dx++) for (int dz = flat ? 0 : -r; dz <= (flat ? 0 : r); dz++) if (Math.abs(dx) + Math.abs(dz) < r + 2 && Math.abs(x + dx) < reach && air(x + dx, y + h, z + dz)) set(x + dx, y + h, z + dz, look.leaf);
		}
		for (int h = 0; h < tall; h++) note(Good.WOOD, x, y + h, z, look.log);
	}

	// ------------------------------------------------------------------ everything with three dimensions

	private int width() {
		return reach * 2 + 1;
	}

	/** Highest block of the ground there, 0 for none. */
	int top(int x, int z) {
		if (flat) return Math.abs(x) > reach ? 0 : heights[x + reach];
		if (Math.abs(x) > reach || Math.abs(z) > reach) return 0;
		return heights[(x + reach) * width() + z + reach];
	}

	private void land() {
		int w = reach;
		heights = new int[width() * width()];
		int[] hangs = new int[heights.length];
		List<int[]> isles = new ArrayList<>();
		if (map.equals("sky")) {
			double home = Math.clamp(w - half + 4, 16, 44);
			isles.add(new int[]{-half, 0, (int) home, 0});
			isles.add(new int[]{half, 0, (int) home, 0});
			isles.add(new int[]{0, 0, 13, 6});
			for (int i = 0; i < 5 + w / 12; i++) isles.add(new int[]{random.nextInt(half * 2 + 1) - half, random.nextInt(w) - w / 2, 4 + random.nextInt(6), random.nextInt(18) - 9});
		}
		for (int x = -w; x <= w; x++) for (int z = -w; z <= w; z++) {
			double far = Math.sqrt(x * x + z * z) * (1 + 0.12 * noise(x * 0.06, 4, z * 0.06)) / (w - 2);
			int i = (x + w) * width() + z + w;
			if (map.equals("sky")) {
				for (int[] isle : isles) {
					double d = Math.hypot(x - isle[0], z - isle[1]) / (isle[2] * (1 + 0.25 * noise(x * 0.13, isle[3], z * 0.13)));
					if (d >= 1) continue;
					heights[i] = GROUND + isle[3] + (int) Math.round(noise(x * 0.07, 1, z * 0.07) * 2.5);
					hangs[i] = 3 + (int) (Math.pow(1 - d, 0.7) * isle[2] * 1.1);
				}
				continue;
			}
			if (far >= 1) continue;
			double hills = noise(x * 0.03, 2, z * 0.03) * 13 + noise(x * 0.09, 6, z * 0.09) * 4;
			// Level enough in the middle and where they start.
			double calm = Math.min(1, Math.min(Math.hypot(x, z), Math.min(Math.hypot(x - half, z), Math.hypot(x + half, z))) / 16);
			heights[i] = GROUND + (int) Math.round(hills * calm);
			hangs[i] = 10 + (int) (Math.pow(1 - far, 0.5) * 46);
			if (map.equals("canyon")) {
				double river = x + noise(z * 0.03, 11, 0) * 14, side = Math.abs(river) / Math.max(9, half * 0.55);
				if (side < 1.25) heights[i] = GROUND - (int) (30 * Math.clamp((1.25 - side) * 2.4, 0, 1)) + (int) Math.round(noise(x * 0.1, 8, z * 0.1) * 2);
			}
		}
		for (int x0 = -w; x0 <= w; x0++) {
			int x = x0;
			for (int part = -w; part <= w; part += 32) {
				int from = part;
				step(() -> {
					for (int z = from; z < Math.min(from + 32, w + 1); z++) if (top(x, z) > 0) pile(x, z, top(x, z), hangs[(x + w) * width() + z + w]);
				});
			}
		}
		if (map.equals("canyon")) step(() -> {
			for (int z = -w; z <= w; z += Math.max(14, w / 3)) for (int x = -half; x <= half; x++) {
				if (top(x, z) == 0 || top(x, z) > GROUND - 5) continue;
				for (int dz = 0; dz < 2; dz++) if (air(x, GROUND - 1, z + dz)) set(x, GROUND - 1, z + dz, "oak_planks*5 spruce_planks air*0.7");
			}
		});
		for (int i = 0; i < w * w / 90; i++) {
			int x = random.nextInt(w * 2) - w, z = random.nextInt(w * 2) - w;
			step(() -> {
				if (top(x, z) > 0 && level.getBlockState(at(x, top(x, z), z)).isSolidRender()) tree(x, z);
			});
		}
		for (int i = 0; i < 6 + w / 8; i++) {
			int x = random.nextInt(w * 2) - w, z = random.nextInt(w * 2) - w;
			step(() -> {
				if (top(x, z) > 0 && Math.abs(x) + Math.abs(z) > 12) chest(x, top(x, z) + 1, z, random.nextInt(4) == 0 ? 1 : 0);
			});
		}
		step(this::vault);
	}

	private void pile(int x, int z, int top, int hang) {
		boolean pool = map.equals("canyon") && top < GROUND - 25;
		for (int k = 0; k <= hang; k++) {
			int y = top - k;
			if (y < 21) break;
			if (k > 5 && k < hang - 3 && Math.abs(noise(x * 0.07, y * 0.12, z * 0.07)) < 0.07 && Math.abs(noise(x * 0.06 + 50, y * 0.1, z * 0.06)) < 0.3) continue;
			if (k > 3) {
				Good good = ore(x, y, z, k + (map.equals("sky") ? 10 : 0));
				if (good != null) {
					note(good, x, y, z, ore(good, k > 34));
					continue;
				}
			}
			set(x, y, z, k == 0 ? look.top : k < 4 ? look.soil : k > 34 ? look.deep : look.rock);
		}
		if (pool) for (int y = top + 1; y <= GROUND - 26; y++) set(x, y, z, look.pool);
		else if (hash(x, 5, z) < 0.12) set(x, top + 1, z, look.plant);
	}

	/** Sand, walls and people on the benches. Nothing to dig up here, only chests to fight for. */
	private void colosseum() {
		int w = reach, floor = w - 14;
		heights = new int[width() * width()];
		for (int x = -w; x <= w; x++) for (int z = -w; z <= w; z++) {
			double d = Math.hypot(x, z);
			if (d > w) continue;
			heights[(x + w) * width() + z + w] = d < floor ? GROUND : GROUND + 7 + (int) ((d - floor) * 0.8);
		}
		for (int x0 = -w; x0 <= w; x0++) {
			int x = x0;
			step(() -> {
				for (int z = -w; z <= w; z++) {
					int top = top(x, z);
					if (top == 0) continue;
					double d = Math.hypot(x, z);
					boolean wall = d >= floor;
					for (int y = GROUND - 6; y <= top; y++) set(x, y, z, !wall ? y == GROUND ? "smooth_sandstone*4 sandstone cut_sandstone" : "sandstone" : d < floor + 1.5 ? y > GROUND + 5 ? "chiseled_sandstone" : "cut_sandstone*3 smooth_sandstone" : y == top && ((int) d & 1) == 0 ? "smooth_sandstone_slab" : "sandstone*3 smooth_sandstone");
					if (d >= floor && d < floor + 1) for (int y = top + 1; y < top + 4; y++) set(x, y, z, "barrier");
					if (wall && d > floor + 3 && hash(x, 2, z) < 0.1 && ((int) d & 1) == 0) set(x, top + 1, z, "red_wool blue_wool white_wool yellow_wool");
				}
			});
		}
		step(() -> {
			int pillars = Math.max(4, floor / 7);
			for (int i = 0; i < pillars; i++) {
				double angle = Math.PI * 2 * i / pillars + 0.4;
				int x = (int) Math.round(Math.sin(angle) * floor * 0.55), z = (int) Math.round(Math.cos(angle) * floor * 0.55), tall = 2 + random.nextInt(5);
				for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++) for (int y = 1; y <= tall; y++) set(x + dx, GROUND + y, z + dz, "quartz_pillar chiseled_quartz_block*0.3");
			}
			int chests = Math.clamp(floor / 3, 8, 40);
			for (int i = 0; i < chests; i++) {
				double angle = Math.PI * 2 * i / chests, r = floor * (i % 3 == 0 ? 0.3 : 0.8);
				int x = (int) Math.round(Math.sin(angle) * r), z = (int) Math.round(Math.cos(angle) * r);
				if (air(x, GROUND + 1, z)) chest(x, GROUND + 1, z, i % 3 == 0 ? 1 : 0);
			}
			set(0, GROUND + 1, 0, "chiseled_quartz_block");
			chest(0, GROUND + 2, 0, 2);
			note(Good.TABLE, 0, GROUND + 1, 3, "enchanting_table");
		});
	}

	// ------------------------------------------------------------------ the real world

	private void scan() {
		for (ChunkPos pos : chunks(0)) step(() -> {
			LevelChunk chunk = level.getChunk(pos.x(), pos.z());
			LevelChunkSection[] sections = chunk.getSections();
			for (int i = 0; i < sections.length; i++) {
				LevelChunkSection s = sections[i];
				if (s.hasOnlyAir() || !s.maybeHas(b -> worth(b) != null)) continue;
				int y0 = net.minecraft.core.SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
				if (y0 < -20) continue;
				for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
					Good good = worth(s.getBlockState(x, y, z));
					if (good != null) goods.get(good).add(new BlockPos(pos.getMinBlockX() + x, y0 + y, pos.getMinBlockZ() + z));
				}
			}
		});
	}

	static Good worth(BlockState s) {
		if (s.isAir()) return null;
		if (s.is(net.minecraft.tags.BlockTags.LOGS)) return Good.WOOD;
		if (s.is(Blocks.COBWEB)) return Good.WEB;
		if (s.is(Blocks.COAL_ORE) || s.is(Blocks.DEEPSLATE_COAL_ORE)) return Good.COAL;
		if (s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE)) return Good.IRON;
		if (s.is(Blocks.GOLD_ORE) || s.is(Blocks.DEEPSLATE_GOLD_ORE) || s.is(Blocks.NETHER_GOLD_ORE)) return Good.GOLD;
		if (s.is(Blocks.DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_DIAMOND_ORE)) return Good.DIAMOND;
		if (s.is(Blocks.LAPIS_ORE) || s.is(Blocks.DEEPSLATE_LAPIS_ORE)) return Good.LAPIS;
		return null;
	}

	// ------------------------------------------------------------------ for those who use it

	/** The middle of an army's side, on the ground. */
	Vec3 home(int team) {
		return ground(team == 0 ? -half : half, 0);
	}

	/** On top of whatever is there. */
	Vec3 ground(int x, int z) {
		if (flat) z = 0;
		int wx = mid.getX() + x, wz = mid.getZ() + z;
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz);
		// In the real world a tree is no place to stand on.
		while (y > level.getMinY() + 2 && level.getBlockState(new BlockPos(wx, y - 1, wz)).is(net.minecraft.tags.BlockTags.LOGS)) y--;
		return new Vec3(wx + 0.5, y, wz + 0.5);
	}

	/** Where the soldier with that number of an army begins. */
	Vec3 spawn(int team, int number, int size) {
		int sign = team == 0 ? -1 : 1;
		if (flat) {
			int room = Math.max(4, reach - half - 3), x = half + number % room;
			return ground(sign * x, 0);
		}
		// In rows, like an army.
		int wide = Math.max(3, (int) Math.ceil(Math.sqrt(size) * 1.3));
		for (int gap = 2; gap > 0; gap--) {
			int row = number / wide, x = sign * (half + row * gap), z = (number % wide - wide / 2) * gap;
			if (map.equals("world") || top(Math.clamp(x, -reach, reach), Math.clamp(z, -reach, reach)) > 0 && Math.hypot(x, z) < reach - (map.equals("colosseum") ? 16 : 3)) return ground(x, z);
		}
		return home(team).add(random.nextInt(7) - 3, 0, flat ? 0 : random.nextInt(7) - 3);
	}

	boolean inside(Vec3 pos) {
		return pos.y > low - 8 && Math.abs(pos.x - mid.getX()) < reach + 40 && Math.abs(pos.z - mid.getZ()) < reach + 40;
	}

	/** Where somebody sees all of it. */
	Vec3 view() {
		if (flat) return new Vec3(mid.getX() + 0.5, GROUND - 4, mid.getZ() + Math.min(46, 18 + half * 0.6));
		return new Vec3(mid.getX() + 0.5, (map.equals("world") ? ground(0, 0).y : GROUND) + 26, mid.getZ() + Math.min(60, half + 12));
	}

	List<ChunkPos> chunks() {
		return chunks(0);
	}
}
