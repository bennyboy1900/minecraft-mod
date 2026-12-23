package dev.lockout.pillars;

/**
 * What the players see when they look past each other: a few large things per map, all of them far outside. They have
 * no part in the game. Nothing here moves, and nobody can get there.
 */
final class Backdrop {
	private static final int TOP = Arena.TOP;
	private static final String[] TOYS = {"red", "blue", "yellow", "lime", "orange", "magenta", "light_blue", "purple"};
	private static final String GRASS = "grass_block*5 moss_block";
	private static final String EARTH = "stone*4 andesite*2 dirt tuff";

	private Backdrop() {
	}

	static void build(String map, Arena a) {
		int turn = a.random.nextInt(4);
		switch (map) {
			case "inferno" -> inferno(a, turn);
			case "vault" -> vault(a, turn);
			case "rising_lava" -> volcano(a, turn);
			case "sky_ruins" -> ruins(a, turn);
			case "frozen_peaks" -> peaks(a, turn);
			case "deep_ocean" -> ocean(a, turn);
			case "clockwork" -> clockwork(a, turn);
			case "toybox" -> toybox(a, turn);
			case "abyss" -> abyss(a, turn);
			case "collapse" -> town(a, turn);
			case "greenhouse" -> garden(a, turn);
			default -> classic(a, turn);
		}
	}

	/** Green islands with waterfalls, a castle and an old bridge that no longer leads anywhere. */
	private static void classic(Arena a, int turn) {
		Vista v = new Vista(a, turn, 30);
		v.island(0, TOP - 8, 0, 25, 34, 9, GRASS, EARTH);
		castle(v, 0, TOP - 2, 2);
		v.fall(-15, -12, TOP - 62, TOP - 7, -18, "water");
		v.fall(11, 13, TOP - 52, TOP - 7, -19, "water");
		for (int i = 0; i < 5; i++) v.tree(-19 + i * 9 + v.pick(-2, 2), TOP - 4, -11 + v.pick(-3, 2), v.pick(4, 6), 3.4, "oak_log", "oak_leaves[persistent=true]*3 azalea_leaves[persistent=true]");

		v = new Vista(a, turn + 1, 24);
		viaduct(v, 5, TOP - 52, 58, 13, "stone_bricks*5 cracked_stone_bricks mossy_stone_bricks*2 andesite*2");
		v.island(-34, TOP + 16, 26, 11, 20, 4, GRASS, EARTH);
		v.tree(-34, TOP + 19, 24, 7, 5, "oak_log", "oak_leaves[persistent=true]*3 azalea_leaves[persistent=true]");

		v = new Vista(a, turn + 2, 32);
		v.island(-10, TOP - 16, 4, 19, 30, 20, GRASS, EARTH);
		v.island(24, TOP + 6, 0, 12, 22, 5, GRASS, EARTH);
		v.fall(20, 22, TOP - 44, TOP + 7, -9, "water");
		for (int i = 0; i < 4; i++) v.tree(-20 + i * 7, TOP - 4, -4 + v.pick(-4, 4), v.pick(4, 7), 3.6, "birch_log", "birch_leaves[persistent=true]*2 oak_leaves[persistent=true]");
		v.tree(25, TOP + 11, 0, 6, 4.4, "cherry_log", "cherry_leaves[persistent=true]");

		v = new Vista(a, turn + 3, 26);
		v.island(12, TOP - 22, 4, 21, 36, 8, GRASS, EARTH);
		windmill(v, 12, TOP - 14, 4);
		v.island(-24, TOP + 4, 12, 10, 18, 3, GRASS, EARTH);
		v.tree(-24, TOP + 7, 11, 8, 5, "cherry_log", "cherry_leaves[persistent=true]");
		clouds(a, "white_concrete*2 snow_block", 9, TOP - 52, TOP - 30);
	}

	private static void castle(Vista v, int u, int y, int w) {
		String wall = "stone_bricks*5 cracked_stone_bricks andesite*2 stone*2";
		int[][] towers = {{-13, 5, 24}, {13, 5, 24}, {-7, 4, 34}, {8, 4, 30}, {0, 6, 44}};
		for (int i = 0; i < towers.length; i++) {
			int[] t = towers[i];
			int back = i < 2 ? w - 3 : i < 4 ? w + 6 : w + 3;
			v.tower(u + t[0], y - 4, back, t[1], t[1] - 0.6, t[2], wall);
			v.tower(u + t[0], y - 4 + t[2], back, t[1] + 1, t[1] + 1, 2, "polished_andesite stone_bricks");
			v.tower(u + t[0], y - 1 + t[2], back, t[1] + 1.2, 0.4, t[1] * 2 + 3, "blue_terracotta*3 cyan_terracotta");
			v.box(u + t[0], y + t[2] + t[1] * 2 + 2, back, u + t[0], y + t[2] + t[1] * 2 + 6, back, "dark_oak_fence");
			v.box(u + t[0] + 1, y + t[2] + t[1] * 2 + 4, back, u + t[0] + 4, y + t[2] + t[1] * 2 + 6, back, "red_wool");
			for (int k = 8; k < t[2] - 3; k += 8) v.box(u + t[0], y + k, back - t[1], u + t[0], y + k + 2, back - t[1] + 1, "shroomlight");
		}
		v.box(u - 13, y - 4, w - 4, u + 13, y + 12, w - 2, wall);
		for (int k = -12; k < 13; k += 3) v.box(u + k, y + 13, w - 4, u + k + 1, y + 14, w - 3, wall);
		v.box(u - 2, y - 2, w - 5, u + 2, y + 6, w - 4, "dark_oak_planks*3 stripped_dark_oak_log");
	}

	private static void windmill(Vista v, int u, int y, int w) {
		v.tower(u, y - 2, w, 6, 4, 22, "white_concrete*3 calcite*2 smooth_quartz");
		v.tower(u, y + 20, w, 5.4, 0.5, 8, "spruce_planks*2 dark_oak_planks");
		int hub = y + 19;
		for (int k = -13; k <= 13; k++) {
			if (Math.abs(k) < 2) continue;
			int side = k > 0 ? 1 : -1;
			v.box(u + k, hub + k, w - 8, u + k, hub + k, w - 8, "dark_oak_log");
			v.box(u - k, hub + k, w - 8, u - k, hub + k, w - 8, "dark_oak_log");
			if (Math.abs(k) < 4) continue;
			for (int s = 1; s < 4; s++) {
				v.box(u + k + s * side, hub + k - s * side, w - 8, u + k + s * side, hub + k - s * side, w - 8, "white_wool");
				v.box(u - k + s * side, hub + k + s * side, w - 8, u - k + s * side, hub + k + s * side, w - 8, "white_wool");
			}
		}
		v.box(u - 1, hub - 1, w - 8, u + 1, hub + 1, w - 4, "dark_oak_log");
	}

	/** Arches side by side, the ones in the middle broken away. */
	private static void viaduct(Vista v, int arches, int y0, int height, int width, String stone) {
		int from = -arches * width / 2;
		for (int i = 0; i <= arches; i++) {
			int u = from + i * width;
			boolean broken = i == arches / 2 + 1;
			v.box(u - 2, y0 + (i % 2) * 5, 0, u + 2, y0 + height - (broken ? 14 : 0), 4, stone);
			if (i < arches && i != arches / 2 && i != arches / 2 + 1) {
				v.arch(u + width / 2 + 1, y0 + height - 6, 0, width / 2 - 2, 3, 5, stone);
				v.box(u, y0 + height, 0, u + width, y0 + height + 2, 4, stone);
				for (int k = 0; k < width; k += 3) v.box(u + k, y0 + height + 3, 0, u + k, y0 + height + 4, 0, stone);
			}
		}
	}

	private static void clouds(Arena a, String white, int count, int low, int high) {
		for (int i = 0; i < count; i++) {
			Vista v = new Vista(a, i, 8);
			v.cloud(v.pick(-45, 45), v.pick(low, high), v.pick(0, 40), v.pick(7, 13), white);
		}
	}

	/** Volcanoes with streams of lava, a fortress on tall legs and the bones of something large. */
	private static void inferno(Arena a, int turn) {
		int sea = a.bottom() + 6;
		String rock = "basalt*4 blackstone*4 smooth_basalt*3 deepslate magma_block*0.3";
		for (int i = 0; i < 2; i++) {
			Vista v = new Vista(a, turn + i * 2, 38);
			int u = i == 0 ? -6 : 10, h = TOP - sea + 62 - i * 14;
			Vista.Mountain m = v.mountain(u, 0, 40 - i * 5, sea, h, 0.35, rock, "magma_block*2 blackstone", TOP + 34);
			String lava = "shroomlight*2 orange_concrete*2 magma_block*0.5";
			for (int s = -1; s <= 1; s++) v.stream(m, 3, 3, s * 17, lava);
			v.cloud(u + 7, sea + h + 4, 4, 13, "gray_concrete_powder black_concrete_powder*2");
			v.cloud(u + 24, sea + h + 14, 6, 10, "gray_concrete_powder black_concrete_powder*2");
		}
		Vista v = new Vista(a, turn + 1, 24);
		String brick = "red_nether_bricks*3 nether_bricks*3 cracked_nether_bricks";
		viaduct(v, 5, sea - 1, TOP - sea + 8, 15, brick);
		for (int u : new int[] {-24, 24}) {
			v.tower(u, sea, 3, 7, 7, TOP - sea + 26, brick);
			v.tower(u, TOP + 27, 3, 8, 0.6, 13, "red_nether_bricks*3 nether_bricks");
			for (int k = 0; k < 3; k++) v.box(u - 1, TOP + 2 + k * 8, -4, u + 1, TOP + 5 + k * 8, -4, "shroomlight");
		}
		v = new Vista(a, turn + 3, 18);
		String bone = "bone_block*4 calcite";
		for (int k = -4; k <= 4; k++) {
			double lift = 8 - Math.abs(k) * 1.2;
			for (int s : new int[] {-1, 1}) {
				v.tube(k * 8, TOP - 12 + lift, 14, k * 8 + 2, TOP - 6 + lift, 14 + s * 11, 1.8, 1.6, bone);
				v.tube(k * 8 + 2, TOP - 6 + lift, 14 + s * 11, k * 8 + 4, sea, 14 + s * 7, 1.6, 0.9, bone);
			}
		}
		v.tube(-38, TOP - 14, 14, 36, TOP - 6, 14, 2.6, 2, bone);
		v.ball(44, TOP - 4, 12, 10, 8, 8, bone);
		v.box(40, TOP - 5, 2, 43, TOP - 2, 5, "shroomlight");
		v.box(46, TOP - 5, 2, 49, TOP - 2, 5, "shroomlight");
	}

	/** The door of the largest strongroom of all, and what was carried out of it. */
	private static void vault(Arena a, int turn) {
				for (int i = 0; i < 2; i++) {
			Vista v = new Vista(a, turn + i * 2, 24);
			int y = TOP + 6, r = 24;
			v.wheel(0, y, 8, 0, r + 9, 3, "polished_andesite*3 smooth_stone*2 stone_bricks");
			v.wheel(0, y, 5, r + 5, r + 8, 3, "gold_block*2 raw_gold_block chiseled_deepslate*2");
			v.wheel(0, y, 3, 0, r, 5, "polished_blackstone*3 polished_deepslate*3 blackstone");
			v.wheel(0, y, 1, r - 3, r, 2, "gold_block*3 raw_gold_block");
			v.wheel(0, y, 1, 12, 13.5, 2, "gold_block");
			for (int k = 0; k < 12; k++) {
				double t = Math.PI * k / 6;
				v.ball(Math.sin(t) * (r - 6), y + Math.cos(t) * (r - 6), 2, 2.4, 2.4, 2.4, "gold_block");
			}
			for (int k = 0; k < 5; k++) {
				double t = Math.PI * 2 * k / 5;
				v.tube(0, y, -2, Math.sin(t) * 9, y + Math.cos(t) * 9, -2, 1.2, 1, "gold_block*3 raw_gold_block");
				v.ball(Math.sin(t) * 10, y + Math.cos(t) * 10, -2, 1.8, 1.8, 1.8, "chiseled_deepslate gold_block");
			}
			v.ball(0, y, -1, 3.4, 3.4, 3.4, "sea_lantern*2 gold_block");
			v.island(0, y - r - 12, 0, 24, 22, 3, "deepslate_tiles*2 gold_block*0.7 polished_deepslate", "deepslate*3 blackstone*2 tuff");
		}
		for (int i = 0; i < 2; i++) {
			Vista v = new Vista(a, turn + 1 + i * 2, 22);
			// Mountains of coins on their own islands.
			int[][] hills = {{-24, -14, 15}, {14, -4, 12}, {36, 16, 8}};
			for (int[] h : hills) {
				v.island(h[0], TOP + h[1], 8, h[2], h[2] * 1.7, 1, "deepslate_tiles polished_deepslate", "deepslate*3 blackstone*2 tuff");
				v.mountain(h[0], 8, h[2] * 0.85, TOP + h[1], h[2] + 2, 0.2, "gold_block*4 raw_gold_block*2 yellow_concrete_powder", "gold_block", 400);
				for (int s : new int[] {-1, 1}) chain(v, h[0] + s * (h[2] - 4), TOP + h[1] + 1, TOP + 100, 11);
				for (int k = 0; k < 4; k++) {
					String gem = "emerald_block diamond_block redstone_block amethyst_block".split(" ")[k];
					v.ball(h[0] + v.pick(-h[2] / 2, h[2] / 2), TOP + h[1] + h[2] * 0.4 + 1, 8 - h[2] * 0.6, 1.6, 1.6, 1.6, gem);
				}
			}
		}
	}

	/** Links as tall as a house. */
	private static void chain(Vista v, int u, int from, int to, int w) {
		for (int y = from, i = 0; y < to; y += 7, i++) {
			boolean wide = i % 2 == 0;
			String iron = "polished_blackstone*2 polished_deepslate";
			if (wide) {
				v.box(u - 2, y, w, u - 2, y + 8, w, iron);
				v.box(u + 2, y, w, u + 2, y + 8, w, iron);
				v.box(u - 1, y, w, u + 1, y, w, iron);
				v.box(u - 1, y + 8, w, u + 1, y + 8, w, iron);
			} else {
				v.box(u, y, w - 2, u, y + 8, w - 2, iron);
				v.box(u, y, w + 2, u, y + 8, w + 2, iron);
				v.box(u, y, w - 1, u, y, w + 1, iron);
				v.box(u, y + 8, w - 1, u, y + 8, w + 1, iron);
			}
		}
	}

	/** On the edge of the crater: cranes, crystals in the rock and a skull that has been there for longer. */
	private static void volcano(Arena a, int turn) {
		for (int i = 0; i < 4; i++) {
			Vista v = new Vista(a, turn + i, 0);
			for (int k = 0; k < 3; k++) {
				// Geodes in the wall
				int u = -24 + k * 22 + v.pick(-4, 4), y = TOP - 24 + v.pick(0, 22);
				v.ball(u, y, 9, 6, 6, 5, "calcite*2 smooth_basalt");
				v.ball(u, y, 5, 4.4, 4.4, 5, "amethyst_block*3 purple_stained_glass budding_amethyst*0.5");
				for (int c = 0; c < 3; c++) v.tube(u, y, 5, u + v.pick(-6, 6), y + v.pick(-3, 6), -1, 1.3, 0.3, "amethyst_block purple_stained_glass*0.5");
			}
			// Peaks behind the rim
			v.mountain(v.pick(-30, 30), 38, 34, TOP - 10, 62, 0.7, "tuff*3 basalt*3 blackstone*2 deepslate*2", "magma_block smooth_basalt*4", TOP + 36);
		}
		for (int i = 0; i < 2; i++) {
			Vista v = new Vista(a, turn + i * 2, 14);
			int u = i == 0 ? -16 : 18, y = TOP + 10;
			String steel = "waxed_oxidized_copper*2 waxed_weathered_copper*2 waxed_exposed_copper";
			for (int[] leg : new int[][] {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) v.tube(u + leg[0], TOP - 12, 5 + leg[1], u + leg[0] / 3.0, y + 24, 5 + leg[1] / 3.0, 1, 0.8, steel);
			for (int k = 0; k < 4; k++) v.box(u - 3, TOP - 4 + k * 8, 2, u + 3, TOP - 4 + k * 8, 8, steel);
			int way = i == 0 ? 1 : -1;
			v.tube(u - 12 * way, y + 24, 5, u + 26 * way, y + 27, 5, 1.2, 0.9, steel);
			v.tube(u, y + 34, 5, u + 25 * way, y + 27, 5, 0.6, 0.5, "polished_deepslate");
			v.tube(u, y + 24, 5, u, y + 34, 5, 1.2, 0.8, steel);
			v.box(u - 14 * way - 2, y + 19, 3, u - 14 * way + 2, y + 24, 7, "polished_deepslate chiseled_deepslate");
			v.box(u + 22 * way, y + 2, 5, u + 22 * way, y + 26, 5, "iron_chain[axis=y]");
			v.box(u + 22 * way - 2, y - 2, 3, u + 22 * way + 2, y + 1, 7, "iron_block waxed_copper_block*2");
		}
		Vista v = new Vista(a, turn + 1, 6);
		String bone = "bone_block*4 calcite";
		v.ball(0, TOP + 8, 8, 13, 10, 9, bone);
		v.ball(0, TOP - 1, 2, 8, 5, 8, bone);
		v.box(-8, TOP + 7, -1, -4, TOP + 11, 2, "black_concrete");
		v.box(4, TOP + 7, -1, 8, TOP + 11, 2, "black_concrete");
		v.box(-7, TOP + 8, -2, -5, TOP + 10, -1, "shroomlight");
		v.box(5, TOP + 8, -2, 7, TOP + 10, -1, "shroomlight");
		for (int s : new int[] {-1, 1}) v.tube(s * 10, TOP + 14, 8, s * 24, TOP + 30, 4, 3, 0.6, bone);
	}

	/** A temple with a dome of copper, a line of statues and an aqueduct that still carries water. */
	private static void ruins(Arena a, int turn) {
		String stone = "sandstone*2 cut_sandstone*3 smooth_sandstone*2 mossy_stone_bricks*0.4";
		String copper = "waxed_oxidized_copper*2 waxed_oxidized_cut_copper*2 waxed_weathered_cut_copper";
		Vista v = new Vista(a, turn, 32);
		v.island(0, TOP - 8, 0, 27, 38, 3, GRASS, EARTH);
		for (int k = 0; k < 4; k++) v.tower(0, TOP - 6 + k * 2, 2, 20 - k * 2, 20 - k * 2, 2, stone);
		for (int k = 0; k < 14; k++) {
			double t = Math.PI * 2 * k / 14;
			v.box((int) Math.round(Math.sin(t) * 12), TOP + 2, 2 + (int) Math.round(Math.cos(t) * 12), (int) Math.round(Math.sin(t) * 12) + 1, TOP + 18, 3 + (int) Math.round(Math.cos(t) * 12), "quartz_pillar[axis=y]*3 smooth_sandstone");
		}
		v.tower(0, TOP + 2, 2, 8, 8, 16, stone);
		v.tower(0, TOP + 19, 2, 14, 14, 3, stone);
		v.ball(0, TOP + 21, 2, 12, 13, 12, copper);
		v.box(-1, TOP + 33, 1, 1, TOP + 38, 3, "gold_block");
		v.box(-2, TOP + 2, -7, 2, TOP + 10, -6, "shroomlight");
		v.fall(-20, -17, TOP - 64, TOP - 7, -16, "water");
		v.fall(17, 19, TOP - 56, TOP - 7, -18, "water");

		v = new Vista(a, turn + 1, 22);
		viaduct(v, 7, TOP - 46, 64, 12, stone);
		v.box(-42, TOP + 21, 1, -8, TOP + 21, 3, "water");
		v.fall(-7, -6, TOP - 40, TOP + 21, 2, "water");

		v = new Vista(a, turn + 2, 26);
		for (int i = 0; i < 3; i++) {
			int u = -30 + i * 30, y = TOP - 14 + (i % 2) * 12;
			v.island(u, y, 4, 12, 24, 1, GRASS, EARTH);
			v.box(u - 5, y + 1, 0, u + 5, y + 4, 8, stone);
			statue(v, u, y + 5, 4, i == 1);
		}
		v = new Vista(a, turn + 3, 26);
		v.island(-14, TOP + 2, 2, 17, 30, 14, GRASS, EARTH);
		v.fall(-20, -18, TOP - 48, TOP + 3, -11, "water");
		for (int i = 0; i < 4; i++) v.tree(-25 + i * 7, TOP + 9, -2 + v.pick(-4, 4), v.pick(4, 7), 4, "acacia_log", "acacia_leaves[persistent=true]*2 flowering_azalea_leaves[persistent=true]");
		v.island(24, TOP - 20, 6, 14, 26, 2, GRASS, EARTH);
		v.arch(24, TOP - 14, 5, 7, 4, 4, stone);
		v.box(13, TOP - 19, 5, 16, TOP - 13, 8, stone);
		v.box(32, TOP - 19, 5, 35, TOP - 13, 8, stone);
		clouds(a, "white_concrete*2 smooth_quartz", 8, TOP - 58, TOP - 38);
	}

	/** Somebody who was important once. One of them has lost the head. */
	private static void statue(Vista v, int u, int y, int w, boolean headless) {
		String marble = "smooth_quartz*4 calcite*2 diorite";
		v.tower(u, y, w, 4.6, 3, 11, marble);
		v.ball(u, y + 14, w, 4.6, 5.5, 3.2, marble);
		v.tube(u - 4, y + 17, w, u - 6, y + 10, w - 3, 1.5, 1.2, marble);
		v.tube(u + 4, y + 17, w, u + 7, y + 24, w - 1, 1.5, 1.2, marble);
		v.box(u + 7, y + 12, w - 2, u + 7, y + 34, w - 2, "waxed_oxidized_cut_copper");
		if (!headless) v.ball(u, y + 22, w, 3, 3.4, 3, marble);
	}

	/** A wall of mountains, a palace of ice, and colored light above it all. */
	private static void peaks(Arena a, int turn) {
		int base = a.bottom() - 20;
		String rock = "stone*4 diorite*2 calcite*2 andesite*2";
		for (int i = 0; i < 4; i++) {
			if (i == 1) continue;
			Vista v = new Vista(a, turn + i, 40);
			v.mountain(-24, 10, 46, base, 116 + v.pick(-8, 12), 0.8, rock, "snow_block*5 packed_ice*0.6", TOP - 6);
			v.mountain(30, 4, 38, base, 92 + v.pick(-8, 8), 0.8, rock, "snow_block*5 packed_ice*0.6", TOP - 10);
		}
		Vista v = new Vista(a, turn + 1, 32);
		v.mountain(0, 8, 36, base, TOP - base + 2, 0.4, rock, "snow_block*5 packed_ice*0.6", TOP - 24);
		String ice = "packed_ice*4 blue_ice*2 light_blue_stained_glass";
		int[][] spires = {{0, 6, 46, 6}, {-10, 4, 30, 2}, {10, 4, 34, 3}, {-18, 3, 20, 5}, {18, 3, 22, 5}, {-5, 3, 24, -5}, {6, 3, 20, -5}};
		for (int[] s : spires) {
			v.tower(s[0], TOP - 14, s[3], s[1], s[1] * 0.75, s[2], ice);
			v.tower(s[0], TOP - 14 + s[2], s[3], s[1] * 0.75 + 1, 0.3, s[1] * 4, "blue_ice*2 packed_ice");
			for (int k = 14; k < s[2] - 2; k += 7) v.box(s[0], TOP - 14 + k, s[3] - s[1], s[0], TOP - 12 + k, s[3] - s[1] + 1, "sea_lantern");
		}
		for (int i = 0; i < 4; i++) {
			// Curtains of light. Glass, so that the sky stays visible behind them.
			Vista sky = new Vista(a, turn + i, 34);
			String[] light = {"lime_stained_glass", "cyan_stained_glass", "light_blue_stained_glass", "purple_stained_glass"};
			int part = i;
			for (int band = 0; band < 2; band++) {
				int b = band;
				sky.step(() -> {
					for (int u = -62; u <= 62; u++) {
						double wave = sky.noise(u * 0.045, 11 + b, part) * 20;
						int high = 15 + (int) (sky.noise(u * 0.11, 14 + b, part) * 9), low = TOP + 68 + b * 14 + (int) (sky.noise(u * 0.05, 17, b) * 8);
						for (int k = 0; k < high; k++) sky.set(u, low + k, 22 - b * 18 + (int) wave, light[Math.min(3, k * 4 / high)]);
					}
				});
			}
		}
	}

	/** An island with a lighthouse, a whale that comes up for air, and a ship on the rocks. */
	private static void ocean(Arena a, int turn) {
		int sea = TOP - 15;
		String rock = "stone*4 andesite*2 mossy_cobblestone tuff";
		Vista v = new Vista(a, turn, 34);
		v.mountain(2, 2, 30, sea - 7, 26, 0.3, rock, GRASS, sea + 3);
		v.tower(-2, sea + 8, 2, 6, 4, 12, "white_concrete*4 smooth_quartz");
		v.tower(-2, sea + 21, 2, 4.8, 4.4, 9, "red_concrete*4 red_terracotta");
		v.tower(-2, sea + 31, 2, 4.4, 3.8, 9, "white_concrete*4 smooth_quartz");
		v.tower(-2, sea + 41, 2, 5.6, 5.6, 1, "polished_blackstone");
		v.tower(-2, sea + 43, 2, 3.2, 3.2, 5, "sea_lantern*3 shroomlight*2 glowstone");
		v.tower(-2, sea + 49, 2, 4.6, 0.4, 5, "red_concrete*4 red_terracotta");
		v.box(9, sea - 2, -5, 17, sea + 8, 2, rock);
		v.box(9, sea + 9, -5, 17, sea + 15, 2, "white_concrete*3 calcite");
		for (int k = 0; k < 5; k++) v.box(8 + k, sea + 16 + k, -6, 18 - k, sea + 16 + k, 3, "spruce_planks*2 dark_oak_planks");
		v.box(12, sea + 11, -6, 14, sea + 13, -6, "shroomlight");
		for (int i = 0; i < 3; i++) v.tree(-18 + i * 5, sea + 8, -6 + i * 3, 6, 3.4, "spruce_log", "spruce_leaves[persistent=true]");

		v = new Vista(a, turn + 1, 24);
		String skin = "blue_terracotta*2 cyan_terracotta*2 light_blue_terracotta", belly = "white_terracotta*2 calcite";
		v.ball(-2, sea + 6, 6, 22, 11, 9, skin);
		v.ball(-6, sea + 2, 4, 17, 8.6, 9, belly);
		v.ball(-11, sea + 7, -2, 1.6, 1.6, 1.6, "black_concrete");
		v.tube(16, sea + 8, 6, 34, sea + 22, 8, 6, 2, skin);
		v.tube(34, sea + 22, 8, 27, sea + 32, 4, 2.6, 1.2, skin);
		v.tube(34, sea + 22, 8, 45, sea + 28, 4, 2.6, 1.2, skin);
		v.tube(-4, sea, -2, 4, sea - 3, -10, 2.4, 1, skin);
		v.step(() -> {
			Vista w = new Vista(a, turn + 1, 24);
			for (int k = 0; k < 16; k++) for (int s = -1; s <= 1; s++) w.set(-6 + s * (k / 4), sea + 17 + (s == 0 ? k : Math.min(k, 26 - k)), 6, "light_blue_stained_glass*2 white_stained_glass");
		});

		v = new Vista(a, turn + 2, 26);
		ship(v, sea);
		v = new Vista(a, turn + 3, 34);
		Vista.Mountain m = v.mountain(-20, 6, 30, sea - 6, 62, 0.6, rock, GRASS, sea + 16);
		v.mountain(20, 8, 25, sea - 6, 44, 0.6, rock, GRASS, sea + 12);
		v.stream(m, 3, 6, 8, "water");
		v.arch(2, sea - 2, -16, 8, 5, 6, rock);
		for (int i = 0; i < 4; i++) v.tree(8 + i * 5, sea + 16, 4 + v.pick(-3, 3), 5, 3.2, "oak_log", "oak_leaves[persistent=true]");
	}

	private static void ship(Vista v, int sea) {
		String wood = "dark_oak_planks*4 spruce_planks*2 stripped_dark_oak_log";
		v.mountain(2, 6, 28, sea - 7, 13, 0.5, "stone*3 andesite mossy_cobblestone", "stone", 400);
		v.step(() -> {
			// It leans back a little, the bow points up.
			for (int t = -26; t <= 26; t++) {
				double w = 7 * Math.pow(Math.max(0, 1 - Math.pow(Math.abs(t) / 27.0, 3)), 0.6);
				int lift = sea - 4 + (t + 26) / 5;
				for (int k = 0; k < 11; k++) {
					double half = w * Math.min(1, 0.35 + k * 0.13);
					for (int s = (int) -Math.ceil(half); s <= Math.ceil(half); s++) {
						if (Math.abs(s) < half - 1 && k > 0 && k != 8) continue;
						if (v.noise(t * 0.2, k * 0.2, s * 0.1) > 0.42) continue;
						v.set(t, lift + k, 4 + s, k == 9 ? "stripped_oak_log[axis=x]" : wood);
					}
				}
			}
		});
		v.box(-25, sea + 9, -1, -16, sea + 17, 9, wood);
		v.box(-23, sea + 12, -2, -18, sea + 14, -2, "shroomlight");
		int[][] masts = {{-10, 40}, {8, 34}};
		for (int[] m : masts) {
			v.box(m[0], sea + 4, 4, m[0] + 1, sea + 4 + m[1], 5, "spruce_log[axis=y]");
			for (int row = 0; row < 2; row++) {
				int y = sea + 18 + row * 12, wide = 11 - row * 3;
				v.box(m[0] - wide, y + 9, 3, m[0] + wide, y + 9, 3, "spruce_planks");
				v.step(() -> {
					for (int u = -wide; u <= wide; u++) for (int k = 0; k < 9; k++) if (v.noise((m[0] + u) * 0.22, y + k * 0.22, 5) < 0.28) v.set(m[0] + u, y + k, 2 - (int) (Math.sin(k / 9.0 * Math.PI) * 2), "white_wool*4 light_gray_wool");
				});
			}
		}
	}

	/** Two clock towers, wheels as large as houses and an airship at anchor. */
	private static void clockwork(Arena a, int turn) {
		String brass = "waxed_cut_copper*3 waxed_copper_block waxed_exposed_cut_copper*2", brick = "bricks*5 granite polished_granite";
		Vista v = new Vista(a, turn, 28);
		v.box(-9, TOP - 60, 0, 9, TOP + 40, 0, brick);
		v.box(-9, TOP - 60, 1, -9, TOP + 40, 18, brick);
		v.box(9, TOP - 60, 1, 9, TOP + 40, 18, brick);
		for (int u : new int[] {-10, 9}) v.box(u, TOP - 60, -1, u + 1, TOP + 42, 0, "polished_andesite*2 stone_bricks");
		for (int k = 0; k < 6; k++) v.box(-10, TOP - 52 + k * 18, -1, 10, TOP - 51 + k * 18, -1, "waxed_oxidized_cut_copper");
		clock(v, 0, TOP + 26, -1);
		for (int k = 0; k <= 11; k++) v.box(-11 + k, TOP + 41 + k * 2, -2 + k, 11 - k, TOP + 42 + k * 2, 20 - k, "waxed_oxidized_cut_copper*2 waxed_oxidized_copper");
		v.box(0, TOP + 64, 9, 0, TOP + 72, 9, "gold_block");
		for (int k = 0; k < 4; k++) for (int u : new int[] {-5, 4}) v.box(u, TOP - 44 + k * 14, -1, u + 1, TOP - 38 + k * 14, -1, "shroomlight");
		v.gear(-30, TOP + 4, 10, 17, brass);
		v.gear(-31, TOP + 38, 13, 12, "waxed_weathered_cut_copper*2 waxed_oxidized_cut_copper");
		v.gear(30, TOP - 8, 10, 14, "waxed_weathered_cut_copper*2 waxed_oxidized_cut_copper");

		v = new Vista(a, turn + 1, 24);
		airship(v, -4, TOP + 24, 12);
		v.gear(34, TOP - 18, 14, 15, brass);
		v = new Vista(a, turn + 2, 30);
		v.gear(0, TOP + 2, 12, 26, brass);
		v.gear(36, TOP + 24, 15, 13, "waxed_exposed_cut_copper*2 waxed_copper_block");
		v.gear(-36, TOP + 20, 15, 14, "waxed_weathered_cut_copper*2 waxed_oxidized_cut_copper");
		v.tube(-60, TOP - 32, 18, 60, TOP - 32, 18, 3, 3, "waxed_copper_block*3 waxed_exposed_copper");
		v = new Vista(a, turn + 3, 28);
		for (int i = 0; i < 4; i++) {
			// A factory: chimneys with smoke that has stopped as well.
			int u = -30 + i * 20, h = 60 + (i * 37 % 26);
			v.tower(u, TOP - 50, 10, 5, 3.4, h, brick);
			v.tower(u, TOP - 50 + h, 10, 4.4, 4.4, 2, "waxed_oxidized_copper");
			v.ball(u + 3, TOP - 42 + h, 11, 5, 4, 4, "gray_wool light_gray_wool*2");
			v.ball(u + 9, TOP - 35 + h, 12, 7, 5, 5, "gray_wool light_gray_wool*2");
		}
		v.box(-38, TOP - 50, 0, 38, TOP - 14, 4, brick);
		for (int i = 0; i < 9; i++) v.box(-35 + i * 8, TOP - 32, -1, -31 + i * 8, TOP - 21, -1, "shroomlight*3 orange_stained_glass");
	}

	private static void clock(Vista v, int u, int y, int w) {
		v.wheel(u, y, w - 1, 0, 8, 1, "white_concrete*3 smooth_quartz");
		v.wheel(u, y, w - 2, 7.6, 9.4, 2, "gold_block*2 raw_gold_block");
		v.step(() -> {
			for (int i = 0; i < 12; i++) v.set(u + (int) Math.round(Math.sin(Math.PI / 6 * i) * 6.4), y + (int) Math.round(Math.cos(Math.PI / 6 * i) * 6.4), w - 2, "black_concrete");
		});
		// It stopped at five to twelve.
		v.tube(u, y, w - 2, u - 3, y + 5, w - 2, 0.4, 0.4, "black_concrete");
		v.tube(u, y, w - 2, u - 1, y + 4, w - 2, 0.4, 0.4, "black_concrete");
	}

	private static void airship(Vista v, int u, int y, int w) {
		v.ball(u, y, w, 27, 10, 10, "red_wool*4 red_terracotta");
		for (int k = -2; k <= 2; k++) {
			double r = 10.3 * Math.sqrt(1 - Math.pow(k * 9 / 27.5, 2));
			int at = u + k * 9;
			v.step(() -> {
				for (double t = 0; t < Math.PI * 2; t += 0.06) v.set(at, y + (int) Math.round(Math.sin(t) * r), w + (int) Math.round(Math.cos(t) * r), "waxed_cut_copper gold_block");
			});
		}
		for (int s : new int[] {-1, 1}) {
			v.tube(u + 22, y, w, u + 33, y + s * 9, w, 1.4, 1, "waxed_cut_copper*2 red_wool");
			v.tube(u + 22, y, w, u + 33, y, w + s * 9, 1.4, 1, "waxed_cut_copper*2 red_wool");
		}
		v.box(u - 9, y - 17, w - 3, u + 9, y - 13, w + 3, "dark_oak_planks*3 stripped_dark_oak_log");
		v.box(u - 7, y - 15, w - 4, u + 7, y - 14, w - 4, "shroomlight");
		for (int k : new int[] {-8, 8}) for (int s : new int[] {-3, 3}) v.box(u + k, y - 12, w + s, u + k, y - 8, w + s, "iron_chain[axis=y]");
	}

	/** The inhabitants of the room: a bear, a rocket, a duck and letters that somebody lined up. */
	private static void toybox(Arena a, int turn) {
		Vista v = new Vista(a, turn, 32);
		String fur = "brown_wool*6 brown_terracotta", light = "white_terracotta*2 calcite";
		int y = TOP - 26;
		v.ball(0, y + 12, 8, 18, 18, 14, fur);
		v.ball(0, y + 11, -3, 11, 12, 5, light);
		v.ball(0, y + 38, 6, 13, 12, 11, fur);
		for (int s : new int[] {-1, 1}) {
			v.ball(s * 11, y + 49, 7, 5, 5, 3.4, fur);
			v.ball(s * 11, y + 49, 4.4, 3, 3, 1.6, "pink_wool");
			v.ball(s * 5, y + 41, -4.2, 1.7, 2, 1.6, "black_concrete");
			v.ball(s * 14, y - 2, -4, 7, 7, 10, fur);
			v.ball(s * 14, y - 2, -14, 4.4, 4.4, 1.6, "pink_wool");
			v.tube(s * 16, y + 20, 5, s * 24, y + 8, -4, 5, 4, fur);
		}
		v.ball(0, y + 34, -5, 5.4, 4.4, 3.6, light);
		v.ball(0, y + 36.5, -8.2, 2, 1.6, 1.4, "black_concrete");
		v.box(-6, y + 26, -6, 6, y + 28, -4, "red_wool");
		v.ball(-6, y + 27, -7, 4, 3, 1.8, "red_wool");
		v.ball(6, y + 27, -7, 4, 3, 1.8, "red_wool");

		v = new Vista(a, turn + 1, 28);
		letters(v, -45, TOP - 20, 4, 3, "blue", " ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #");
		letters(v, -26, TOP - 12, 8, 3, "red", "#### ", "#   #", "#   #", "#### ", "#   #", "#   #", "#### ");
		letters(v, -7, TOP - 20, 4, 3, "yellow", " ####", "#    ", "#    ", "#    ", "#    ", "#    ", " ####");
		duck(v, 32, TOP - 16, 8);

		v = new Vista(a, turn + 2, 28);
		int foot = TOP - 30;
		v.tower(0, foot, 8, 7, 9, 18, "white_concrete*5 light_gray_concrete");
		v.tower(0, foot + 19, 8, 9, 7.4, 18, "white_concrete*5 light_gray_concrete");
		v.tower(0, foot + 38, 8, 7.4, 0.6, 18, "red_concrete");
		v.tower(0, foot + 6, 8, 8.6, 8.6, 2, "red_concrete");
		v.ball(0, foot + 26, 0, 5, 5, 2.4, "yellow_concrete");
		v.ball(0, foot + 26, -1.6, 3.5, 3.5, 2, "light_blue_concrete");
		for (int s : new int[] {-1, 1}) {
			v.tube(s * 7, foot + 12, 8, s * 16, foot - 4, 8, 2.4, 1.6, "red_concrete");
			v.box(Math.min(s * 14, s * 18), foot - 10, 7, Math.max(s * 14, s * 18), foot - 2, 9, "red_concrete");
		}
		v.tower(0, foot - 10, 8, 1, 6, 9, "orange_wool*2 yellow_wool*2 red_wool");
		ballOfToys(v, -34, TOP - 6, 6, 11, "yellow", "blue");
		ballOfToys(v, 34, TOP + 10, 10, 9, "lime", "white");

		v = new Vista(a, turn + 3, 30);
		for (int i = 0; i < 6; i++) {
			// Bricks somebody piled up into a pyramid
			int row = i < 3 ? 0 : i < 5 ? 1 : 2, at = i < 3 ? i : i < 5 ? i - 3 : 0;
			int u = -44 + at * 20 + row * 10, by = TOP - 30 + row * 17;
			String color = TOYS[i], other = TOYS[(i + 3) % 8];
			v.box(u, by, 0, u + 16, by + 16, 0, color + "_concrete");
			v.box(u, by, 1, u, by + 16, 16, color + "_concrete");
			v.box(u + 16, by, 1, u + 16, by + 16, 16, color + "_concrete");
			v.box(u, by + 16, 1, u + 16, by + 16, 16, color + "_concrete");
			v.box(u + 3, by + 3, -1, u + 13, by + 13, -1, "white_concrete");
			switch (i % 3) {
				case 0 -> v.wheel(u + 8, by + 8, -2, 0, 3.6, 1, other + "_concrete");
				case 1 -> v.box(u + 5, by + 5, -2, u + 11, by + 11, -2, other + "_concrete");
				default -> {
					for (int k = 0; k < 7; k++) v.box(u + 5 + k / 2, by + 5 + k, -2, u + 11 - k / 2, by + 5 + k, -2, other + "_concrete");
				}
			}
		}
		duck(v, 36, TOP - 8, 6);
	}

	private static void letters(Vista v, int u, int y, int w, int scale, String color, String... rows) {
		v.picture(u, y, w, 5, scale, c -> color + "_concrete", rows);
	}

	private static void ballOfToys(Vista v, int u, int y, int w, int r, String one, String two) {
		v.step(() -> {
			for (int x = -r; x <= r; x++) for (int k = -r; k <= r; k++) for (int z = -r; z <= r; z++) {
				double d = Math.sqrt(x * x + k * k + z * z);
				if (d < r && d > r - 1.8) v.set(u + x, y + k, w + z, Math.abs(k) < r * 0.22 ? "white_concrete" : (k > 0 ? one : two) + "_concrete");
			}
		});
	}

	private static void duck(Vista v, int u, int y, int w) {
		v.ball(u, y, w, 14, 8.5, 10, "yellow_concrete*5 yellow_wool");
		v.ball(u - 7, y + 13, w, 7.5, 7.5, 7, "yellow_concrete*5 yellow_wool");
		v.ball(u - 15, y + 11, w, 4, 1.8, 3.4, "orange_concrete");
		v.ball(u - 10, y + 15, w - 6, 1.5, 1.5, 1.4, "black_concrete");
		v.tube(u + 9, y + 4, w, u + 17, y + 10, w, 4, 1, "yellow_concrete*5 yellow_wool");
		v.ball(u + 2, y + 1, w - 9, 7, 4, 2.4, "yellow_wool");
	}

	/** A dead star that swallows light, a city that nobody has seen from inside, and a ship above it. */
	private static void abyss(Arena a, int turn) {
		Vista sun = new Vista(a, 2, 46);
		int y = TOP + 26;
		sun.ball(0, y, 8, 17, 17, 17, "black_concrete");
		sun.step(() -> {
			// The disc around it is tilted. Behind the star it is bent upwards, as it should be.
			for (int u = -46; u <= 46; u++) for (int w = -46; w <= 46; w++) {
				double d = Math.hypot(u, w);
				if (d < 23 || d > 44 + sun.noise(u * 0.1, 3, w * 0.1) * 4 || sun.noise(d * 0.35, 2, Math.atan2(u, w) * 2) > 0.35) continue;
				int lift = (int) Math.round(u * 0.25 + w * 0.34);
				sun.set(u, y + lift, 8 + w, d < 29 ? "ochre_froglight*3 shroomlight" : d < 35 ? "shroomlight*4 orange_concrete" : d < 40 ? "pearlescent_froglight*2 shroomlight magenta_concrete*2" : "pearlescent_froglight purple_concrete*2 magenta_concrete*2");
			}
		});
		sun.wheel(0, y, 9, 18, 20.5, 1, "ochre_froglight*2 shroomlight");

		Vista v = new Vista(a, 1, 26);
		String wall = "purpur_block*4 end_stone_bricks*2 purpur_pillar";
		v.island(-4, TOP - 14, 4, 27, 40, 3, "end_stone", "end_stone*5 obsidian*0.6");
		int[][] towers = {{-16, 46, 4}, {-2, 62, 6}, {12, 36, 2}, {20, 24, 8}};
		for (int[] t : towers) {
			for (int k = 0; k < t[1]; k += 14) {
				int wide = 4 + (k / 14 % 2) * 2;
				v.tower(t[0], TOP - 14 + k, t[2], wide, wide, 12, wall);
				v.tower(t[0], TOP - 2 + k, t[2], wide + 2, wide + 2, 1, "purpur_pillar end_stone_bricks");
				v.box(t[0], TOP - 9 + k, t[2] - wide, t[0] + 1, TOP - 7 + k, t[2] - wide, "magenta_stained_glass pearlescent_froglight*2");
			}
			v.box(t[0], TOP - 14 + t[1], t[2], t[0], TOP - 4 + t[1], t[2], "end_rod[facing=up]");
		}
		v.tube(-16, TOP + 14, 4, -2, TOP + 16, 6, 1.6, 1.6, wall);
		endShip(v, 38, TOP + 32, 10);

		Vista gate = new Vista(a, 3, 28);
		for (int i = 0; i < 4; i++) {
			int u = -36 + i * 24, h = 34 + (i * 29 % 30);
			gate.island(u, TOP - 18 + (i % 2) * 9, 8, 9, 20, 0, "end_stone", "end_stone*5 obsidian*0.6");
			int foot = TOP - 18 + (i % 2) * 9;
			gate.tower(u, foot, 8, 4.6, 4.6, h, "crying_obsidian*3 purpur_block*2 obsidian");
			gate.step(() -> {
				// A band of light winds around it.
				for (double t = 0; t < h - 2; t += 0.12) gate.set(u + (int) Math.round(Math.sin(t * 0.5) * 5.2), foot + 1 + (int) t, 8 - (int) Math.round(Math.cos(t * 0.5) * 5.2), "pearlescent_froglight");
			});
			gate.box(u - 1, TOP - 15 + (i % 2) * 9 + h, 7, u + 1, TOP - 13 + (i % 2) * 9 + h, 9, "pearlescent_froglight*2 magenta_stained_glass");
		}
	}

	private static void endShip(Vista v, int u, int y, int w) {
		String hull = "purpur_block*4 end_stone_bricks purpur_pillar";
		v.step(() -> {
			for (int t = -15; t <= 15; t++) for (int k = 0; k < 7; k++) {
				double half = 4.4 * Math.sqrt(Math.max(0, 1 - Math.pow(t / 15.5, 2))) * Math.min(1, 0.3 + k * 0.16);
				for (int s = (int) -Math.ceil(half); s <= Math.ceil(half); s++) if (Math.abs(s) >= half - 1 || k == 0 || k == 4) v.set(u + t, y + k, w + s, hull);
			}
		});
		v.box(u, y + 5, w, u, y + 24, w, "purpur_pillar");
		v.box(u - 8, y + 12, w, u + 8, y + 20, w, "magenta_wool*2 purple_wool");
		v.box(u - 18, y + 5, w - 1, u - 16, y + 7, w + 1, "obsidian");
	}

	/** The rest of the town: a cathedral, a row of houses, a bridge with a piece missing. */
	private static void town(Arena a, int turn) {
		String stone = "stone_bricks*5 cracked_stone_bricks mossy_stone_bricks andesite*2";
		String ground = "stone_bricks*2 cobblestone*2 grass_block*2", body = "stone*3 cobblestone*2 dirt andesite";
		Vista v = new Vista(a, turn, 30);
		v.island(0, TOP - 14, 4, 28, 34, 1, ground, body);
		v.box(-12, TOP - 13, 0, 12, TOP + 18, 1, stone);
		v.box(-12, TOP - 13, 1, -11, TOP + 12, 26, stone);
		v.box(11, TOP - 13, 1, 12, TOP + 12, 26, stone);
		for (int k = 0; k <= 12; k++) v.box(-13 + k, TOP + 12 + k, 0, 13 - k, TOP + 12 + k, 20 - k, "deepslate_tiles*3 cracked_deepslate_tiles");
		v.wheel(0, TOP + 9, -1, 0, 6.5, 1, "red_stained_glass blue_stained_glass yellow_stained_glass magenta_stained_glass");
		v.wheel(0, TOP + 9, 0, 0, 6.5, 1, "shroomlight");
		v.wheel(0, TOP + 9, -2, 6.4, 8, 2, "polished_diorite*3 calcite");
		v.box(-4, TOP - 13, -1, 4, TOP - 3, 0, "dark_oak_planks*3 stripped_dark_oak_log");
		for (int s : new int[] {-1, 1}) {
			// Only one of the towers still has its roof.
			int h = s < 0 ? 52 : 38;
			v.tower(s * 17, TOP - 14, 4, 6, 5.4, h, stone);
			if (s < 0) v.tower(s * 17, TOP - 13 + h, 4, 6.8, 0.4, 20, "deepslate_tiles*3 cracked_deepslate_tiles");
			for (int k = 14; k < h - 4; k += 12) v.box(s * 17 - 1, TOP - 14 + k, -2, s * 17 + 1, TOP - 9 + k, -1, "shroomlight*2 yellow_stained_glass");
		}
		v = new Vista(a, turn + 1, 24);
		viaduct(v, 5, TOP - 48, 52, 15, stone);
		for (int u : new int[] {-38, -23, 37}) {
			v.box(u, TOP + 8, 0, u, TOP + 12, 0, "polished_blackstone_wall");
			v.box(u, TOP + 13, 0, u, TOP + 13, 0, "shroomlight");
		}
		v = new Vista(a, turn + 2, 26);
		v.island(0, TOP - 16, 6, 30, 30, 1, ground, body);
		String[] walls = {"white_terracotta*3 calcite", "bricks*4 granite", "yellow_terracotta*3 smooth_sandstone", "light_blue_terracotta*3", "mud_bricks*3 packed_mud"};
		String[] roofs = {"dark_oak_planks*2 spruce_planks", "deepslate_tiles*2 cracked_deepslate_tiles", "bricks*2 red_terracotta"};
		for (int i = 0; i < 5; i++) house(v, -27 + i * 11, TOP - 15 + (i * 7 % 3), 2 + (i * 5 % 4), 9, 12 + (i * 11 % 9), walls[i], roofs[i % 3]);
		v = new Vista(a, turn + 3, 28);
		v.island(-16, TOP - 6, 4, 15, 26, 1, ground, body);
		windmill(v, -16, TOP - 4, 5);
		v.island(20, TOP - 20, 6, 17, 28, 1, ground, body);
		for (int i = 0; i < 2; i++) house(v, 10 + i * 11, TOP - 19, 2 + i * 3, 9, 13 + i * 5, walls[i + 1], roofs[i]);
		v.tree(33, TOP - 18, 4, 6, 4, "oak_log", "oak_leaves[persistent=true]*2 azalea_leaves[persistent=true]");
	}

	private static void house(Vista v, int u, int y, int w, int wide, int high, String wall, String roof) {
		v.box(u, y, w, u + wide, y + high, w, wall);
		v.box(u, y, w + 1, u, y + high, w + 10, wall);
		v.box(u + wide, y, w + 1, u + wide, y + high, w + 10, wall);
		for (int s : new int[] {0, wide}) v.box(u + s, y, w - 1, u + s, y + high, w - 1, "stripped_dark_oak_log[axis=y]");
		for (int k = 6; k < high; k += 6) v.box(u, y + k, w - 1, u + wide, y + k, w - 1, "stripped_dark_oak_log[axis=x]");
		for (int k = 2; k + 2 < high; k += 6) for (int x : new int[] {2, wide - 3}) v.box(u + x, y + k, w - 1, u + x + 1, y + k + 2, w - 1, k == 2 && x == 2 ? "dark_oak_planks" : "shroomlight*2 yellow_stained_glass");
		for (int k = 0; k <= wide / 2 + 1; k++) v.box(u - 1 + k, y + high + k, w - 2, u + wide + 1 - k, y + high + k, w + 11, roof);
	}

	/** Behind the beds: old trees, giant toadstools, a watering can and butterflies that sit still. */
	private static void garden(Arena a, int turn) {
		int foot = a.bottom() - 2;
		for (int i = 0; i < 4; i++) {
			Vista v = new Vista(a, turn + i, 2);
			String[] wings = {"orange", "light_blue", "pink", "yellow"};
			// Butterflies above, turned towards the middle
			butterfly(v, v.pick(-26, -12), TOP + v.pick(14, 26), 14, wings[i]);
			butterfly(v, v.pick(12, 28), TOP + v.pick(4, 16), 12, wings[(i + 2) % 4]);
			if (i % 2 == 0) {
				int u = i == 0 ? -8 : 9;
				v.tube(u, foot, 16, u + 3, TOP + 4, 14, 4.4, 2.6, "jungle_log*2 jungle_wood*3 mossy_cobblestone*0.4");
				v.tube(u + 3, TOP - 6, 14, u - 12, TOP + 10, 12, 2, 1, "jungle_wood");
				v.tube(u + 3, TOP - 2, 14, u + 16, TOP + 14, 12, 2, 1, "jungle_wood");
				String leaves = "jungle_leaves[persistent=true]*3 azalea_leaves[persistent=true]*2 flowering_azalea_leaves[persistent=true]";
				v.ball(u + 3, TOP + 13, 13, 13, 8, 9, leaves);
				v.ball(u - 13, TOP + 13, 12, 9, 6, 8, leaves);
				v.ball(u + 17, TOP + 17, 12, 9, 6, 8, leaves);
				for (int k = 0; k < 9; k++) v.box(u - 18 + k * 5, TOP - 4 + (k * 7 % 9), 7, u - 18 + k * 5, TOP + 10, 7, "azalea_leaves[persistent=true] flowering_azalea_leaves[persistent=true]");
			}
			toadstool(v, i % 2 == 0 ? 26 : -24, foot, 12, TOP - 14 + v.pick(-6, 6) - foot, 10, i % 2 == 0 ? "red" : "brown");
			toadstool(v, i % 2 == 0 ? -30 : 24, foot, 14, TOP - 26 + v.pick(-4, 6) - foot, 8, i % 2 == 0 ? "brown" : "red");
		}
		Vista v = new Vista(a, turn + 1, 4);
		String tin = "waxed_weathered_copper*2 waxed_weathered_cut_copper*2 waxed_oxidized_copper";
		int y = TOP - 14;
		v.tower(0, foot, 14, 3, 3, y - foot, "stripped_spruce_log*2 spruce_planks");
		v.tower(0, y, 14, 12, 10, 18, tin);
		v.tower(0, y + 18, 14, 10.6, 10.6, 1, "waxed_copper_block");
		v.tube(-10, y + 4, 14, -24, y + 22, 10, 2, 1.4, tin);
		v.wheel(-25, y + 23, 8, 0, 4, 2, "waxed_copper_block waxed_copper_grate");
		v.wheel(10, y + 10, 13, 6, 8, 3, "waxed_copper_block");
	}

	private static void toadstool(Vista v, int u, int foot, int w, int height, int r, String color) {
		v.tower(u, foot, w, 3, 2.2, height, "mushroom_stem");
		v.ball(u, foot + height, w, r, r * 0.6, r, color + "_mushroom_block");
		if (!color.equals("red")) return;
		for (int k = 0; k < 5; k++) v.ball(u - r * 0.7 + k * r * 0.35, foot + height + 1 + (k * 3 % 4), w - r * Math.sqrt(1 - Math.pow(k * 0.35 - 0.7, 2)) * 0.9, 1.3, 1.3, 1.3, "white_wool");
	}

	private static void butterfly(Vista v, int u, int y, int w, String color) {
		v.picture(u - 9, y, w, 1, 1, c -> c == 'b' ? "black_concrete" : c == 'w' ? "white_wool" : color + "_stained_glass",
				"      b   b      ", "bbb    b b    bbb", "bccbb  b b  bbccb", "bcwccb bbb bccwcb", "bccwccbbbbbccwccb", " bcccccbbbcccccb ", " bccccccbccccccb ", "  bbccccbccccbb  ", "   bcwccbccwcb   ", "  bcwccbbbccwcb  ", "  bcccb b bcccb  ", "   bbb     bbb   ");
	}
}
