package dev.lockout.mole;

import static dev.lockout.mole.Town.DEEP;
import static dev.lockout.mole.Town.SKY;

/** Paints the crater, the town in it, the mine below and the airship above. */
final class Builder {
	private static final String ROCK = "stone*4 andesite*2 tuff*1.4 cobblestone*0.6", DEEP_ROCK = "deepslate*3 tuff*2 stone*1.5 cobbled_deepslate*0.7";
	private static final String GRASS = "grass_block*6 podzol*1 coarse_dirt*0.7 moss_block*1.2", ROAD = "gravel*2 packed_mud*2 coarse_dirt*1.2 cobblestone*0.8 dirt_path*1.6";
	private static final String BRICK = "stone_bricks*4 cracked_stone_bricks*1 mossy_stone_bricks*0.7 andesite*0.6";
	private static final String CAVE_FLOOR = "tuff*2 cobbled_deepslate*2 gravel*1.4 packed_mud*1.2 deepslate";

	private final Canvas c = new Canvas(1313);

	static Canvas paint() {
		Builder b = new Builder();
		b.land();
		b.mine();
		b.roads();
		b.hall();
		b.engine();
		b.smithy();
		b.storage();
		b.tower();
		b.houses();
		b.chapel();
		b.farm();
		b.lake();
		b.range();
		b.plaza();
		b.adit();
		Dressing more = new Dressing(b.c);
		more.below();
		b.holes();
		more.above();
		b.trees();
		b.airship();
		return b.c;
	}

	// ------------------------------------------------------------------ ground

	/** 1 on the edge of the flat ground, more further out. */
	private double edge(int x, int z) {
		double e = Math.pow(Math.pow(Math.abs(x) / 59.0, 4) + Math.pow(Math.abs(z) / 51.0, 4), 0.25);
		return e + 0.05 * c.noise(x * 0.09, 1, z * 0.09) + 0.02 * c.noise(x * 0.3, 2, z * 0.3);
	}

	private int height(int x, int z) {
		double e = edge(x, z);
		if (e < 1) return 0;
		double peak = 25 + 9 * c.noise(x * 0.045, 3, z * 0.045) + 3 * c.noise(x * 0.16, 4, z * 0.16);
		if (e < 1.22) {
			double t = (e - 1) / 0.22;
			// Steep with ledges.
			t = Math.floor(t * 4 + 0.35 * c.noise(x * 0.2, 6, z * 0.2)) / 4 * 0.45 + t * 0.55;
			return (int) Math.round(peak * Math.min(1, Math.pow(t, 0.62)));
		}
		return (int) Math.round(peak - Math.pow(e - 1.22, 1.15) * 135);
	}

	private void land() {
		for (int x = -Canvas.REACH; x < Canvas.REACH; x++) for (int z = -Canvas.REACH; z < Canvas.REACH; z++) {
			int h = height(x, z);
			double e = edge(x, z);
			int low = e < 1.2 ? -30 : h - 9;
			for (int y = Math.max(Canvas.LOW, low); y < h; y++) {
				int depth = h - 1 - y;
				boolean steep = e >= 1 && e < 1.2;
				String block = y < -8 ? DEEP_ROCK : depth == 0 && (!steep || c.noise(x * 0.2, 8, z * 0.2) > 0) ? h > 27 ? "snow_block*2 stone" : GRASS : depth < 3 && !steep ? "dirt*3 coarse_dirt" : (y + (int) (3 * c.noise(x * 0.05, 7, z * 0.05))) % 9 == 0 ? "tuff*2 deepslate" : ROCK;
				c.set(x, y, z, block);
			}
			if (e > 0.99 && e < 1.15 && h > 2 && c.hash(x, h, z) < 0.05) c.set(x, h, z, "moss_carpet");
		}
	}

	private void roads() {
		Canvas.Column road = (x, z) -> {
			if (c.air(x, 0, z)) c.swap(x, -1, z, ROAD);
		};
		c.way(2.1, road, 0, 8, 0, -20);
		c.way(2.1, road, 0, 0, 26, -3);
		c.way(1.9, road, 14, -4, 23, -10, 23, -20, 27, -23);
		c.way(1.9, road, 28, -21, 45, -16, 45, -15);
		c.way(2.1, road, 6, 2, 22, 10, 36, 10, 49, 12);
		c.way(1.8, road, 30, 10, 30, 16);
		c.way(1.8, road, 36, 7, 36, 11);
		c.way(2.1, road, 0, 0, -16, 9, -34, 11, -34, 24, -46, 22);
		c.way(1.7, road, -34, 24, -34, 31, -33, 31);
		c.way(1.9, road, 0, 0, -20, -5, -39, -3);
		c.way(1.9, road, -20, -5, -24, -14, -27, -22, -30, -29);
		c.way(1.8, road, -2, 6, -7, 18, -5, 28);
		c.way(1.7, road, 14, 6, 17, 20, 21, 25);
	}

	// ------------------------------------------------------------------ below

	private void cave(double cx, double cz, double rx, double rz, int tall, String wall) {
		c.disc(cx, cz, rx * 1.3, rz * 1.3, (x, z) -> {
			double d = Math.hypot((x - cx) / rx, (z - cz) / rz) * (1 + 0.16 * c.noise(x * 0.2, 11, z * 0.2));
			if (d >= 1.12) return;
			int top = d >= 1 ? 0 : (int) Math.round(tall * Math.min(1, 1.5 * Math.pow(1 - d, 0.42)) + 1.3 * c.noise(x * 0.3, 12, z * 0.3));
			if (d < 1) top = Math.max(3, top);
			for (int k = -1; k <= tall + 2; k++) {
				if (c.air(x, DEEP + k, z)) continue;
				if (k >= 0 && k < top) c.set(x, DEEP + k, z, "air");
				else c.set(x, DEEP + k, z, k < 0 ? CAVE_FLOOR : wall);
			}
		});
	}

	/** A way through the rock with wooden supports. */
	private void tunnel(double width, double... points) {
		c.way(width, (x, z) -> {
			for (int k = 0; k < 4; k++) c.set(x, DEEP + k, z, "air");
			c.set(x, DEEP - 1, z, CAVE_FLOOR);
			c.swap(x, DEEP + 4, z, DEEP_ROCK);
		}, points);
	}

	private void support(int x, int z, boolean alongX, int half) {
		for (int s = -half; s <= half; s++) {
			int px = alongX ? x : x + s, pz = alongX ? z + s : z;
			c.set(px, DEEP + 3, pz, "stripped_spruce_log[axis=" + (alongX ? "z" : "x") + "]");
			if (Math.abs(s) == half) for (int k = 0; k < 3; k++) c.set(px, DEEP + k, pz, "spruce_fence");
		}
		c.set(x, DEEP + 2, z, "lantern[hanging=true]");
	}

	private void mine() {
		cave(8, -2, 15, 14, 11, "deepslate*3 tuff*2 calcite*0.3 cobbled_deepslate");
		cave(4, -33, 15, 9, 6, "deepslate*3 tuff*2 cobbled_deepslate*0.6");
		cave(34, 14, 11, 8, 6, "deepslate*3 tuff cobbled_deepslate");
		cave(-34, -8, 11, 11, 9, "smooth_basalt*2 calcite*2 amethyst_block*2.4 budding_amethyst*0.6");
		cave(-2, 26, 10, 9, 6, "deepslate*2 tuff*2 mossy_cobblestone prismarine*0.7");
		tunnel(1.9, 7, -15, 7, -26);
		tunnel(1.9, 20, 6, 26, 12);
		tunnel(1.9, -6, -3, -17, -4, -25, -7);
		tunnel(1.9, 3, 10, 0, 18);
		tunnel(1.7, -10, -33, -20, -30, -30, -17);
		tunnel(1.7, 7, 27, 20, 25, 27, 18);
		tunnel(1.7, -11, 25, -20, 21, -27, 21);
		tunnel(1.7, -29, 18, -31, 10, -33, 1);
		tunnel(1.6, 14, -12, 18, -14);
		int[][] supports = {{7, -21, 0, 2}, {7, -17, 0, 2}, {-14, -4, 1, 2}, {-20, -5, 1, 2}, {-25, -24, 1, 2}, {13, 26, 1, 2}, {20, 25, 1, 2}, {-18, 22, 1, 2}, {-31, 8, 0, 2}, {2, 14, 0, 2}, {23, 9, 1, 2}};
		for (int[] s : supports) support(s[0], s[1], s[2] == 1, s[3]);
		// The great cavern: pillars, crystals, rails and hanging lights.
		int[][] pillars = {{-1, -8}, {16, 2}, {4, 6}, {13, -10}};
		for (int[] p : pillars) {
			for (int k = 0; k < 12; k++) {
				c.box(p[0], DEEP + k, p[1], p[0] + 1, DEEP + k, p[1] + 1, "stripped_dark_oak_log");
				if (k % 4 == 1) c.walls(p[0] - 1, DEEP + k, p[1] - 1, p[0] + 2, DEEP + k, p[1] + 2, k == 1 ? "spruce_slab[type=bottom]" : "spruce_trapdoor[half=top]");
			}
			c.set(p[0] - 1, DEEP, p[1], "barrel[facing=up]");
			hang(p[0] + 2, DEEP + 9, p[1] - 1, 4, "lantern");
		}
		for (int i = 0; i < 26; i++) {
			int x = -6 + (int) (c.hash(i, 1, 0) * 28), z = -15 + (int) (c.hash(i, 2, 0) * 26);
			if (c.air(x, DEEP, z) && !c.air(x, DEEP - 1, z) && near(x, z)) crystal(x, DEEP, z, 1 + (int) (c.hash(i, 3, 0) * 3), i % 3 == 0 ? "amethyst_block" : i % 3 == 1 ? "light_blue_stained_glass" : "glow_lichen");
		}
		for (int x = -4; x <= 22; x++) if (c.air(x, DEEP, -2)) c.set(x, DEEP, -2, "rail[shape=east_west]");
		c.set(20, DEEP, -2, "air");
		for (int i = 0; i < 9; i++) {
			int x = -44 + (int) (c.hash(i, 5, 1) * 20), z = -17 + (int) (c.hash(i, 6, 1) * 18);
			if (c.air(x, DEEP, z) && Math.hypot(x + 34, z + 8) > 5) {
				crystal(x, DEEP, z, 2 + i % 4, "amethyst_block");
				c.add(x + 1, DEEP, z, "amethyst_cluster[facing=up]");
			}
		}
		for (int[] g : new int[][] {{-38, -14}, {-28, -2}, {-31, -14}, {-41, -8}}) c.set(g[0], DEEP - 1, g[1], "shroomlight");
		for (int[] d : Town.DIGS) {
			c.box(d[0] - 1, d[1], d[2] - 1, d[0] + 1, d[1], d[2] + 1, "sand*2 gravel*2 sandstone");
			for (int k = 0; k < 4; k++) c.set(d[0], d[1] + 1 + k, d[2], "air");
			c.set(d[0], d[1], d[2], "gravel");
		}
		for (int[] l : new int[][] {{-34, -8}, {-8, -33}, {4, -37}, {14, -31}, {-4, -28}, {30, 11}, {40, 16}, {34, 19}, {-6, 22}, {2, 30}, {18, -7}, {8, -2}, {-2, 3}}) {
			int y = DEEP;
			while (c.air(l[0], y, l[1]) && y < DEEP + 13) y++;
			hang(l[0], y - 1, l[1], Math.max(1, y - DEEP - 4), "lantern");
		}
		pumps();
		station();
		veins(4, -33, 21, 13, 0.16, "deepslate_iron_ore", "raw_iron_block");
		veins(34, 14, 16, 12, 0.17, "deepslate_coal_ore", "coal_block");
		for (int i = 0; i < 4; i++) veins(8, -2, 21, 20, 0.47, new String[] {"deepslate_gold_ore", "deepslate_redstone_ore[lit=true]", "deepslate_lapis_ore", "deepslate_diamond_ore"}[i], i == 0 ? "raw_gold_block" : "");
		veins(4, -33, 21, 13, 0.44, "deepslate_copper_ore", "raw_copper_block");
		drips(8, -2, 14, 13);
		drips(4, -33, 13, 8);
		drips(34, 14, 10, 7);
	}

	/** Ore the way it grows: whole patches where the rock is open, at a height that hands can reach and a little above. */
	private void veins(int cx, int cz, int rx, int rz, double rare, String ore, String heart) {
		int seed = 20 + Math.floorMod(ore.hashCode(), 97) * 31;
		for (int x = cx - rx; x <= cx + rx; x++) for (int z = cz - rz; z <= cz + rz; z++) for (int y = DEEP; y < DEEP + 7; y++) {
			if (!c.is(x, y, z, "deepslate", "tuff", "cobbled_deepslate")) continue;
			double rich = c.noise(x * 0.31, y * 0.36 + seed, z * 0.31);
			if (rich < rare || !open(x, y, z)) continue;
			c.set(x, y, z, !heart.isEmpty() && rich > rare + 0.3 ? heart : ore);
		}
	}

	private boolean open(int x, int y, int z) {
		return c.air(x + 1, y, z) || c.air(x - 1, y, z) || c.air(x, y, z + 1) || c.air(x, y, z - 1);
	}

	/** Stone that has been dripping since long before the miners came. */
	private void drips(int cx, int cz, int rx, int rz) {
		for (int i = 0; i < rx * rz / 4; i++) {
			int x = cx - rx + (int) (c.hash(i, 21, cx) * rx * 2), z = cz - rz + (int) (c.hash(i, 22, cz) * rz * 2), y = DEEP + 3;
			if (!c.air(x, y, z)) continue;
			while (c.air(x, y, z) && y < DEEP + 14) y++;
			if (!c.is(x, y, z, "deepslate", "tuff", "cobbled_deepslate", "calcite") || y < DEEP + 5) continue;
			int length = Math.min(y - DEEP - 3, 1 + (int) (c.hash(i, 23, cx) * 3.6));
			c.set(x, y, z, "dripstone_block");
			for (int k = 1; k <= length; k++) c.set(x, y - k, z, "pointed_dripstone[vertical_direction=down,thickness=" + (k == length ? "tip" : k == length - 1 ? "frustum" : "middle") + "]");
		}
	}

	private boolean near(int x, int z) {
		int walls = 0;
		for (int[] d : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) if (!c.air(x + d[0], DEEP, z + d[1])) walls++;
		return walls > 0;
	}

	private void crystal(int x, int y, int z, int tall, String block) {
		if (block.equals("glow_lichen")) {
			c.set(x, y - 1, z, "shroomlight");
			return;
		}
		for (int k = 0; k < tall; k++) c.set(x, y + k, z, block);
		c.add(x, y + tall, z, "amethyst_cluster[facing=up]");
	}

	private void hang(int x, int y, int z, int chain, String light) {
		for (int k = 0; k < chain; k++) c.add(x, y - k, z, "iron_chain");
		c.set(x, y - chain, z, light + "[hanging=true]");
	}

	private void pumps() {
		for (int[] v : Town.VALVES) {
			int side = v[0] < -5 ? -1 : v[0] > 3 ? 1 : 0, back = side == 0 ? 1 : 0;
			// A pump against the wall with a wheel in front.
			int px = v[0] + side, pz = v[2] + back;
			c.box(px - 1 + Math.abs(side), DEEP, pz - 1 + back, px + 1 - Math.abs(side), DEEP + 2, pz + 1 - back, "waxed_exposed_copper");
			c.set(px, DEEP + 1, pz, "waxed_copper_block");
			for (int k = 3; k < 7; k++) c.set(px, DEEP + k, pz, "waxed_weathered_copper");
			c.set(v[0], v[1], v[2], "lever[face=wall,facing=" + (side < 0 ? "east" : side > 0 ? "west" : "north") + "]");
			c.set(v[0], DEEP, v[2], "air");
		}
		c.disc(-2, 25, 3.2, 2.6, (x, z) -> {
			c.set(x, DEEP - 1, z, "water");
			c.set(x, DEEP - 2, z, "prismarine*2 sea_lantern*0.7");
		});
		for (int x = -4; x <= 0; x++) c.set(x, DEEP - 1, 25, "waxed_copper_grate");
	}

	private void station() {
		int z = Town.RAIL_Z;
		for (int x = Town.RAIL_FROM - 1; x <= Town.RAIL_TO + 1; x++) {
			for (int dz = -1; dz <= 1; dz++) {
				c.set(x, DEEP - 1, z + dz, dz == 0 ? "gravel" : "spruce_planks*2 gravel");
				for (int k = 0; k < 3; k++) c.set(x, DEEP + k, z + dz, "air");
			}
		}
		for (int x = Town.RAIL_FROM; x <= Town.RAIL_TO; x++) c.set(x, DEEP, z, x <= Town.RAIL_FROM + 3 ? "powered_rail[shape=east_west]" : "rail[shape=east_west]");
		c.set(Town.RAIL_FROM - 1, DEEP, z, "spruce_log");
		c.set(Town.RAIL_TO + 1, DEEP, z, "hay_block");
		int[] l = Town.RAIL_LEVER;
		c.set(l[0], l[1] - 1, l[2], "polished_blackstone");
		c.set(l[0], l[1], l[2], "lever[face=floor,facing=north]");
		c.set(l[0] + 1, l[1], l[2], "air");
		c.box(30, DEEP, 20, 32, DEEP + 1, 20, "barrel[facing=north]");
	}

	private void adit() {
		// The great stairs from the street down into the station.
		int z0 = 10, z1 = 12;
		for (int i = 0; i <= 18; i++) {
			int x = 48 - i, y = -1 - i;
			for (int z = z0 - 1; z <= z1 + 1; z++) {
				boolean side = z < z0 || z > z1;
				for (int k = 0; k < 6; k++) if (y + k < 0 || i < 7) c.set(x, y + k, z, side && y + k < 0 ? BRICK : "air");
				if (!side) {
					c.set(x, y, z, "deepslate_brick_stairs[facing=east]");
					c.set(x, y - 1, z, BRICK);
				}
				if (y + 5 < -1) c.swap(x, y + 5, z, "spruce_planks*3 dark_oak_planks");
			}
			if (i % 5 == 3) {
				c.set(x, y + 3, z0 - 1, BRICK);
				c.set(x, y + 3, z0, "wall_torch[facing=south]");
			}
		}
		for (int x = 41; x <= 48; x++) for (int z : new int[] {z0 - 1, z1 + 1}) {
			c.set(x, -1, z, BRICK);
			c.set(x, 0, z, "stone_brick_wall");
		}
		for (int z = z0 - 1; z <= z1 + 1; z++) c.set(40, 0, z, "stone_brick_wall");
		// Frame of beams with the sign of the miners.
		for (int z : new int[] {z0 - 1, z1 + 1}) for (int k = 0; k < 5; k++) for (int x : new int[] {41, 48}) c.set(x, k, z, "stripped_dark_oak_log");
		for (int x = 40; x <= 49; x++) {
			for (int z = z0 - 2; z <= z1 + 2; z++) c.set(x, 5, z, "spruce_slab[type=bottom]");
			c.set(x, 6, 11, "spruce_slab[type=bottom]");
			c.set(x, 5, 11, "spruce_planks");
			c.set(x, 5, 10, "spruce_planks");
			c.set(x, 5, 12, "spruce_planks");
		}
		hang(48, 4, 11, 0, "lantern");
		hang(43, 4, 11, 1, "lantern");
		for (int k = 0; k < 4; k++) for (int z = z0; z <= z1; z++) for (int x = 24; x <= 30; x++) c.set(x, DEEP + k, z, "air");
	}

	/** Stairs that wind down in a square of five by five, open from the street to the mine. */
	private void spiral(int cx, int cz, String wall) {
		int[][] ring = new int[16][];
		String[] faces = new String[16];
		for (int i = 0; i < 4; i++) {
			ring[i] = new int[] {-2 + i, -2};
			faces[i] = "west";
			ring[4 + i] = new int[] {2, -2 + i};
			faces[4 + i] = "north";
			ring[8 + i] = new int[] {2 - i, 2};
			faces[8 + i] = "east";
			ring[12 + i] = new int[] {-2, 2 - i};
			faces[12 + i] = "south";
		}
		for (int y = DEEP; y < 0; y++) {
			c.walls(cx - 3, y, cz - 3, cx + 3, y, cz + 3, wall);
			c.box(cx - 2, y, cz - 2, cx + 2, y, cz + 2, "air");
			c.set(cx, y, cz, y % 6 == 0 ? "shroomlight" : "stripped_dark_oak_log");
			for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) c.set(cx + d[0], y, cz + d[1], "dark_oak_fence");
		}
		for (int i = 0; i < 18; i++) {
			int[] at = ring[i % 16];
			boolean corner = i % 4 == 0;
			c.set(cx + at[0], -1 - i, cz + at[1], corner && i > 0 ? "spruce_slab[type=top]" : "spruce_stairs[facing=" + faces[i % 16] + "]");
		}
		c.box(cx - 2, DEEP - 1, cz - 2, cx + 2, DEEP - 1, cz + 2, "deepslate_tiles");
	}

	// ------------------------------------------------------------------ houses

	/** Walls with beams, a roof along the longer side and nothing inside. */
	private void house(int x0, int z0, int x1, int z1, int tall, String wall, String beam, String roof, String floor) {
		c.box(x0, -1, z0, x1, -1, z1, floor);
		c.box(x0 + 1, 0, z0 + 1, x1 - 1, tall + 12, z1 - 1, "air");
		c.walls(x0, 0, z0, x1, 0, z1, BRICK);
		c.walls(x0, 1, z0, x1, tall, z1, wall);
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
			if (!ex && !ez) continue;
			boolean post = ex && ez || ez && (x - x0) % 5 == 0 && x1 - x > 2 || ex && (z - z0) % 5 == 0 && z1 - z > 2;
			if (post) for (int k = 0; k <= tall; k++) c.set(x, k, z, beam);
			else c.set(x, tall, z, beam.endsWith("_log") ? beam + "[axis=" + (ez ? "x" : "z") + "]" : beam);
		}
		roof(x0, z0, x1, z1, tall + 1, wall, roof);
	}

	private void roof(int x0, int z0, int x1, int z1, int y, String wall, String roof) {
		String full = roof.endsWith("tile") ? roof + "s" : roof + "_planks";
		boolean along = x1 - x0 >= z1 - z0;
		int half = ((along ? z1 - z0 : x1 - x0) + 2) / 2;
		for (int i = 0; i <= half; i++) {
			int a = (along ? z0 : x0) - 1 + i, b = (along ? z1 : x1) + 1 - i, k = y + i - 1;
			for (int s = (along ? x0 : z0) - 1; s <= (along ? x1 : z1) + 1; s++) {
				boolean rim = s == (along ? x0 : z0) - 1 || s == (along ? x1 : z1) + 1;
				if (a < b) {
					cell(along, s, k, a, roof + "_stairs[facing=" + (along ? "south" : "east") + "]");
					cell(along, s, k, b, roof + "_stairs[facing=" + (along ? "north" : "west") + "]");
					if (i > 0 && !rim) {
						cell(along, s, k - 1, a, full);
						cell(along, s, k - 1, b, full);
					}
				} else if (a == b) cell(along, s, k, a, roof + "_slab[type=bottom]");
				if ((s == (along ? x0 : z0) || s == (along ? x1 : z1)) && i > 0) for (int q = a + 1; q < b; q++) cell(along, s, k, q, wall);
			}
		}
	}

	private void cell(boolean along, int s, int y, int q, String block) {
		c.set(along ? s : q, y, along ? q : s, block);
	}

	private void window(int x, int y, int z, int w, int h, boolean alongX) {
		for (int i = 0; i < w; i++) for (int k = 0; k < h; k++) c.set(alongX ? x + i : x, y + k, alongX ? z : z + i, "glass_pane");
	}

	private void gate(int x0, int z0, int x1, int z1, int tall) {
		c.box(x0, 0, z0, x1, tall - 1, z1, "air");
	}

	private void light(int x, int z) {
		c.set(x, 0, z, "polished_andesite");
		c.set(x, 1, z, "dark_oak_fence");
		c.set(x, 2, z, "dark_oak_fence");
		c.set(x, 3, z, "lantern");
	}

	private void chimney(int x, int z, int from, int to) {
		c.box(x, from, z, x + 1, to, z + 1, "bricks*3 cracked_stone_bricks");
		c.set(x, to + 1, z, "campfire[lit=true,signal_fire=true]");
		c.set(x + 1, to + 1, z + 1, "brick_wall");
	}

	private void hall() {
		house(-10, -38, 10, -20, 7, "white_terracotta*3 calcite", "stripped_dark_oak_log", "dark_oak", "dark_oak_planks*3 spruce_planks");
		c.box(-9, 6, -37, 9, 6, -21, "air");
		gate(-1, -20, 1, -20, 4);
		for (int x : new int[] {-8, -5, 4, 7}) window(x, 2, -20, 2, 3, true);
		for (int z : new int[] {-35, -31, -27, -24}) {
			window(-10, 2, z, 2, 3, false);
			window(10, 2, z, 2, 3, false);
		}
		// The round table has a hole in the middle. What is in there is nobody's business.
		int tx = Town.TABLE[0], tz = Town.TABLE[2];
		c.disc(tx, tz, 8, 7.6, (x, z) -> {
			double d = Math.hypot(x - tx, z - tz);
			if (d < 7.6) c.set(x, -1, z, d > 6.9 ? "polished_andesite" : d > 3.6 ? "dark_oak_planks" : "polished_deepslate");
			if (d >= 2.4 && d < 3.7) c.set(x, 0, z, "dark_oak_slab[type=top]");
		});
		c.disc(tx, tz, 3.4, 3.4, (x, z) -> {
			boolean open = Math.hypot(x - tx, z - tz) < 2.4;
			for (int k = -11; k < 0; k++) {
				if (open) c.set(x, k, z, k == -11 ? "magma_block" : k == -10 ? "lava" : k == -1 ? "iron_trapdoor[half=top]" : "air");
				else c.set(x, k, z, k == -1 ? "polished_deepslate" : "deepslate_bricks*3 cracked_deepslate_bricks");
			}
		});
		for (int i = 0; i < 12; i++) {
			double a = Math.PI * 2 * i / 12;
			int x = (int) Math.round(tx + Math.sin(a) * 7.4), z = (int) Math.round(tz + Math.cos(a) * 7);
			if (i % 3 == 1) c.set(x, 0, z, "dark_oak_fence");
			if (i % 3 == 1) c.set(x, 1, z, "lantern");
		}
		c.set(tx, 7, tz, "air");
		for (int[] d : new int[][] {{0, 0}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}}) hang(tx + d[0], 11 - Math.abs(d[0] + d[1]), tz + d[1], d[0] + d[1] == 0 ? 4 : 3, "lantern");
		for (int x = -9; x <= 9; x++) c.set(x, 7, tz, "stripped_dark_oak_log[axis=x]");
		// The hearth hides the way down.
		spiral(7, -35, "deepslate_bricks*3 cracked_deepslate_bricks");
		c.box(4, -1, -38, 10, -1, -32, "deepslate_tiles");
		c.box(5, -1, -37, 9, -1, -33, "air");
		c.set(7, -1, -35, "stripped_dark_oak_log");
		for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) c.set(7 + d[0], -1, -35 + d[1], "spruce_slab[type=top]");
		c.set(5, -1, -37, "spruce_stairs[facing=west]");
		c.walls(5, 0, -37, 9, 4, -32, "bookshelf*4 dark_oak_planks");
		c.box(5, 0, -32, 9, 4, -32, "bookshelf*4 dark_oak_planks");
		c.box(6, 0, -37, 9, 3, -33, "air");
		c.set(8, 3, -33, "lantern[hanging=true]");
		c.box(5, 5, -37, 9, 5, -32, "dark_oak_slab[type=bottom]");
		int[] b = Town.BOOK_HALL;
		c.set(b[0], 0, b[2], "dark_oak_planks");
		c.set(b[0], 1, b[2], "chiseled_bookshelf[facing=west,slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]");
		// Chimney corner and paintings of the founders.
		c.box(-9, 0, -37, -7, 3, -37, "bricks");
		c.set(-8, 0, -37, "campfire[facing=south]");
		c.set(-8, 1, -37, "air");
		c.box(-9, 0, -24, -9, 0, -22, "barrel[facing=east]");
		c.set(-9, 1, -23, "lantern");
		for (int x : new int[] {-3, 3}) light(x, -18);
	}

	private void engine() {
		house(26, -12, 46, 6, 8, "bricks*4 granite", "waxed_weathered_copper", "deepslate_tile", "polished_andesite*2 smooth_stone");
		gate(26, -4, 26, -2, 4);
		gate(35, 6, 37, 6, 4);
		for (int z : new int[] {-10, 2}) window(26, 2, z, 3, 3, false);
		for (int x : new int[] {28, 31}) window(x, 2, 6, 2, 3, true);
		for (int z : new int[] {-9, 1}) window(46, 4, z, 3, 3, false);
		// The boiler: a great copper drum on its side with a fire below.
		for (int z = -9; z <= 3; z++) for (int x = 41; x <= 45; x++) for (int y = 1; y <= 6; y++) {
			double d = Math.hypot(x - 43.4, y - 3.6);
			if (d < 2.7) c.set(x, y, z, z % 4 == 0 ? "waxed_cut_copper" : "waxed_copper_block*3 waxed_exposed_copper");
		}
		c.box(42, 0, -9, 45, 0, 3, "bricks*2 blackstone");
		int[] b = Town.BOILER;
		c.box(41, 0, b[2] - 1, 45, 2, b[2] + 1, "blackstone*2 polished_blackstone_bricks");
		c.set(41, 1, b[2], "blast_furnace[facing=west,lit=true]");
		c.set(41, 0, b[2], "magma_block");
		for (int y = 6; y <= 24; y++) c.walls(43, y, -4, 45, y, -2, "bricks*4 cracked_stone_bricks");
		c.box(44, 6, -3, 44, 24, -3, "air");
		c.set(44, 23, -3, "campfire[signal_fire=true]");
		// Pipes along the north wall.
		for (int x = 28; x <= 42; x++) for (int y : new int[] {1, 3}) c.set(x, y, -10, "waxed_oxidized_copper");
		for (int[] p : Town.PIPES) c.set(p[0], p[1], p[2], "waxed_oxidized_copper");
		for (int x : new int[] {28, 34, 39}) c.box(x, 0, -10, x, 6, -10, "waxed_weathered_cut_copper");
		// Generator with a turning wheel (the wheel itself is drawn by the client).
		c.box(32, 0, -5, 38, 0, 0, "polished_deepslate");
		c.box(33, 1, -4, 37, 2, -1, "iron_block*2 waxed_copper_block");
		c.box(34, 3, -3, 36, 3, -2, "waxed_copper_bulb[lit=true]");
		for (int x : new int[] {32, 38}) for (int z : new int[] {-5, 0}) c.set(x, 1, z, "lightning_rod[facing=up]");
		// Fuse line on the floor.
		int fx = Town.FUSE_FROM[0];
		c.set(fx, 0, Town.FUSE_FROM[2], "redstone_block");
		for (int z = Town.FUSE_TO[2] + 1; z < Town.FUSE_FROM[2]; z++) c.set(fx, 0, z, "redstone_wire[north=side,south=side,power=" + Math.max(1, 15 - (Town.FUSE_FROM[2] - 1 - z)) + "]");
		c.set(fx, 0, Town.FUSE_TO[2], "redstone_lamp[lit=true]");
		c.set(fx, 1, Town.FUSE_TO[2], "redstone_lamp");
		c.set(fx, 0, Town.FUSE_FROM[2] + 1, "iron_block");
		// Switchboard.
		c.box(38, 0, 6, 44, 3, 6, "polished_blackstone");
		for (int[] s : Town.SWITCHES) {
			c.set(s[0], s[1], s[2], "lever[face=wall,facing=north,powered=true]");
			c.set(s[0], 2, 6, "waxed_copper_bulb[lit=true]");
		}
		int[] r = Town.RELIEF[0];
		c.box(r[0] - 1, 0, -11, r[0] + 1, 2, -11, "air");
		c.set(r[0], r[1], -10, "red_concrete");
		c.set(r[0], r[1], -9, "lever[face=wall,facing=south]");
		for (int x : new int[] {30, 37}) hang(x, 7, 2, 1, "lantern");
		for (int x : new int[] {30, 36}) hang(x, 7, -7, 1, "lantern");
		c.box(27, 0, -8, 27, 1, -7, "barrel[facing=east]");
		light(24, 0);
	}

	private void smithy() {
		house(22, 17, 42, 33, 6, "stone_bricks*3 cobblestone*2 andesite", "stripped_spruce_log", "spruce", "smooth_stone*2 andesite*2 cobblestone");
		gate(29, 17, 31, 17, 4);
		gate(22, 24, 22, 26, 4);
		for (int x : new int[] {24, 34, 38}) window(x, 2, 17, 2, 2, true);
		for (int x : new int[] {26, 32}) window(x, 2, 33, 3, 2, true);
		// Forge with an open fire.
		c.box(36, 0, 28, 41, 0, 32, "polished_blackstone_bricks");
		c.box(38, 1, 31, 41, 3, 32, "bricks*2 blackstone");
		int[] s = Town.SMELTER;
		c.box(s[0] - 1, 0, s[2], s[0] + 1, 2, s[2], "polished_blackstone_bricks");
		c.set(s[0], 1, s[2], "blast_furnace[facing=north,lit=true]");
		c.set(s[0] - 2, 1, 31, "lava_cauldron");
		c.box(39, 0, 29, 41, 0, 29, "polished_blackstone_brick_slab");
		c.box(36, 0, 28, 41, 0, 28, "air");
		c.box(36, 0, 29, 38, 0, 32, "polished_blackstone_bricks");
		chimney(40, 32, 4, 17);
		for (int[] a : new int[][] {{33, 25}, {27, 28}}) {
			c.set(a[0], 0, a[1], "anvil[facing=east]");
			c.set(a[0] + 1, 0, a[1] + 1, "smithing_table");
		}
		c.set(36, 0, 21, "stonecutter");
		c.set(38, 0, 21, "grindstone[face=floor]");
		c.box(40, 0, 19, 41, 1, 22, "raw_iron_block*2 iron_block raw_copper_block");
		c.set(33, 0, 19, "crafting_table");
		c.box(24, 0, 19, 24, 1, 20, "barrel[facing=east]");
		// Conveyor out of the mine.
		for (int x = 24; x <= 34; x++) c.set(x, 0, 23, x % 3 == 0 ? "polished_deepslate_slab" : "deepslate_tile_slab");
		int[] d = Town.DROPS[0];
		c.set(d[0], -1, d[2], "yellow_concrete");
		int[] r = Town.RELIEF[1];
		c.set(r[0] - 1, r[1], r[2], "red_concrete");
		c.set(r[0], r[1], r[2], "lever[face=wall,facing=east]");
		for (int[] l : new int[][] {{26, 21}, {33, 28}, {38, 24}}) hang(l[0], 6, l[1], 1, "lantern");
		light(28, 15);
	}

	private void storage() {
		house(20, -38, 36, -24, 6, "spruce_planks*3 dark_oak_planks", "stripped_dark_oak_log", "dark_oak", "spruce_planks*2 packed_mud");
		gate(26, -24, 28, -24, 4);
		gate(20, -32, 20, -30, 4);
		for (int x : new int[] {22, 31}) window(x, 2, -24, 3, 2, true);
		int[][] stacks = {{23, -36, 2}, {24, -36, 3}, {27, -36, 2}, {28, -35, 1}, {34, -34, 2}, {34, -33, 1}, {33, -26, 2}, {34, -27, 3}, {22, -27, 2}, {27, -30, 1}, {28, -30, 2}, {30, -31, 1}};
		for (int[] s : stacks) for (int k = 0; k < s[2]; k++) c.set(s[0], k, s[1], "barrel[facing=up]*2 composter chiseled_bookshelf barrel[facing=south]");
		c.box(30, 0, -37, 35, 0, -37, "spruce_slab[type=top]");
		int[] p = Town.CRATES;
		c.set(p[0], 0, p[2], "barrel[facing=south]");
		c.set(p[0], 1, p[2], "barrel[facing=south]");
		for (int[] w : new int[][] {{21, -37, 4}, {35, -37, 3}, {21, -25, 4}}) c.set(w[0], w[2], w[1], "cobweb");
		for (int[] l : new int[][] {{24, -31}, {31, -29}}) hang(l[0], 6, l[1], 1, "lantern");
		light(24, -22);
	}

	private void tower() {
		int cx = Town.CAGE[0], cz = Town.CAGE[2];
		spiral(cx, cz, "deepslate_bricks*3 deepslate_tiles");
		// One way out at the bottom, towards the cavern.
		c.box(cx - 3, DEEP, cz - 1, cx - 3, DEEP + 3, cz + 1, "air");
		c.box(cx - 4, -1, cz - 4, cx + 4, -1, cz + 4, "polished_andesite*2 smooth_stone");
		c.box(cx - 2, -1, cz - 2, cx + 2, -1, cz + 2, "air");
		c.box(cx - 1, -1, cz - 1, cx + 1, -1, cz + 1, "waxed_copper_grate");
		c.set(cx - 2, -1, cz - 2, "spruce_stairs[facing=west]");
		for (int k = 0; k < 24; k++) {
			double t = k / 24.0;
			int r = (int) Math.round(4 - 2.4 * t);
			for (int[] d : new int[][] {{-r, -r}, {r, -r}, {-r, r}, {r, r}}) c.set(cx + d[0], k, cz + d[1], "stripped_dark_oak_log");
			if (k % 6 == 5) c.walls(cx - r, k, cz - r, cx + r, k, cz + r, "stripped_spruce_log[axis=x]");
		}
		c.box(cx - 3, 24, cz - 2, cx + 3, 24, cz + 2, "spruce_planks");
		c.walls(cx - 3, 25, cz - 2, cx + 3, 25, cz + 2, "spruce_fence");
		for (int x : new int[] {cx - 3, cx + 3}) c.set(x, 26, cz - 2, "lantern");
		// The rope of the cage. Where the cage waits in the finale the grate is.
		for (int k = 6; k < 24; k++) c.add(cx, k, cz, "iron_chain");
		c.walls(cx - 4, 0, cz - 4, cx + 4, 0, cz + 4, "spruce_fence");
		c.box(cx - 4, 0, cz - 2, cx - 4, 0, cz, "air");
		c.box(cx - 1, 0, cz + 4, cx + 1, 0, cz + 4, "air");
		int[] f = Town.FANS[1];
		c.box(f[0], 0, f[2], f[0], 1, f[2], "iron_block");
		c.set(f[0], f[1], f[2] + 1, "lever[face=wall,facing=south]");
		c.set(f[0], 2, f[2], "lantern");
		// The second fan down in the grotto.
		int[] g = Town.FANS[0];
		c.box(g[0] - 1, DEEP, g[2] - 1, g[0] + 1, DEEP + 2, g[2] - 1, "waxed_copper_grate");
		c.box(g[0] - 1, DEEP, g[2], g[0] + 1, DEEP + 2, g[2] + 2, "air");
		c.set(g[0], g[1], g[2], "lever[face=wall,facing=south]");
	}

	private void bed(int x, int z, String color) {
		c.set(x, 0, z, color + "_bed[part=head,facing=north]");
		c.set(x, 0, z + 1, color + "_bed[part=foot,facing=north]");
	}

	private void mailbox(int[] at) {
		c.set(at[0], 0, at[2], "spruce_fence");
		c.set(at[0], at[1], at[2], "barrel[facing=up]");
	}

	private void houses() {
		// Bakery.
		house(-20, 12, -11, 21, 4, "white_terracotta*3 smooth_sandstone", "stripped_oak_log", "mangrove", "oak_planks");
		gate(-11, 16, -11, 16, 2);
		c.set(-11, 2, 16, "stripped_oak_log[axis=z]");
		window(-17, 1, 12, 3, 2, true);
		window(-20, 1, 15, 3, 2, false);
		c.box(-19, 0, 20, -16, 0, 20, "smooth_stone");
		c.set(-16, 0, 20, "smoker[facing=north,lit=true]");
		c.set(-15, 0, 20, "crafting_table");
		c.set(-13, 0, 20, "hay_block");
		c.set(-19, 0, 13, "cake");
		c.set(-14, 3, 16, "lantern[hanging=true]");
		c.set(-14, 4, 16, "stripped_oak_log[axis=x]");
		chimney(-19, 19, 1, 11);
		// Library with the post office in front.
		house(-32, 14, -23, 25, 5, "terracotta*2 packed_mud*2", "stripped_dark_oak_log", "spruce", "spruce_planks");
		gate(-28, 14, -28, 14, 2);
		window(-26, 1, 14, 2, 2, true);
		window(-31, 1, 14, 2, 2, true);
		window(-32, 1, 16, 2, 2, false);
		spiral(-28, 22, "stone_bricks*3 mossy_stone_bricks");
		c.box(-31, -1, 18, -24, -1, 24, "spruce_planks");
		c.box(-30, -1, 20, -26, -1, 24, "air");
		for (int[] d : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) c.set(-28 + d[0], -1, 22 + d[1], "spruce_slab[type=top]");
		c.set(-30, -1, 20, "spruce_stairs[facing=west]");
		c.box(-31, 0, 18, -24, 4, 18, "bookshelf*5 chiseled_bookshelf[facing=north]");
		c.box(-31, 0, 19, -24, 4, 24, "air");
		c.set(-28, 3, 24, "lantern[hanging=true]");
		c.set(-28, 4, 24, "spruce_planks");
		int[] b = Town.BOOK_LIBRARY;
		c.set(b[0], 0, b[2], "bookshelf");
		c.set(b[0], 1, b[2], "lectern[facing=north,has_book=true]");
		int[] p = Town.POST;
		c.set(p[0], 0, p[2], "spruce_planks");
		c.set(p[0], 1, p[2], "decorated_pot");
		c.set(p[0], 0, p[2] + 1, "barrel[facing=west]");
		int[] r = Town.RADIO;
		c.set(r[0], 0, r[2], "polished_blackstone");
		c.set(r[0], 1, r[2], "note_block[note=12]");
		c.set(r[0] - 1, 0, r[2], "jukebox");
		c.set(r[0] - 1, 1, r[2], "lightning_rod[facing=up]");
		c.set(-28, 4, 16, "lantern[hanging=true]");
		c.set(-28, 5, 16, "spruce_planks");
		// Weaver.
		house(-46, 10, -37, 19, 4, "light_blue_terracotta*2 white_terracotta*2", "stripped_spruce_log", "dark_oak", "spruce_planks*2 oak_planks");
		gate(-41, 19, -41, 19, 2);
		window(-37, 1, 13, 3, 2, false);
		window(-44, 1, 10, 3, 2, true);
		c.set(-45, 0, 18, "loom[facing=east]");
		c.set(-45, 0, 17, "loom[facing=east]");
		c.box(-45, 0, 11, -45, 1, 13, "red_wool blue_wool yellow_wool lime_wool");
		bed(-39, 12, "red");
		c.box(-43, 0, 14, -41, 0, 15, "cyan_carpet white_carpet");
		c.set(-42, 3, 15, "lantern[hanging=true]");
		c.set(-42, 4, 15, "spruce_planks");
		// Clinic.
		house(-45, 26, -35, 36, 4, "white_concrete*2 calcite*2", "stripped_birch_log", "deepslate_tile", "white_terracotta smooth_quartz");
		gate(-35, 30, -35, 30, 2);
		window(-42, 1, 26, 4, 2, true);
		window(-45, 1, 29, 3, 2, false);
		for (int x : new int[] {-44, -42, -40}) bed(x, 34, "white");
		int[] w = Town.BREWER;
		c.box(w[0] - 1, 0, w[2] + 1, w[0] + 1, 0, w[2] + 1, "smooth_quartz");
		c.set(w[0], 0, w[2], "smooth_quartz");
		c.set(w[0], 1, w[2], "brewing_stand[has_bottle_0=true,has_bottle_1=true]");
		c.set(w[0] - 1, 0, w[2], "water_cauldron[level=3]");
		c.set(-40, 3, 31, "lantern[hanging=true]");
		c.set(-40, 4, 31, "smooth_quartz");
		for (int[] m : Town.MAILBOXES) mailbox(m);
		light(-21, 10);
		light(-36, 21);
		light(-33, 28);
		light(-8, 14);
	}

	private void chapel() {
		house(-52, -9, -40, 3, 6, "stone_bricks*3 cobbled_deepslate mossy_stone_bricks", "polished_deepslate", "deepslate_tile", "polished_andesite*2 stone_bricks");
		gate(-40, -4, -40, -2, 3);
		for (int x : new int[] {-50, -47, -44}) {
			for (int z : new int[] {-9, 3}) for (int k = 2; k < 5; k++) c.set(x, k, z, k == 3 ? "yellow_stained_glass_pane" : "red_stained_glass_pane");
		}
		for (int k = 2; k < 6; k++) c.set(-52, k, -3, "blue_stained_glass_pane");
		c.box(-50, 0, -5, -50, 0, -1, "polished_deepslate");
		c.set(-50, 1, -3, "bell[attachment=floor,facing=east]");
		for (int[] k : Town.CANDLES) {
			c.set(k[0], 0, k[2], "chiseled_stone_bricks");
			c.set(k[0], 1, k[2], "white_candle[candles=3,lit=true]");
		}
		for (int x : new int[] {-46, -44, -42}) for (int z : new int[] {-7, -6, 0, 1}) if (x != -47) c.set(x, 0, z, "dark_oak_stairs[facing=east]");
		c.box(-47, -1, -4, -40, -1, -2, "red_wool");
		// Bell tower.
		for (int k = 7; k <= 17; k++) {
			c.walls(-44, k, -5, -40, k, -1, k < 12 || k == 17 ? "stone_bricks*3 cobbled_deepslate" : "air");
			for (int x : new int[] {-44, -40}) for (int z : new int[] {-5, -1}) c.set(x, k, z, "polished_deepslate");
		}
		c.set(-42, 15, -3, "bell[attachment=ceiling]");
		c.box(-43, 16, -4, -41, 16, -2, "deepslate_tiles");
		for (int i = 0; i < 4; i++) c.walls(-45 + i, 18 + i, -6 + i, -39 - i, 18 + i, 0 - i, "deepslate_tile_slab");
		c.set(-42, 22, -3, "lightning_rod[facing=up]");
		// Graves, one row of them free for whoever comes tonight.
		for (int i = 0; i < 6; i++) {
			int x = -38 + i * 2, z = 5;
			c.set(x, -1, z + 1, "coarse_dirt");
			c.set(x, 0, z, i % 2 == 0 ? "stone_brick_wall" : "cobblestone_wall");
			if (i % 3 == 0) c.set(x, 0, z + 1, "wither_rose");
		}
		light(-38, -6);
		light(-24, -8);
	}

	private void farm() {
		house(-36, -42, -24, -30, 5, "red_terracotta*3 bricks*0.6", "stripped_oak_log", "spruce", "coarse_dirt*2 packed_mud*2 hay_block*0.4");
		gate(-31, -30, -29, -30, 4);
		for (int x : new int[] {-34, -27}) window(x, 2, -30, 2, 2, true);
		c.box(-35, 0, -41, -33, 1, -39, "hay_block");
		c.set(-34, 2, -40, "hay_block");
		c.box(-28, 0, -41, -28, 0, -37, "spruce_fence");
		c.set(-26, 0, -36, "composter");
		hang(-30, 6, -36, 2, "lantern");
		int[] d = Town.DROPS[1];
		c.set(d[0], -1, d[2], "yellow_concrete");
		int[] f = Town.FIELD;
		for (int x = f[0]; x <= f[2]; x++) for (int z = f[1]; z <= f[3]; z++) {
			boolean water = (x - f[0]) % 6 == 3;
			c.set(x, -1, z, water ? "water" : "farmland[moisture=7]");
			c.set(x, -2, z, "dirt");
			c.set(x, 0, z, water ? "air" : "wheat[age=7]");
			if (water && (z - f[1]) % 4 == 2) {
				c.set(x, -1, z, "oak_planks");
				c.set(x, 0, z, "lantern");
			}
		}
		c.walls(f[0] - 1, 0, f[1] - 1, f[2] + 1, 0, f[3] + 1, "spruce_fence");
		c.box(f[2] + 1, 0, -22, f[2] + 1, 0, -20, "air");
		c.box(-39, 0, f[3] + 1, -37, 0, f[3] + 1, "air");
		// A scarecrow that has seen everything.
		c.set(-38, 0, -21, "oak_fence");
		c.set(-38, 1, -21, "hay_block");
		c.set(-38, 2, -21, "carved_pumpkin[facing=south]");
		c.set(-39, 1, -21, "oak_fence");
		c.set(-37, 1, -21, "oak_fence");
		int[] p = Town.PEN;
		c.walls(p[0], 0, p[1], p[2], 0, p[3], "oak_fence");
		c.set(p[2] - 4, 0, p[3], "oak_fence_gate[facing=south,open=false]");
		c.box(p[0] + 1, 0, p[1] + 1, p[0] + 2, 0, p[1] + 1, "hay_block");
		c.set(p[2] - 1, -1, p[1] + 1, "water");
		light(-37, -29);
		light(-26, -13);
	}

	private void lake() {
		c.disc(-4, 37, 16, 8.5, (x, z) -> {
			double d = Math.hypot((x + 4) / 16.0, (z - 37) / 8.5);
			int deep = (int) Math.round(1 + 3 * (1 - d));
			for (int k = 1; k <= deep; k++) c.set(x, -k, z, "water");
			c.set(x, -deep - 1, z, "sand*2 gravel clay");
			c.set(x, 0, z, d < 0.85 && c.hash(x, 3, z) < 0.05 ? "lily_pad" : "air");
		});
		c.disc(-4, 37, 18, 10.5, (x, z) -> {
			if (c.air(x, 0, z) && !c.get(x, -1, z).liquid()) {
				c.swap(x, -1, z, "sand*2 gravel grass_block*2");
				if (c.hash(x, 4, z) < 0.14) c.set(x, 0, z, "short_grass*2 fern");
			}
		});
		// The jetty.
		for (int z = 27; z <= 37; z++) for (int x = -6; x <= -4; x++) {
			c.set(x, -1, z, z < 29 ? "spruce_planks" : "spruce_slab[type=top]");
			c.set(x, 0, z, "air");
		}
		for (int x = -8; x <= -2; x++) for (int z = 36; z <= 38; z++) {
			c.set(x, -1, z, "spruce_slab[type=top]");
			c.set(x, 0, z, "air");
		}
		for (int[] p : new int[][] {{-8, 38}, {-2, 38}, {-7, 30}, {-3, 30}}) {
			for (int k = -4; k <= 1; k++) c.set(p[0], k, p[1], "stripped_spruce_log");
			c.set(p[0], 2, p[1], "lantern");
		}
		// A waterfall out of the southern cliff.
		for (int y = 0; y < 22; y++) for (int x = 3; x <= 5; x++) for (int z = 46; z < 58; z++) if (!c.air(x, y, z)) {
			c.set(x, y, z - 1, "water[level=8]");
			break;
		}
	}

	private void range() {
		c.box(40, -1, -36, 50, -1, -18, "coarse_dirt*2 packed_mud grass_block");
		c.walls(39, 0, -38, 51, 0, -17, "spruce_fence");
		c.box(43, 0, -17, 47, 0, -17, "air");
		c.box(39, 0, -39, 51, 5, -38, "hay_block*3 spruce_log");
		for (int[] t : Town.TARGETS) {
			c.box(t[0], 0, t[2], t[0], t[1], t[2], "stripped_spruce_log");
			c.set(t[0], t[1], t[2], "target");
		}
		c.box(41, 0, -20, 49, 0, -20, "spruce_slab[type=bottom]");
		c.set(45, 0, -20, "air");
		light(40, -22);
		light(50, -30);
	}

	private void plaza() {
		c.disc(0, 0, 10.5, 10.5, (x, z) -> {
			double d = Math.hypot(x, z);
			c.set(x, -1, z, d > 9.6 ? "polished_andesite" : d > 5 && d < 6 ? "polished_deepslate" : d < 3 ? "polished_andesite" : "stone_bricks*2 cobblestone*2 andesite*1.5 mossy_cobblestone*0.6");
			c.set(x, 0, z, "air");
		});
		// The bell under its own little roof.
		c.disc(0, 0, 2.3, 2.3, (x, z) -> c.set(x, -1, z, "chiseled_stone_bricks"));
		c.set(0, 0, 0, "polished_blackstone");
		c.set(0, 1, 0, "bell[attachment=floor,facing=north]");
		for (int[] d : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) for (int k = 0; k < 4; k++) c.set(d[0], k, d[1], k == 0 ? "stone_brick_wall" : "dark_oak_fence");
		for (int i = 0; i < 3; i++) c.walls(-3 + i, 4 + i, -3 + i, 3 - i, 4 + i, 3 - i, "dark_oak_slab[type=bottom]");
		c.box(-2, 4, -2, 2, 4, 2, "dark_oak_slab[type=top]");
		c.set(0, 6, 0, "lantern");
		c.set(1, 3, 1, "lantern[hanging=true]");
		for (int i = 0; i < 8; i++) {
			double a = Math.PI / 8 + Math.PI / 4 * i;
			light((int) Math.round(Math.sin(a) * 9.6), (int) Math.round(Math.cos(a) * 9.6));
		}
		// Carts with things to sell, a memorial and benches.
		stall(-9, 4, "red_wool", "white_wool");
		stall(7, -8, "blue_wool", "white_wool");
		for (int[] b : new int[][] {{5, 6}, {-5, -6}, {6, 5}}) c.set(b[0], 0, b[1], "spruce_stairs[facing=" + (b[0] > 0 ? "east" : "west") + "]");
		for (int k = 0; k < 4; k++) c.set(-7, k, -7, k < 1 ? "polished_deepslate" : "polished_deepslate_wall");
		c.set(-7, 4, -7, "soul_lantern");
	}

	private void stall(int x, int z, String a, String b) {
		for (int[] d : new int[][] {{0, 0}, {3, 0}, {0, 2}, {3, 2}}) for (int k = 0; k < 3; k++) c.set(x + d[0], k, z + d[1], "spruce_fence");
		for (int i = -1; i <= 4; i++) for (int j = -1; j <= 3; j++) c.set(x + i, 3, z + j, i % 2 == 0 ? a : b);
		c.box(x + 1, 0, z, x + 2, 0, z, "barrel[facing=up]");
		c.set(x + 1, 2, z + 1, "lantern[hanging=true]");
	}

	private void holes() {
		for (int[][] net : Town.HOLES) for (int[] h : net) {
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
				c.set(h[0] + dx, h[1], h[2] + dz, "air");
				c.set(h[0] + dx, h[1] + 1, h[2] + dz, "air");
				if (Math.abs(dx) + Math.abs(dz) < 2 || c.hash(h[0] + dx, 1, h[2] + dz) < 0.6) c.set(h[0] + dx, h[1] - 1, h[2] + dz, dx == 0 && dz == 0 ? "rooted_dirt" : "coarse_dirt*2 rooted_dirt packed_mud");
			}
		}
	}

	private void trees() {
		for (int i = 0; i < 900; i++) {
			int x = (int) ((c.hash(i, 21, i >> 8) + c.hash(i, 25, 3) / 256) * 2 * Canvas.REACH) - Canvas.REACH, z = (int) ((c.hash(i, 22, i >> 8) + c.hash(i, 26, 5) / 256) * 2 * Canvas.REACH) - Canvas.REACH;
			double e = edge(x, z);
			int h = height(x, z);
			if (h < -20 || e > 1.02 && e < 1.13) continue;
			String ground = c.get(x, h - 1, z).getBlock().getDescriptionId();
			if (!ground.contains("grass_block") && !ground.contains("podzol") && !ground.contains("moss") && !ground.contains("snow")) continue;
			boolean free = true;
			int room = e < 1 ? 3 : 1;
			for (int dx = -room; dx <= room && free; dx++) for (int dz = -room; dz <= room && free; dz++) for (int k = 1; k < 4 && free; k++) free = e >= 1 || c.air(x + dx, h + k, z + dz);
			// Within the walls only at the edge, so that nobody runs into them all the time.
			if (!free || e < 0.86 && i % 7 != 0) continue;
			spruce(x, h, z, 5 + (int) (c.hash(x, 31, z) * 6));
		}
		for (int x = -58; x <= 58; x++) for (int z = -50; z <= 50; z++) {
			String ground = c.get(x, -1, z).getBlock().getDescriptionId();
			if (!c.air(x, 0, z) || !ground.contains("grass_block") && !ground.contains("moss") && !ground.contains("podzol")) continue;
			double v = c.hash(x, 41, z);
			if (v < 0.13) c.set(x, 0, z, "short_grass*3 fern*2");
			else if (v < 0.15) c.set(x, 0, z, "blue_orchid cornflower allium oxeye_daisy");
			else if (v < 0.156 && edge(x, z) > 0.8) c.set(x, 0, z, "mossy_cobblestone");
			else if (v < 0.166) c.set(x, 0, z, "azalea sweet_berry_bush[age=1]");
		}
	}

	private void spruce(int x, int y, int z, int tall) {
		for (int k = 0; k < tall; k++) c.set(x, y + k, z, "spruce_log");
		for (int k = 2; k <= tall + 1; k++) {
			double r = (tall + 1.6 - k) * 0.42 * (k % 2 == 0 ? 1 : 0.62) + 0.4;
			c.disc(x, z, r, r, layer(k + y));
		}
		c.add(x, y + tall + 1, z, "spruce_leaves[persistent=true]");
	}

	private Canvas.Column layer(int y) {
		return (x, z) -> c.add(x, y, z, "spruce_leaves[persistent=true]");
	}

	// ------------------------------------------------------------------ the airship

	private void airship() {
		// Deck: 37 long, 13 wide, pointed at both ends.
		for (int x = -20; x <= 20; x++) {
			double t = Math.abs(x) / 20.0, half = 6.4 * Math.pow(1 - Math.pow(t, 3.2), 0.6);
			for (int z = -7; z <= 7; z++) {
				if (Math.abs(z) > half) continue;
				boolean rim = Math.abs(z) + 1 > half || Math.abs(x) == 20;
				c.set(x, SKY - 1, z, rim ? "stripped_dark_oak_log[axis=x]" : Math.abs(x) < 6 && Math.abs(z) < 3 ? "glass" : (z & 1) == 0 ? "spruce_planks" : "stripped_spruce_wood");
				if (rim) c.set(x, SKY, z, "dark_oak_fence");
				if (rim && x % 6 == 0) c.set(x, SKY + 1, z, "lantern");
				if (Math.abs(x) < 6 && Math.abs(z) < 4) continue;
				int depth = (int) Math.round(3.2 * (1 - Math.abs(z) / (half + 0.5)) * (1 - t * 0.5));
				for (int k = 2; k <= depth + 1; k++) c.set(x, SKY - k, z, "dark_oak_planks*2 spruce_planks");
			}
		}
		c.walls(-6, SKY - 1, -3, 6, SKY - 1, 3, "stripped_dark_oak_log[axis=x]");
		// Balloon in stripes.
		for (int x = -25; x <= 25; x++) for (int z = -10; z <= 10; z++) for (int y = -8; y <= 8; y++) {
			double d = Math.pow(x / 25.0, 2) + Math.pow(z / 9.6, 2) + Math.pow(y / 8.0, 2);
			if (d > 1 || d < 0.72) continue;
			int stripe = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(z, y)) / 30), 2);
			c.set(x, SKY + 19 + y, z, Math.abs(x) > 21 ? "yellow_wool" : stripe == 0 ? "red_wool" : "white_wool");
		}
		for (int x : new int[] {-14, -5, 5, 17}) for (int side : new int[] {-1, 1}) {
			// The front ropes frame the settings wall.
			int z = side * (x == 17 ? 8 : 5);
			for (int k = 0; k < 13; k++) c.add(x, SKY + k, z, k < 3 ? "dark_oak_fence" : "iron_chain");
		}
		// Rudder and engines.
		for (int y = 13; y <= 25; y++) for (int x = -31; x <= -24; x++) if (Math.abs(y - 19) < (x + 32) * 0.9) c.add(x, SKY + y, 0, "yellow_wool");
		for (int z : new int[] {-8, 8}) {
			c.box(-13, SKY, z, -9, SKY + 1, z, "waxed_copper_block");
			c.set(-14, SKY + 1, z, "waxed_copper_bulb[lit=true]");
		}
		// Wall of settings in the east, the wheel in the west.
		c.box(17, SKY, -7, 17, SKY + 6, 7, "stripped_dark_oak_log dark_oak_planks*3");
		c.box(-17, SKY, -1, -17, SKY, 1, "dark_oak_planks");
		c.set(-17, SKY + 1, 0, "lodestone");
		for (int[] s : new int[][] {{-11, -5}, {-11, 5}, {10, 5}, {10, -5}}) c.set(s[0], SKY, s[1], "barrel[facing=up]");
	}
}
