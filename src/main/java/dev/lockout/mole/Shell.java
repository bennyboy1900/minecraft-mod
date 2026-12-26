package dev.lockout.mole;

import java.util.Set;

/**
 * The tools of the carpenter. What makes a house look built instead of stacked: a frame that stands out, walls that stand
 * back behind it, and a roof that swings up from wide eaves.
 */
final class Shell {
	private static final Set<String> WOOD = Set.of("oak", "spruce", "birch", "dark_oak", "mangrove", "cherry", "acacia", "crimson", "warped", "pale_oak", "jungle");
	private final Canvas c;

	Shell(Canvas canvas) {
		c = canvas;
	}

	/** The whole block that belongs to a kind of stairs. */
	static String full(String kind) {
		if (WOOD.contains(kind)) return kind + "_planks";
		if (kind.equals("quartz")) return "quartz_block";
		if (kind.equals("purpur")) return "purpur_block";
		return kind.endsWith("tile") || kind.endsWith("brick") ? kind + "s" : kind;
	}

	static String log(String wood, char axis) {
		return wood + "[axis=" + axis + "]";
	}

	// ------------------------------------------------------------------ walls

	/** The room itself: a floor, bare walls and nothing in it up to the ceiling. */
	void room(int x0, int z0, int x1, int z1, int tall, String floor, String foot, String wall) {
		c.box(x0, -1, z0, x1, -1, z1, floor);
		c.box(x0, 0, z0, x1, tall, z1, "air");
		c.walls(x0, 0, z0, x1, 0, z1, foot);
		c.walls(x0, 1, z0, x1, tall, z1, wall);
	}

	/** Posts from the ground to a beam that runs all around. The numbers say where posts stand between the corners: x for north and south, z for east and west. */
	void frame(int x0, int z0, int x1, int z1, int y0, int y1, String log, int[] xs, int[] zs) {
		for (int x = x0; x <= x1; x++) for (int z : new int[] {z0, z1}) c.set(x, y1, z, log(log, 'x'));
		for (int z = z0; z <= z1; z++) for (int x : new int[] {x0, x1}) c.set(x, y1, z, log(log, 'z'));
		for (int x : new int[] {x0, x1}) for (int z : new int[] {z0, z1}) c.box(x, y0, z, x, y1, z, log);
		for (int x : xs) for (int z : new int[] {z0, z1}) c.box(x, y0, z, x, y1, z, log);
		for (int z : zs) for (int x : new int[] {x0, x1}) c.box(x, y0, z, x, y1, z, log);
	}

	/** A sloping foot of stone around a house. */
	void skirt(int x0, int z0, int x1, int z1, String kind) {
		skirtAt(x0, z0, x1, z1, 0, kind);
	}

	void skirtAt(int x0, int z0, int x1, int z1, int y, String kind) {
		for (int x = x0; x <= x1; x++) {
			c.add(x, y, z0, kind + "_stairs[facing=south]");
			c.add(x, y, z1, kind + "_stairs[facing=north]");
		}
		for (int z = z0; z <= z1; z++) {
			c.add(x0, y, z, kind + "_stairs[facing=east]");
			c.add(x1, y, z, kind + "_stairs[facing=west]");
		}
	}

	// ------------------------------------------------------------------ on a wall

	/** One place on or before a wall. The side is n, e, s or w; p runs along it, plane is where it stands, out how far before it. */
	void on(char side, int p, int y, int plane, int out, String block) {
		switch (side) {
			case 'n' -> c.set(p, y, plane - out, block);
			case 's' -> c.set(p, y, plane + out, block);
			case 'w' -> c.set(plane - out, y, p, block);
			default -> c.set(plane + out, y, p, block);
		}
	}

	static String out(char side) {
		return switch (side) {
			case 'n' -> "north";
			case 's' -> "south";
			case 'w' -> "west";
			default -> "east";
		};
	}

	static String in(char side) {
		return switch (side) {
			case 'n' -> "south";
			case 's' -> "north";
			case 'w' -> "east";
			default -> "west";
		};
	}

	/** Towards smaller and larger p. */
	private static String[] ends(char side) {
		return side == 'n' || side == 's' ? new String[] {"west", "east"} : new String[] {"north", "south"};
	}

	/** Glass with a sill, shutters in the depth of the frame and something in bloom. */
	void window(char side, int p, int y, int plane, int w, int h, String wood, boolean shutters, String flowers) {
		String[] ends = ends(side);
		for (int i = 0; i < w; i++) {
			for (int k = 0; k < h; k++) on(side, p + i, y + k, plane, 0, "glass_pane");
			on(side, p + i, y - 1, plane, 1, wood + "_stairs[half=top,facing=" + in(side) + "]");
			if (!flowers.isEmpty() && (w == 1 || i != w / 2)) on(side, p + i, y, plane, 1, flowers);
			on(side, p + i, y + h, plane, 1, wood + "_slab[type=bottom]");
		}
		if (shutters) for (int k = 0; k < h; k++) for (int e = 0; e < 2; e++) on(side, e == 0 ? p - 1 : p + w, y + k, plane, 1, wood + "_trapdoor[open=true,half=bottom,facing=" + out(side) + "]");
	}

	/** A tall window that closes in an arch, with a frame of stone that stands out. */
	void arch(char side, int p0, int p1, int y0, int y1, int plane, String kind, String glass, boolean frame) {
		String[] ends = ends(side);
		for (int p = p0; p <= p1; p++) for (int y = y0; y <= y1; y++) on(side, p, y, plane, 0, glass);
		if (p1 - p0 > 1) {
			on(side, p0, y1, plane, 0, kind + "_stairs[half=top,facing=" + ends[0] + "]");
			on(side, p1, y1, plane, 0, kind + "_stairs[half=top,facing=" + ends[1] + "]");
		}
		if (!frame) return;
		for (int y = y0; y <= y1; y++) {
			on(side, p0 - 1, y, plane, 1, kind + "_wall");
			on(side, p1 + 1, y, plane, 1, kind + "_wall");
		}
		for (int p = p0 - 1; p <= p1 + 1; p++) {
			on(side, p, y0 - 1, plane, 1, kind + "_stairs[half=top,facing=" + in(side) + "]");
			on(side, p, y1 + 1, plane, 1, p == p0 - 1 || p == p1 + 1 ? kind + "_stairs[facing=" + ends[p == p0 - 1 ? 1 : 0] + "]" : full(kind));
		}
	}

	/** Leans against the wall in two steps. */
	void buttress(char side, int p, int plane, int y0, int y1, String kind) {
		String slope = kind + "_stairs[facing=" + in(side) + "]";
		int mid = y0 + (y1 - y0) * 3 / 5;
		for (int y = y0; y < y1; y++) on(side, p, y, plane, 1, full(kind));
		on(side, p, y1, plane, 1, slope);
		for (int y = y0; y < mid; y++) on(side, p, y, plane, 2, full(kind));
		on(side, p, mid, plane, 2, slope);
	}

	/** Cloth in stripes above a door or a shop window. */
	void awning(char side, int p0, int p1, int y, int plane, String a, String b) {
		for (int p = p0; p <= p1; p++) {
			String cloth = (p - p0) % 2 == 0 ? a : b;
			on(side, p, y, plane, 1, cloth + "_wool");
			on(side, p, y - 1, plane, 2, cloth + "_wool");
		}
	}

	/** A lamp on an arm. */
	void lamp(char side, int p, int y, int plane, String wood) {
		on(side, p, y, plane, 1, wood + "_fence");
		on(side, p, y - 1, plane, 1, "lantern[hanging=true]");
	}

	// ------------------------------------------------------------------ roofs

	private static int rise(char step) {
		return switch (step) {
			case '_' -> 0;
			case '-', '/' -> 1;
			case 'F' -> 2;
			case 'T' -> 3;
			default -> 4;
		};
	}

	private String tile(String[] kinds, double t, int x, int y, int z) {
		int i = (int) Math.floor(t * kinds.length + (c.hash(x, y, z) - 0.5) * 0.9);
		return kinds[Math.clamp(i, 0, kinds.length - 1)];
	}

	private void step(char step, int x, int y, int z, String facing, String kind) {
		switch (step) {
			case '_' -> c.set(x, y, z, kind + "_slab[type=bottom]");
			case '-' -> c.set(x, y, z, kind + "_slab[type=top]");
			default -> {
				for (int k = 0; k < rise(step) - 1; k++) c.set(x, y + k, z, full(kind));
				c.set(x, y + rise(step) - 1, z, kind + "_stairs[facing=" + facing + "]");
			}
		}
	}

	private static char stepOf(String steps, int i) {
		return steps.charAt(Math.min(i, steps.length() - 1));
	}

	/**
	 * A roof with two sides. It runs along x or z from s0 to s1 and spans q0 to q1, eaves included. The steps lead up from the
	 * eaves: _ and - are half a block, / is one, F two, T three.
	 *
	 * @return where the roof begins above each column between q0 and q1
	 */
	int[] gable(boolean alongX, int s0, int s1, int q0, int q1, int y, String steps, int over, String trim, String... tiles) {
		int half = (q1 - q0) / 2, tall = 1, k = y;
		int[] base = new int[q1 - q0 + 1];
		for (int i = 0; i <= half; i++) tall += rise(stepOf(steps, i));
		for (int i = 0; i <= half; i++) {
			char step = stepOf(steps, i);
			int a = q0 + i, b = q1 - i;
			base[i] = base[q1 - q0 - i] = k;
			for (int s = s0; s <= s1; s++) {
				boolean rim = s == s0 || s == s1;
				for (int side = 0; side < (a == b ? 1 : 2); side++) {
					int q = side == 0 ? a : b, x = alongX ? s : q, z = alongX ? q : s;
					String kind = rim ? trim : tile(tiles, (k - y) / (double) tall, x, k, z);
					String to = alongX ? side == 0 ? "south" : "north" : side == 0 ? "east" : "west", from = alongX ? side == 0 ? "north" : "south" : side == 0 ? "west" : "east";
					if (a == b) {
						c.set(x, k - 1, z, full(trim));
						c.set(x, k, z, trim + "_slab[type=bottom]");
						continue;
					}
					step(step, x, k, z, to, kind);
					if (rim && i > 0) c.set(x, k - 1, z, trim + "_stairs[half=top,facing=" + from + "]");
					else if (i >= over) c.set(x, k - 1, z, full(kind));
				}
			}
			k += rise(step);
		}
		return base;
	}

	/** Closes the end of such a roof with a wall from height y on. Posts stand before it, every few blocks from its middle. */
	void end(boolean alongX, int s, int out, int q0, int[] base, int w0, int w1, int y, String wall, String log, int every) {
		double middle = q0 + (base.length - 1) / 2.0;
		for (int q = w0; q <= w1; q++) {
			int top = base[q - q0] - 1;
			for (int k = y; k <= top; k++) cell(alongX, s, k, q, wall);
			if (out == 0 || top < y) continue;
			cell(alongX, s + out, y, q, log(log, alongX ? 'z' : 'x'));
			double far = Math.abs(q - middle);
			if (far < 1 ? every % 2 == 0 : Math.round(far) % every == 0) for (int k = y; k < base[q - q0] - (far > 1 ? 0 : 1); k++) cell(alongX, s + out, k, q, log);
		}
	}

	/** A beam across the room under the roof, with a post to the ridge and brackets on both walls. */
	void truss(boolean alongX, int[] at, int q0, int[] base, int w0, int w1, int y, String wood) {
		int middle = q0 + (base.length - 1) / 2;
		String low = alongX ? "north" : "west", high = alongX ? "south" : "east";
		for (int s : at) {
			for (int q = w0; q <= w1; q++) cell(alongX, s, y, q, log("stripped_" + wood + "_log", alongX ? 'z' : 'x'));
			for (int k = y + 1; k < base[middle - q0] - 1; k++) cell(alongX, s, k, middle, "stripped_" + wood + "_log");
			cell(alongX, s, y - 1, w0, wood + "_stairs[half=top,facing=" + low + "]");
			cell(alongX, s, y - 1, w1, wood + "_stairs[half=top,facing=" + high + "]");
			for (int e = 1; e <= 2; e++) {
				cell(alongX, s, y + e, middle - 3 + e, wood + "_stairs[half=" + (e == 1 ? "bottom" : "top") + ",facing=" + high + "]");
				cell(alongX, s, y + e, middle + 3 - e, wood + "_stairs[half=" + (e == 1 ? "bottom" : "top") + ",facing=" + low + "]");
			}
		}
	}

	void cell(boolean alongX, int s, int y, int q, String block) {
		c.set(alongX ? s : q, y, alongX ? q : s, block);
	}

	/** A roof with four sides, for towers. @return the height above its tip */
	int hip(int x0, int z0, int x1, int z1, int y, String steps, String... tiles) {
		int half = Math.min(x1 - x0, z1 - z0) / 2, tall = 1, k = y;
		for (int i = 0; i <= half; i++) tall += rise(stepOf(steps, i));
		for (int i = 0; i <= half; i++) {
			int ax = x0 + i, bx = x1 - i, az = z0 + i, bz = z1 - i;
			char step = stepOf(steps, i);
			double t = (k - y) / (double) tall;
			if (ax == bx || az == bz) {
				for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) for (int q = -1; q < Math.max(1, rise(step)); q++) c.set(x, k + q, z, full(tile(tiles, t, x, k, z)));
				return k + Math.max(1, rise(step));
			}
			for (int x = ax; x <= bx; x++) {
				step(step, x, k, az, "south", tile(tiles, t, x, k, az));
				step(step, x, k, bz, "north", tile(tiles, t, x, k, bz));
			}
			for (int z = az + 1; z < bz; z++) {
				step(step, ax, k, z, "east", tile(tiles, t, ax, k, z));
				step(step, bx, k, z, "west", tile(tiles, t, bx, k, z));
			}
			if (i > 0) c.walls(ax, k - 1, az, bx, k - 1, bz, full(tiles[Math.min(tiles.length - 1, (int) (t * tiles.length))]));
			k += rise(step);
		}
		return k;
	}

	/** A pointed roof on a round tower. */
	int cone(double cx, double cz, double r, int y, int tall, String... tiles) {
		for (int k = 0; k < tall; k++) {
			double t = k / (double) tall, wide = 0.4 + r * Math.pow(1 - t, 1.25);
			int h = y + k;
			c.disc(cx, cz, wide, wide, (x, z) -> c.set(x, h, z, full(tile(tiles, t, x, h, z))));
		}
		return y + tall;
	}

	/** A small gable that looks out of a roof, with its own window. It grows inwards until it meets the big one. */
	void dormer(char side, int p, int y, int plane, int depth, String wall, String log, String trim, String tile) {
		for (int d = 0; d < depth; d++) for (int i = -1; i <= 1; i++) for (int k = 0; k < 3; k++) if (d == 0) on(side, p + i, y + k, plane, -d, i == 0 && k < 2 ? "glass_pane" : i == 0 ? wall : log);
		for (int i = -1; i <= 1; i++) on(side, p + i, y - 1, plane, 1, trim + "_stairs[half=top,facing=" + in(side) + "]");
		on(side, p, y + 1, plane, -1, "lantern");
		on(side, p, y, plane, -1, full(tile));
		String[] ends = ends(side);
		for (int d = -1; d < depth; d++) {
			String kind = d < 0 ? trim : tile;
			on(side, p - 2, y + 2, plane, -d, kind + "_stairs[facing=" + ends[1] + "]");
			on(side, p + 2, y + 2, plane, -d, kind + "_stairs[facing=" + ends[0] + "]");
			on(side, p - 1, y + 3, plane, -d, kind + "_stairs[facing=" + ends[1] + "]");
			on(side, p + 1, y + 3, plane, -d, kind + "_stairs[facing=" + ends[0] + "]");
			on(side, p, y + 3, plane, -d, full(kind));
			on(side, p, y + 4, plane, -d, trim + "_slab[type=bottom]");
		}
	}

	/** A stack of brick that gets narrower on its way up, and smokes. */
	void chimney(int x0, int z0, int x1, int z1, int y0, int y1, String kind) {
		c.box(x0, y0, z0, x1, y1, z1, full(kind));
		for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) {
			if (x >= x0 && x <= x1 && z >= z0 && z <= z1) continue;
			String to = x < x0 ? "east" : x > x1 ? "west" : z < z0 ? "south" : "north";
			c.set(x, y1 - 1, z, kind + "_stairs[half=top,facing=" + to + "]");
			c.set(x, y1, z, kind + "_slab[type=bottom]");
		}
		c.box(x0, y1, z0, x1, y1, z1, "campfire[lit=true,signal_fire=true]");
	}
}
