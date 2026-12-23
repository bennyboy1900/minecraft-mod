package dev.lockout.quiz.arena;

import dev.lockout.quiz.Site;
import dev.lockout.quiz.Stagecraft;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The library of sets. Every one fills the whole hall: a painted sky on the walls, a floor to play on around the
 * middle, and scenery outside of it. The playing field itself stays free, games put into it what they need.
 */
public final class Sets {
	private static final Map<String, Built> ALL = new LinkedHashMap<>();

	private record Built(String title, Consumer<Site> plan) {
	}

	private record Ready(String title, String key, Consumer<Site> plan) implements Stagecraft {
		@Override
		public void build(Site s) {
			plan.accept(s);
		}
	}

	private Sets() {
	}

	public static List<String> names() {
		return List.copyOf(ALL.keySet());
	}

	public static Stagecraft of(String name) {
		Built b = ALL.get(name);
		return new Ready(b.title, name, b.plan);
	}

	/** A set with something extra in the middle. The key says what, so that it is not taken for the plain one. */
	public static Stagecraft of(String name, String key, Consumer<Site> extra) {
		Built b = ALL.get(name);
		return new Ready(b.title, name + "/" + key, b.plan.andThen(extra));
	}

	// ------------------------------------------------------------------ pieces

	/** Paints walls and ceiling. The palettes go from the horizon up, the last one is the ceiling. */
	static void sky(Site s, String... bands) {
		s.slices(-32, 31, i -> {
			for (int y = -28; y <= 39; y++) {
				int band = Math.clamp((int) ((Math.max(0, y) + s.noise(i * 0.15, y * 0.2, 3) * 2.5) / 40.0 * bands.length), 0, bands.length - 1);
				s.set(i, y, -32, bands[band]);
				s.set(-32, y, i, bands[band]);
				s.set(31, y, i, bands[band]);
				boolean opening = y >= 0 && y <= 18 && (Math.abs(i) <= 15 || Math.abs(i) >= 21 && Math.abs(i) <= 25);
				if (!opening) s.set(i, y, 31, bands[band]);
			}
			for (int z = -32; z <= 31; z++) s.set(i, 40, z, bands[bands.length - 1]);
		});
	}

	static void clouds(Site s, String block) {
		s.slices(-30, 30, x -> {
			for (int z = -30; z <= 30; z++) if (s.noise(x * 0.09, 7, z * 0.09) > 0.32) s.set(x, 38, z, block);
		});
	}

	/** Invisible lamps, so that nothing lies in the dark. */
	static void lamps(Site s, int level) {
		s.step(() -> {
			for (int x = -28; x <= 28; x += 7) for (int z = -28; z <= 28; z += 7) {
				s.add(x, 7, z, "light[level=" + level + "]");
				s.add(x, 20, z, "light[level=" + level + "]");
			}
		});
	}

	/** Ground up to the walls. The upper layer lies at -1, so that everybody stands at height 0. */
	static void ground(Site s, String top, String below) {
		s.slices(-31, 30, x -> {
			for (int z = -31; z <= 30; z++) {
				s.set(x, -1, z, top);
				s.set(x, -2, z, below);
				s.set(x, -3, z, below);
			}
		});
	}

	/** Hills that start at the edge of the field and grow towards the walls. */
	static void hills(Site s, double from, double height, String top, String body) {
		s.slices(-31, 30, x -> {
			for (int z = -31; z <= 30; z++) {
				double d = Math.hypot(x, z);
				// The side of the gates stays low, or nobody could look in.
				double open = z > 8 && Math.abs(x) < 17 ? 0 : 1;
				int h = (int) Math.round(Math.max(0, d - from) / (32 - from) * height * (0.75 + 0.5 * s.noise(x * 0.12, 1, z * 0.12)) * open);
				for (int y = 0; y < h; y++) s.set(x, y, z, y == h - 1 ? top : body);
			}
		});
	}

	static int top(Site s, int x, int z) {
		for (int y = 30; y > -3; y--) if (!s.air(x, y, z)) return y + 1;
		return 0;
	}

	static void spruce(Site s, int x, int z, int height, boolean snow) {
		int y = top(s, x, z);
		for (int i = 0; i < height; i++) s.set(x, y + i, z, "spruce_log");
		for (int i = 2; i <= height; i++) {
			double r = (height - i) * 0.36 * (i % 2 == 0 ? 1 : 0.62) + 0.4;
			int yy = y + i;
			s.disc(x, z, r, (a, b) -> {
				if (s.air(a, yy, b)) s.set(a, yy, b, "spruce_leaves[persistent=true]");
				if (snow) s.add(a, yy + 1, b, "snow[layers=2]");
			});
		}
		s.set(x, y + height, z, "spruce_leaves[persistent=true]");
	}

	static void oak(Site s, int x, int z, int height, String log, String leaves) {
		int y = top(s, x, z);
		s.blob(x, y + height, z, 3.2, 2.4, 3.2, leaves);
		for (int i = 0; i < height; i++) s.set(x, y + i, z, log);
	}

	/** A small house with a roof and warm windows. Its door looks to the middle. */
	static void house(Site s, int x, int z, int w, int d, int h, String wall, String post, String roof, boolean snow) {
		int y = top(s, x, z);
		int x1 = x + w, z1 = z + d;
		s.box(x, y - 1, z, x1, y - 1, z1, post.contains("log") ? post : wall);
		s.walls(x, y, z, x1, y + h, z1, wall);
		for (int i = 0; i <= h; i++) {
			s.set(x, y + i, z, post);
			s.set(x1, y + i, z, post);
			s.set(x, y + i, z1, post);
			s.set(x1, y + i, z1, post);
		}
		s.box(x + 1, y, z + 1, x1 - 1, y + h, z1 - 1, "air");
		int mx = (x + x1) / 2, mz = (z + z1) / 2;
		for (int[] p : new int[][] {{mx, z}, {mx, z1}, {x, mz}, {x1, mz}}) {
			s.set(p[0], y + 1, p[1], "yellow_stained_glass");
			s.set(p[0], y + 2, p[1], "yellow_stained_glass");
		}
		s.set(mx, y + 1, mz, "lantern");
		s.set(mx, y, mz, "shroomlight");
		for (int i = 0; i <= w / 2 + 1; i++) {
			int yy = y + h + i;
			for (int zz = z - 1; zz <= z1 + 1; zz++) {
				s.set(x - 1 + i, yy, zz, roof + "_stairs[facing=east]");
				s.set(x1 + 1 - i, yy, zz, roof + "_stairs[facing=west]");
				if (snow) {
					s.add(x - 1 + i, yy + 1, zz, "snow[layers=2]");
					s.add(x1 + 1 - i, yy + 1, zz, "snow[layers=2]");
				}
			}
			for (int xx = x + i; xx <= x1 - i; xx++) {
				s.set(xx, yy, z, wall);
				s.set(xx, yy, z1, wall);
			}
		}
	}

	static void rock(Site s, int x, int z, double r, String block) {
		s.blob(x, top(s, x, z) + r * 0.3, z, r, r * 0.8, r, block);
	}

	static void post(Site s, int x, int z, int height, String pole, String lamp) {
		int y = top(s, x, z);
		for (int i = 0; i < height; i++) s.set(x, y + i, z, pole);
		s.set(x, y + height, z, lamp);
	}

	/** Rows of seats behind the field, with a rail of light. */
	static void stands(Site s, double from, int rows, String step, String seat, String light) {
		for (int row = 0; row < rows; row++) {
			int r = row;
			s.step(() -> s.ring(0, 0, from + r * 2, from + r * 2 + 2, (x, z) -> {
				if (z > 10 && Math.abs(x) < 17 || Math.abs(x) > 31 || Math.abs(z) > 31) return;
				for (int y = 0; y <= r + 2; y++) s.set(x, y, z, step);
				boolean outer = Math.hypot(x, z) > from + r * 2 + 1;
				s.set(x, r + 3, z, outer ? seat : r == 0 ? "air" : "air");
				if (!outer && (x + z) % 5 == 0) s.set(x, r + 2, z, light);
			}));
		}
	}

	/** A wall around the field, open towards the gates only above eye level. */
	static void rail(Site s, double radius, int height, String block, String cap) {
		s.step(() -> s.ring(0, 0, radius, radius + 1, (x, z) -> {
			int h = z > 6 && Math.abs(x) < 15 ? 1 : height;
			for (int y = 0; y < h; y++) s.set(x, y, z, block);
			s.set(x, h, z, cap);
			for (int y = h + 1; y < 9; y++) s.add(x, y, z, "barrier");
		}));
	}

	static void disc(Site s, double radius, int y, String block) {
		s.step(() -> s.disc(0, 0, radius, (x, z) -> s.set(x, y, z, block)));
	}

	/** An arch that stands across the way, in x direction. */
	static void arch(Site s, int x, int z, int half, int height, String block, String trim) {
		for (int i = -half; i <= half; i++) {
			int top = height + (int) Math.round(Math.sqrt(Math.max(0, half * half - i * i)) * 0.8);
			for (int y = 0; y <= top + 1; y++) if (Math.abs(i) >= half - 1 || y >= top) s.set(x + i, y, z, Math.abs(i) == half || y == top + 1 ? trim : block);
		}
	}

	private static void set(String name, String title, Consumer<Site> plan) {
		ALL.put(name, new Built(title, plan));
	}

	// ------------------------------------------------------------------ the sets

	static {
		set("colosseum", "Kolosseum", s -> {
			sky(s, "orange_terracotta*2 yellow_terracotta", "yellow_terracotta white_terracotta", "white_terracotta light_blue_concrete", "light_blue_concrete");
			ground(s, "sand*4 red_sand smooth_sandstone", "sandstone");
			rail(s, 18, 3, "cut_sandstone*2 sandstone", "smooth_sandstone");
			stands(s, 19, 5, "sandstone smooth_sandstone", "red_wool*2 sandstone_slab", "ochre_froglight");
			s.step(() -> {
				for (int i = 0; i < 16; i++) {
					double a = i * Math.PI / 8 + Math.PI / 16;
					int x = (int) Math.round(Math.sin(a) * 28), z = (int) Math.round(Math.cos(a) * 28);
					if (z > 12 && Math.abs(x) < 18) continue;
					s.box(x - 1, 0, z - 1, x + 1, 15, z + 1, "cut_sandstone sandstone");
					s.box(x - 2, 16, z - 2, x + 2, 16, z + 2, "smooth_sandstone");
					s.set(x, 17, z, "campfire");
					s.box(x, 9, z, x, 13, z, "red_wool");
				}
				for (int[] g : new int[][] {{0, -19}, {-19, 0}, {19, 0}}) {
					boolean side = g[0] != 0;
					for (int i = -2; i <= 2; i++) for (int y = 0; y < 5; y++) {
						String b = Math.abs(i) == 2 || y == 4 ? "chiseled_sandstone" : "iron_bars";
						s.live(side ? g[0] : i, y, side ? i : g[1], b);
					}
				}
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6;
					int x = (int) Math.round(Math.sin(a) * 17), z = (int) Math.round(Math.cos(a) * 17);
					s.set(x, 0, z, "polished_andesite_wall".replace("polished_", ""));
					s.set(x, 1, z, "torch");
				}
			});
			lamps(s, 13);
		});
		set("crypt", "Gruft", s -> {
			sky(s, "deepslate tuff", "deepslate*2 cobbled_deepslate", "black_concrete");
			ground(s, "stone_bricks*3 cracked_stone_bricks mossy_stone_bricks", "deepslate");
			rail(s, 18, 4, "deepslate_bricks*3 cracked_deepslate_bricks", "deepslate_brick_slab");
			s.step(() -> {
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6 + 0.26;
					int x = (int) Math.round(Math.sin(a) * 24), z = (int) Math.round(Math.cos(a) * 24);
					if (z > 12 && Math.abs(x) < 17) continue;
					s.box(x - 1, 0, z - 1, x + 1, 18, z + 1, "deepslate_bricks deepslate_tiles");
					s.box(x - 2, 0, z - 2, x + 2, 1, z + 2, "polished_deepslate");
					s.set(x, 8, z + 2, "soul_lantern");
					s.box(x - 3, 18, z - 3, x + 3, 19, z + 3, "deepslate_tiles");
				}
				for (int i = 0; i < 26; i++) {
					int x = (int) (s.hash(i, 1, 0) * 54) - 27, z = (int) (s.hash(i, 2, 0) * 40) - 28;
					if (Math.hypot(x, z) < 20.5) continue;
					if (!s.air(x, 0, z)) continue;
					s.set(x, 0, z, "mossy_stone_bricks");
					s.set(x, 1, z, "stone_brick_wall");
					s.set(x, 2, z, i % 3 == 0 ? "skeleton_skull" : i % 3 == 1 ? "candle[candles=3,lit=true]" : "cobweb");
				}
				arch(s, 0, -24, 6, 7, "deepslate_bricks", "chiseled_deepslate");
				s.box(-3, 0, -29, 3, 1, -27, "polished_blackstone");
				s.box(-1, 2, -28, 1, 2, -28, "crying_obsidian");
				s.set(0, 3, -28, "wither_skeleton_skull");
			});
			s.step(() -> {
				for (int x = -30; x < 30; x += 4) for (int z = -30; z < 30; z += 4) if (s.hash(x, 9, z) > 0.6) {
					int n = 2 + (int) (s.hash(x, 8, z) * 6);
					for (int y = 0; y < n; y++) s.set(x, 39 - y, z, "iron_chain");
					s.set(x, 39 - n, z, "soul_lantern[hanging=true]");
				}
			});
			lamps(s, 9);
		});
		set("cave", "Spinnenhöhle", s -> {
			sky(s, "stone tuff", "tuff deepslate", "deepslate");
			ground(s, "tuff*2 stone gravel coarse_dirt", "deepslate");
			hills(s, 17, 22, "stone moss_block tuff", "stone*2 tuff andesite");
			s.step(() -> {
				for (int i = 0; i < 90; i++) {
					int x = (int) (s.hash(i, 3, 0) * 60) - 30, z = (int) (s.hash(i, 4, 0) * 60) - 30, n = 3 + (int) (s.hash(i, 5, 0) * 9);
					for (int y = 0; y < n; y++) s.disc(x, z, (n - y) * 0.28, stalactite(s, 39 - y));
				}
				for (int i = 0; i < 70; i++) {
					double a = s.hash(i, 6, 0) * 6.28, r = 18 + s.hash(i, 7, 0) * 9;
					int x = (int) (Math.sin(a) * r), z = (int) (Math.cos(a) * r);
					if (z > 8 && Math.abs(x) < 17) continue;
					int y = top(s, x, z);
					s.set(x, y, z, i % 4 == 0 ? "glow_lichen[down=true]" : i % 4 == 1 ? "amethyst_cluster" : i % 4 == 2 ? "cobweb" : "shroomlight");
				}
			});
			rail(s, 17, 1, "cobblestone mossy_cobblestone", "cobblestone_wall");
			lamps(s, 10);
		});
		set("rink", "Eisstadion", s -> {
			sky(s, "blue_concrete", "blue_concrete black_concrete", "black_concrete");
			ground(s, "packed_ice*3 blue_ice", "blue_ice");
			rail(s, 17, 2, "white_concrete*3 blue_concrete", "light_blue_stained_glass");
			stands(s, 19, 5, "light_gray_concrete", "blue_wool*2 white_wool", "sea_lantern");
			s.step(() -> {
				for (int i = -16; i <= 16; i++) if (Math.abs(i) < 17) s.set(i, -1, 0, "red_concrete");
				s.ring(0, 0, 4, 5, (x, z) -> s.set(x, -1, z, "blue_concrete"));
				for (int x = -24; x <= 24; x += 8) for (int z = -20; z <= 20; z += 20) {
					s.box(x - 2, 24, z, x + 2, 24, z, "sea_lantern");
					s.box(x, 25, z, x, 39, z, "iron_chain");
				}
				s.box(-7, 14, -30, 7, 21, -30, "black_concrete");
				s.box(-6, 15, -29, 6, 20, -29, "light_blue_stained_glass");
			});
			lamps(s, 14);
		});
		set("winter", "Winterdorf", s -> {
			sky(s, "pink_terracotta light_blue_concrete", "light_blue_concrete blue_terracotta", "blue_concrete blue_terracotta", "blue_concrete");
			ground(s, "snow_block", "packed_ice snow_block");
			hills(s, 20, 11, "snow_block", "snow_block*3 stone");
			s.step(() -> {
				house(s, -28, -14, 6, 6, 3, "spruce_planks", "stripped_spruce_log", "dark_oak", true);
				house(s, 21, -12, 6, 6, 3, "spruce_planks", "stripped_spruce_log", "spruce", true);
			});
			s.step(() -> house(s, -4, -29, 8, 5, 4, "oak_planks", "spruce_log", "dark_oak", true));
			s.step(() -> {
				for (int[] t : new int[][] {{-20, -22, 11}, {-13, -26, 9}, {14, -25, 12}, {21, -21, 9}, {27, -25, 10}, {-27, -26, 12}, {-26, 4, 10}, {26, 5, 11}, {-23, 13, 8}, {23, 14, 9}, {-28, 18, 11}, {28, 20, 10}}) spruce(s, t[0], t[1], t[2], true);
				for (int[] p : new int[][] {{-18, 8}, {18, 8}, {-18, -8}, {18, -8}, {0, -20}}) post(s, p[0], p[1], 3, "spruce_fence", "lantern");
			});
			lamps(s, 12);
		});
		set("western", "Wilder Westen", s -> {
			sky(s, "orange_terracotta red_terracotta", "orange_terracotta yellow_terracotta", "yellow_terracotta light_blue_terracotta", "light_blue_concrete");
			ground(s, "red_sand*3 terracotta coarse_dirt", "red_sandstone");
			hills(s, 25, 16, "red_sand orange_terracotta", "terracotta orange_terracotta red_terracotta");
			s.step(() -> {
				facade(s, -24, -23, 9, 9, "spruce_planks", "dark_oak_planks");
				facade(s, -13, -24, 11, 11, "acacia_planks", "spruce_planks");
				facade(s, 3, -24, 9, 8, "oak_planks", "dark_oak_planks");
				facade(s, 14, -23, 10, 10, "birch_planks", "spruce_planks");
				for (int[] b : new int[][] {{-21, -10}, {-22, -5}, {21, -9}, {22, 0}, {-22, 6}, {22, 8}}) {
					s.set(b[0], 0, b[1], "barrel[facing=up]");
					s.set(b[0] + 1, 0, b[1], "hay_block");
					s.set(b[0], 1, b[1], "barrel[facing=up]");
				}
				for (int[] c : new int[][] {{-25, 10}, {25, -14}, {-19, -17}, {26, 12}}) {
					int y = top(s, c[0], c[1]);
					s.box(c[0], y, c[1], c[0], y + 4, c[1], "cactus");
				}
				s.disc(-24, 18, 3, (x, z) -> s.box(x, 0, z, x, 1, z, "spruce_planks"));
			});
			lamps(s, 14);
		});
		set("factory", "Alte Fabrik", s -> {
			sky(s, "gray_concrete*3 bricks", "gray_concrete light_gray_concrete", "gray_concrete", "black_concrete");
			ground(s, "gray_concrete*3 smooth_stone light_gray_concrete", "deepslate");
			s.slices(-30, 30, i -> {
				if (Math.floorMod(i, 10) != 0) return;
				s.box(i, 0, -30, i, 30, -30, "iron_block*2 weathered_copper");
				s.box(-30, 0, i, -30, 30, i, "oxidized_copper weathered_copper");
				s.box(30, 0, i, 30, 30, i, "exposed_copper weathered_copper");
				s.box(i, 28, -30, i, 28, 26, "gray_concrete");
			});
			s.step(() -> {
				for (int[] t : new int[][] {{-25, -24, 14}, {25, -24, 18}, {-25, 12, 11}, {25, 10, 15}}) {
					s.cylinder(t[0], t[1], 3.2, 0, t[2], "copper_block*2 exposed_copper weathered_copper");
					s.disc(t[0], t[1], 2, (x, z) -> s.set(x, t[2] + 1, z, "cut_copper"));
					s.box(t[0], t[2] + 2, t[1], t[0], 38, t[1], "lightning_rod");
				}
				for (int x = -24; x <= 24; x += 6) {
					s.box(x, 24, -20, x, 27, -20, "iron_chain");
					s.set(x, 23, -20, x % 12 == 0 ? "redstone_block" : "ochre_froglight");
				}
				s.box(-29, 9, -29, 29, 9, -28, "cut_copper_slab");
				for (int x = -29; x <= 29; x++) s.live(x, 10, -28, "iron_bars");
				for (int i = 0; i < 24; i++) {
					int x = (int) (s.hash(i, 1, 1) * 58) - 29, z = (int) (s.hash(i, 1, 2) * 46) - 29;
					if (Math.hypot(x, z) > 20) s.box(x, 0, z, x, (int) (s.hash(i, 1, 3) * 3), z, i % 2 == 0 ? "barrel" : "iron_block");
				}
			});
			lamps(s, 12);
		});
		set("disco", "Disco", s -> {
			sky(s, "purple_concrete black_concrete", "black_concrete*3 purple_concrete", "black_concrete");
			ground(s, "black_concrete*3 polished_blackstone", "black_concrete");
			s.step(() -> {
				String[] neon = {"pearlescent_froglight", "sea_lantern", "ochre_froglight", "verdant_froglight"};
				for (int i = 0; i < 20; i++) {
					double a = i * Math.PI / 10;
					int x = (int) Math.round(Math.sin(a) * 27), z = (int) Math.round(Math.cos(a) * 27);
					if (z > 12 && Math.abs(x) < 17) continue;
					s.box(x, 0, z, x, 5 + i % 4 * 3, z, neon[i % 4]);
				}
				for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 2; k++) {
					int x = side * 22, z = -22 + k * 16;
					s.box(x - 2, 0, z - 2, x + 2, 8, z + 2, "black_concrete gray_concrete");
					for (int y = 2; y <= 6; y += 4) s.box(x - side * 3, y - 1, z - 1, x - side * 3, y + 1, z + 1, "note_block");
				}
				s.box(-7, 0, -27, 7, 2, -22, "polished_blackstone");
				s.box(-5, 3, -22, 5, 3, -22, "jukebox note_block");
				s.blob(0, 22, 0, 3, 3, 3, "white_stained_glass light_gray_stained_glass sea_lantern");
				s.box(0, 25, 0, 0, 39, 0, "iron_chain");
			});
			lamps(s, 10);
		});
		set("fortress", "Bergfestung", s -> {
			sky(s, "light_blue_concrete white_concrete", "light_blue_concrete", "light_blue_concrete blue_concrete", "blue_concrete");
			clouds(s, "white_concrete");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					s.set(x, -28, z, "white_wool*2 light_blue_stained_glass");
					double d = Math.hypot(x, z);
					if (d > 16.4) continue;
					int h = d < 3.2 ? 5 : d < 6.2 ? 3 : d < 9.2 ? 1 : 0;
					int depth = (int) ((16.5 - d) * 1.2 + 2 + s.noise(x * 0.3, 2, z * 0.3) * 2);
					for (int y = -depth; y < h; y++) s.set(x, y, z, y == h - 1 ? (d < 3.2 ? "gold_block" : d < 9.2 ? "stone_bricks*2 mossy_stone_bricks" : "grass_block") : "stone*2 andesite tuff");
				}
			});
			s.step(() -> {
				for (int i = 0; i < 4; i++) {
					double a = i * Math.PI / 2;
					// Ways up on all four sides, so nobody has a shorter one.
					for (int k = 0; k < 3; k++) for (int w = -1; w <= 1; w++) {
						ramp(s, a, 9.6 - k * 3 + 0.4, w, k * 2 - (k == 0 ? 0 : 1));
					}
					int x = (int) Math.round(Math.sin(a + 0.785) * 13.5), z = (int) Math.round(Math.cos(a + 0.785) * 13.5);
					s.box(x, 0, z, x, 3, z, "stone_brick_wall");
					s.set(x, 4, z, "lantern");
				}
				for (int[] m : new int[][] {{-25, -20, 9}, {24, -24, 7}, {-24, 10, 6}, {26, 8, 8}, {0, -27, 6}}) {
					s.blob(m[0], -5, m[1], m[2] * 0.7, m[2], m[2] * 0.7, "stone*2 andesite moss_block");
					oak(s, m[0], m[1], 5, "oak_log", "oak_leaves[persistent=true]*3 azalea_leaves[persistent=true]");
				}
			});
			lamps(s, 14);
		});
		set("farm", "Bauernhof", s -> {
			sky(s, "white_concrete light_blue_concrete", "light_blue_concrete", "light_blue_concrete");
			clouds(s, "white_concrete");
			ground(s, "grass_block", "dirt");
			hills(s, 25, 6, "grass_block", "dirt");
			s.step(() -> {
				house(s, -30, -28, 11, 9, 7, "red_terracotta", "white_concrete", "dark_oak", false);
				s.box(-26, 0, -19, -23, 4, -19, "white_concrete");
				s.box(-25, 0, -19, -24, 3, -19, "dark_oak_planks");
			});
			s.step(() -> {
				s.cylinder(24, -24, 4, 0, 15, "white_terracotta light_gray_concrete");
				s.blob(24, 16, -24, 4.4, 3, 4.4, "red_concrete");
				for (int x = -14; x <= 12; x++) for (int z = -30; z <= -24; z++) {
					if (Math.floorMod(x, 5) == 0) {
						s.set(x, -1, z, "water");
						continue;
					}
					s.box(x, 0, z, x, 5, z, "air");
					s.set(x, -1, z, "farmland[moisture=7]");
					s.set(x, 0, z, x < -4 ? "wheat[age=7]" : x < 5 ? "carrots[age=7]" : "potatoes[age=7]");
				}
				for (int[] h : new int[][] {{-28, 2}, {-27, 4}, {27, -6}, {28, -4}, {26, 10}, {-26, 14}}) {
					int y = top(s, h[0], h[1]);
					s.box(h[0], y, h[1], h[0] + 1, y + 1, h[1] + 1, "hay_block");
					s.set(h[0], y + 2, h[1], "hay_block");
				}
				oak(s, 28, 18, 6, "oak_log", "oak_leaves[persistent=true]*4 flowering_azalea_leaves[persistent=true]");
				oak(s, -28, 20, 6, "oak_log", "oak_leaves[persistent=true]");
				for (int i = 0; i < 90; i++) {
					double a = s.hash(i, 11, 0) * 6.28, r = 20 + s.hash(i, 12, 0) * 10;
					int x = (int) (Math.sin(a) * r), z = (int) (Math.cos(a) * r), y = top(s, x, z);
					if (s.get(x, y - 1, z).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) s.add(x, y, z, new String[] {"poppy", "dandelion", "short_grass", "oxeye_daisy", "cornflower"}[i % 5]);
				}
			});
			lamps(s, 14);
		});
		set("mine", "Bergwerk", s -> {
			sky(s, "stone*3 andesite granite", "stone tuff diorite", "deepslate tuff");
			ground(s, "stone*3 andesite gravel cobblestone", "stone");
			hills(s, 23, 26, "stone andesite", "stone*4 andesite granite coal_ore iron_ore copper_ore");
			s.step(() -> {
				for (int z = -22; z <= 14; z += 9) for (int side = -1; side <= 1; side += 2) {
					s.box(side * 20, 0, z, side * 20, 11, z, "stripped_dark_oak_log");
					s.box(side * 20, 12, z, side * 6, 12, z, "dark_oak_planks");
					s.set(side * 19, 10, z, "lantern[hanging=true]");
				}
				for (int z = -22; z <= 14; z += 9) s.box(-6, 12, z, 6, 12, z, "dark_oak_planks");
				for (int i = -22; i <= 14; i++) {
					s.live(-22, 0, i, "rail");
					s.live(22, 0, i, "rail");
				}
				for (int[] c : new int[][] {{-23, -8}, {23, 3}, {-24, 8}, {24, -14}}) {
					s.box(c[0], 0, c[1], c[0] + 1, 1, c[1] + 1, "raw_gold_block raw_iron_block raw_copper_block coal_block");
				}
			});
			lamps(s, 11);
		});
		set("yard", "Baustelle", s -> {
			sky(s, "light_blue_concrete white_concrete", "light_blue_concrete", "light_blue_concrete");
			clouds(s, "white_concrete");
			ground(s, "gravel*2 coarse_dirt light_gray_concrete_powder", "stone");
			s.step(() -> {
				crane(s, -24, -23, 25, 1);
				crane(s, 24, -21, 20, -1);
				for (int x = -14; x <= 14; x += 4) for (int y = 0; y < 15; y++) {
					s.set(x, y, -27, y % 5 == 4 ? "orange_concrete" : "scaffolding[distance=0]");
					s.set(x, y, -25, "scaffolding[distance=0]");
				}
				for (int y = 4; y < 15; y += 5) s.box(-14, y, -27, 14, y, -25, "spruce_planks oak_planks");
				s.box(-13, 0, -29, 13, 11, -29, "bricks*3 light_gray_concrete");
				for (int[] p : new int[][] {{-26, 2}, {26, 0}, {-25, 12}, {25, 12}}) {
					s.box(p[0] - 1, 0, p[1] - 1, p[0] + 1, 1, p[1] + 1, "bricks");
					s.set(p[0], 2, p[1], "orange_concrete");
				}
				for (int i = -20; i <= 20; i += 4) {
					s.set(i, 0, -21, "orange_concrete");
					s.set(i, 1, -21, "redstone_torch");
				}
			});
			lamps(s, 14);
		});
		set("kitchen", "Riesenküche", s -> {
			sky(s, "white_terracotta", "white_terracotta yellow_terracotta", "white_concrete");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					s.set(x, -1, z, (Math.floorDiv(x, 4) + Math.floorDiv(z, 4)) % 2 == 0 ? "smooth_quartz" : "light_blue_terracotta");
					s.set(x, -2, z, "smooth_stone");
				}
			});
			s.step(() -> {
				s.box(-31, 0, -31, 30, 11, -24, "spruce_planks");
				s.box(-31, 12, -31, 30, 13, -23, "polished_diorite");
				for (int x = -28; x <= 20; x += 12) {
					s.box(x, 1, -24, x + 9, 10, -24, "stripped_spruce_wood");
					s.box(x + 4, 6, -23, x + 5, 6, -23, "gold_block");
				}
				s.box(-8, 0, -23, 8, 11, -23, "light_gray_concrete");
				s.box(-6, 2, -22, 6, 8, -22, "black_stained_glass orange_stained_glass");
				s.box(-5, 3, -23, 5, 7, -23, "shroomlight magma_block");
				s.cylinder(-20, -27, 3.4, 14, 19, "copper_block");
				s.cylinder(19, -27, 4, 14, 16, "iron_block");
				s.box(-31, 0, -22, -24, 26, -6, "white_concrete");
				s.box(-23, 2, -20, -23, 24, -20, "light_gray_concrete");
			});
			s.step(() -> {
				// A table leg, a carrot and potatoes nobody has peeled yet.
				s.box(24, 0, 2, 28, 19, 6, "dark_oak_planks");
				s.box(16, 20, -4, 31, 21, 12, "dark_oak_planks spruce_planks");
				for (int[] p : new int[][] {{-26, 6, 4}, {-25, 15, 3}, {25, -14, 4}, {-20, 21, 3}}) s.blob(p[0], p[2] * 0.6, p[1], p[2], p[2] * 0.75, p[2] * 0.8, "brown_terracotta yellow_terracotta*2 packed_mud");
			});
			lamps(s, 14);
		});
		set("harbour", "Hafen", s -> {
			sky(s, "orange_concrete pink_concrete", "pink_terracotta light_blue_concrete", "light_blue_concrete blue_terracotta", "blue_concrete");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					s.set(x, -7, z, "sand gravel clay");
					double d = Math.hypot(x, z);
					boolean pier = d > 9.5 && d < 15 || Math.abs(x) <= 1 && z > 9 || Math.abs(z) <= 1 && Math.abs(x) > 9;
					for (int y = -6; y <= -2; y++) s.set(x, y, z, "water");
					s.set(x, -1, z, pier ? "spruce_planks*3 oak_planks" : "water");
				}
			});
			s.step(() -> {
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6 + 0.26;
					int x = (int) Math.round(Math.sin(a) * 15), z = (int) Math.round(Math.cos(a) * 15);
					s.box(x, -6, z, x, 1, z, "stripped_spruce_log");
					s.set(x, 2, z, "lantern");
				}
				boat(s, -24, -12);
				boat(s, 22, -16);
				boat(s, 23, 12);
				for (int x = -30; x <= 30; x++) for (int z = -31; z <= -25; z++) s.box(x, -6, z, x, 0, z, "stone_bricks cobblestone");
				for (int[] p : new int[][] {{12, 5}, {-12, 5}, {5, -12}, {-5, -12}}) {
					s.set(p[0], 0, p[1], "barrel[facing=up]");
					s.set(p[0] + 1, 0, p[1], "chest");
				}
			});
			s.step(() -> {
				house(s, -26, -31, 8, 5, 5, "white_terracotta", "stripped_oak_log", "dark_oak", false);
				house(s, -10, -31, 7, 5, 6, "blue_terracotta", "stripped_oak_log", "spruce", false);
				house(s, 5, -31, 7, 5, 4, "yellow_terracotta", "stripped_oak_log", "dark_oak", false);
				house(s, 18, -31, 8, 5, 6, "red_terracotta", "stripped_oak_log", "spruce", false);
			});
			lamps(s, 13);
		});
		set("future", "Versuchshalle", s -> {
			sky(s, "black_concrete*3 cyan_concrete", "black_concrete*4 gray_concrete", "black_concrete");
			ground(s, "gray_concrete*3 black_concrete", "black_concrete");
			s.slices(-30, 30, i -> {
				if (Math.floorMod(i, 6) == 0) {
					s.box(i, 0, -31, i, 39, -31, "sea_lantern");
					s.box(-31, 0, i, -31, 39, i, "sea_lantern");
					s.box(30, 0, i, 30, 39, i, "sea_lantern");
				}
			});
			s.step(() -> {
				s.ring(0, 0, 17, 18, (x, z) -> s.set(x, -1, z, "sea_lantern"));
				for (int[] t : new int[][] {{-25, -22}, {25, -22}, {-25, 6}, {25, 6}, {0, -26}}) {
					s.cylinder(t[0], t[1], 3, 0, 1, "iron_block");
					s.cylinder(t[0], t[1], 2.2, 2, 11, "light_blue_stained_glass");
					s.cylinder(t[0], t[1], 1, 2, 11, "verdant_froglight pearlescent_froglight");
					s.cylinder(t[0], t[1], 3, 12, 13, "iron_block");
				}
			});
			lamps(s, 12);
		});
		set("coop", "Hühnerfarm", s -> {
			sky(s, "yellow_concrete orange_concrete", "yellow_concrete", "light_blue_concrete");
			ground(s, "grass_block*2 yellow_concrete_powder coarse_dirt", "dirt");
			rail(s, 19, 1, "white_concrete red_concrete", "oak_fence");
			s.step(() -> {
				// One very large hen looks after everything.
				s.blob(0, 8, -26, 9, 8, 5, "white_wool*4 white_concrete");
				s.blob(0, 18, -25, 4, 5, 4, "white_wool");
				s.box(-1, 17, -21, 1, 18, -19, "orange_concrete");
				s.box(-1, 14, -20, 1, 16, -20, "red_concrete");
				s.set(-3, 20, -21, "black_concrete");
				s.set(3, 20, -21, "black_concrete");
				s.box(0, 23, -26, 0, 25, -23, "red_concrete");
				for (int[] e : new int[][] {{-24, -20, 3}, {24, -18, 4}, {-26, 2, 3}, {26, 4, 3}, {-23, 17, 2}, {24, 18, 3}}) s.blob(e[0], e[2], e[1], e[2] * 0.8, e[2] * 1.2, e[2] * 0.8, "white_concrete*3 white_terracotta");
				for (int i = 0; i < 18; i++) {
					double a = i * Math.PI / 9;
					int x = (int) Math.round(Math.sin(a) * 22), z = (int) Math.round(Math.cos(a) * 22);
					if (z > 10) continue;
					s.add(x, 0, z, "hay_block");
				}
			});
			lamps(s, 14);
		});
		set("parlour", "Riesiges Wohnzimmer", s -> {
			sky(s, "brown_terracotta", "white_terracotta*3 yellow_terracotta", "white_terracotta");
			ground(s, "stripped_oak_wood oak_planks", "oak_planks");
			s.step(() -> {
				s.disc(0, 0, 15, (x, z) -> s.set(x, -1, z, Math.hypot(x, z) > 13 ? "yellow_wool" : "red_wool*4 orange_wool"));
				s.box(-31, 0, -31, -14, 24, -28, "dark_oak_planks");
				for (int y = 1; y < 22; y += 7) for (int x = -30; x < -15; x++) {
					int h = 3 + (int) (s.hash(x, y, 5) * 3);
					s.box(x, y, -28, x, y + h, -28, new String[] {"red_concrete", "blue_concrete", "green_concrete", "yellow_concrete", "purple_concrete"}[(int) (s.hash(x, y, 6) * 5)]);
				}
				s.box(-7, 0, -31, 7, 16, -26, "bricks*3 granite");
				s.box(-4, 0, -28, 4, 7, -26, "air");
				s.box(-3, 0, -28, 3, 1, -28, "campfire");
				s.box(-8, 17, -31, 8, 18, -25, "dark_oak_planks");
				s.box(-3, 19, -28, 3, 25, -28, "gold_block");
				s.box(-2, 20, -27, 2, 24, -27, "light_blue_concrete green_concrete");
				s.box(14, 0, -30, 30, 5, -22, "blue_wool");
				s.box(14, 6, -30, 30, 13, -28, "blue_wool");
				s.box(13, 0, -30, 14, 9, -21, "blue_wool light_blue_wool");
				s.cylinder(25, 14, 1.2, 0, 21, "stripped_dark_oak_log");
				s.cylinder(25, 14, 5, 22, 27, "ochre_froglight");
			});
			lamps(s, 14);
		});
		set("alchemy", "Zauberlabor", s -> {
			sky(s, "purple_terracotta deepslate", "purple_concrete black_concrete", "black_concrete*2 purple_concrete");
			ground(s, "polished_blackstone_bricks*3 cracked_polished_blackstone_bricks polished_blackstone", "blackstone");
			s.slices(-29, 29, x -> {
				if (Math.floorMod(x, 12) < 9) for (int y = 0; y < 13; y++) s.set(x, y, -29, y % 4 == 3 ? "dark_oak_planks" : s.hash(x, y, 1) > 0.35 ? "bookshelf" : "chiseled_bookshelf");
			});
			s.step(() -> {
				String[] liquid = {"magenta_stained_glass", "lime_stained_glass", "light_blue_stained_glass", "orange_stained_glass"};
				for (int i = 0; i < 4; i++) {
					int x = i < 2 ? -25 : 25, z = i % 2 == 0 ? -18 : 4;
					s.blob(x, 5, z, 4, 4, 4, liquid[i]);
					s.blob(x, 4, z, 3, 2.6, 3, i % 2 == 0 ? "pearlescent_froglight" : "verdant_froglight");
					s.cylinder(x, z, 1.2, 9, 14, liquid[i]);
				}
				s.ring(0, 0, 15, 16, (x, z) -> s.set(x, -1, z, "crying_obsidian amethyst_block"));
				for (int i = 0; i < 16; i++) {
					double a = i * Math.PI / 8;
					int x = (int) Math.round(Math.sin(a) * 21), z = (int) Math.round(Math.cos(a) * 21);
					if (z > 12) continue;
					s.add(x, 0, z, "polished_blackstone");
					s.add(x, 1, z, i % 2 == 0 ? "purple_candle[candles=4,lit=true]" : "brewing_stand");
				}
			});
			lamps(s, 11);
		});
		set("market", "Marktplatz", s -> {
			sky(s, "light_blue_concrete white_concrete", "light_blue_concrete", "light_blue_concrete");
			clouds(s, "white_concrete");
			ground(s, "stone_bricks*2 cobblestone andesite polished_andesite", "stone");
			s.step(() -> {
				house(s, -30, -31, 9, 6, 7, "white_terracotta", "stripped_dark_oak_log", "dark_oak", false);
				house(s, -16, -31, 9, 6, 9, "yellow_terracotta", "stripped_spruce_log", "spruce", false);
			});
			s.step(() -> {
				house(s, 6, -31, 9, 6, 8, "light_blue_terracotta", "stripped_dark_oak_log", "dark_oak", false);
				house(s, 20, -31, 9, 6, 7, "pink_terracotta", "stripped_spruce_log", "spruce", false);
			});
			s.step(() -> {
				s.box(-3, 0, -31, 3, 20, -26, "stone_bricks*3 polished_andesite");
				s.box(-1, 13, -25, 1, 15, -25, "white_concrete");
				s.box(-4, 21, -31, 4, 21, -25, "dark_oak_planks");
				s.cylinder(0, 0, 3, 0, 0, "stone_brick_slab");
				s.cylinder(0, 0, 2, 0, 0, "water");
				s.box(0, 0, 0, 0, 2, 0, "chiseled_stone_bricks");
				s.set(0, 3, 0, "lantern");
				for (int[] p : new int[][] {{-20, 10}, {20, 10}, {-24, -8}, {24, -8}}) post(s, p[0], p[1], 4, "dark_oak_fence", "lantern");
				oak(s, -27, 16, 6, "oak_log", "oak_leaves[persistent=true]");
				oak(s, 27, 16, 6, "cherry_log", "cherry_leaves[persistent=true]");
			});
			lamps(s, 14);
		});
		set("fair", "Jahrmarkt", s -> {
			sky(s, "magenta_concrete orange_concrete", "purple_concrete blue_concrete", "blue_concrete black_concrete", "black_concrete");
			ground(s, "grass_block*2 coarse_dirt podzol", "dirt");
			s.step(() -> {
				s.ring(0, 0, 0, 0, (x, z) -> {
				});
				for (int i = 0; i < 96; i++) {
					double a = i * Math.PI / 48;
					s.set((int) Math.round(Math.sin(a) * 12), 16 + (int) Math.round(Math.cos(a) * 12), -28, i % 3 == 0 ? "ochre_froglight" : "red_concrete");
				}
				for (int k = 0; k < 8; k++) {
					double a = k * Math.PI / 4;
					for (int r = 1; r < 12; r++) s.set((int) Math.round(Math.sin(a) * r), 16 + (int) Math.round(Math.cos(a) * r), -28, "white_concrete");
					int x = (int) Math.round(Math.sin(a) * 12), y = 16 + (int) Math.round(Math.cos(a) * 12);
					s.box(x - 1, y - 3, -28, x + 1, y - 2, -27, k % 2 == 0 ? "yellow_concrete" : "light_blue_concrete");
				}
				s.box(-5, 0, -29, -4, 15, -29, "white_concrete");
				s.box(4, 0, -29, 5, 15, -29, "white_concrete");
				for (int[] t : new int[][] {{-23, -20}, {23, -20}, {-24, 6}, {24, 6}}) tent(s, t[0], t[1]);
			});
			lamps(s, 12);
		});
		set("ballroom", "Festsaal", s -> {
			sky(s, "white_terracotta", "white_terracotta quartz_block", "quartz_block");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					double d = Math.hypot(x, z);
					s.set(x, -1, z, d > 17 && d < 18.3 ? "gold_block" : (Math.floorDiv(x, 2) + Math.floorDiv(z, 2)) % 2 == 0 ? "polished_diorite" : "smooth_quartz");
					s.set(x, -2, z, "smooth_stone");
				}
			});
			s.step(() -> {
				for (int i = 0; i < 14; i++) {
					double a = i * Math.PI / 7 + 0.22;
					int x = (int) Math.round(Math.sin(a) * 25), z = (int) Math.round(Math.cos(a) * 25);
					if (z > 12 && Math.abs(x) < 17) continue;
					s.cylinder(x, z, 1.2, 0, 22, "quartz_pillar");
					s.cylinder(x, z, 2, 0, 0, "gold_block");
					s.cylinder(x, z, 2, 23, 24, "gold_block chiseled_quartz_block");
				}
				for (int x = -24; x <= 24; x += 12) {
					s.box(x - 2, 4, -31, x + 2, 20, -31, "light_blue_stained_glass");
					s.box(x - 4, 3, -30, x - 3, 21, -30, "red_wool");
					s.box(x + 3, 3, -30, x + 4, 21, -30, "red_wool");
				}
				for (int[] c : new int[][] {{0, 0}, {-15, -12}, {15, -12}}) {
					s.box(c[0], 27, c[1], c[0], 39, c[1], "gold_block");
					s.ring(c[0], c[1], 2.5, 3.5, (x, z) -> {
						s.set(x, 26, z, "gold_block");
						s.set(x, 27, z, "ochre_froglight");
					});
					s.box(c[0] - 3, 26, c[1], c[0] + 3, 26, c[1], "gold_block");
					s.box(c[0], 26, c[1] - 3, c[0], 26, c[1] + 3, "gold_block");
				}
			});
			lamps(s, 14);
		});
		set("tank", "Aquarium", s -> {
			sky(s, "blue_concrete cyan_terracotta", "blue_concrete", "blue_concrete black_concrete", "black_concrete");
			ground(s, "dark_prismarine*2 prismarine_bricks", "dark_prismarine");
			s.slices(-29, 29, x -> {
				for (int z = -29; z <= -24; z++) for (int y = 0; y <= 14; y++) {
					boolean glass = z == -24 || y == 14;
					s.set(x, y, z, glass ? "light_blue_stained_glass" : y == 0 ? "sand" : "water");
				}
				if (Math.floorMod(x, 4) == 1) s.set(x, 1, -26, new String[] {"tube_coral_block", "brain_coral_block", "horn_coral_block", "fire_coral_block"}[Math.floorMod(x / 4, 4)]);
			});
			s.step(() -> {
				for (int[] p : new int[][] {{-24, -14}, {24, -14}, {-26, 4}, {26, 4}}) {
					s.cylinder(p[0], p[1], 3, 0, 12, "light_blue_stained_glass");
					s.cylinder(p[0], p[1], 2, 0, 12, "water");
					s.cylinder(p[0], p[1], 3, 13, 13, "prismarine_bricks");
					s.set(p[0], 0, p[1], "sea_lantern");
				}
			});
			lamps(s, 13);
		});
		set("maze", "Heckengarten", s -> {
			sky(s, "pink_terracotta purple_terracotta", "purple_terracotta blue_terracotta", "blue_concrete black_concrete", "black_concrete");
			ground(s, "grass_block*3 podzol moss_block", "dirt");
			hills(s, 25, 12, "moss_block", "dirt");
			s.step(() -> {
				for (int[] t : new int[][] {{-27, -24}, {-16, -28}, {14, -28}, {27, -22}, {-28, 6}, {28, 8}}) oak(s, t[0], t[1], 7, "dark_oak_log", "dark_oak_leaves[persistent=true]");
			});
			lamps(s, 9);
		});
		set("end", "Ende der Welt", s -> {
			sky(s, "black_concrete purple_concrete", "black_concrete*4 purple_concrete", "black_concrete");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					double d = Math.hypot(x, z);
					if (d < 17.5) for (int y = (int) (-1 - (17.5 - d) * 0.8); y <= -1; y++) s.set(x, y, z, "end_stone");
					if (s.hash(x, 5, z) > 0.985) s.set(x, 39, z, "end_rod[facing=down]");
				}
			});
			s.step(() -> {
				for (int i = 0; i < 9; i++) {
					double a = i * Math.PI * 2 / 9;
					int x = (int) Math.round(Math.sin(a) * 25), z = (int) Math.round(Math.cos(a) * 25), h = 10 + (i * 7) % 12;
					if (z > 14 && Math.abs(x) < 17) continue;
					s.cylinder(x, z, 2.4, -20, h, "obsidian*4 crying_obsidian");
					s.set(x, h + 1, z, "bedrock");
					s.set(x, h + 2, z, "purple_stained_glass");
				}
				for (int i = 0; i < 12; i++) {
					double a = s.hash(i, 1, 7) * 6.28, r = 12 + s.hash(i, 1, 8) * 4;
					s.add((int) (Math.sin(a) * r), 0, (int) (Math.cos(a) * r), "chorus_flower[age=5]");
				}
			});
			lamps(s, 11);
		});
		set("nether", "Höllenschlund", s -> {
			sky(s, "netherrack red_nether_bricks", "netherrack*3 nether_wart_block", "netherrack blackstone", "blackstone");
			ground(s, "netherrack*2 blackstone basalt", "netherrack");
			hills(s, 19, 14, "crimson_nylium netherrack", "netherrack*3 blackstone magma_block");
			s.step(() -> {
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4 + 0.4;
					int x = (int) Math.round(Math.sin(a) * 24), z = (int) Math.round(Math.cos(a) * 24);
					if (z > 8 && Math.abs(x) < 18) continue;
					int y = top(s, x, z);
					s.box(x, y, z, x, y + 7, z, "crimson_stem");
					s.blob(x, y + 8, z, 3.4, 2.2, 3.4, "nether_wart_block*5 shroomlight");
				}
				s.box(-14, 8, -30, 14, 10, -28, "nether_bricks");
				for (int x = -12; x <= 12; x += 6) s.box(x, 0, -30, x + 1, 8, -28, "nether_bricks red_nether_bricks");
				for (int i = 0; i < 70; i++) {
					int x = (int) (s.hash(i, 3, 3) * 60) - 30, z = (int) (s.hash(i, 3, 4) * 60) - 30;
					s.set(x, 39 - i % 3, z, "glowstone");
				}
			});
			rail(s, 18, 1, "nether_bricks", "nether_brick_fence");
			lamps(s, 12);
		});
		set("jungle", "Dschungeltempel", s -> {
			sky(s, "green_terracotta lime_terracotta", "lime_terracotta light_blue_concrete", "light_blue_concrete");
			ground(s, "grass_block*3 podzol moss_block", "dirt");
			hills(s, 22, 8, "grass_block moss_block", "dirt");
			s.step(() -> {
				for (int k = 0; k < 6; k++) s.box(-12 + k * 2, k * 3, -31, 12 - k * 2, k * 3 + 2, -24 - k, "mossy_cobblestone*2 cobblestone mossy_stone_bricks");
				s.box(-1, 0, -24, 1, 4, -24, "chiseled_stone_bricks");
				for (int[] t : new int[][] {{-26, -18, 13}, {25, -20, 15}, {-28, 2, 12}, {28, 4, 14}, {-25, 18, 11}, {26, 19, 12}}) {
					int y = top(s, t[0], t[1]);
					s.box(t[0], y, t[1], t[0] + 1, y + t[2], t[1] + 1, "jungle_log");
					s.blob(t[0], y + t[2] + 1, t[1], 5, 2.6, 5, "jungle_leaves[persistent=true]");
				}
			});
			lamps(s, 13);
		});
		set("icetrack", "Eisrennbahn", s -> {
			sky(s, "pink_terracotta light_blue_concrete", "light_blue_concrete blue_terracotta", "blue_concrete blue_terracotta", "blue_concrete black_concrete");
			ground(s, "snow_block", "packed_ice snow_block");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					double d = Math.hypot(x, z);
					if (d < 13) {
						int h = (int) Math.round(Math.max(0, 11 - d) * 0.8 * (0.8 + 0.4 * s.noise(x * 0.2, 1, z * 0.2)));
						for (int y = 0; y < h; y++) s.set(x, y, z, y == h - 1 ? "snow_block" : "stone*2 packed_ice");
					} else if (d < 14.2 || d > 26.4 && d < 27.6) {
						s.set(x, 0, z, (Math.floorMod((int) Math.round(Math.atan2(x, z) * 12), 2) == 0) ? "red_concrete" : "white_concrete");
						s.set(x, 1, z, "barrier");
					} else if (d < 26.5) {
						s.set(x, -1, z, "packed_ice*3 blue_ice");
					} else if (z < 12 || Math.abs(x) > 18) {
						for (int y = 0; y < 2 + (int) (d - 27) / 2; y++) s.set(x, y, z, "snow_block");
					}
				}
			});
			s.step(() -> {
				// A tunnel in the far bend and a gate of light at the finish.
				for (int i = -6; i <= 6; i++) for (int r = 13; r <= 27; r++) {
					double a = Math.PI + i * 0.055;
					int x = (int) Math.round(Math.sin(a) * r), z = (int) Math.round(Math.cos(a) * r);
					s.set(x, 6, z, "stone packed_ice snow_block");
					s.set(x, 7, z, "snow_block");
					if (r == 13 || r == 27) s.box(x, 0, z, x, 6, z, "stone packed_ice");
					if (r % 5 == 0 && i % 3 == 0) s.set(x, 5, z, "lantern[hanging=true]");
				}
				for (int z = 14; z <= 26; z++) {
					s.set(0, -1, z, z % 2 == 0 ? "black_concrete" : "white_concrete");
					s.set(1, -1, z, z % 2 == 0 ? "white_concrete" : "black_concrete");
					s.set(0, 7, z, "gold_block");
				}
				s.box(0, 0, 13, 0, 7, 13, "gold_block");
				s.box(0, 0, 27, 0, 7, 27, "gold_block");
				spruce(s, 0, 0, 12, true);
				for (int[] t : new int[][] {{-7, 3, 8}, {6, -5, 9}, {4, 6, 7}, {-5, -6, 8}, {-27, -27, 10}, {27, -27, 11}, {-28, 27, 9}, {28, 27, 10}}) spruce(s, t[0], t[1], t[2], true);
			});
			lamps(s, 13);
		});
		set("clouds", "Über den Wolken", s -> {
			sky(s, "light_blue_concrete white_concrete", "light_blue_concrete", "light_blue_concrete", "blue_concrete light_blue_concrete");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					double n = s.noise(x * 0.11, 3, z * 0.11);
					if (n > -0.3) s.set(x, -20 + (int) (n * 4), z, "white_wool snow_block");
				}
			});
			s.step(() -> {
				for (int[] c : new int[][] {{-24, 6, -24}, {22, 12, -26}, {-27, 15, 4}, {27, 4, 0}, {-22, 22, 18}, {24, 20, 18}, {2, 24, -28}}) s.blob(c[0], c[1], c[2], 5, 2, 4, "white_wool snow_block");
				s.box(-9, 6, -30, 9, 6, -30, "red_concrete");
				String[] bow = {"red_concrete", "orange_concrete", "yellow_concrete", "lime_concrete", "light_blue_concrete", "purple_concrete"};
				for (int b = 0; b < 6; b++) for (int i = 0; i <= 120; i++) {
					double a = Math.PI * i / 120;
					s.set((int) Math.round(Math.cos(a) * (26 - b)), -4 + (int) Math.round(Math.sin(a) * (26 - b)), -31, bow[b]);
				}
			});
			lamps(s, 15);
		});
		set("workshop", "Versuchslabor", s -> {
			sky(s, "light_gray_concrete", "white_concrete*3 light_gray_concrete", "white_concrete", "light_gray_concrete");
			s.slices(-31, 30, x -> {
				for (int z = -31; z <= 30; z++) {
					boolean line = Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0;
					s.set(x, -1, z, line ? "light_blue_concrete" : "white_concrete");
					s.set(x, -2, z, "obsidian");
				}
			});
			s.step(() -> {
				for (int i = -28; i <= 28; i += 8) {
					s.box(i, 0, -31, i, 30, -30, "yellow_concrete");
					s.box(-31, 0, i, -30, 30, i, "yellow_concrete");
					s.box(29, 0, i, 30, 30, i, "yellow_concrete");
				}
				for (int x = -30; x <= 30; x++) {
					s.set(x, 12, -30, Math.floorMod(x, 4) < 2 ? "black_concrete" : "yellow_concrete");
					s.set(x, 13, -30, "sea_lantern");
				}
				for (int[] p : new int[][] {{-26, -26}, {26, -26}}) {
					s.cylinder(p[0], p[1], 3.4, 0, 16, "iron_block light_gray_concrete");
					s.cylinder(p[0], p[1], 3.6, 7, 9, "light_blue_stained_glass");
				}
			});
			lamps(s, 15);
		});
	}

	private static Site.Column stalactite(Site s, int y) {
		return (x, z) -> s.set(x, y, z, "stone tuff dripstone_block");
	}

	private static void ramp(Site s, double angle, double radius, int side, int y) {
		int x = (int) Math.round(Math.sin(angle) * radius + Math.cos(angle) * side), z = (int) Math.round(Math.cos(angle) * radius - Math.sin(angle) * side);
		int in = Math.round((float) Math.sin(angle)), inZ = Math.round((float) Math.cos(angle));
		String face = in > 0 ? "west" : in < 0 ? "east" : inZ > 0 ? "north" : "south";
		s.set(x, Math.max(0, y), z, "stone_brick_stairs[facing=" + face + "]");
	}

	private static void facade(Site s, int x, int z, int w, int h, String wall, String trim) {
		s.box(x, 0, z - 3, x + w, h, z, wall);
		s.box(x, 0, z, x, h + 1, z, trim);
		s.box(x + w, 0, z, x + w, h + 1, z, trim);
		s.box(x, h + 1, z, x + w, h + 1, z, trim);
		s.box(x, 4, z + 1, x + w, 4, z + 2, "spruce_slab");
		for (int i = 0; i <= w; i += w) s.box(x + i, 0, z + 2, x + i, 3, z + 2, "spruce_fence");
		int m = x + w / 2;
		s.box(m, 0, z, m + 1, 2, z, "dark_oak_planks");
		for (int i = 2; i < w - 1; i += 3) s.box(x + i, 6, z, x + i, 7, z, "yellow_stained_glass");
		s.set(x + 1, 3, z + 1, "lantern[hanging=true]");
	}

	private static void crane(Site s, int x, int z, int h, int side) {
		for (int y = 0; y < h; y++) {
			s.set(x, y, z, "yellow_concrete");
			if (y % 2 == 0) s.set(x + side, y, z, "yellow_concrete");
			s.set(x, y, z + 1, y % 2 == 0 ? "air" : "yellow_concrete");
		}
		for (int i = -5; i < 20; i++) {
			s.set(x + i * side, h, z, "yellow_concrete");
			if (i % 2 == 0) s.set(x + i * side, h + 1, z, "yellow_concrete");
		}
		s.box(x - 5 * side, h - 2, z - 1, x - 4 * side, h - 1, z + 1, "gray_concrete");
		s.box(x + 16 * side, h - 9, z, x + 16 * side, h - 1, z, "iron_chain");
		s.box(x + 15 * side, h - 11, z - 1, x + 17 * side, h - 10, z + 1, "bricks");
	}

	private static void boat(Site s, int x, int z) {
		for (int i = -5; i <= 5; i++) {
			int w = i > 3 ? 1 : i < -4 ? 1 : 2;
			for (int k = -w; k <= w; k++) {
				s.set(x + k, -1, z + i, "dark_oak_planks");
				if (Math.abs(k) == w || i == -5 || i == 5) s.set(x + k, 0, z + i, "spruce_planks");
			}
		}
		s.box(x, 0, z, x, 9, z, "stripped_spruce_log");
		for (int y = 3; y < 9; y++) s.box(x + 1, y, z, x + 1, y, z + (9 - y) / 2 + 1, "white_wool");
		s.set(x, 10, z, "lantern");
	}

	private static void tent(Site s, int x, int z) {
		for (int y = 0; y < 5; y++) {
			int yy = y;
			s.ring(x, z, 4, 5, (a, b) -> s.set(a, yy, b, (a + b) % 2 == 0 ? "red_wool" : "white_wool"));
		}
		for (int y = 0; y < 5; y++) {
			int yy = y;
			s.disc(x, z, 5.6 - y * 1.2, (a, b) -> s.set(a, 5 + yy, b, Math.floorMod(a - x, 2) == 0 ? "red_wool" : "yellow_wool"));
		}
		s.set(x, 10, z, "ochre_froglight");
	}
}
