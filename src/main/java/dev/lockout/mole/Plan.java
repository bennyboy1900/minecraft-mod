package dev.lockout.mole;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** The town from above, once the streets and once the mine, in the colours of the maps everybody knows. One pixel is one block. */
public record Plan(int[] above, int[] below) {
	public static final int X = -62, Z = -52, WIDE = 124, HIGH = 104;
	private static final int ROCK = 0xFF17151C, EDGE = 0xFF3A3542;

	/** Takes a moment, so not on a thread somebody waits for. */
	public static Plan draw() {
		Canvas c = Builder.paint();
		int[] above = new int[WIDE * HIGH], below = new int[WIDE * HIGH];
		for (int x = 0; x < WIDE; x++) {
			int north = 0;
			for (int z = 0; z < HIGH; z++) {
				int bx = X + x, bz = Z + z, y = 24;
				while (y > Canvas.LOW + 1 && color(c.get(bx, y, bz)) == MapColor.NONE) y--;
				MapColor color = color(c.get(bx, y, bz));
				int depth = 0;
				if (color == MapColor.WATER) while (color(c.get(bx, y - depth, bz)) == MapColor.WATER) depth++;
				MapColor.Brightness light = depth > 0 ? depth > 3 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL : z == 0 || y == north ? MapColor.Brightness.NORMAL : y > north ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
				above[z * WIDE + x] = 0xFF000000 | color.calculateARGBColor(light);
				north = y;
				below[z * WIDE + x] = floor(c, bx, bz);
			}
		}
		return new Plan(above, below);
	}

	private static MapColor color(BlockState state) {
		return state.isAir() ? MapColor.NONE : state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	private static boolean open(Canvas c, int x, int z) {
		return !c.get(x, Town.DEEP + 1, z).isSolid() || !c.get(x, Town.DEEP + 2, z).isSolid();
	}

	private static int floor(Canvas c, int x, int z) {
		if (!open(c, x, z)) {
			for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (open(c, x + d[0], z + d[1])) return EDGE;
			return ROCK;
		}
		int y = Town.DEEP + 1;
		while (y > Canvas.LOW + 1 && color(c.get(x, y, z)) == MapColor.NONE) y--;
		return 0xFF000000 | color(c.get(x, y, z)).calculateARGBColor(y < Town.DEEP - 1 ? MapColor.Brightness.NORMAL : MapColor.Brightness.HIGH);
	}
}
