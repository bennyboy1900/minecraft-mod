package dev.lockout.world;

import dev.lockout.core.Course;
import dev.lockout.game.TeamColors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.HashSet;
import java.util.Set;

/**
 * The spawn: an island in the sky with a round plaza in the middle. The settings stand in the north, the preview with the
 * reference book in the east, the player management in the south and the team tools in the west. The pedestals of the
 * teams are scattered in between, and the {@link Course} winds up above all of it. Coordinates are relative to
 * {@link Stage#LOBBY}, y 0 is the floor.
 */
final class LobbyBuilder {
	private static final String DARK = "polished_deepslate";
	private static final String QUARTZ = "smooth_quartz";
	private static final String GOLD = "gold_block";
	private static final String LIGHT = "ochre_froglight";
	private static final String BLACK = "black_concrete";
	private static final String WALL = "polished_blackstone_bricks";
	private static final String[] WAY = {"stone_bricks", "stone_bricks", "polished_andesite", "andesite", "mossy_stone_bricks", "smooth_stone"};
	private static final String[] ROCK = {"stone", "stone", "andesite", "tuff", "stone", "cobblestone"};
	private static final String[] FLOWERS = {"short_grass", "short_grass", "short_grass", "short_grass", "fern", "poppy", "dandelion", "azure_bluet", "oxeye_daisy", "cornflower", "pink_tulip", "allium"};
	/** Chunks around the middle that belong to the lobby. */
	private static final int REACH = 6;
	private static final double RADIUS = 36;
	private static final int PEAK_X = 23, PEAK_Z = -22, PEAK = 9;
	/** Colour of every stage of the parkour, from easy to hard. */
	private static final String[] STAGES = {"lime", "yellow", "orange", "red", "purple"};

	private final ServerLevel level;
	private final Painter p;
	/** Where somebody on the parkour needs room. Nature stays out of it. */
	private final Set<Long> free = new HashSet<>();

	private LobbyBuilder(ServerLevel level) {
		this.level = level;
		p = new Painter(level, Stage.LOBBY);
	}

	static void build(ServerLevel level) {
		LobbyBuilder b = new LobbyBuilder(level);
		b.wipe();
		b.keepFree();
		b.island();
		b.pond();
		b.waterfalls();
		b.ways();
		b.plaza();
		b.settingsWall();
		b.preview();
		b.teamTools();
		b.players();
		for (int team = 0; team < Stage.TEAMS; team++) b.pedestal(team);
		b.trees();
		b.lounge();
		b.lamps();
		b.meadow();
		b.neighbours();
		b.balloon(-46, 20, -34, "red", "white");
		b.balloon(50, 30, 30, "light_blue", "yellow");
		b.balloon(-40, 34, 46, "lime", "white");
		b.course();
	}

	/** Takes away whatever an older version has built here, and brings the evening sky. */
	private void wipe() {
		for (int x = -REACH; x < REACH; x++) {
			for (int z = -REACH; z < REACH; z++) {
				ChunkPos pos = new ChunkPos(x, z);
				LevelChunk chunk = level.getChunk(x, z);
				Chunks.erase(level, pos);
				Chunks.biome(chunk, "lobby");
			}
		}
	}

	private static long key(int x, int y, int z) {
		return net.minecraft.core.BlockPos.asLong(x, y, z);
	}

	private void keepFree() {
		for (int i = 1; i < Course.STEPS.size(); i++) {
			Course.Step a = Course.STEPS.get(i - 1), b = Course.STEPS.get(i);
			for (double t = 0; t <= 1; t += 0.1) {
				double x = a.cx() + (b.cx() - a.cx()) * t, z = a.cz() + (b.cz() - a.cz()) * t;
				int low = (int) Math.floor(Math.min(a.top(), b.top()));
				for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = low; y <= low + 5; y++) {
					free.add(key((int) Math.floor(x) + dx, y, (int) Math.floor(z) + dz));
				}
			}
		}
	}

	/** For everything that grows: only into empty air, and never into the way of the parkour. */
	private void grow(int x, int y, int z, String block) {
		if (!free.contains(key(x, y, z)) && p.air(x, y, z)) p.set(x, y, z, block);
	}

	// ------------------------------------------------------------------ landscape

	/** Always the same number from 0 to 1 for the same place. */
	private static double hash(int x, int y, int z) {
		long h = x * 734287L + y * 912271L + z * 438289L;
		h = (h ^ h >>> 13) * 1274126177L;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
	}

	/** Smooth noise, about -1 to 1. */
	private static double noise(double x, double y, double z) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
		double u = fade(x - xi), v = fade(y - yi), w = fade(z - zi);
		double value = 0;
		for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++) for (int dz = 0; dz < 2; dz++) {
			value += (dx == 0 ? 1 - u : u) * (dy == 0 ? 1 - v : v) * (dz == 0 ? 1 - w : w) * hash(xi + dx, yi + dy, zi + dz);
		}
		return value * 2 - 1;
	}

	private static double fade(double t) {
		return t * t * (3 - 2 * t);
	}

	private static String pick(String[] palette, int x, int y, int z) {
		return palette[(int) (hash(x, y, z) * 0.9999 * palette.length)];
	}

	/** 0 in the middle, 1 at the ragged edge of the island. */
	private static double out(int x, int z) {
		double angle = Math.atan2(x, z);
		return Math.hypot(x, z) / (RADIUS * (1 + 0.13 * noise(Math.sin(angle) * 2.4 + 9, 3, Math.cos(angle) * 2.4 + 9) + 0.04 * noise(x * 0.3, 5, z * 0.3)));
	}

	/** Height of the ground. Flat where people walk, with a mountain in the north-east and a mound in the south-east. */
	private static int ground(int x, int z) {
		double peak = PEAK * 1.25 * (1 - Math.hypot(x - PEAK_X, z - PEAK_Z) / 11.5) + noise(x * 0.35, 1, z * 0.35) * 1.6;
		double mound = 3.4 * (1 - Math.hypot(x - 24, z - 21) / 8);
		double ridge = z < -21 && Math.abs(x) < 17 ? 1.5 + noise(x * 0.25, 2, z * 0.25) * 2 : 0;
		return (int) Math.round(Math.clamp(Math.max(peak, Math.max(mound, ridge)), 0, PEAK));
	}

	private void island() {
		int r = (int) (RADIUS * 1.2);
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				double d = out(x, z);
				if (d >= 1) continue;
				int top = ground(x, z);
				double depth = 3 + Math.pow(1 - d, 0.8) * 25 * (0.75 + 0.45 * noise(x * 0.14, 11, z * 0.14)) + 5 * Math.max(0, noise(x * 0.45, 12, z * 0.45));
				boolean bare = top > 4 && noise(x * 0.5, 8, z * 0.5) > -0.1;
				for (int y = -(int) depth; y <= top; y++) {
					boolean soil = y > top - 3 && !bare;
					p.set(x, y, z, y == top && !bare ? "grass_block" : soil ? hash(x, y, z) > 0.8 ? "rooted_dirt" : "dirt" : y < -9 && hash(x, y, z) > 0.55 ? "tuff" : pick(ROCK, x, y, z));
				}
				underside(x, -(int) depth - 1, z);
			}
		}
	}

	/** Roots, glowing berries and crystals hang from below. */
	private void underside(int x, int y, int z) {
		double luck = hash(x, 77, z);
		if (noise(x * 0.2, 30, z * 0.2) > 0.42) {
			p.set(x, y + 1, z, luck > 0.8 ? "pearlescent_froglight" : "amethyst_block");
			if (luck > 0.45) p.set(x, y, z, "amethyst_cluster[facing=down]");
		} else if (luck > 0.9) {
			int length = 2 + (int) (hash(z, 78, x) * 7);
			for (int i = 0; i < length; i++) p.set(x, y - i, z, i == length - 1 ? "cave_vines[age=25,berries=true]" : hash(x, y - i, z) > 0.5 ? "cave_vines_plant[berries=true]" : "cave_vines_plant");
		} else if (luck > 0.8) {
			p.set(x, y, z, "hanging_roots");
		}
	}

	private void pond() {
		for (int x = -32; x <= -14; x++) {
			for (int z = 14; z <= 36; z++) {
				double d = Math.hypot((x + 23) * 0.9, z - 23) + noise(x * 0.4, 4, z * 0.4) * 0.8;
				if (out(x, z) >= 0.97 || ground(x, z) != 0) continue;
				if (d < 5.2) {
					int deep = d < 3 ? 2 : 1;
					for (int y = 0; y > -deep; y--) p.still(x, y, z, "water");
					p.set(x, -deep, z, hash(x, 5, z) > 0.75 ? "clay" : hash(x, 5, z) > 0.7 ? "sea_lantern" : "sandstone");
					if (hash(x, 6, z) > 0.9) p.set(x, 1, z, "lily_pad");
				} else if (d < 6.4 && hash(x, 7, z) > 0.45) {
					p.set(x, 0, z, hash(x, 8, z) > 0.5 ? "mossy_cobblestone" : "moss_block");
				}
			}
		}
		// The brook out of the pond ends in the sky.
		brook(-25, 26, -0.55, 0.84);
	}

	/** A brook two blocks wide that runs in one direction and falls over the edge. */
	private void brook(int x0, int z0, double dx, double dz) {
		for (double t = 0; t < 40; t += 0.5) {
			int x = (int) Math.round(x0 + dx * t), z = (int) Math.round(z0 + dz * t);
			boolean over = out(x, z) >= 1;
			for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
				if (over && p.air(x + i, 0, z + j)) fall(x + i, 0, z + j, 24);
				else if (!over && ground(x + i, z + j) == 0 && !p.air(x + i, 0, z + j)) p.still(x + i, 0, z + j, "water");
			}
			if (over) return;
		}
	}

	private void fall(int x, int top, int z, int length) {
		int end = length - (int) (hash(x, 9, z) * 9);
		for (int i = 0; i < end && p.air(x, top - i, z); i++) p.still(x, top - i, z, i == 0 ? "water" : "water[level=8]");
	}

	/** From a spring near the summit, one brook runs down to a pool at the settings wall and one falls into the sky. */
	private void waterfalls() {
		double length = Math.hypot(18 - PEAK_X, -15 - PEAK_Z);
		int before = PEAK;
		for (double t = 0; t <= 1; t += 0.5 / length) {
			for (int side = 0; side < 2; side++) {
				int x = (int) Math.round(PEAK_X + (18 - PEAK_X) * t) + side, z = (int) Math.round(PEAK_Z + (-15 - PEAK_Z) * t);
				int y = Math.min(before, ground(x, z));
				for (int k = ground(x, z); k > y; k--) p.set(x, k, z, "air");
				p.still(x, y, z, "water");
				for (int k = y + 1; k < before && p.air(x, k, z); k++) p.still(x, k, z, "water[level=8]");
				if (side == 1) before = y;
			}
		}
		for (int x = 14; x <= 22; x++) {
			for (int z = -18; z <= -11; z++) {
				double d = Math.hypot(x - 18.5, z + 14.2);
				if (ground(x, z) > 1) continue;
				if (d < 2.6) {
					for (int y = 1; y <= 2; y++) if (!p.air(x, y, z)) p.set(x, y, z, "air");
					p.still(x, 0, z, "water");
					p.set(x, -1, z, hash(x, 3, z) > 0.8 ? "sea_lantern" : "sandstone");
				} else if (d < 3.5 && hash(x, 4, z) > 0.4) {
					p.set(x, ground(x, z), z, "mossy_cobblestone");
				}
			}
		}
		// The other way, over the cliff.
		for (double t = 0; t < 22; t += 0.5) {
			int x = (int) Math.round(PEAK_X + 0.72 * t), z = (int) Math.round(PEAK_Z - 0.69 * t);
			for (int side = 0; side < 2; side++) {
				if (out(x + side, z) < 1) {
					int y = ground(x + side, z);
					p.still(x + side, y, z, "water");
				} else if (p.air(x + side, 3, z)) {
					fall(x + side, 3, z, 26);
				}
			}
			if (out(x, z) >= 1) break;
		}
	}

	private void ways() {
		// Straight and even on both sides, with a dark edge and lights let into the floor.
		way(1, 4, -15);
		way(1, 3, 22);
		way(0, 3, 27);
		way(0, 3, -27);
		// Only the one to the parkour is a row of round stepping stones across the lawn.
		Course.Step start = Course.PADS.getFirst();
		for (int i = 0; i < 5; i++) {
			double t = 0.42 + i * 0.105;
			int x = (int) Math.round(start.x() * t), z = (int) Math.round(start.z() * t);
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx == 0 || dz == 0) p.set(x + dx, 0, z + dz, dx == 0 && dz == 0 ? LIGHT : "smooth_stone");
		}
	}

	/** From the plaza to one of the walls. axis 0 runs along x, 1 along z. */
	private void way(int axis, int half, int end) {
		int sign = Integer.signum(end);
		for (int along = 0; along <= Math.abs(end); along++) for (int side = -half; side <= half; side++) {
			boolean edge = Math.abs(side) == half;
			String block = edge ? along % 5 == 0 ? LIGHT : DARK : Math.abs(side) == half - 1 ? "polished_andesite" : "smooth_stone";
			p.set(axis == 0 ? along * sign : side, 0, axis == 0 ? side : along * sign, block);
		}
	}

	private void plaza() {
		p.columns(10, 0, 0, Painter.ring(0, 9.4), "smooth_stone");
		p.columns(10, 0, 0, Painter.ring(8.4, 9.4), DARK);
		p.columns(10, 0, 0, Painter.ring(6.4, 7.2), "polished_andesite");
		for (int a = 0; a < 360; a += 30) {
			p.set((int) Math.round(Math.sin(Math.toRadians(a)) * 8.8), 0, (int) Math.round(Math.cos(Math.toRadians(a)) * 8.8), LIGHT);
		}
		p.columns(5, 0, 0, Painter.ring(0, 5.4), DARK);
		p.columns(5, 0, 0, Painter.ring(4.2, 5.2), GOLD);
		p.columns(5, 0, 0, Painter.ring(3.2, 4.2), BLACK);
		p.columns(3, 0, 0, Painter.ring(0, 1.5), LIGHT);
		p.columns(3, 0, 0, Painter.ring(1.5, 2.3), "black_stained_glass");
		// A bed of petals and tulips around it, open where the ways begin.
		for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
			double d = Math.hypot(x, z);
			if (d < 9.4 || d >= 11.4 || Math.abs(x) < 5 || Math.abs(z) < 4) continue;
			p.set(x, 0, z, "grass_block");
			p.set(x, 1, z, d < 10.4 ? "pink_petals[flower_amount=4]" : (x + z & 1) == 0 ? "white_tulip" : "pink_tulip");
		}
	}

	// ------------------------------------------------------------------ stations

	private void settingsWall() {
		p.box(-15, 1, -19, 15, 1, -18, "stone_bricks");
		p.box(-15, 1, -17, 15, 13, -17, WALL);
		for (int x = -15; x <= 15; x++) for (int y = 1; y <= 13; y++) back(x, y, -18, 0, -1);
		// Frame around the black surface the client draws the settings on.
		p.box(-14, 1, -17, 14, 13, -17, "polished_blackstone");
		p.box(-13, 2, -17, 13, 10, -17, BLACK);
		p.box(-14, 1, -17, 14, 1, -17, QUARTZ);
		p.box(-14, 11, -17, 14, 11, -17, GOLD);
		p.box(-14, 1, -17, -14, 11, -17, GOLD);
		p.box(14, 1, -17, 14, 11, -17, GOLD);
		p.box(-14, 1, -16, 14, 1, -16, "polished_deepslate_slab[type=bottom]");
		for (int x = -12; x <= 12; x += 6) p.set(x, 0, -14, LIGHT);
		for (int side : new int[] {-1, 1}) {
			// A slim column of quartz on either side holds the wall.
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
				int x = side * 16 + dx, z = -17 + dz;
				p.box(x, 0, z, x, 14, z, dx != 0 && dz != 0 ? "quartz_pillar" : QUARTZ);
				p.set(x, 1, z, DARK);
				p.set(x, 15, z, GOLD);
				p.set(x, 16, z, dx == 0 && dz == 0 ? LIGHT : "smooth_quartz_slab[type=bottom]");
			}
			p.box(side * 16, 4, -16, side * 16, 12, -16, LIGHT);
			p.box(side * 16, 4, -15, side * 16, 12, -15, "white_stained_glass_pane[east=true,west=true]");
			p.set(side * 16, 17, -17, "lantern");
		}
		// A green crown on top, thicker towards the towers. The logo in the middle stays free.
		for (int x = -15; x <= 15; x++) {
			p.set(x, 14, -17, "moss_block");
			p.set(x, 14, -18, "moss_block");
			if (hash(Math.abs(x), 31, 1) > 0.35) p.set(x, 15, -17, hash(Math.abs(x), 32, 1) > 0.6 ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
			if (hash(Math.abs(x), 31, 2) > 0.35) p.set(x, 15, -18, "azalea_leaves[persistent=true]");
			int hang = Math.abs(x) - 11 + (int) (hash(Math.abs(x), 33, 0) * 2);
			for (int k = 0; k < hang; k++) p.set(x, 13 - k, -16, hash(Math.abs(x), 34, k) > 0.6 ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
		}
	}

	/** The wall that shows what the chosen mode is like, and in front of it the podium with the reference book. */
	private void preview() {
		for (int x = -6; x <= 6; x++) {
			for (int z = -6; z <= 6; z++) {
				double d = Math.hypot(x, z);
				if (d < 6.4) p.set(20 + x, 0, z, d > 5.4 ? DARK : "smooth_stone");
				if (d < 4.4) p.set(20 + x, 0, z, d > 3.4 ? GOLD : BLACK);
				if (d < 2.4) p.set(20 + x, 1, z, d > 1.5 ? "quartz_slab[type=bottom]" : QUARTZ);
				if (d < 0.9) p.set(20 + x, 1, z, LIGHT);
			}
		}
		screen(1, 5, 10);
	}

	private void teamTools() {
		p.box(-28, 0, -6, -22, 0, 6, "smooth_stone");
		p.box(-28, 0, -7, -22, 0, -7, DARK);
		p.box(-28, 0, 7, -22, 0, 7, DARK);
		for (int z = -6; z <= 6; z += 4) p.set(-24, 0, z, LIGHT);
		screen(-1, 7, 8);
	}

	/** A black surface in a golden frame under a roof of beams and leaves. side is 1 for the east and -1 for the west. */
	private void screen(int side, int half, int high) {
		int x = side * 30;
		p.box(x, 0, -half - 2, x, high + 2, half + 2, WALL);
		for (int z = -half - 2; z <= half + 2; z++) for (int y = 0; y <= high + 2; y++) back(x + side, y, z, side, 0);
		p.box(x, 1, -half - 1, x, high + 1, half + 1, GOLD);
		p.box(x, 1, -half - 1, x, 1, half + 1, QUARTZ);
		p.box(x, 2, -half, x, high, half, BLACK);
		for (int z : new int[] {-half - 2, half + 2}) {
			p.box(x, 0, z, x, high + 2, z, "quartz_pillar");
			p.box(side * 26, 1, z, side * 26, high + 2, z, "stripped_dark_oak_log");
			p.set(side * 26, 0, z, "chiseled_stone_bricks");
			p.set(side * 26, high + 1, z + (z < 0 ? 1 : -1), "lantern[hanging=true]");
		}
		for (int z = -half - 3; z <= half + 3; z++) {
			p.set(side * 26, high + 2, z, "stripped_dark_oak_log[axis=z]");
			p.set(x, high + 2, z, "stripped_dark_oak_log[axis=z]");
		}
		for (int z = -half - 2; z <= half + 2; z += 2) for (int dx = -1; dx <= 6; dx++) p.set(side * (25 + dx), high + 3, z, "dark_oak_slab[type=bottom]");
		for (int dx = 0; dx <= 6; dx++) for (int z = -half - 3; z <= half + 3; z++) {
			if (noise(dx * 0.5, 40 + side, Math.abs(z) * 0.4) > 0.05) grow(side * (25 + dx), high + 3, z, side > 0 ? "cherry_leaves[persistent=true]" : "flowering_azalea_leaves[persistent=true]");
			else if (Math.abs(z) > half + 1 && hash(dx, 41, Math.abs(z)) > 0.4) grow(side * (25 + dx), high + 2, z, side > 0 ? "cherry_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
		}
	}

	/** The rear of a screen: old stone, overgrown with leaves on the side that faces dx and dz. */
	private void back(int x, int y, int z, int dx, int dz) {
		p.set(x, y, z, pick(WAY, x, y, z));
		double green = noise(x * 0.22 + 3, y * 0.22, z * 0.22) + 0.25 - y * 0.03;
		if (y > 0 && green > 0.1) grow(x + dx, y, z + dz, hash(x, y, z) > 0.75 ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
	}

	private void players() {
		p.box(-8, 0, 23, 8, 10, 23, WALL);
		for (int x = -8; x <= 8; x++) for (int y = 0; y <= 10; y++) back(x, y, 24, 0, 1);
		p.box(-6, 1, 23, 6, 10, 23, GOLD);
		p.box(-6, 2, 23, 6, 9, 23, BLACK);
		p.box(-9, 11, 23, 9, 11, 24, "dark_oak_slab[type=bottom]");
		for (int side : new int[] {-1, 1}) {
			p.box(side * 8, 0, 22, side * 8, 10, 22, "quartz_pillar");
			p.set(side * 8, 10, 21, "stripped_dark_oak_log[axis=z]");
			p.set(side * 8, 9, 21, "lantern[hanging=true]");
			for (int x = 10; x <= 12; x++) p.set(side * x, 1, 22, "dark_oak_stairs[facing=south]");
			for (int x : new int[] {9, 13}) {
				p.set(side * x, 1, 22, "azalea_leaves[persistent=true]");
				p.set(side * x, 2, 22, "flowering_azalea_leaves[persistent=true]");
			}
		}
	}

	/** Every team has a gate of quartz with a window in its colour, and in front of it the glass block to click on. */
	private void pedestal(int team) {
		String color = TeamColors.dye(team);
		var at = Stage.podium(team).subtract(Stage.LOBBY);
		// It opens towards the plaza. out counts away from there, side along the window.
		boolean alongX = Math.abs(at.getX()) > Math.abs(at.getZ());
		int sign = Integer.signum(alongX ? at.getX() : at.getZ());
		String[] sides = alongX ? new String[] {"north", "south"} : new String[] {"west", "east"};
		for (int out = -2; out <= 2; out++) for (int side = -2; side <= 2; side++) {
			if (out == -2 && Math.abs(side) == 2) continue;
			boolean edge = Math.max(Math.abs(out), Math.abs(side)) == 2;
			gate(at, alongX, sign, out, 0, side, edge ? QUARTZ : color + "_concrete");
			for (int y = 1; y <= 6; y++) gate(at, alongX, sign, out, y, side, "air");
		}
		gate(at, alongX, sign, 0, 0, 0, "sea_lantern");
		gate(at, alongX, sign, 0, 1, 0, color + "_stained_glass");
		for (int side : new int[] {-2, 2}) {
			for (int y = 1; y <= 4; y++) gate(at, alongX, sign, 2, y, side, y == 1 ? "chiseled_quartz_block" : "quartz_pillar");
			gate(at, alongX, sign, 2, 5, side, "smooth_quartz_stairs[half=bottom,facing=" + sides[side < 0 ? 1 : 0] + "]");
		}
		for (int side = -1; side <= 1; side++) {
			for (int y = 1; y <= 4; y++) gate(at, alongX, sign, 2, y, side, color + "_stained_glass");
			gate(at, alongX, sign, 2, 5, side, color + "_concrete");
			gate(at, alongX, sign, 2, 6, side, "smooth_quartz_slab[type=bottom]");
		}
		// The upper corners of the window are round.
		for (int side : new int[] {-1, 1}) gate(at, alongX, sign, 2, 4, side, "smooth_quartz_stairs[half=top,facing=" + sides[side < 0 ? 0 : 1] + "]");
	}

	private void gate(net.minecraft.core.Vec3i at, boolean alongX, int sign, int out, int y, int side, String block) {
		p.set(at.getX() + (alongX ? out * sign : side), y, at.getZ() + (alongX ? side : out * sign), block);
	}

	// ------------------------------------------------------------------ plants, light and things to look at

	private void trees() {
		tree(25, 21, 6, 4.6, "cherry_log", "cherry_leaves");
		tree(-30, 13, 7, 4, "oak_log", "oak_leaves");
		tree(-14, 28, 6, 3.6, "birch_log", "birch_leaves");
		tree(31, -10, 5, 3, "birch_log", "birch_leaves");
		tree(-31, -12, 6, 3.8, "cherry_log", "cherry_leaves");
		tree(30, 12, 6, 3.4, "oak_log", "oak_leaves");
		tree(2, 31, 5, 3.2, "oak_log", "oak_leaves");
		tree(-9, -33, 3, 2.6, "cherry_log", "cherry_leaves");
		tree(6, -34, 4, 2.8, "birch_log", "birch_leaves");
	}

	private void tree(int x, int z, int height, double crown, String log, String leaves) {
		if (out(x, z) > 0.97) return;
		int foot = ground(x, z) + 1;
		p.set(x, foot - 1, z, "dirt");
		for (int k = 0; k < height; k++) p.set(x, foot + k, z, log);
		crown(x, foot + height, z, crown, leaves);
	}

	private void crown(int x, int y, int z, double crown, String leaves) {
		int r = (int) Math.ceil(crown + 1);
		for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
			double d = Math.sqrt(dx * dx + dy * dy * 1.8 + dz * dz);
			if (d <= crown + noise((x + dx) * 0.5, (y + dy) * 0.5, (z + dz) * 0.5) * 1.3) grow(x + dx, y + dy, z + dz, leaves + "[persistent=true]");
		}
	}

	/** A camp fire at the edge, with a view over the sky for everybody who waits. */
	private void lounge() {
		int x = 14, z = 28;
		for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (Math.hypot(dx, dz) < 3.4) {
			p.set(x + dx, 0, z + dz, Math.hypot(dx, dz) < 1.5 ? DARK : "smooth_stone");
			for (int y = 1; y <= 3; y++) p.set(x + dx, y, z + dz, "air");
		}
		p.set(x, 1, z, "campfire[lit=true]");
		for (int i = -1; i <= 1; i++) {
			p.set(x + i, 1, z - 3, "dark_oak_stairs[facing=north]");
			p.set(x - 3, 1, z + i, "dark_oak_stairs[facing=west]");
			p.set(x + 3, 1, z + i, "dark_oak_stairs[facing=east]");
		}
	}

	/** Low lanterns on quartz along both sides of the ways, so that nobody has to look past them at a screen. */
	private void lamps() {
		for (int side : new int[] {-1, 1}) {
			lamp(side * 13, -14);
			for (int z : new int[] {11, 15}) lamp(side * 4, z);
			for (int x : new int[] {11, 16, 21}) for (int z : new int[] {-4, 4}) if (side < 0 || x < 14) lamp(side * x, z);
		}
	}

	private void lamp(int x, int z) {
		p.set(x, 0, z, DARK);
		p.set(x, 1, z, "quartz_pillar");
		p.set(x, 2, z, "lantern");
	}

	private void meadow() {
		int r = (int) (RADIUS * 1.2);
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			// A trimmed lawn in the middle, wild flowers only towards the edge.
			if (out(x, z) >= 1 || hash(x, 50, z) < (Math.hypot(x, z) < 27 ? 0.985 : 0.75)) continue;
			int y = ground(x, z);
			if (!level.getBlockState(Stage.LOBBY.offset(x, y, z)).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) continue;
			// Flowers of one kind stand together.
			String plant = noise(x * 0.25, 51, z * 0.25) > 0.1 ? FLOWERS[5 + (int) (Math.clamp(noise(x * 0.09, 52, z * 0.09) * 0.7 + 0.5, 0, 0.999) * 7)] : pick(FLOWERS, x, 53, z);
			grow(x, y + 1, z, plant);
		}
	}

	/** Small islands all around, too far away to jump to. */
	private void neighbours() {
		int[][] places = {{-58, -8, -22, 7}, {56, -4, -30, 8}, {60, 10, 14, 6}, {-56, 6, 26, 8}, {12, -10, 62, 9}, {-20, 12, -62, 7}, {34, 18, -60, 6}, {-34, 20, 62, 5}};
		for (int i = 0; i < places.length; i++) {
			int[] a = places[i];
			for (int x = -a[3] - 2; x <= a[3] + 2; x++) for (int z = -a[3] - 2; z <= a[3] + 2; z++) {
				double d = Math.hypot(x, z) / (a[3] * (1 + 0.25 * noise((a[0] + x) * 0.3, i, (a[2] + z) * 0.3)));
				if (d >= 1) continue;
				int depth = 1 + (int) (Math.pow(1 - d, 0.8) * a[3] * 1.6 * (0.8 + 0.4 * noise(x * 0.5, 60 + i, z * 0.5)));
				for (int k = 0; k <= depth; k++) p.set(a[0] + x, a[1] - k, a[2] + z, k == 0 ? "grass_block" : k < 3 ? "dirt" : pick(ROCK, x, k, z));
				if (hash(x, 61 + i, z) > 0.7) p.set(a[0] + x, a[1] + 1, a[2] + z, pick(FLOWERS, x, 62 + i, z));
			}
			String wood = i % 3 == 0 ? "cherry" : i % 3 == 1 ? "oak" : "birch";
			for (int k = 1; k <= 5; k++) p.set(a[0], a[1] + k, a[2], wood + "_log");
			crown(a[0], a[1] + 6, a[2], a[3] * 0.5, wood + "_leaves");
			if (i % 2 == 0) for (int x = a[0]; x < a[0] + 2; x++) {
				int z = a[2];
				while (!p.air(x, a[1], z)) {
					if (z > a[2] + 1) p.still(x, a[1], z, "water");
					if (z > a[2] + 1 && !p.air(x, a[1] + 1, z)) p.set(x, a[1] + 1, z, "air");
					z++;
				}
				fall(x, a[1], z, 20);
			}
		}
	}

	private void balloon(int x, int y, int z, String one, String two) {
		for (int dy = -8; dy <= 6; dy++) {
			double r = dy < 0 ? 6 * Math.cos(-dy / 8.0 * 1.25) : 6 * Math.sqrt(Math.max(0, 1 - dy * dy / 40.0));
			for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
				double d = Math.hypot(dx, dz);
				if (d > r || d < r - 1.5 && dy < 5) continue;
				double part = (Math.atan2(dx, dz) / Math.PI + 1) * 6;
				p.set(x + dx, y + 12 + dy, z + dz, ((int) part & 1) == 0 ? one + "_wool" : two + "_wool");
			}
		}
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			p.set(x + dx, y, z + dz, "spruce_planks");
			if (dx != 0 || dz != 0) p.set(x + dx, y + 1, z + dz, "spruce_slab[type=bottom]");
			if (dx != 0 && dz != 0) p.box(x + dx, y + 2, z + dz, x + dx, y + 4, z + dz, "iron_chain[axis=y]");
		}
		p.set(x, y + 1, z, "shroomlight");
	}

	// ------------------------------------------------------------------ parkour

	private void course() {
		for (long at : free) {
			var pos = net.minecraft.core.BlockPos.of(at);
			if (pos.getY() > 0 && !p.air(pos.getX(), pos.getY(), pos.getZ())) p.set(pos.getX(), pos.getY(), pos.getZ(), "air");
		}
		for (int i = 0; i < Course.STEPS.size(); i++) {
			Course.Step s = Course.STEPS.get(i);
			int x = s.x(), y = s.y(), z = s.z();
			switch (s.shape()) {
				case PAD -> pad(s);
				case WIDE -> {
					// Little islands, so that it begins as harmless as it looks.
					p.box(x - 1, y, z - 1, x + 1, y, z + 1, "grass_block");
					p.box(x - 1, y - 1, z, x + 1, y - 1, z, "dirt");
					p.box(x, y - 1, z - 1, x, y - 1, z + 1, "dirt");
					p.set(x, y - 2, z, "stone");
					p.set(x, y, z, "verdant_froglight");
				}
				case DOUBLE -> {
					p.box(x, y, z, x + 1, y, z + 1, i % 2 == 0 ? "bamboo_mosaic" : "waxed_cut_copper");
					p.set(x + i / 2 % 2, y, z + i % 2, LIGHT);
				}
				case BLOCK -> {
					if (s.stage() == 2) {
						p.set(x, y, z, i % 2 == 0 ? "shroomlight" : "orange_glazed_terracotta");
						p.set(x, y - 1, z, "lantern[hanging=true]");
					} else if (s.stage() == 3) {
						p.set(x, y, z, "red_nether_bricks");
						p.set(x, y - 1, z, "soul_lantern[hanging=true]");
					} else {
						p.set(x, y, z, i % 3 == 0 ? "crying_obsidian" : "amethyst_block");
						p.set(x, y - 1, z, "amethyst_cluster[facing=down]");
					}
				}
				case SLAB -> p.set(x, y, z, "waxed_cut_copper_slab[type=bottom]");
				case WALL -> p.set(x, y, z, s.stage() == 3 ? "red_nether_brick_wall" : "polished_blackstone_wall");
				case FENCE -> p.set(x, y, z, "crimson_fence");
				case ROD -> p.set(x, y, z, "end_rod[facing=up]");
			}
		}
	}

	/** Start, checkpoints and finish in the colour of the stage that begins there. */
	private void pad(Course.Step s) {
		boolean finish = s.stage() == Course.STAGES;
		String color = finish ? "" : STAGES[s.stage()];
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
			boolean edge = Math.max(Math.abs(dx), Math.abs(dz)) == 2;
			p.set(s.x() + dx, s.y(), s.z() + dz, edge ? finish ? GOLD : color + "_concrete" : finish ? "diamond_block" : QUARTZ);
			if (s.stage() > 0 && !edge) p.set(s.x() + dx, s.y() - 1, s.z() + dz, finish ? "gold_block" : color + "_terracotta");
		}
		p.set(s.x(), s.y(), s.z(), "sea_lantern");
		if (s.stage() > 0) p.set(s.x(), s.y() - 2, s.z(), "sea_lantern");
	}
}
