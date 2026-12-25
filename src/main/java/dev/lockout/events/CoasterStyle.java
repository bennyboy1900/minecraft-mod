package dev.lockout.events;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

import java.util.List;

/**
 * What a roller coaster is made of and how it is built. Every one has its own blocks, its own way to stand on the
 * ground and its own things to drive through. All of it stays within two blocks beside the rails and four above.
 */
enum CoasterStyle {
	/** The classic: a wooden trestle with crossbeams. */
	WOOD("spruce_fence", "oak_planks", 5, EntityTypes.PIG) {
		@Override
		String bed(int i, boolean slope) {
			return i % 2 == 0 ? "spruce_planks" : "stripped_spruce_log";
		}

		@Override
		void pillar(Site s, int deep) {
			if (deep % 5 == 0) for (int side = -1; side <= 1; side++) s.set(side, 0, "spruce_planks");
			else for (int side = -1; side <= 1; side += 2) s.set(side, 0, "spruce_fence");
		}

		@Override
		void beside(Site s, int i) {
			rims(s, "spruce_slab");
			if (i % 24 == 0) {
				gate(s, "stripped_spruce_log", "spruce_planks");
				s.set(0, 4, "shroomlight");
			}
		}
	},
	/** Dark bricks, magma under the wheels and heavy gates. */
	NETHER("red_stained_glass", "nether_bricks", 8, EntityTypes.ZOMBIFIED_PIGLIN) {
		@Override
		String bed(int i, boolean slope) {
			return i % 5 == 0 ? "magma_block" : i % 5 == 3 ? "red_nether_bricks" : "nether_bricks";
		}

		@Override
		void pillar(Site s, int deep) {
			s.set(0, 0, deep % 6 == 5 ? "chiseled_nether_bricks" : "nether_bricks");
			if (deep < 3) for (int side = -1; side <= 1; side += 2) s.set(side, 0, "nether_brick_fence");
		}

		@Override
		void beside(Site s, int i) {
			for (int side = -1; side <= 1; side += 2) {
				s.set(side, -1, "nether_bricks");
				if (i % 4 == 0) s.set(side * 2, -1, "crying_obsidian");
			}
			if (i % 14 == 0) {
				gate(s, "polished_blackstone_bricks", "red_nether_bricks");
				for (int side = -1; side <= 1; side += 2) s.set(side * 2, 4, "shroomlight");
			}
		}
	},
	/** Striped like a sweet, with lollipops along the way. */
	CANDY("pink_stained_glass", "pink_concrete", 7, EntityTypes.CHICKEN) {
		@Override
		String bed(int i, boolean slope) {
			return i % 4 < 2 ? "pink_concrete" : "white_concrete";
		}

		@Override
		void pillar(Site s, int deep) {
			s.set(0, 0, deep % 4 < 2 ? "red_concrete" : "white_concrete");
		}

		@Override
		void beside(Site s, int i) {
			for (int side = -1; side <= 1; side += 2) s.set(side, -1, i % 4 < 2 ? "white_wool" : "pink_wool");
			if (i % 7 == 0) {
				int side = i % 14 == 0 ? 2 : -2;
				String sweet = List.of("magenta", "lime", "light_blue", "orange", "yellow").get(i / 7 % 5);
				s.set(side, -1, "white_concrete");
				s.set(side, 0, "birch_fence");
				s.set(side, 1, "birch_fence");
				s.set(side, 2, sweet + "_concrete");
				s.set(side, 3, "pearlescent_froglight");
				s.set(side, 4, sweet + "_concrete");
			}
		}
	},
	/** Long pipes of glass, lights in the ice and icicles below. */
	ICE("light_blue_stained_glass", "packed_ice", 9, EntityTypes.FOX) {
		@Override
		String bed(int i, boolean slope) {
			return i % 8 == 0 ? "sea_lantern" : i % 2 == 0 ? "packed_ice" : "blue_ice";
		}

		@Override
		void pillar(Site s, int deep) {
			s.set(0, 0, "packed_ice");
			// Thick at the top and thinner further down, like an icicle that has reached the ground.
			if (deep < 6) s.set(-1, 0, "blue_ice");
			if (deep < 4) s.set(1, 0, "blue_ice");
		}

		@Override
		void beside(Site s, int i) {
			for (int side = -1; side <= 1; side += 2) s.set(side, -1, "snow_block");
			if (i % 5 == 2) s.set(i % 2 == 0 ? 1 : -1, -2, "packed_ice");
			if (i % 40 >= 12 && i % 40 < 28) ring(s, i % 4 == 0 ? "white_stained_glass" : "light_blue_stained_glass");
		}
	},
	/** Floats without any pillar through rings of light. */
	SPACE("purple_stained_glass", "black_concrete", 0, EntityTypes.SHEEP) {
		@Override
		String bed(int i, boolean slope) {
			return i % 6 == 0 ? "sea_lantern" : i % 6 == 3 ? "purpur_block" : "black_concrete";
		}

		@Override
		void pillar(Site s, int deep) {
		}

		@Override
		void beside(Site s, int i) {
			for (int side = -1; side <= 1; side += 2) s.set(side, -1, i % 3 == 0 ? "end_rod" : "black_stained_glass");
			if (i % 10 == 0) {
				ring(s, List.of("magenta", "cyan", "purple", "blue").get(i / 10 % 4) + "_stained_glass");
				for (int side = -2; side <= 2; side += 4) s.set(side, 1, "pearlescent_froglight");
				s.set(0, 4, "pearlescent_froglight");
			}
		}
	},
	/** An overgrown temple on tree trunks. */
	JUNGLE("green_stained_glass", "mossy_cobblestone", 7, EntityTypes.PARROT) {
		@Override
		String bed(int i, boolean slope) {
			return i % 5 == 0 ? "mossy_stone_bricks" : i % 5 == 2 ? "cobblestone" : "mossy_cobblestone";
		}

		@Override
		void pillar(Site s, int deep) {
			s.set(0, 0, "jungle_log");
			if (deep > 0 && deep < 3) for (int side = -1; side <= 1; side += 2) s.set(side, 0, "jungle_leaves");
		}

		@Override
		void beside(Site s, int i) {
			for (int side = -1; side <= 1; side += 2) {
				s.set(side, -1, s.chance(3) ? "moss_block" : "jungle_leaves");
				if (s.chance(4)) s.set(side * 2, -1, "jungle_leaves");
				if (s.chance(6)) s.set(side * 2, 0, "flowering_azalea_leaves");
			}
			if (i % 18 == 0) {
				gate(s, "mossy_stone_bricks", "chiseled_stone_bricks");
				for (int side = -2; side <= 2; side += 4) s.set(side, 2, "ochre_froglight");
				for (int side = -1; side <= 1; side += 2) s.set(side, 3, "jungle_leaves");
			}
		}
	},
	/** Copper in all its colours, boilers and cogwheels. */
	STEAM("orange_stained_glass", "waxed_cut_copper", 8, EntityTypes.VILLAGER) {
		@Override
		String bed(int i, boolean slope) {
			return i % 4 == 0 ? "waxed_exposed_cut_copper" : "waxed_cut_copper";
		}

		@Override
		void pillar(Site s, int deep) {
			s.set(0, 0, deep % 5 == 4 ? "iron_block" : "waxed_weathered_cut_copper");
			if (deep % 5 == 4) for (int side = -1; side <= 1; side += 2) s.set(side, 0, "waxed_oxidized_cut_copper");
		}

		@Override
		void beside(Site s, int i) {
			for (int side = -1; side <= 1; side += 2) s.set(side, -1, i % 2 == 0 ? "bricks" : "smooth_stone");
			if (i % 16 == 0) {
				gate(s, "bricks", "waxed_copper_block");
				s.set(0, 4, "ochre_froglight");
			} else if (i % 16 == 8) for (int side = -2; side <= 2; side += 4) {
				s.set(side, -1, "waxed_oxidized_copper");
				s.set(side, 0, "waxed_copper_block");
				s.set(side, 1, "waxed_oxidized_copper");
			}
		}
	},
	/** A wide ribbon of all colours, and rainbows above it. */
	RAINBOW("white_stained_glass", "white_concrete", 10, EntityTypes.GOAT) {
		@Override
		String bed(int i, boolean slope) {
			return colour(i / 2) + "_concrete";
		}

		@Override
		void pillar(Site s, int deep) {
			s.set(0, 0, deep < 7 ? colour(deep) + "_wool" : "white_wool");
		}

		@Override
		void beside(Site s, int i) {
			for (int side = -1; side <= 1; side += 2) s.set(side, -1, colour(i / 2 + 1) + "_concrete");
			// Three rails deep, and every layer has another colour.
			if (i % 20 < 3) ring(s, colour(i / 20 * 3 + i % 20) + "_stained_glass");
			if (i % 20 == 10) for (int side = -2; side <= 2; side += 4) s.set(side, -1, "sea_lantern");
		}
	};

	/** Places blocks around one rail: sideways, seen in the direction of travel, and up from the rail. */
	interface Site {
		void set(int side, int up, String block);

		/** One in so many. */
		boolean chance(int of);
	}

	private static final List<String> COLOURS = List.of("red", "orange", "yellow", "lime", "light_blue", "blue", "purple");

	/** Keeps water and lava out where the track leads through them. */
	final String window;
	/** Below the corners and wherever else nothing special belongs. */
	final String wall;
	/** Rails from one pillar to the next, 0 for none. */
	final int step;
	/** Who sits in the last cart. */
	final EntityType<? extends Entity> guest;

	CoasterStyle(String window, String wall, int step, EntityType<? extends Entity> guest) {
		this.window = window;
		this.wall = wall;
		this.step = step;
		this.guest = guest;
	}

	abstract String bed(int i, boolean slope);

	/** One layer of a pillar. @param deep blocks below its top */
	abstract void pillar(Site s, int deep);

	/** Rims, gates and rings along a straight rail. */
	abstract void beside(Site s, int i);

	private static String colour(int i) {
		return COLOURS.get(i % COLOURS.size());
	}

	private static void rims(Site s, String block) {
		for (int side = -1; side <= 1; side += 2) s.set(side, -1, block);
	}

	private static void gate(Site s, String post, String beam) {
		for (int side = -2; side <= 2; side += 4) for (int up = -1; up <= 3; up++) s.set(side, up, post);
		for (int side = -2; side <= 2; side++) s.set(side, 4, beam);
	}

	/** Round, so without its corners. */
	private static void ring(Site s, String block) {
		for (int side = -2; side <= 2; side += 4) for (int up = 0; up <= 3; up++) s.set(side, up, block);
		for (int side = -1; side <= 1; side++) s.set(side, 4, block);
	}
}
