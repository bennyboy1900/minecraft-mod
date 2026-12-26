package dev.lockout.mole;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The whole town as a block of memory. It is painted away from the server thread and only then written into the world,
 * chunk by chunk. Afterwards it is the memory of how everything belongs, so that a round can be cleaned up again.
 *
 * <p>Height 0 is where feet stand in the streets.
 */
final class Canvas {
	/** Blocks from the middle to each side, whole chunks. */
	static final int REACH = 96;
	static final int LOW = -40, HIGH = 104;
	private static final int SIDE = REACH * 2, TALL = HIGH - LOW;

	private final char[] cells = new char[SIDE * SIDE * TALL];
	private final List<BlockState> palette = new ArrayList<>();
	private final Map<BlockState, Character> numbers = new IdentityHashMap<>();
	private final Map<String, Character> names = new HashMap<>();
	private final int[] perm = new int[512];

	/** How far everything is moved that is painted at the moment. */
	private int dx, dz;

	interface Column {
		void at(int x, int z);
	}

	Canvas(long seed) {
		number(Blocks.AIR.defaultBlockState());
		Random random = new Random(seed);
		for (int i = 0; i < 256; i++) perm[i] = i;
		for (int i = 255; i > 0; i--) {
			int j = random.nextInt(i + 1), t = perm[i];
			perm[i] = perm[j];
			perm[j] = t;
		}
		for (int i = 0; i < 256; i++) perm[256 + i] = perm[i];
	}

	private char number(BlockState state) {
		return numbers.computeIfAbsent(state, s -> {
			palette.add(s);
			return (char) (palette.size() - 1);
		});
	}

	private char number(String block) {
		Character known = names.get(block);
		if (known != null) return known;
		try {
			char n = number(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, block, false).blockState());
			names.put(block, n);
			return n;
		} catch (CommandSyntaxException e) {
			throw new IllegalArgumentException("Bad block " + block, e);
		}
	}

	/** Paints a whole house somewhere else than its own numbers say. */
	void moved(int x, int z, Runnable house) {
		dx += x;
		dz += z;
		house.run();
		dx -= x;
		dz -= z;
	}

	static boolean inside(int x, int y, int z) {
		return x >= -REACH && x < REACH && z >= -REACH && z < REACH && y >= LOW && y < HIGH;
	}

	private static int index(int x, int y, int z) {
		return ((y - LOW) * SIDE + z + REACH) * SIDE + x + REACH;
	}

	BlockState get(int x, int y, int z) {
		return inside(x + dx, y, z + dz) ? palette.get(cells[index(x + dx, y, z + dz)]) : Blocks.AIR.defaultBlockState();
	}

	boolean air(int x, int y, int z) {
		return !inside(x + dx, y, z + dz) || cells[index(x + dx, y, z + dz)] == 0;
	}

	/** Whether one of these is there, whatever its state. */
	boolean is(int x, int y, int z, String... blocks) {
		String name = BuiltInRegistries.BLOCK.getKey(get(x, y, z).getBlock()).getPath();
		for (String b : blocks) if (b.equals(name)) return true;
		return false;
	}

	void put(int x, int y, int z, BlockState state) {
		if (inside(x, y, z)) cells[index(x, y, z)] = number(state);
	}

	/** One block, or one out of a palette such as "stone*3 andesite". */
	void set(int x, int y, int z, String block) {
		if (inside(x + dx, y, z + dz)) cells[index(x + dx, y, z + dz)] = number(pick(block, x, y, z));
	}

	/** Only where nothing is yet. */
	void add(int x, int y, int z, String block) {
		if (air(x, y, z)) set(x, y, z, block);
	}

	/** Only where something is already. */
	void swap(int x, int y, int z, String block) {
		if (!air(x, y, z)) set(x, y, z, block);
	}

	void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) set(x, y, z, block);
	}

	void walls(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		box(x0, y0, z0, x1, y1, z0, block);
		box(x0, y0, z1, x1, y1, z1, block);
		box(x0, y0, z0, x0, y1, z1, block);
		box(x1, y0, z0, x1, y1, z1, block);
	}

	void disc(double cx, double cz, double rx, double rz, Column column) {
		for (int x = (int) Math.floor(cx - rx); x <= Math.ceil(cx + rx); x++) for (int z = (int) Math.floor(cz - rz); z <= Math.ceil(cz + rz); z++) {
			double dx = (x - cx) / rx, dz = (z - cz) / rz;
			if (dx * dx + dz * dz <= 1) column.at(x, z);
		}
	}

	/** Along a way with corners, given as x, z pairs. */
	void way(double radius, Column column, double... points) {
		for (int i = 0; i + 3 < points.length; i += 2) {
			double ax = points[i], az = points[i + 1], bx = points[i + 2], bz = points[i + 3], length = Math.hypot(bx - ax, bz - az);
			for (double s = 0; s <= length; s += 0.5) {
				double x = ax + (bx - ax) * s / length, z = az + (bz - az) * s / length;
				disc(x + 0.8 * noise(x * 0.13, 5, z * 0.13), z + 0.8 * noise(x * 0.13, 9, z * 0.13), radius, radius, column);
			}
		}
	}

	String pick(String palette, int x, int y, int z) {
		if (palette.indexOf(' ') < 0) return palette;
		String[] parts = palette.split(" ");
		double[] weights = new double[parts.length];
		double sum = 0;
		for (int i = 0; i < parts.length; i++) {
			int star = parts[i].lastIndexOf('*');
			weights[i] = star < 0 ? 1 : Double.parseDouble(parts[i].substring(star + 1));
			if (star >= 0) parts[i] = parts[i].substring(0, star);
			sum += weights[i];
		}
		double value = Math.clamp((noise(x * 0.23, y * 0.33, z * 0.23) * 0.62 + 0.5) * 0.7 + hash(x, y, z) * 0.3, 0, 0.9999) * sum;
		for (int i = 0; i < parts.length; i++) if ((value -= weights[i]) < 0) return parts[i];
		return parts[parts.length - 1];
	}

	/** Always the same number from 0 to 1 for the same place. */
	double hash(int x, int y, int z) {
		return perm[(perm[(perm[x & 255] + y) & 255] + z) & 255] / 256.0;
	}

	/** Smooth noise, about -1 to 1. */
	double noise(double x, double y, double z) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
		double u = fade(x - xi), v = fade(y - yi), w = fade(z - zi), value = 0;
		for (int k = 0; k < 8; k++) {
			int dx = k & 1, dy = k >> 1 & 1, dz = k >> 2;
			value += (dx == 0 ? 1 - u : u) * (dy == 0 ? 1 - v : v) * (dz == 0 ? 1 - w : w) * hash(xi + dx, yi + dy, zi + dz);
		}
		return value * 2 - 1;
	}

	private static double fade(double t) {
		return t * t * (3 - 2 * t);
	}
}
