package dev.lockout.mole;

/**
 * The houses from outside. Each one has a shape and a colour of roof that belongs to it alone, so that everybody finds the way
 * by looking up. The rooms keep the measures of {@link Town}; frames, eaves and towers stand around them.
 */
final class Houses {
	private static final String STONE = "stone_bricks*6 cracked_stone_bricks andesite", PLASTER = "calcite*3 diorite";
	private static final int[] NONE = {};
	private final Canvas c;
	private final Shell s;

	Houses(Canvas canvas) {
		c = canvas;
		s = new Shell(canvas);
	}

	private void gate(int x0, int z0, int x1, int z1, int tall) {
		c.box(x0, 0, z0, x1, tall - 1, z1, "air");
	}

	/** Inverted stairs all around, on which an upper floor that juts out rests. */
	private void corbel(int x0, int z0, int x1, int z1, int y, String kind) {
		for (int x = x0; x <= x1; x++) {
			c.add(x, y, z0, kind + "_stairs[half=top,facing=south]");
			c.add(x, y, z1, kind + "_stairs[half=top,facing=north]");
		}
		for (int z = z0; z <= z1; z++) {
			c.add(x0, y, z, kind + "_stairs[half=top,facing=east]");
			c.add(x1, y, z, kind + "_stairs[half=top,facing=west]");
		}
	}

	// ------------------------------------------------------------------ in the middle

	/** Copper roof gone green, a clock over the door. */
	void hall() {
		s.room(-10, -38, 10, -20, 9, "dark_oak_planks*3 spruce_planks", "stone_bricks", PLASTER);
		c.walls(-10, 1, -38, 10, 1, -20, "stone_bricks");
		String glass = "light_blue_stained_glass_pane";
		for (int x : new int[] {-8, 6}) s.arch('s', x, x + 2, 2, 7, -20, "stone_brick", glass, false);
		for (int z : new int[] {-36, -30, -24}) for (char side : new char[] {'w', 'e'}) s.arch(side, z, z + 2, 2, 7, side == 'w' ? -10 : 10, "stone_brick", glass, false);
		for (int x : new int[] {-4, 0}) s.arch('n', x, x + 2, 2, 7, -38, "stone_brick", glass, false);
		for (int z : new int[] {-38, -32, -26, -20}) for (char side : new char[] {'w', 'e'}) s.buttress(side, z, side == 'w' ? -10 : 10, 0, 8, "stone_brick");
		for (int x : new int[] {-10, -6, 4, 10}) s.buttress('n', x, -38, 0, 8, "stone_brick");
		for (int x : new int[] {-10, 10}) s.buttress('s', x, -20, 0, 8, "stone_brick");
		s.skirt(-11, -39, 11, -19, "stone_brick");
		corbel(-11, -39, 11, -19, 9, "dark_oak");
		String[] roof = {"waxed_weathered_cut_copper", "waxed_oxidized_cut_copper", "waxed_oxidized_cut_copper"};
		int[] base = s.gable(true, -13, 13, -41, -17, 9, "_-_-////FFFFF", 3, "dark_oak", roof);
		s.end(true, -10, -1, -41, base, -38, -20, 10, PLASTER, "stripped_dark_oak_log", 4);
		s.end(true, 10, 1, -41, base, -38, -20, 10, PLASTER, "stripped_dark_oak_log", 4);
		s.truss(true, new int[] {-6, 6}, -41, base, -37, -21, 9, "dark_oak");
		// Books between the windows, and a carpet from the door to the table.
		for (int z : new int[] {-33, -27}) c.box(-9, 0, z, -9, 3, z + 2, "bookshelf*5 chiseled_bookshelf[facing=east]");
		c.box(-1, -1, -22, 1, -1, -20, "red_wool");
		for (char side : new char[] {'w', 'e'}) c.box(side == 'w' ? -10 : 10, 13, -30, side == 'w' ? -10 : 10, 15, -28, glass);
		for (int x : new int[] {-8, 8}) s.dormer('s', x, 12, -21, 5, PLASTER, "stripped_dark_oak_log", "dark_oak", "waxed_oxidized_cut_copper");
		for (int x : new int[] {-6, 0, 6}) s.dormer('n', x, 12, -37, 5, PLASTER, "stripped_dark_oak_log", "dark_oak", "waxed_oxidized_cut_copper");
		// The porch: three arches and a balcony on top.
		c.box(-5, 0, -19, 5, 7, -15, STONE);
		c.box(-4, 0, -19, 4, 6, -16, "air");
		c.box(-5, -1, -19, 5, -1, -15, "polished_andesite");
		for (int z = -15; z <= -15; z++) s.arch('s', -2, 2, 0, 5, z, "stone_brick", "air", false);
		for (char side : new char[] {'w', 'e'}) s.arch(side, -18, -17, 0, 4, side == 'w' ? -5 : 5, "stone_brick", "air", false);
		for (int x : new int[] {-3, 3}) {
			c.set(x, 6, -17, "iron_chain");
			c.set(x, 5, -17, "lantern[hanging=true]");
		}
		for (int x : new int[] {-5, -3, 3, 5}) s.buttress('s', x, -15, 0, 6, "stone_brick");
		corbel(-6, -19, 6, -14, 7, "stone_brick");
		c.box(-5, 8, -18, 5, 8, -14, "dark_oak_slab[type=bottom]");
		c.box(-5, 9, -14, 5, 9, -14, "dark_oak_fence");
		for (int x : new int[] {-5, 5}) {
			c.box(x, 9, -18, x, 9, -14, "dark_oak_fence");
			c.set(x, 10, -14, "lantern");
		}
		c.box(-1, 0, -20, 1, 3, -20, "air");
		c.box(-2, 0, -20, -2, 4, -20, "stripped_dark_oak_log");
		c.box(2, 0, -20, 2, 4, -20, "stripped_dark_oak_log");
		c.box(-1, 4, -20, 1, 4, -20, "stripped_dark_oak_log[axis=x]");
		// The clock tower.
		int x0 = -3, x1 = 3, z0 = -23, z1 = -17;
		c.box(x0, 9, z0, x1, 29, z1, "air");
		c.box(x0, 9, z0, x1, 9, z1, "dark_oak_planks");
		c.walls(x0, 9, z0, x1, 15, z1, STONE);
		c.walls(x0, 16, z0, x1, 25, z1, PLASTER);
		s.arch('s', -1, 1, 10, 12, z1, "stone_brick", "dark_oak_planks", true);
		corbel(x0 - 1, z0 - 1, x1 + 1, z1 + 1, 15, "stone_brick");
		s.frame(x0 - 1, z0 - 1, x1 + 1, z1 + 1, 16, 25, "stripped_dark_oak_log", NONE, NONE);
		for (int x = x0 - 1; x <= x1 + 1; x++) for (int z : new int[] {z0 - 1, z1 + 1}) c.set(x, 16, z, "stripped_dark_oak_log[axis=x]");
		for (int z = z0 - 1; z <= z1 + 1; z++) for (int x : new int[] {x0 - 1, x1 + 1}) c.set(x, 16, z, "stripped_dark_oak_log[axis=z]");
		for (char side : new char[] {'s', 'w', 'e'}) clock(side, side == 's' ? 0 : -20, 21, side == 's' ? z1 : side == 'w' ? x0 : x1);
		c.box(x0 - 1, 26, z0 - 1, x1 + 1, 26, z1 + 1, "dark_oak_slab[type=bottom]");
		for (int x : new int[] {x0, x1}) for (int z : new int[] {z0, z1}) c.box(x, 26, z, x, 29, z, "stripped_dark_oak_log");
		for (int x : new int[] {x0, x1}) for (int z = z0 + 1; z < z1; z++) c.set(x, 26, z, "dark_oak_fence");
		for (int z : new int[] {z0, z1}) for (int x = x0 + 1; x < x1; x++) c.set(x, 26, z, "dark_oak_fence");
		c.box(-1, 26, -21, 1, 28, -19, "shroomlight");
		int top = s.hip(x0 - 2, z0 - 2, x1 + 2, z1 + 2, 29, "_-/FTT", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper");
		c.set(0, top, -20, "waxed_oxidized_cut_copper");
		c.set(0, top + 1, -20, "lightning_rod[facing=up]");
	}

	private void clock(char side, int p, int y, int plane) {
		for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
			double d = Math.hypot(a, b);
			if (d > 3.3) continue;
			s.on(side, p + a, y + b, plane, 1, d > 2.5 ? "gold_block" : "smooth_quartz");
		}
		// Ten to two, as in every shop window.
		for (int[] h : new int[][] {{0, 0}, {0, 1}, {0, 2}, {1, 0}}) s.on(side, p + h[0], y + h[1], plane, 1, "black_concrete");
	}

	// ------------------------------------------------------------------ the works in the east

	/** Red brick, glass teeth on the roof, and the tallest stack in town. */
	void engine() {
		String brick = "bricks*6 granite";
		s.room(26, -12, 46, 6, 9, "polished_andesite*2 smooth_stone", "polished_blackstone_bricks", brick);
		for (int z : new int[] {-10, 2}) {
			s.arch('w', z, z + 2, 2, 7, 26, "brick", "glass_pane", false);
			s.arch('e', z, z + 2, 5, 8, 46, "brick", "glass_pane", false);
		}
		s.arch('s', 28, 30, 2, 7, 6, "brick", "glass_pane", false);
		s.arch('s', 40, 42, 5, 8, 6, "brick", "glass_pane", false);
		for (int x : new int[] {28, 34, 40}) s.arch('n', x, x + 2, 5, 8, -12, "brick", "glass_pane", false);
		for (int z : new int[] {-12, -6, 0, 6}) for (char side : new char[] {'w', 'e'}) for (int y = 0; y < 10; y++) s.on(side, z, y, side == 'w' ? 26 : 46, 1, y < 2 ? "polished_blackstone_bricks" : "bricks");
		for (int x : new int[] {26, 32, 38, 46}) for (char side : new char[] {'n', 's'}) for (int y = 0; y < 10; y++) s.on(side, x, y, side == 'n' ? -12 : 6, 1, y < 2 ? "polished_blackstone_bricks" : "bricks");
		s.skirt(25, -13, 47, 7, "polished_blackstone_brick");
		corbel(25, -13, 47, 7, 9, "brick");
		c.walls(25, 10, -13, 47, 10, 7, "polished_blackstone_brick_slab[type=bottom]");
		c.walls(26, 10, -12, 46, 10, 6, "bricks");
		// Teeth: glass towards the plaza, slate behind it.
		for (int t = 0; t < 3; t++) {
			int x0 = 26 + t * 7;
			for (int i = 0; i < 7; i++) {
				int x = x0 + i, y = i == 0 ? 17 : 18 - i;
				for (int z = -13; z <= 7; z++) {
					boolean rim = z == -13 || z == 7;
					c.set(x, y, z, i == 0 ? "polished_blackstone_bricks" : (rim ? "polished_blackstone_brick" : "deepslate_tile") + "_stairs[facing=west]");
					if (i > 0 && !rim) c.set(x, y - 1, z, "deepslate_tiles");
					if (rim) c.set(x, y - 1, z, "polished_blackstone_brick_stairs[half=top,facing=east]");
				}
				for (int z : new int[] {-12, 6}) for (int k = 11; k < y; k++) c.set(x, k, z, "bricks");
			}
			for (int z = -11; z <= 5; z++) for (int y = 11; y < 17; y++) c.set(x0, y, z, z % 4 == 1 || z % 4 == -3 ? "waxed_oxidized_cut_copper" : y == 14 ? "waxed_copper_grate" : "glass");
		}
		// Doorways of iron.
		for (int y = 0; y < 5; y++) for (int z : new int[] {-5, -1}) c.set(25, y, z, "polished_blackstone_bricks");
		c.box(25, 5, -5, 25, 5, -1, "waxed_cut_copper");
		for (int z = -5; z <= -1; z++) c.set(24, 5, z, "waxed_cut_copper_slab[type=bottom]");
		c.box(26, 0, -4, 26, 4, -2, "air");
		c.box(25, 0, -4, 25, 4, -2, "air");
		c.box(35, 0, 6, 37, 3, 7, "air");
		c.box(34, 0, 7, 34, 4, 7, "polished_blackstone_bricks");
		c.box(38, 0, 7, 38, 4, 7, "polished_blackstone_bricks");
		c.box(34, 5, 7, 38, 5, 7, "waxed_cut_copper");
		// The stack.
		c.box(42, 10, -5, 46, 18, -1, "bricks");
		s.skirtAt(42, -5, 46, -1, 19, "brick");
		for (int y = 6; y <= 40; y++) c.walls(43, y, -4, 45, y, -2, y % 8 == 0 ? "waxed_oxidized_cut_copper" : y > 34 ? "polished_blackstone_bricks" : "bricks*5 cracked_stone_bricks*0.4");
		c.box(44, 6, -3, 44, 40, -3, "air");
		corbel(42, -5, 46, -1, 38, "polished_blackstone_brick");
		c.walls(42, 39, -5, 46, 39, -1, "polished_blackstone_brick_slab[type=bottom]");
		c.set(44, 40, -3, "campfire[signal_fire=true]");
		// Two tanks on the roof side and the pipe between them.
		for (int z : new int[] {-16, 10}) if (z < 0) tank(43, z);
	}

	private void tank(int x, int z) {
		for (int y = 0; y < 7; y++) {
			int h = y;
			c.disc(x, z, 2.4, 2.4, (px, pz) -> c.set(px, h, pz, h == 0 ? "polished_blackstone_bricks" : h == 3 || h == 6 ? "waxed_weathered_cut_copper" : "waxed_copper_block"));
		}
		c.disc(x, z, 1.5, 1.5, (px, pz) -> c.set(px, 7, pz, "waxed_cut_copper_slab[type=bottom]"));
		c.box(x - 4, 5, z, x - 3, 5, z, "waxed_oxidized_copper");
		c.box(x - 4, 5, z + 1, x - 4, 5, z + 3, "waxed_oxidized_copper");
	}

	/** A heavy hall of dark stone under a low, wide roof. The fire is seen through the bars. */
	void smithy() {
		String wall = "cobbled_deepslate*3 stone_bricks*3 andesite";
		s.room(22, 17, 42, 33, 6, "smooth_stone*2 andesite*2", "cobbled_deepslate", wall);
		for (int x : new int[] {24, 34, 38}) s.arch('n', x, x + 2, 1, 4, 17, "cobbled_deepslate", "iron_bars", false);
		for (int x : new int[] {24, 30}) s.arch('s', x, x + 2, 1, 4, 33, "cobbled_deepslate", "iron_bars", false);
		s.arch('w', 19, 21, 1, 4, 22, "cobbled_deepslate", "iron_bars", false);
		for (int z : new int[] {19, 25}) s.arch('e', z, z + 2, 1, 4, 42, "cobbled_deepslate", "iron_bars", false);
		for (int x : new int[] {22, 28, 32, 37, 42}) s.buttress('n', x, 17, 0, 5, "cobbled_deepslate");
		for (int x : new int[] {22, 28, 34, 42}) s.buttress('s', x, 33, 0, 5, "cobbled_deepslate");
		for (int z : new int[] {17, 23, 27, 33}) s.buttress('w', z, 22, 0, 5, "cobbled_deepslate");
		for (int z : new int[] {17, 23, 28, 33}) s.buttress('e', z, 42, 0, 5, "cobbled_deepslate");
		s.frame(21, 16, 43, 34, 6, 6, "spruce_log", NONE, NONE);
		int[] base = s.gable(true, 20, 44, 14, 36, 6, "_-_-////FFFF", 3, "spruce", "polished_blackstone_brick", "deepslate_brick", "deepslate_tile");
		for (int side = 0; side < 2; side++) s.end(true, side == 0 ? 22 : 42, side == 0 ? -1 : 1, 14, base, 17, 33, 7, "spruce_planks", "spruce_log", 3);
		for (int x : new int[] {22, 42}) c.box(x, 9, 24, x, 11, 26, "iron_bars");
		s.truss(true, new int[] {26, 31, 36}, 14, base, 18, 32, 6, "spruce");
		for (int x : new int[] {26, 31, 36}) for (int z : new int[] {21, 29}) c.set(x, 5, z, "lantern[hanging=true]");
		// Smoke leaves through a lantern on the ridge.
		c.box(27, 17, 23, 36, 21, 27, "air");
		for (int x = 27; x <= 36; x++) for (int z : new int[] {23, 27}) c.box(x, 17, z, x, 20, z, x % 3 == 0 ? "spruce_log" : "spruce_fence");
		for (int x : new int[] {27, 36}) c.box(x, 17, 23, x, 20, 27, "spruce_planks");
		s.gable(true, 25, 38, 21, 29, 20, "_-//", 2, "spruce", "deepslate_brick", "deepslate_tile");
		gate(29, 16, 31, 17, 4);
		c.box(28, 4, 16, 32, 4, 16, "spruce_log[axis=x]");
		gate(21, 24, 22, 26, 4);
		c.box(21, 4, 23, 21, 4, 27, "spruce_log[axis=z]");
		s.chimney(38, 30, 41, 33, 5, 26, "deepslate_brick");
		s.lamp('n', 28, 4, 15, "spruce");
		s.lamp('n', 32, 4, 15, "spruce");
	}

	/** A warehouse with its gable to the street and a crane under the ridge. */
	void storage() {
		String wall = "spruce_planks";
		s.room(20, -38, 36, -24, 6, "spruce_planks*2 packed_mud", "cobblestone", wall);
		c.walls(20, 0, -38, 36, 1, -24, "stone_bricks*2 cobblestone*2");
		s.frame(19, -39, 37, -23, 0, 6, "dark_oak_log", new int[] {25, 29, 33}, new int[] {-33, -29});
		s.skirt(19, -39, 37, -23, "cobblestone");
		for (int x : new int[] {22, 31}) s.window('s', x, 3, -24, 2, 2, "dark_oak", true, "");
		s.window('w', -27, 3, 20, 2, 2, "dark_oak", true, "");
		s.window('w', -36, 3, 20, 2, 2, "dark_oak", true, "");
		for (int z : new int[] {-36, -31, -27}) s.window('e', z, 3, 36, 2, 2, "dark_oak", true, "");
		int[] base = s.gable(false, -41, -21, 17, 39, 6, "_-_///FFFFFF", 3, "dark_oak", "spruce", "spruce", "oak");
		s.end(false, -24, 1, 17, base, 20, 36, 7, wall, "dark_oak_log", 4);
		s.end(false, -38, -1, 17, base, 20, 36, 7, wall, "dark_oak_log", 4);
		s.truss(false, new int[] {-34, -29}, 17, base, 21, 35, 7, "dark_oak");
		// A loft along the back wall, full to the roof.
		c.box(21, 5, -37, 35, 5, -35, "spruce_slab[type=top]");
		for (int x : new int[] {23, 28, 32}) c.box(x, 0, -35, x, 4, -35, "stripped_dark_oak_log");
		for (int x = 21; x <= 35; x++) {
			if (c.hash(x, 5, 1) < 0.7) c.set(x, 6, -37, "barrel[facing=up] barrel[facing=south] composter");
			if (c.hash(x, 6, 2) < 0.4) c.set(x, 7, -37, "barrel[facing=south] hay_block");
			c.set(x, 6, -35, "dark_oak_fence");
		}
		c.box(20, 11, -23, 36, 11, -23, "air");
		for (int x = 22; x <= 34; x++) c.set(x, 12, -23, "dark_oak_log[axis=x]");
		// Doors to the loft, one above the other, and what hangs before them.
		for (int y : new int[] {8, 13}) {
			c.box(27, y, -23, 29, y + 2, -23, "air");
			c.box(27, y, -24, 29, y + 2, -24, "stripped_spruce_log");
			c.set(28, y + 1, -24, "shroomlight");
			for (int k = 0; k < 3; k++) for (int x : new int[] {26, 30}) c.set(x, y + k, -23, "spruce_trapdoor[open=true,facing=south]");
			c.box(26, y - 1, -23, 30, y - 1, -23, "dark_oak_log[axis=x]");
			c.box(27, y - 1, -22, 29, y - 1, -22, "dark_oak_slab[type=top]");
		}
		c.box(28, 18, -23, 28, 18, -18, "dark_oak_log[axis=z]");
		c.box(28, 10, -18, 28, 17, -18, "iron_chain");
		c.set(28, 9, -18, "barrel[facing=up]");
		for (int side : new int[] {0, 1}) s.dormer(side == 0 ? 'w' : 'e', -31, 10, side == 0 ? 22 : 34, 4, wall, "dark_oak_log", "dark_oak", "spruce");
		gate(26, -24, 28, -22, 4);
		c.box(25, 4, -23, 29, 4, -23, "dark_oak_log[axis=x]");
		gate(18, -32, 20, -30, 4);
		c.box(19, 4, -33, 19, 4, -29, "dark_oak_log[axis=z]");
		s.lamp('s', 25, 4, -23, "dark_oak");
		s.lamp('s', 29, 4, -23, "dark_oak");
		// What did not fit in any more.
		for (int[] b : new int[][] {{33, -21, 2}, {34, -21, 1}, {34, -20, 2}, {22, -21, 1}}) for (int k = 0; k < b[2]; k++) c.set(b[0], k, b[1], "barrel[facing=up]");
	}

	// ------------------------------------------------------------------ the village in the west

	/** Timber and plaster, red tiles, and a striped awning that says bread. */
	void bakery() {
		String log = "stripped_dark_oak_log";
		s.room(-20, 12, -11, 21, 4, "oak_planks", "stone_bricks", PLASTER);
		s.frame(-21, 11, -10, 22, 0, 4, log, new int[] {-17, -14}, new int[] {14, 17});
		s.skirt(-21, 11, -10, 22, "stone_brick");
		c.box(-20, 4, 12, -11, 4, 21, "spruce_planks");
		c.walls(-20, 5, 11, -10, 8, 22, PLASTER);
		corbel(-21, 10, -9, 23, 4, "dark_oak");
		s.frame(-21, 10, -9, 23, 5, 8, log, new int[] {-17, -13}, new int[] {13, 20});
		s.window('n', -19, 1, 12, 2, 2, "mangrove", false, "potted_red_tulip");
		s.window('n', -13, 1, 12, 2, 2, "mangrove", false, "potted_oxeye_daisy");
		s.window('s', -16, 2, 21, 1, 1, "mangrove", true, "");
		for (int x : new int[] {-19, -16, -12}) for (char side : new char[] {'n', 's'}) s.window(side, x, 6, side == 'n' ? 11 : 22, 1, 2, "mangrove", true, side == 'n' ? "potted_poppy" : "");
		int[] base = s.gable(true, -23, -7, 8, 25, 8, "_-////FFFF", 3, "dark_oak", "mangrove", "brick", "brick");
		s.end(true, -10, 1, 8, base, 11, 22, 9, PLASTER, log, 3);
		s.end(true, -20, -1, 8, base, 11, 22, 9, PLASTER, log, 3);
		s.window('e', 16, 6, -10, 2, 2, "mangrove", true, "potted_poppy");
		s.window('e', 16, 11, -10, 2, 2, "mangrove", true, "");
		s.window('w', 16, 6, -20, 2, 2, "mangrove", true, "potted_poppy");
		s.window('w', 16, 11, -20, 2, 2, "mangrove", true, "");
		c.box(-11, 1, 19, -11, 2, 20, "glass_pane");
		c.box(-10, 0, 19, -10, 0, 20, "dark_oak_stairs[half=top,facing=west]");
		s.awning('e', 13, 21, 4, -10, "red", "white");
		gate(-11, 15, -10, 16, 3);
		s.dormer('n', -14, 12, 13, 4, PLASTER, log, "dark_oak", "brick");
		s.chimney(-19, 18, -17, 20, 5, 24, "brick");
	}

	/** Three narrow floors under a violet roof, a turret on the corner. */
	void library() {
		String log = "dark_oak_log", plaster = "packed_mud*3 mud_bricks";
		s.room(-32, 14, -23, 25, 5, "spruce_planks", "stone_bricks", STONE + " mossy_stone_bricks");
		c.box(-33, 5, 13, -23, 5, 26, "spruce_planks");
		c.walls(-33, 6, 13, -23, 10, 26, plaster);
		corbel(-34, 12, -22, 27, 5, "dark_oak");
		s.frame(-34, 12, -22, 27, 6, 10, log, new int[] {-31, -25}, new int[] {17, 22});
		for (char side : new char[] {'n', 's'}) {
			s.window(side, -29, 7, side == 'n' ? 13 : 26, 3, 3, "crimson", false, side == 'n' ? "potted_allium" : "");
			s.window(side, -24, 7, side == 'n' ? 13 : 26, 1, 2, "crimson", false, "");
		}
		s.window('w', 19, 7, -33, 2, 3, "crimson", false, "potted_blue_orchid");
		s.window('w', 24, 7, -33, 2, 3, "crimson", false, "");
		s.window('e', 24, 7, -23, 2, 3, "crimson", false, "");
		int[] base = s.gable(false, 10, 29, -35, -21, 10, "_-/FFFFFF", 2, "dark_oak", "crimson", "crimson", "purpur");
		s.end(false, 13, -1, -35, base, -33, -23, 11, plaster, log, 3);
		s.end(false, 26, 1, -35, base, -33, -23, 11, plaster, log, 3);
		for (int z : new int[] {13, 26}) c.box(-29, 13, z, -27, 15, z, "glass_pane");
		for (int z : new int[] {12, 27}) c.box(-28, 12, z, -28, 16, z, "air");
		c.box(-28, 6, 19, -28, 6, 20, "shroomlight");
		c.set(-28, 12, 15, "shroomlight");
		// Below: small windows in thick walls, and a lamp on each side of the door.
		for (int x : new int[] {-31, -25}) c.box(x, 1, 14, x + 1, 2, 14, "glass_pane");
		c.box(-32, 1, 16, -32, 2, 17, "glass_pane");
		gate(-28, 13, -27, 14, 3);
		s.lamp('n', -26, 4, 14, "dark_oak");
		s.lamp('n', -29, 4, 14, "dark_oak");
		// The turret.
		for (int k = 0; k < 14; k++) {
			double r = k == 0 ? 1.2 : k == 1 ? 1.9 : 2.5;
			int y = 5 + k;
			c.disc(-33, 12, r, r, (x, z) -> c.set(x, y, z, y > 12 && y < 16 && Math.hypot(x + 33, z - 12) > 1.5 && (x == -33 || z == 12) ? "purple_stained_glass" : "stone_bricks*4 mossy_stone_bricks andesite"));
		}
		c.disc(-33, 12, 1.2, 1.2, (x, z) -> c.set(x, 14, z, "shroomlight"));
		int top = s.cone(-33, 12, 3.5, 19, 12, "crimson", "crimson", "purpur");
		c.set(-33, top, 12, "lightning_rod[facing=up]");
	}

	/** A low cottage under thatch, with cloth hung out to dry. */
	void weaver() {
		String log = "stripped_spruce_log", wall = "white_terracotta*3 calcite";
		s.room(-46, 10, -37, 19, 4, "spruce_planks*2 oak_planks", "cobblestone", wall);
		s.frame(-47, 9, -37, 20, 0, 4, log, new int[] {-44, -40}, new int[] {13, 16});
		s.skirt(-47, 9, -37, 20, "cobblestone");
		int[] base = s.gable(true, -49, -36, 7, 22, 4, "_-//FFFF", 3, "spruce", "bamboo_mosaic", "bamboo_mosaic", "birch");
		s.end(true, -46, -1, 7, base, 10, 19, 5, wall, log, 3);
		s.end(true, -37, 0, 7, base, 10, 19, 5, wall, log, 3);
		s.window('w', 14, 1, -46, 2, 2, "spruce", true, "potted_cornflower");
		s.window('w', 14, 7, -46, 2, 2, "spruce", true, "");
		s.window('n', -43, 1, 10, 3, 2, "spruce", false, "potted_pink_tulip");
		s.window('s', -39, 1, 19, 1, 2, "spruce", false, "");
		c.box(-37, 1, 13, -37, 2, 15, "glass_pane");
		gate(-43, 19, -42, 20, 3);
		s.chimney(-40, 11, -39, 12, 4, 17, "cobblestone");
		c.box(-40, 0, 11, -39, 3, 12, "cobblestone*2 stone_bricks");
		c.set(-40, 0, 13, "air");
	}

	/** Lines on the meadow, where the weaver hangs out what has just been dyed. */
	void cloth() {
		String[] dyes = {"red", "orange", "yellow", "lime", "light_blue", "blue", "magenta"};
		for (int row = 0; row < 2; row++) {
			int x = -27 + row * 3;
			for (int z : new int[] {30, 34, 38}) c.box(x, 0, z, x, 3, z, "spruce_fence");
			for (int z = 30; z <= 38; z++) {
				c.set(x, 4, z, "spruce_slab[type=bottom]");
				if ((z - 30) % 4 != 0) for (int k = z % 3 == 0 ? 2 : 1; k < 4; k++) c.set(x, k, z, dyes[(z + row * 3) % dyes.length] + "_wool");
			}
		}
	}

	/** White, with a roof in blossom pink and a glass house for the herbs. */
	void clinic() {
		String log = "stripped_pale_oak_log", wall = "calcite*4 smooth_quartz";
		s.room(-45, 26, -35, 36, 4, "white_terracotta smooth_quartz", "polished_diorite", wall);
		c.box(-45, 4, 26, -35, 4, 36, "pale_oak_planks");
		c.walls(-45, 5, 26, -35, 8, 36, wall);
		s.frame(-46, 25, -34, 37, 0, 4, log, new int[] {-42, -38}, new int[] {28, 33});
		s.frame(-46, 25, -34, 37, 5, 8, log, new int[] {-42, -38}, new int[] {28, 34});
		s.skirt(-46, 25, -34, 37, "polished_diorite");
		for (int x : new int[] {-44, -37}) for (char side : new char[] {'n', 's'}) {
			s.window(side, x, 1, side == 'n' ? 26 : 36, 1, 2, "cherry", true, "");
			s.window(side, x, 6, side == 'n' ? 26 : 36, 1, 2, "cherry", true, "potted_pink_tulip");
		}
		for (char side : new char[] {'n', 's'}) s.window(side, -41, 6, side == 'n' ? 26 : 36, 3, 2, "cherry", false, "potted_white_tulip");
		int[] base = s.gable(true, -48, -32, 23, 39, 8, "_-///FFFF", 3, "pale_oak", "cherry", "cherry", "cherry");
		s.end(true, -35, 1, 23, base, 26, 36, 9, wall, log, 5);
		s.end(true, -45, -1, 23, base, 26, 36, 9, wall, log, 5);
		s.window('e', 30, 6, -35, 3, 2, "cherry", true, "potted_pink_tulip");
		c.box(-35, 1, 34, -35, 2, 35, "glass_pane");
		for (int y = 10; y < 16; y++) s.on('e', 31, y, -35, 1, "air");
		c.box(-35, 11, 29, -35, 15, 33, "smooth_quartz");
		for (int d = -1; d <= 1; d++) {
			s.on('e', 31 + d, 13, -35, 1, "red_concrete");
			s.on('e', 31, 13 + d, -35, 1, "red_concrete");
		}
		for (int x : new int[] {-43, -37}) s.dormer('n', x, 12, 28, 4, wall, log, "pale_oak", "cherry");
		for (int x : new int[] {-43, -37}) s.dormer('s', x, 12, 34, 4, wall, log, "pale_oak", "cherry");
		gate(-35, 29, -34, 30, 3);
		for (int z = 28; z <= 31; z++) c.set(-33, 3, z, "cherry_slab[type=top]");
		c.set(-36, 3, 27, "sea_lantern");
		// The glass house.
		for (int x = -52; x <= -47; x++) for (int z = 27; z <= 35; z++) {
			boolean rim = x == -52 || z == 27 || z == 35, rib = z % 4 == 3;
			c.set(x, -1, z, x == -50 || x == -49 ? "polished_diorite" : "farmland[moisture=7]");
			c.set(x, 0, z, rim ? "stone_bricks" : x == -50 || x == -49 ? "air" : "beetroots[age=3]*2 potatoes[age=7] carrots[age=7]");
			for (int k = 1; k <= 3; k++) if (rim) c.set(x, k, z, x == -52 && rib || (z == 27 || z == 35) && x == -52 ? "waxed_oxidized_cut_copper" : "glass");
			int roof = x == -52 || x == -47 ? 4 : 5;
			c.set(x, roof, z, rib ? "waxed_oxidized_cut_copper" : "glass");
			if (x == -51) c.set(x, 4, z, rim ? "glass" : "air");
		}
		c.box(-50, 0, 27, -49, 1, 27, "air");
	}

	/** Dark slate, coloured glass and a spire that nothing in the west reaches up to. */
	void chapel() {
		String wall = "stone_bricks*5 cracked_stone_bricks mossy_stone_bricks andesite";
		s.room(-52, -9, -40, 3, 9, "polished_andesite*2 stone_bricks", "polished_deepslate", wall);
		String glass = "red_stained_glass_pane*2 orange_stained_glass_pane yellow_stained_glass_pane*2 light_blue_stained_glass_pane*2 blue_stained_glass_pane*2";
		for (int x : new int[] {-51, -47, -43}) for (char side : new char[] {'n', 's'}) s.arch(side, x, x + 2, 2, 8, side == 'n' ? -9 : 3, "deepslate_brick", glass, false);
		s.arch('w', -5, -1, 2, 8, -52, "deepslate_brick", glass, false);
		for (int x : new int[] {-52, -48, -44, -40}) {
			s.buttress('n', x, -9, 0, 9, "deepslate_brick");
			s.buttress('s', x, 3, 0, 9, "deepslate_brick");
		}
		for (int z : new int[] {-9, -7, 1, 3}) s.buttress('w', z, -52, 0, 9, "deepslate_brick");
		s.skirt(-53, -10, -39, 4, "deepslate_brick");
		int[] base = s.gable(true, -54, -38, -12, 6, 9, "_/FFFFFFFF", 3, "polished_blackstone_brick", "deepslate_brick", "deepslate_tile", "deepslate_tile");
		s.end(true, -52, 0, -12, base, -9, 3, 10, wall, "polished_deepslate", 3);
		s.end(true, -40, 0, -12, base, -9, 3, 10, wall, "polished_deepslate", 3);
		c.box(-52, 13, -4, -52, 16, -2, glass);
		// Ribs that meet under the ridge, and a ring of light between them.
		for (int x : new int[] {-48, -44}) for (int i = 0; i < 6; i++) {
			int y = 6 + i * 2;
			for (int side : new int[] {-1, 1}) {
				int z = -3 + side * (5 - i);
				c.box(x, y + 1, z, x, y + 2, z, "polished_deepslate");
				c.set(x, y, z, "deepslate_brick_stairs[half=top,facing=" + (side < 0 ? "north" : "south") + "]");
			}
		}
		c.box(-46, 9, -3, -46, 24, -3, "iron_chain");
		for (int[] d : new int[][] {{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) {
			c.set(-46 + d[0], 8, -3 + d[1], "deepslate_brick_slab[type=top]");
			c.set(-46 + d[0], 7, -3 + d[1], "lantern[hanging=true]");
		}
		c.set(-46, 8, -3, "gold_block");
		for (int x = -50; x <= -46; x += 4) c.set(x, base[9] + 1, -3, "polished_blackstone_brick_wall");
		// The tower stands before the nave; the way in leads through it.
		int x0 = -42, x1 = -36, z0 = -6, z1 = 0, cx = -39, cz = -3;
		c.box(-39, 0, z0, x1, 9, z1, wall);
		c.box(x0, 10, z0, x1, 28, z1, "air");
		c.box(x0, 10, z0, x1, 10, z1, "spruce_planks");
		c.walls(x0, 10, z0, x1, 26, z1, wall);
		c.box(-40, 0, -4, x1 + 1, 3, -2, "air");
		c.box(-40, 0, -5, -40, 4, -5, "polished_deepslate");
		c.box(-40, 0, -1, -40, 4, -1, "polished_deepslate");
		c.box(-39, 4, -4, x1, 4, -2, "air");
		c.box(-37, -1, -5, x1 + 1, -1, -1, "polished_deepslate");
		for (int y = 0; y < 6; y++) for (int z : new int[] {-5, -1}) c.set(x1 + 1, y, z, "polished_deepslate_wall");
		for (int z = -5; z <= -1; z++) c.set(x1 + 1, 6, z, "deepslate_tile_stairs[facing=west]");
		c.set(cx, 4, cz, "lantern[hanging=true]");
		for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (Math.hypot(a, b) < 2.6) c.set(x1, 11 + b, cz + a, a == 0 || b == 0 ? "yellow_stained_glass" : "red_stained_glass*2 blue_stained_glass*2");
		c.box(x1 - 1, 9, cz - 1, x1 - 1, 9, cz + 1, "shroomlight");
		for (int x : new int[] {x0 - 1, x1 + 1}) for (int z : new int[] {z0 - 1, z1 + 1}) {
			int from = x > cx ? 0 : 18;
			c.box(x, from, z, x, 28, z, "deepslate_bricks");
			c.box(x, 29, z, x, 30, z, "polished_deepslate_wall");
			c.set(x, 31, z, "lantern");
		}
		for (char side : new char[] {'n', 's', 'w', 'e'}) {
			int p = side == 'n' || side == 's' ? cx : cz, plane = side == 'n' ? z0 : side == 's' ? z1 : side == 'w' ? x0 : x1;
			s.arch(side, p - 1, p + 1, 20, 24, plane, "deepslate_brick", "air", true);
		}
		corbel(x0 - 1, z0 - 1, x1 + 1, z1 + 1, 17, "deepslate_brick");
		corbel(x0 - 1, z0 - 1, x1 + 1, z1 + 1, 26, "deepslate_brick");
		c.box(cx, 25, cz, cx, 26, cz, "iron_chain");
		c.set(cx, 24, cz, "gold_block");
		c.box(cx - 1, 22, cz - 1, cx + 1, 23, cz + 1, "gold_block");
		c.set(cx, 21, cz, "iron_block");
		c.box(x0, 27, z0, x1, 27, z1, "polished_deepslate");
		int top = s.hip(x0 - 1, z0 - 1, x1 + 1, z1 + 1, 28, "/TTTT", "deepslate_brick", "deepslate_tile");
		c.set(cx, top, cz, "polished_deepslate_wall");
		c.set(cx, top + 1, cz, "lightning_rod[facing=up]");
	}

	/** Red boards, white posts, a roof with a kink, and the silo next to it. */
	void barn() {
		String red = "mangrove_planks", log = "stripped_pale_oak_log";
		s.room(-36, -42, -24, -30, 6, "coarse_dirt*2 packed_mud*2", "cobblestone", red);
		s.frame(-37, -43, -23, -29, 0, 6, log, new int[] {-32, -28}, new int[] {-38, -34});
		s.skirt(-37, -43, -23, -29, "cobblestone");
		for (int x : new int[] {-35, -26}) s.window('s', x, 2, -30, 2, 2, "pale_oak", false, "");
		for (int z : new int[] {-41, -37, -32}) for (char side : new char[] {'w', 'e'}) s.window(side, z, 2, side == 'w' ? -36 : -24, 2, 2, "pale_oak", false, "");
		int[] base = s.gable(false, -45, -27, -39, -21, 6, "_/FFF//_-_", 3, "pale_oak", "spruce", "dark_oak", "dark_oak");
		s.end(false, -30, 1, -39, base, -36, -24, 7, red, log, 4);
		s.end(false, -42, -1, -39, base, -36, -24, 7, red, log, 4);
		s.truss(false, new int[] {-34}, -39, base, -35, -25, 7, "dark_oak");
		// The hayloft.
		c.box(-35, 5, -41, -25, 5, -38, "spruce_planks");
		c.box(-35, 5, -37, -25, 5, -37, "stripped_dark_oak_log[axis=x]");
		c.box(-35, 6, -41, -25, 7, -40, "hay_block");
		c.box(-33, 8, -41, -27, 8, -41, "hay_block");
		for (int x : new int[] {-32, -28}) {
			c.box(x, 0, -37, x, 4, -37, "stripped_dark_oak_log");
			c.set(x, 3, -36, "lantern[hanging=true]");
			c.set(x, 4, -36, "dark_oak_fence");
		}
		c.box(-35, 0, -37, -35, 5, -37, "ladder[facing=south]");
		c.box(-31, 8, -29, -29, 11, -29, "air");
		c.box(-31, 8, -30, -29, 10, -30, "hay_block");
		c.box(-32, 11, -29, -28, 11, -29, log + "[axis=x]");
		c.box(-32, 8, -29, -32, 10, -29, log);
		c.box(-28, 8, -29, -28, 10, -29, log);
		c.box(-30, 13, -29, -30, 13, -25, "dark_oak_log[axis=z]");
		c.box(-30, 10, -25, -30, 12, -25, "iron_chain");
		c.set(-30, 9, -25, "hay_block");
		gate(-31, -30, -29, -28, 4);
		for (int k = 0; k < 4; k++) for (int x : new int[] {-33, -27}) c.set(x, k, -28, k == 0 || k == 3 ? "pale_oak_trapdoor[open=true,facing=south]" : "mangrove_trapdoor[open=true,facing=south]");
		s.lamp('s', -32, 5, -29, "dark_oak");
		s.lamp('s', -28, 5, -29, "dark_oak");
		// A little tower for the doves, with the weather on top.
		int ridge = base[9];
		c.box(-31, ridge - 1, -37, -29, ridge + 3, -35, red);
		for (int x : new int[] {-31, -29}) for (int z : new int[] {-37, -35}) c.box(x, ridge, z, x, ridge + 3, z, log);
		for (int[] w : new int[][] {{-30, -37}, {-30, -35}, {-31, -36}, {-29, -36}}) c.set(w[0], ridge + 2, w[1], "pale_oak_fence");
		int top = s.hip(-32, -38, -28, -34, ridge + 4, "/F", "spruce", "dark_oak");
		c.set(-30, top, -36, "lightning_rod[facing=up]");
		// The silo.
		for (int y = 0; y < 15; y++) {
			int h = y;
			c.disc(-18, -38, 3.3, 3.3, (x, z) -> c.set(x, h, z, h % 5 == 0 ? "stripped_dark_oak_wood" : h == 0 ? "cobblestone" : "white_terracotta*3 calcite"));
		}
		int cap = s.cone(-18, -38, 3.9, 15, 5, "mangrove", "mangrove");
		c.set(-18, cap, -38, "lightning_rod[facing=up]");
		c.box(-18, 1, -34, -18, 14, -34, "ladder[facing=south]");
	}

	// ------------------------------------------------------------------ the bell

	/**
	 * The bell everybody runs to. The small one that is rung hangs between four piers, and high above it swings the great one
	 * under a roof of copper, so that the middle of the town is seen from its last corner.
	 */
	void bell() {
		for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
			for (int y = 0; y < 9; y++) c.box(4 * sx, y, 4 * sz, 5 * sx, y, 5 * sz, y < 2 ? "polished_andesite" : STONE);
			// Feet that lean outwards.
			for (int[] d : new int[][] {{6, 4}, {6, 5}, {4, 6}, {5, 6}}) {
				String to = d[0] == 6 ? sx > 0 ? "west" : "east" : sz > 0 ? "north" : "south";
				c.box(d[0] * sx, 0, d[1] * sz, d[0] * sx, 1, d[1] * sz, "polished_andesite");
				c.set(d[0] * sx, 2, d[1] * sz, "stone_brick_stairs[facing=" + to + "]");
			}
		}
		// Arches from pier to pier.
		for (char side : new char[] {'n', 's', 'w', 'e'}) for (int out = 0; out < 2; out++) {
			int plane = side == 'n' || side == 'w' ? -4 : 4;
			for (int p = -3; p <= 3; p++) {
				s.on(side, p, 8, plane, out, "stone_bricks");
				s.on(side, p, 7, plane, out, "stone_bricks");
			}
			s.on(side, -3, 5, plane, out, "stone_brick_stairs[half=top,facing=" + (side == 'n' || side == 's' ? "west" : "north") + "]");
			s.on(side, 3, 5, plane, out, "stone_brick_stairs[half=top,facing=" + (side == 'n' || side == 's' ? "east" : "south") + "]");
			s.on(side, -3, 6, plane, out, "stone_bricks");
			s.on(side, 3, 6, plane, out, "stone_bricks");
			s.on(side, -2, 6, plane, out, "stone_brick_stairs[half=top,facing=" + (side == 'n' || side == 's' ? "west" : "north") + "]");
			s.on(side, 2, 6, plane, out, "stone_brick_stairs[half=top,facing=" + (side == 'n' || side == 's' ? "east" : "south") + "]");
			if (out == 1) s.on(side, 0, 7, plane, out, "gold_block");
		}
		corbel(-6, -6, 6, 6, 8, "deepslate_brick");
		c.walls(-6, 9, -6, 6, 9, 6, "deepslate_brick_slab[type=bottom]");
		c.walls(-5, 9, -5, 5, 9, 5, "dark_oak_planks");
		c.walls(-4, 9, -4, 4, 9, 4, "dark_oak_planks");
		c.walls(-3, 9, -3, 3, 9, 3, "dark_oak_slab[type=top]");
		c.walls(-5, 10, -5, 5, 10, 5, "dark_oak_fence");
		// The belfry.
		for (int x : new int[] {-5, 5}) for (int z : new int[] {-5, 5}) c.box(x, 10, z, x, 19, z, "dark_oak_log");
		for (char side : new char[] {'n', 's', 'w', 'e'}) {
			int plane = side == 'n' || side == 'w' ? -5 : 5;
			String low = side == 'n' || side == 's' ? "west" : "north", high = side == 'n' || side == 's' ? "east" : "south";
			for (int p = -5; p <= 5; p++) s.on(side, p, 19, plane, 0, Shell.log("dark_oak_log", side == 'n' || side == 's' ? 'x' : 'z'));
			for (int i = 0; i < 2; i++) {
				s.on(side, -4 + i, 17 + i, plane, 0, "dark_oak_stairs[half=top,facing=" + low + "]");
				s.on(side, 4 - i, 17 + i, plane, 0, "dark_oak_stairs[half=top,facing=" + high + "]");
			}
			s.on(side, -4, 18, plane, 0, "dark_oak_planks");
			s.on(side, 4, 18, plane, 0, "dark_oak_planks");
		}
		for (int x : new int[] {-4, 4}) for (int z : new int[] {-4, 4}) c.set(x, 16, z, "lantern[hanging=true]");
		for (int x : new int[] {-4, 4}) for (int z : new int[] {-4, 4}) c.box(x, 17, z, x, 19, z, "iron_chain");
		c.box(-4, 19, 0, 4, 19, 0, "dark_oak_log[axis=x]");
		c.box(0, 19, -4, 0, 19, 4, "dark_oak_log[axis=z]");
		double[] wide = {3.3, 2.6, 2.4, 2.2, 1.6, 0.6};
		for (int k = 0; k < wide.length; k++) {
			double r = wide[k];
			int y = 12 + k;
			c.disc(0, 0, r, r, (x, z) -> {
				if (y > 15 || Math.hypot(x, z) > r - 1.1) c.set(x, y, z, y == 12 ? "gold_block" : y == 15 ? "raw_gold_block" : "gold_block");
			});
		}
		c.box(0, 12, 0, 0, 15, 0, "iron_chain");
		c.set(0, 11, 0, "iron_block");
		c.set(0, 18, 0, "gold_block");
		int top = s.hip(-8, -8, 8, 8, 19, "_-_-/FFFT", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper", "waxed_oxidized_cut_copper");
		c.set(0, top, 0, "gold_block");
		c.set(0, top + 1, 0, "lightning_rod[facing=up]");
		for (int[] d : new int[][] {{-8, -8}, {8, -8}, {-8, 8}, {8, 8}}) c.set(d[0], 18, d[1], "lantern[hanging=true]");
		// The one that is rung.
		c.disc(0, 0, 2.3, 2.3, (x, z) -> c.set(x, -1, z, "chiseled_stone_bricks"));
		c.set(0, 0, 0, "polished_blackstone");
		c.set(0, 1, 0, "bell[attachment=floor,facing=north]");
	}

	/** A stand with a striped roof. */
	void stall(int x, int z, String a, String b) {
		for (int[] d : new int[][] {{0, 0}, {3, 0}, {0, 2}, {3, 2}}) c.box(x + d[0], 0, z + d[1], x + d[0], 2, z + d[1], "dark_oak_fence");
		for (int i = -1; i <= 4; i++) {
			String cloth = i % 2 == 0 ? a : b;
			c.set(x + i, 3, z - 1, cloth);
			c.box(x + i, 4, z, x + i, 4, z + 2, cloth);
			c.set(x + i, 3, z + 3, cloth);
		}
		c.box(x + 1, 0, z, x + 2, 0, z, "barrel[facing=up]");
		c.set(x + 1, 1, z, "potted_poppy potted_dandelion");
		c.set(x + 1, 3, z + 1, "lantern[hanging=true]");
	}
}
