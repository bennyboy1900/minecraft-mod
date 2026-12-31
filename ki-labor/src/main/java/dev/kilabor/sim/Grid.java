package dev.kilabor.sim;

/** The blocks around a bot, no matter whether they belong to the fast simulation or to a real Minecraft world. */
public interface Grid {
	byte AIR = 0, SOLID = 1, WATER = 2, LAVA = 3, PLACED = 4, GOAL = 5, WALL = 6;

	byte get(int x, int y, int z);

	void set(int x, int y, int z, byte block);

	/** How high the solid part of a block is, 0 for nothing to stand on. */
	default float top(int x, int y, int z) {
		return solid(get(x, y, z)) ? 1 : 0;
	}

	/** Everything is air again. */
	default void clear() {
	}

	default void fill(int x0, int y0, int z0, int x1, int y1, int z1, byte block) {
		for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) set(x, y, z, block);
	}

	static boolean solid(byte b) {
		return b == SOLID || b >= PLACED;
	}
}
