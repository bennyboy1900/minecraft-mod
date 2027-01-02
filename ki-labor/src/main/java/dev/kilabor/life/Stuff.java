package dev.kilabor.life;

import dev.kilabor.sim.Grid;

/** What blocks are, as far as a bot can tell them apart by looking, and what the game's rules say about them. */
public final class Stuff {
	public static final byte AIR = Grid.AIR, GROUND = 1, WATER = Grid.WATER, LAVA = Grid.LAVA, PLANKS = 4, GOAL = Grid.GOAL, WALL = Grid.WALL,
			LOG = 7, LEAVES = 8, STONE = 9, COAL = 10, IRON = 11, TABLE = 12, FURNACE = 13, CHEST = 14, DIAMOND = 15, PLANT = 16,
			/** Not a block, but rays end on them as well. */
			MONSTER = 17;
	public static final int COUNT = 18;

	private static final float[] HARD = {0, 0.6F, -1, -1, 2, -1, 3, 2, 0.2F, 1.5F, 3, 3, 2.5F, 3.5F, 2.5F, 3, 0};

	private Stuff() {
	}

	public static boolean solid(byte b) {
		return b != PLANT && Grid.solid(b);
	}

	/** Whether the crosshair ends there. Plants and water do not stop a hand. */
	public static boolean touch(byte b) {
		return solid(b);
	}

	/** Below zero if it cannot be broken. */
	public static float hardness(byte b) {
		return b < HARD.length ? HARD[b] : -1;
	}

	/** Whether nothing comes out of it without a pickaxe. */
	public static boolean rock(byte b) {
		return b == STONE || b == COAL || b == IRON || b == DIAMOND || b == FURNACE || b == WALL;
	}
}
