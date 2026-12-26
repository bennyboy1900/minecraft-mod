package dev.lockout.mole;

import static dev.lockout.mole.Town.DEEP;

/**
 * Everything below the streets. Five caves, each with stone, light and a landmark of its own, and between them tunnels whose
 * gates show by their colour where they lead.
 */
final class Mine {
	private static final String FLOOR = "tuff*3 deepslate*3 cobbled_deepslate";
	private static final String[] GREY = {"deepslate*3 cobbled_deepslate", "deepslate*3 tuff", "tuff*3 deepslate", "tuff*3 andesite"};
	private static final String[] RUST = {"deepslate*3 tuff", "tuff*2 granite", "granite*3 dripstone_block", "dripstone_block*2 granite"};
	private static final String[] COAL = {"deepslate*2 blackstone", "deepslate*3 blackstone", "deepslate", "tuff*2 deepslate"};
	private static final String[] GEODE = {"smooth_basalt", "smooth_basalt", "smooth_basalt*4 calcite", "calcite", "amethyst_block"};
	private static final String[] WET = {"deepslate*2 mossy_cobblestone", "tuff*2 moss_block", "tuff*2 moss_block", "moss_block*2 tuff"};
	private static final String IRON = "orange_concrete", STATION = "yellow_concrete", CRYSTAL = "purple_concrete", PUMPS = "cyan_concrete", HALL = "red_concrete";
	private final Canvas c;
	private final Shell s;

	Mine(Canvas canvas) {
		c = canvas;
		s = new Shell(canvas);
	}

	void dig() {
		cave(8, -2, 16, 16, 14, GREY);
		cave(4, -33, 16, 10, 9, RUST);
		cave(34, 14, 12.5, 9.5, 10, COAL);
		cave(-34, -8, 12, 12, 12, GEODE);
		cave(-2, 26, 11, 10, 9, WET);
		tunnel(1.9, 7, -15, 7, -26);
		tunnel(1.9, 20, 7, 26, 12);
		tunnel(1.9, -6, -3, -17, -4, -25, -7);
		tunnel(1.9, 3, 10, 0, 18);
		tunnel(1.8, -10, -33, -20, -30, -30, -17);
		tunnel(1.8, 7, 27, 20, 25, 27, 18);
		tunnel(1.8, -11, 25, -20, 21, -27, 21);
		tunnel(1.8, -27, 21, -27, 16, -31, 10, -33, 1);
		tunnel(1.7, 12, -12, 12, -14);
		hall();
		iron();
		grotto();
		pumps();
		station();
		ways();
		int[][] supports = {{-14, -4, 1}, {-20, -5, 1}, {-25, -24, 0}, {13, 26, 1}, {20, 25, 1}, {-18, 22, 1}, {-29, 13, 0}, {-32, 7, 0}, {-15, -32, 1}};
		for (int[] p : supports) support(p[0], p[1], p[2] == 1);
		veins(4, -33, 22, 14, 0.16, "deepslate_iron_ore", "raw_iron_block");
		veins(34, 14, 17, 13, 0.17, "deepslate_coal_ore", "coal_block");
		for (int i = 0; i < 4; i++) veins(8, -2, 22, 21, 0.47, new String[] {"deepslate_gold_ore", "deepslate_redstone_ore[lit=true]", "deepslate_lapis_ore", "deepslate_diamond_ore"}[i], i == 0 ? "raw_gold_block" : "");
		veins(4, -33, 22, 14, 0.44, "deepslate_copper_ore", "raw_copper_block");
		drips(8, -2, 15, 15);
		drips(4, -33, 14, 9);
	}

	/** Light without a lamp, high under the ceilings, so that nobody has to guess who stands over there. */
	void glow() {
		for (int x = 25; x <= 45; x += 4) for (int z : new int[] {6, 16, 20}) if (c.air(x, DEEP + 4, z)) c.set(x, DEEP + 4, z, "light[level=14]");
		for (int x = -46; x <= 46; x += 5) for (int z = -44; z <= 36; z += 5) {
			for (int y : new int[] {DEEP + 6, DEEP + 10}) if (c.air(x, y, z) && c.air(x, y - 3, z) && !c.air(x, -2, z)) c.set(x, y, z, "light[level=" + (y == DEEP + 6 ? 13 : 11) + "]");
		}
	}

	// ------------------------------------------------------------------ rock

	/** Wide at the foot, a little wider above it, and closed by a dome. The stone changes from the floor to the ceiling. */
	private void cave(double cx, double cz, double rx, double rz, int tall, String... bands) {
		c.disc(cx, cz, rx * 1.45, rz * 1.45, (x, z) -> {
			double d = Math.hypot((x - cx) / rx, (z - cz) / rz) * (1 + 0.15 * c.noise(x * 0.16, 11, z * 0.16));
			for (int k = -1; k <= tall + 2; k++) {
				int y = DEEP + k;
				if (c.air(x, y, z)) continue;
				double t = k / (double) tall, bulge = k < 4 ? 0 : 0.16 * c.noise(x * 0.22, y * 0.3, z * 0.22);
				double room = (1 + 0.06 * Math.min(1, k / 4.0)) * Math.sqrt(Math.max(0, 1 - Math.pow(Math.max(0, t), 2.6)));
				if (k >= 0 && k < tall && (d + bulge < room || k < 3 && d < 0.97)) c.set(x, y, z, "air");
				else if (d < 1.36) {
					double band = Math.max(0, t) * bands.length + 0.8 * c.noise(x * 0.14, y * 0.2, z * 0.14);
					c.set(x, y, z, k < 0 && d < 1 ? FLOOR : bands[Math.clamp((int) band, 0, bands.length - 1)]);
				}
			}
		});
	}

	/** A way through the rock. */
	private void tunnel(double width, double... points) {
		c.way(width, (x, z) -> {
			for (int k = 0; k < 4; k++) c.set(x, DEEP + k, z, "air");
			c.set(x, DEEP - 1, z, FLOOR);
			c.swap(x, DEEP + 4, z, "deepslate*3 tuff");
		}, points);
	}

	/** Two posts, a beam and what holds them together. */
	private void support(int x, int z, boolean alongX) {
		for (int q = -2; q <= 2; q++) {
			int px = alongX ? x : x + q, pz = alongX ? z + q : z;
			c.set(px, DEEP + 3, pz, Shell.log("dark_oak_log", alongX ? 'z' : 'x'));
			if (Math.abs(q) == 2) c.box(px, DEEP, pz, px, DEEP + 2, pz, "stripped_dark_oak_log");
		}
		for (int q : new int[] {-1, 1}) c.set(alongX ? x : x + q, DEEP + 2, alongX ? z + q : z, q < 0 == alongX ? "lantern[hanging=true]" : "air");
	}

	/** A gate of cut stone from a to b across the way; its keystone shows by its colour what lies behind. */
	private void portal(boolean alongX, int at, int a, int b, String colour) {
		for (int q = a; q <= b; q++) for (int k = 0; k <= 5; k++) {
			boolean post = q == a || q == b;
			int x = alongX ? at : q, z = alongX ? q : at;
			String low = alongX ? "north" : "west", high = alongX ? "south" : "east";
			c.set(x, DEEP + k, z, post ? k == 0 ? "polished_blackstone" : "deepslate_bricks" : k == 5 ? "deepslate_tiles" : k == 4 ? "deepslate_bricks" : k == 3 && (q == a + 1 || q == b - 1) ? "deepslate_brick_stairs[half=top,facing=" + (q == a + 1 ? low : high) + "]" : "air");
		}
		int middle = (a + b) / 2;
		for (int q = middle; q <= middle + (b - a) % 2; q++) for (int e = -1; e <= 1; e++) {
			int x = alongX ? at + e : q, z = alongX ? q : at + e;
			c.set(x, DEEP + 4, z, colour);
			c.set(x, DEEP + 5, z, e == 0 ? "sea_lantern" : "deepslate_tile_slab[type=bottom]");
		}
	}

	/** Boards on the floor from gate to gate. */
	private void ways() {
		Canvas.Column boards = (x, z) -> {
			if (c.air(x, DEEP, z) && c.is(x, DEEP - 1, z, "tuff", "deepslate", "cobbled_deepslate")) c.set(x, DEEP - 1, z, "spruce_planks*4 stripped_spruce_wood");
		};
		c.way(1.1, boards, 6, -26, 6, -12, 0, -6, 0, 6, 3, 10, 0, 19);
		c.way(1.1, boards, 0, -3, -17, -4, -25, -7, -29, -8);
		c.way(1.1, boards, 3, 9, 20, 8, 26, 12, 28, 16);
		c.way(1.1, boards, 13, -4, 13, -11, 6, -11);
		c.way(1.1, boards, 12, -11, 12, -14);
		c.way(1.1, boards, 0, -33, -10, -33, -20, -30, -30, -17, -31, -12);
		c.way(1.1, boards, 5, 27, 20, 25, 27, 18);
		c.way(1.1, boards, -9, 25, -20, 21, -27, 21, -27, 16, -31, 10, -33, 0);
		portal(false, -17, 3, 10, IRON);
		portal(false, -25, 3, 10, HALL);
		portal(true, -9, -7, -1, CRYSTAL);
		portal(true, -23, -10, -3, HALL);
		portal(false, 13, -1, 4, PUMPS);
		portal(true, 23, 6, 12, STATION);
	}

	/** Stone that hangs down or grows up, thick where it is held. */
	private void spike(double cx, double cz, double r, int from, int length, boolean down, String block) {
		for (int k = 0; k < length; k++) {
			double wide = r * Math.pow(1 - k / (double) length, 0.8) + 0.3;
			int y = down ? from - k : from + k;
			c.disc(cx, cz, wide, wide, (x, z) -> c.add(x, y, z, block));
		}
	}

	private int ceiling(int x, int z) {
		int y = DEEP;
		while (y < -2 && c.air(x, y, z)) y++;
		return y;
	}

	/** Lanterns on a cross of beams. */
	private void chandelier(int x, int z, int height) {
		int top = ceiling(x, z), y = DEEP + height;
		if (top <= y + 1) return;
		c.box(x, y + 1, z, x, top - 1, z, "iron_chain");
		c.box(x - 2, y, z, x + 2, y, z, "stripped_dark_oak_log[axis=x]");
		c.box(x, y, z - 2, x, y, z + 2, "stripped_dark_oak_log[axis=z]");
		for (int[] d : new int[][] {{-2, 0}, {2, 0}, {0, -2}, {0, 2}}) c.set(x + d[0], y - 1, z + d[1], "lantern[hanging=true]");
	}

	// ------------------------------------------------------------------ the great hall

	/** A gorge splits it in two. Lava runs at its bottom, and a bridge leads across. */
	private void hall() {
		double cx = 13.5, cz = 1.5, rx = 8.5, rz = 3.7;
		c.box(21, DEEP, -2, 26, DEEP + 9, 5, "deepslate*3 tuff");
		c.disc(cx, cz, rx * 1.6, rz * 2.2, (x, z) -> {
			for (int y = -38; y < DEEP; y++) {
				double d = Math.hypot((x - cx) / rx, (z - cz) / rz) * (1 + 0.12 * c.noise(x * 0.3, y * 0.25, z * 0.3) * Math.min(1, (DEEP - 1 - y) / 3.0));
				if (d < 1 && y > -36) c.set(x, y, z, y < -31 ? "lava" : "air");
				else if (y < DEEP - 1) c.set(x, y, z, y < -28 ? "blackstone*3 magma_block*2 basalt" : "deepslate*3 tuff");
			}
		});
		// Lava breaks out of the eastern wall.
		for (int z = 1; z <= 2; z++) {
			for (int y = -31; y <= DEEP + 6; y++) c.set(20, y, z, "lava[level=8]");
			c.box(21, DEEP - 2, z, 22, DEEP + 6, z, "magma_block*2 blackstone");
			c.set(21, DEEP + 6, z, "lava");
		}
		c.box(20, DEEP + 7, 0, 22, DEEP + 8, 3, "deepslate_tiles");
		for (int z : new int[] {0, 3}) c.box(20, DEEP - 6, z, 20, DEEP + 6, z, "deepslate*2 blackstone magma_block*0.5");
		for (int x = 3; x <= 21; x++) for (int z = -4; z <= 7; z++) {
			if (!c.air(x, DEEP, z) || c.air(x, DEEP - 1, z)) continue;
			boolean edge = false;
			for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) edge |= c.air(x + d[0], DEEP - 1, z + d[1]);
			if (edge) {
				c.set(x, DEEP, z, "polished_deepslate_wall");
				c.set(x, DEEP - 1, z, "polished_deepslate");
			}
		}
		for (int z = -4; z <= 7; z++) {
			boolean over = c.air(13, DEEP - 1, z);
			if (!over && !c.is(13, DEEP, z, "polished_deepslate_wall")) continue;
			c.box(11, DEEP - 1, z, 15, DEEP - 1, z, "spruce_planks");
			c.box(12, DEEP, z, 14, DEEP, z, "air");
			for (int x : new int[] {11, 15}) {
				c.set(x, DEEP - 1, z, "dark_oak_log[axis=z]");
				c.set(x, DEEP, z, "dark_oak_fence");
				c.set(x, DEEP - 2, z, "dark_oak_stairs[half=top,facing=" + (z < 2 ? "north" : "south") + "]");
			}
		}
		for (int x : new int[] {11, 15}) for (int z : new int[] {-3, 6}) {
			c.box(x, DEEP, z, x, DEEP + 3, z, "stripped_dark_oak_log");
			c.set(x, DEEP + 4, z, "lantern");
		}
		// Pillars the miners left standing, and what hangs above them.
		for (int[] p : new int[][] {{-3, -12, 3}, {20, -9, 2}, {-4, 9, 2}}) for (int k = 0; k < 15; k++) {
			double wide = p[2] * (0.62 + 0.9 * Math.pow(Math.abs(k / 14.0 - 0.45), 1.6) * 2);
			int y = DEEP + k;
			c.disc(p[0], p[1], wide, wide, (x, z) -> c.add(x, y, z, y < DEEP + 5 ? GREY[0] : y < DEEP + 9 ? GREY[1] : GREY[2]));
		}
		for (double[] p : new double[][] {{4, -10, 2.2, 6}, {16, -4, 2.4, 7}, {8, 3, 2, 6}, {17, 7, 2.2, 6}, {0, 0, 1.7, 5}, {10, -9, 1.6, 4}, {-1, 5, 1.6, 4}, {11, 10, 1.7, 5}}) spike(p[0], p[1], p[2], -3, (int) p[3], true, "tuff*3 dripstone_block*2 andesite");
		chandelier(3, -3, 7);
		chandelier(12, -8, 7);
		chandelier(8, 9, 6);
		scaffold(0, -14, 5, -11, 9);
		scaffold(17, 8, 21, 11, 8);
		// Veins that glow in the dark corners.
		for (int[] p : new int[][] {{-5, 3, 4}, {15, -14, 0}, {21, -5, 3}, {10, 12, 4}, {-6, -8, 0}}) {
			shard(p[0], DEEP - 1, p[1], 0.25 * Integer.signum(8 - p[0]), 1, 0.2 * Integer.signum(-2 - p[1]), 5, 1.1, "packed_ice", "light_blue_stained_glass");
			shard(p[0] + 1, DEEP - 1, p[1] + 1, 0.5 * Integer.signum(8 - p[0]), 1, 0, 3, 0.8, "packed_ice", "light_blue_stained_glass");
		}
	}

	/** Timber against the wall with floors, rails and things left lying about. */
	private void scaffold(int x0, int z0, int x1, int z1, int tall) {
		for (int x : new int[] {x0, x1}) for (int z : new int[] {z0, z1}) for (int k = 0; k <= tall; k++) c.add(x, DEEP + k, z, "stripped_dark_oak_log");
		for (int k = 4; k <= tall; k += 4) {
			for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) c.add(x, DEEP + k, z, "spruce_planks");
			for (int x = x0 + 1; x < x1; x++) for (int z : new int[] {z0, z1}) c.add(x, DEEP + k + 1, z, "dark_oak_fence");
			for (int z = z0 + 1; z < z1; z++) for (int x : new int[] {x0, x1}) c.add(x, DEEP + k + 1, z, "dark_oak_fence");
			c.add(x0 + 1, DEEP + k + 1, z0 + 1, "barrel[facing=up]");
			c.add(x1 - 1, DEEP + k + 1, z0 + 1, "raw_iron_block raw_copper_block raw_gold_block");
			c.add(x0 + 1, DEEP + k - 1, z1 - 1, "lantern[hanging=true]");
			c.add(x1 - 1, DEEP + k - 1, z1 - 1, "lantern[hanging=true]");
		}
	}

	/** A crystal that grows in any direction. Its tip is clear. */
	private void shard(double x, double y, double z, double dx, double dy, double dz, int length, double r, String block, String tip) {
		double n = Math.sqrt(dx * dx + dy * dy + dz * dz);
		for (double t = 0; t <= length; t += 0.4) {
			double px = x + dx / n * t, py = y + dy / n * t, pz = z + dz / n * t, wide = t > length * 0.65 ? r * (1.15 - (t - length * 0.65) / (length * 0.35)) : r;
			int b = (int) Math.ceil(wide);
			for (int i = -b; i <= b; i++) for (int j = -b; j <= b; j++) for (int k = -b; k <= b; k++) {
				if (Math.sqrt(i * i + j * j + k * k) > wide + 0.2) continue;
				int bx = (int) Math.round(px + i), by = (int) Math.round(py + j), bz = (int) Math.round(pz + k);
				if (c.air(bx, by, bz)) c.set(bx, by, bz, t > length * 0.55 ? tip : block);
			}
		}
	}

	// ------------------------------------------------------------------ the other caves

	/** Rusty stone, scaffolds up to the ceiling, and the shaft of the town hall that hangs in from above. */
	private void iron() {
		for (double[] p : new double[][] {{-6, -30, 1.8, 4}, {12, -30, 2, 5}, {-4, -38, 1.7, 4}, {17, -34, 1.6, 4}}) spike(p[0], p[1], p[2], DEEP + 8, (int) p[3], true, "dripstone_block*3 granite");
		for (double[] p : new double[][] {{-9, -28, 1.8, 4}, {15, -40, 2, 5}, {-6, -41, 1.6, 4}, {19, -29, 1.7, 4}}) spike(p[0], p[1], p[2], DEEP, (int) p[3], false, "dripstone_block*3 granite");
		scaffold(-3, -42, 1, -40, 5);
		scaffold(12, -41, 16, -38, 5);
		for (int[] p : new int[][] {{-7, -34}, {-3, -31}, {13, -35}}) chandelier(p[0], p[1], 5);
		for (int[] p : new int[][] {{-10, -36}, {14, -28}, {2, -38}}) {
			c.disc(p[0], p[1], 1.6, 1.3, (x, z) -> c.add(x, DEEP, z, "raw_iron_block*3 raw_copper_block"));
			c.add(p[0], DEEP + 1, p[1], "raw_iron_block");
		}
	}

	/** Crystals as tall as houses around a mirror of water. */
	private void grotto() {
		c.disc(-35, -9, 2.9, 2.2, (x, z) -> {
			c.set(x, DEEP - 1, z, "water");
			c.set(x, DEEP - 2, z, "sea_lantern amethyst_block*3");
		});
		double[][] big = {{-44, -13, 0.7, 1, 0.5, 11, 1.7}, {-45, -3, 0.8, 1, -0.1, 10, 1.6}, {-38, 2, 0.1, 1, -0.7, 9, 1.4}, {-37, -18, 0.2, 1, 0.8, 10, 1.6}, {-25, -16, -0.6, 1, 0.6, 9, 1.4}, {-25, 0, -0.7, 1, -0.5, 10, 1.6}};
		for (int i = 0; i < big.length; i++) {
			double[] p = big[i];
			String glass = i % 2 == 0 ? "purple_stained_glass" : "magenta_stained_glass";
			shard(p[0], DEEP - 1, p[1], p[2], p[3], p[4], (int) p[5], p[6], "amethyst_block", glass);
			shard(p[0] - 1.5 * p[2], DEEP - 1, p[1] + 2, p[2] * 0.3, 1, p[4], (int) p[5] / 2, 0.9, "amethyst_block*3 budding_amethyst", "magenta_stained_glass");
			shard(p[0] + 1.5, DEEP - 1, p[1] - 1.5 * p[4], p[2] * 1.4, 1, p[4] * 1.2, (int) p[5] / 2 + 1, 0.8, "amethyst_block", "pink_stained_glass");
		}
		for (double[] p : new double[][] {{-34, -8, 0.1, -1, 0.15, 5, 1.6}, {-30, -12, -0.2, -1, 0, 4, 1.2}, {-39, -6, 0.3, -1, -0.2, 4, 1.2}}) shard(p[0], ceiling((int) p[0], (int) p[1]), p[1], p[2], p[3], p[4], (int) p[5], p[6], "amethyst_block", "purple_stained_glass");
		for (int i = 0; i < 60; i++) {
			int x = -46 + (int) (c.hash(i, 5, 1) * 24), z = -20 + (int) (c.hash(i, 6, 1) * 25);
			if (c.air(x, DEEP, z) && c.is(x, DEEP - 1, z, "tuff", "deepslate", "cobbled_deepslate") && near(x, z)) c.set(x, DEEP, z, "amethyst_cluster[facing=up]");
		}
		for (int[] d : Town.DIGS) {
			c.box(d[0] - 1, d[1], d[2] - 1, d[0] + 1, d[1], d[2] + 1, "sand*2 gravel*2 sandstone");
			c.box(d[0] - 1, d[1] + 1, d[2] - 1, d[0] + 1, d[1] + 4, d[2] + 1, "air");
			c.set(d[0], d[1], d[2], "gravel");
		}
	}

	private void pumps() {
		for (int[] v : Town.VALVES) {
			int side = v[0] < -5 ? -1 : v[0] > 3 ? 1 : 0, back = side == 0 ? 1 : 0;
			// A pump against the wall with a wheel in front.
			int px = v[0] + side, pz = v[2] + back;
			c.box(px - 1 + Math.abs(side), DEEP, pz - 1 + back, px + 1 - Math.abs(side), DEEP + 2, pz + 1 - back, "waxed_exposed_copper");
			c.set(px, DEEP + 1, pz, "waxed_copper_block");
			for (int k = 3; k < 10; k++) c.set(px, DEEP + k, pz, k == 5 || k == 8 ? "waxed_cut_copper" : "waxed_weathered_copper");
			c.set(v[0], v[1], v[2], "lever[face=wall,facing=" + (side < 0 ? "east" : side > 0 ? "west" : "north") + "]");
			c.set(v[0], DEEP, v[2], "air");
		}
		c.disc(-2, 25, 4.2, 3.2, (x, z) -> {
			c.set(x, DEEP - 1, z, "water");
			c.set(x, DEEP - 2, z, "prismarine*2 sea_lantern*0.7");
		});
		for (int x = -6; x <= 2; x++) c.set(x, DEEP - 1, 25, "waxed_copper_grate");
		for (int z = 22; z <= 28; z++) c.set(-2, DEEP - 1, z, "waxed_copper_grate");
	}

	/** Arches of brick over a platform. */
	private void station() {
		int z = Town.RAIL_Z;
		for (int x = Town.RAIL_FROM - 1; x <= Town.RAIL_TO + 1; x++) {
			for (int dz = -1; dz <= 1; dz++) {
				c.set(x, DEEP - 1, z + dz, dz == 0 ? "gravel" : "spruce_planks*2 gravel");
				for (int k = 0; k < 3; k++) c.set(x, DEEP + k, z + dz, "air");
			}
			for (int dz = 2; dz <= 7; dz++) if (c.air(x, DEEP, z + dz)) c.set(x, DEEP - 1, z + dz, dz == 2 ? "yellow_terracotta" : "polished_andesite*3 smooth_stone");
		}
		for (int x : new int[] {28, 33, 38, 43}) for (int q = 13; q <= 22; q++) {
			int up = (int) Math.round(8.5 * Math.sqrt(1 - Math.pow((q - 17.5) / 5.2, 2)));
			boolean foot = q == 13 || q == 22;
			for (int k = foot ? 0 : Math.max(3, up - 1); k <= up; k++) if (q != 13 || k > 2) c.set(x, DEEP + k, q, k == 0 ? "polished_blackstone" : "deepslate_bricks*4 cracked_deepslate_bricks");
			if (foot && q == 22) c.set(x, DEEP + 2, q - 1, "wall_torch[facing=north]");
			if (q == 17) {
				c.set(x, DEEP + up - 2, q, "iron_chain");
				c.set(x, DEEP + up - 3, q, "lantern[hanging=true]");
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
		for (int x : new int[] {35, 40}) c.box(x, DEEP, 20, x + 1, DEEP, 20, "dark_oak_stairs[facing=south]");
	}

	// ------------------------------------------------------------------ on the rock

	/** Ore the way it grows: whole patches where the rock is open, at a height that hands can reach and a little above. */
	private void veins(int cx, int cz, int rx, int rz, double rare, String ore, String heart) {
		int seed = 20 + Math.floorMod(ore.hashCode(), 97) * 31;
		for (int x = cx - rx; x <= cx + rx; x++) for (int z = cz - rz; z <= cz + rz; z++) for (int y = DEEP; y < DEEP + 7; y++) {
			if (!c.is(x, y, z, "deepslate", "tuff", "cobbled_deepslate", "granite", "blackstone")) continue;
			double rich = c.noise(x * 0.31, y * 0.36 + seed, z * 0.31);
			if (rich < rare || !open(x, y, z)) continue;
			c.set(x, y, z, !heart.isEmpty() && rich > rare + 0.3 ? heart : ore);
		}
	}

	private boolean near(int x, int z) {
		for (int[] d : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) if (!c.air(x + d[0], DEEP, z + d[1])) return true;
		return false;
	}

	private boolean open(int x, int y, int z) {
		return c.air(x + 1, y, z) || c.air(x - 1, y, z) || c.air(x, y, z + 1) || c.air(x, y, z - 1);
	}

	/** Stone that has been dripping since long before the miners came. */
	private void drips(int cx, int cz, int rx, int rz) {
		for (int i = 0; i < rx * rz / 4; i++) {
			int x = cx - rx + (int) (c.hash(i, 21, cx) * rx * 2), z = cz - rz + (int) (c.hash(i, 22, cz) * rz * 2), y = DEEP + 4;
			if (!c.air(x, y, z)) continue;
			while (c.air(x, y, z) && y < -3) y++;
			if (!c.is(x, y, z, "deepslate", "tuff", "cobbled_deepslate", "andesite", "granite", "dripstone_block") || y < DEEP + 6) continue;
			int length = Math.min(y - DEEP - 4, 1 + (int) (c.hash(i, 23, cx) * 3.6));
			c.set(x, y, z, "dripstone_block");
			for (int k = 1; k <= length; k++) c.set(x, y - k, z, "pointed_dripstone[vertical_direction=down,thickness=" + (k == length ? "tip" : k == length - 1 ? "frustum" : "middle") + "]");
		}
	}
}
