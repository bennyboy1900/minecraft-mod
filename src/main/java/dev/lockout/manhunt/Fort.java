package dev.lockout.manhunt;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * The place made for the mode Warlord: two castles, a river between them, and three islands in it that are worth
 * fighting for. Three roads lead across, hills and woods lie between them, and each side has a quarry of its own.
 * Everything is the same on both sides, mirrored at the river.
 */
final class Fort {
	/** What the masons of a country use. */
	private record Stone(String wall, String dark, String floor, String road, String fence, String stairs, String slab, String wood) {
	}

	/** How far to the side the outer islands lie. */
	static final int FAR = 38;
	private static final int G = Field.GROUND, FRONT = -18, BACK = 13, WIDE = 18, WALK = 6;
	private static final int[] ISLE = {12, 15, 12};

	private final Field f;
	private final Stone st;
	/** From the middle to the beds. */
	private final int b;
	private final int wide, deep;
	private final List<double[]> roads = new ArrayList<>();
	private int s = 1;

	Fort(Field f) {
		this.f = f;
		b = f.half + 9;
		wide = b + 26;
		deep = FAR + 27;
		st = switch (f.look()) {
			case "desert" -> new Stone("smooth_sandstone*4 cut_sandstone*2 sandstone*3", "mud_bricks*3 packed_mud", "smooth_sandstone*3 cut_sandstone polished_granite*0.5", "gravel*2 coarse_dirt*2 sandstone", "sandstone_wall", "sandstone_stairs", "sandstone_slab", "acacia");
			case "snow" -> new Stone("stone_bricks*5 andesite cracked_stone_bricks", "deepslate_bricks*4 cracked_deepslate_bricks", "polished_andesite*3 stone_bricks*2 smooth_stone", "gravel*3 cobblestone stone", "stone_brick_wall", "stone_brick_stairs", "stone_brick_slab", "spruce");
			case "nether" -> new Stone("polished_blackstone_bricks*5 cracked_polished_blackstone_bricks blackstone", "nether_bricks*3 cracked_nether_bricks", "polished_blackstone*3 polished_basalt[axis=y] polished_blackstone_bricks", "blackstone*2 gravel basalt", "polished_blackstone_brick_wall", "polished_blackstone_brick_stairs", "polished_blackstone_brick_slab", "dark_oak");
			default -> new Stone("stone_bricks*6 cracked_stone_bricks mossy_stone_bricks andesite", "deepslate_bricks*3 cobbled_deepslate", "polished_andesite*2 stone_bricks*3 smooth_stone cobblestone*0.6", "dirt_path*5 gravel*1.5 coarse_dirt*1.5", "stone_brick_wall", "stone_brick_stairs", "stone_brick_slab", "spruce");
		};
	}

	int reach() {
		return wide;
	}

	// ------------------------------------------------------------------ brushes

	/** The colour of whoever lives on that side. */
	private String team(String thing) {
		return (s < 0 ? "red_" : "blue_") + thing;
	}

	private String roof() {
		return s < 0 ? "red_nether_bricks" : "blue_concrete_powder*2 lapis_block blue_concrete";
	}

	/** Which way things look: "mid" is towards the river, "back" away from it. */
	private String turn(String block) {
		return block.indexOf('=') < 0 ? block : block.replace("=mid", s > 0 ? "=west" : "=east").replace("=back", s > 0 ? "=east" : "=west");
	}

	/** Something made by people: no bot digs through it. */
	private void put(int u, int y, int z, String block) {
		f.set(s * u, y, z, turn(block));
		if (!block.equals("air")) f.firm.add(f.at(s * u, y, z).asLong());
	}

	/** Relative to the bed. */
	private void c(int a, int h, int z, String block) {
		put(b + a, G + 1 + h, z, block);
	}

	private void box(int a0, int h0, int z0, int a1, int h1, int z1, String block) {
		for (int a = a0; a <= a1; a++) for (int z = z0; z <= z1; z++) for (int h = h0; h <= h1; h++) c(a, h, z, block);
	}

	/** Where feet go, one block above that. */
	private void walk(int u, int z, int y) {
		if (f.walk == null) return;
		int i = (s * u + f.reach) * (f.reach * 2 + 1) + z + f.reach;
		if (i >= 0 && i < f.walk.length) f.walk[i] = y;
	}

	private static double smooth(double t) {
		t = Math.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	// ------------------------------------------------------------------ the land

	private void road(double... points) {
		for (int i = 0; i + 3 < points.length; i += 2) {
			roads.add(new double[]{points[i], points[i + 1], points[i + 2], points[i + 3]});
			// The same on the other bank of the lane.
			roads.add(new double[]{points[i], -points[i + 1], points[i + 2], -points[i + 3]});
		}
	}

	private double road(double u, double z) {
		double least = 99;
		for (double[] r : roads) {
			double dx = r[2] - r[0], dz = r[3] - r[1], t = Math.clamp(((u - r[0]) * dx + (z - r[1]) * dz) / (dx * dx + dz * dz), 0, 1);
			least = Math.min(least, Math.hypot(u - r[0] - dx * t, z - r[1] - dz * t));
		}
		return least;
	}

	/** Blocks from there to the end of the world. */
	private double edge(int u, int z) {
		double qx = Math.abs(u) - (wide - 22), qz = Math.abs(z) - (deep - 22);
		return 22 - Math.hypot(Math.max(qx, 0), Math.max(qz, 0)) - Math.min(Math.max(qx, qz), 0) + f.noise(Math.abs(u) * 0.09, 14, z * 0.09) * 3;
	}

	private static int island(int z) {
		return z < -FAR / 2 ? 0 : z > FAR / 2 ? 2 : 1;
	}

	/** From the middle of the river: how much further out its bank is. Below 0 is water, or an island. */
	private double bank(int u, int z) {
		int i = island(z);
		double dz = z - (i - 1) * FAR, r = ISLE[i] + 7, w = 6.5 + f.noise(3, 20, z * 0.08) * 1.6;
		if (Math.abs(dz) < r) w = Math.max(w, Math.sqrt(r * r - dz * dz));
		return u - w;
	}

	private double isle(int u, int z) {
		int i = island(z);
		return Math.hypot(u, z - (i - 1) * FAR) - ISLE[i] - f.noise(u * 0.2, 9, z * 0.2) * 0.9;
	}

	private boolean ford(int z) {
		return Math.abs(Math.abs(z) - FAR / 2) <= 2;
	}

	/** Distance from the walls of the castle, 0 and less inside. */
	private int outside(int u, int z) {
		int a = u - b;
		return Math.max(Math.max(FRONT - a, a - BACK), Math.abs(z) - WIDE);
	}

	/** The rocks with the ore: iron on one side of the castle, everything that shines on the other. */
	private double rock(int u, int z) {
		return Math.hypot(u - (b + 3), (Math.abs(z) - 36) * 1.1) / (9 + f.noise(u * 0.16, 31, z * 0.16) * 2);
	}

	private int height(int u, int z) {
		double edge = edge(u, z);
		if (edge <= 0) return 0;
		double h = f.noise(u * 0.05, 2, z * 0.05) * 2 + f.noise(u * 0.13, 6, z * 0.13) * 0.8;
		// A ridge between the roads, so that nobody sees all of it at once.
		double ridge = Math.exp(-Math.pow((Math.abs(z) - 19.5) / 6.5, 2)) * smooth((u - 13) / 9.0) * smooth((b - 20 - u) / 9.0);
		h += ridge * (7 + f.noise(u * 0.11, 12, z * 0.11) * 4);
		double hill = smooth((17 - edge) / 17);
		h += Math.pow(hill, 1.2) * (20 + f.noise(u * 0.09, 15, z * 0.09) * 10);
		double way = road(u, z);
		h *= smooth((way - 2) / 6);
		double wall = outside(u, z);
		if (wall < 9) h = wall <= 3 ? 1 : 1 + (h - 1) * smooth((wall - 3) / 6);
		double rock = rock(u, z);
		if (rock < 1.7) h = rock < 1 ? 1 + 8 * Math.pow(1 - rock, 0.55) : h * smooth((rock - 1) / 0.7) + (1 - smooth((rock - 1) / 0.7));
		double bank = bank(u, z);
		if (bank < 6 && bank >= 0) h = Math.max(0, h * smooth(bank / 6));
		int y = G + (int) Math.round(h);
		if (bank < 0) {
			double isle = isle(u, z);
			if (isle < 0) return G + (isle < -4 ? 1 : 0);
			double low = Math.min(-bank, isle);
			return ford(z) ? G - 2 : G - 2 - (int) Math.min(3, low);
		}
		return y;
	}

	void build() {
		road(14, 0, b - 18, 0);
		road(13, FAR, b - 22, FAR, b - 9, 29, b, 24, b, 18);
		road(b - 24, 0, b - 32, 9, b - 34, 28, b - 30, FAR);
		road(23, 0, 23, FAR);
		road(b, 24, b + 3, 30);
		int r = f.reach, w = r * 2 + 1;
		f.heights = new int[w * w];
		f.walk = new int[w * w];
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) f.walk[(x + r) * w + z + r] = f.heights[(x + r) * w + z + r] = height(Math.abs(x), z);
		for (int x0 = -r; x0 <= r; x0++) {
			int x = x0;
			f.step(() -> {
				for (int z = -deep; z <= deep; z++) column(x, z);
			});
		}
		for (int side = -1; side < 2; side += 2) {
			int now = side;
			for (Runnable part : List.<Runnable>of(this::walls, this::gate, this::towers, this::keep, this::yard, this::bridges, this::quarry, this::ruins)) f.step(() -> {
				s = now;
				part.run();
			});
		}
		for (Runnable part : List.<Runnable>of(this::mine, this::siege, this::barracks)) f.step(() -> {
			s = 1;
			part.run();
		});
		// One wood after the other, the same on both sides.
		for (int u0 = 12; u0 < wide; u0 += 4) {
			int from = u0;
			f.step(() -> {
				for (int u = from; u < from + 4; u++) for (int z = -deep; z <= deep; z++) grow(u, z);
			});
		}
		f.step(this::lamps);
	}

	private void column(int x, int z) {
		int u = Math.abs(x), top = f.top(x, z);
		if (top == 0) return;
		double edge = edge(u, z), way = road(u, z), bank = bank(u, z);
		boolean wet = bank < 0 && isle(u, z) >= 0, steep = false;
		for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (f.top(x + d[0], z + d[1]) > 0 && Math.abs(f.top(x + d[0], z + d[1]) - top) > 1) steep = true;
		double rock = rock(u, z);
		int hang = 7 + (int) (Math.pow(Math.clamp(edge / 40, 0, 1), 0.6) * 24 + f.noise(x * 0.1, 40, z * 0.1) * 3), foot = Math.min(top, G) - hang;
		for (int y = top; y > foot; y--) {
			int k = top - y;
			if (rock < 1 && y > G - 3) {
				ore(x, y, z, k);
				continue;
			}
			String block = k == 0 ? f.look.top() : k < 4 ? f.look.soil() : k > 14 ? f.look.deep() : f.look.rock();
			if (steep && k < 5) block = f.look.rock();
			if (wet && k < 3) block = f.look.id().equals("nether") ? "blackstone magma_block" : "sand*2 gravel*2 clay*0.6 dirt";
			if (k == 0 && !wet && bank < 1.6 && bank >= 0) block = f.look.id().equals("nether") ? "blackstone gravel" : "sand*2 gravel coarse_dirt*0.6";
			if (k == 0 && !wet && way < 2.1 + f.hash(u, 3, z) * 0.9 && outside(u, z) > 0) block = st.road;
			f.set(x, y, z, block);
		}
		if (wet) {
			for (int y = top + 1; y < G; y++) f.set(x, y, z, f.look.pool());
			// The river falls off the end of the world.
			if (edge < 2.2) for (int y = G - 1; y > foot - 14; y--) if (y <= top) f.set(x, y, z, f.look.pool() + "[level=8]");
			if (!ford(z) && f.look.pool().equals("water")) {
				double h = f.hash(u, 7, z);
				if (h < 0.12) f.set(x, top + 1, z, "seagrass");
				else if (h > 0.95) f.set(x, G, z, "lily_pad");
			}
			return;
		}
		if (outside(u, z) <= 0 || rock < 1.1 || way < 2.6) return;
		double h = f.hash(u, 5, z), patch = f.noise(u * 0.15, 25, z * 0.15);
		if (steep) return;
		if (h < 0.16 + patch * 0.22) f.set(x, top + 1, z, plant(u, z));
		else if (f.look.id().equals("snow")) f.set(x, top + 1, z, "snow[layers=" + (1 + (int) (f.hash(u, 6, z) * 2.4)) + "]");
	}

	private String plant(int u, int z) {
		double k = f.hash(u, 8, z), field = f.noise(u * 0.12 + 9, 50, z * 0.12);
		return switch (f.look.id()) {
			case "desert" -> k < 0.7 ? "dead_bush" : "short_dry_grass";
			case "meadow" -> k < 0.62 ? "short_grass" : k < 0.7 ? "fern" : field > 0.25 ? "cornflower azure_bluet oxeye_daisy" : field < -0.2 ? "poppy dandelion" : "short_grass";
			default -> f.look.plant();
		};
	}

	/** Not one lump looks like the next one, but iron is iron and jewels are jewels. */
	private void ore(int x, int y, int z, int k) {
		int u = Math.abs(x);
		double lump = f.noise(u * 0.4 + 40, y * 0.4, z * 0.4 + 9), kind = f.noise(u * 0.2 - 60, y * 0.2, z * 0.2);
		if (lump < 0.08 || f.poor) {
			f.set(x, y, z, k == 0 && f.noise(u * 0.3, 60, z * 0.3) > 0.1 && !f.look.id().equals("nether") ? "mossy_cobblestone cobblestone" : f.look.rock());
			return;
		}
		Field.Good good = z > 0 ? kind > 0.3 ? Field.Good.COAL : Field.Good.IRON : kind > 0.05 ? Field.Good.DIAMOND : kind > -0.12 ? Field.Good.GOLD : kind > -0.4 ? Field.Good.IRON : Field.Good.LAPIS;
		f.note(good, x, y, z, f.ore(good, false));
	}

	// ------------------------------------------------------------------ what grows

	private void grow(int u, int z) {
		int top = f.top(u, z);
		if (top == 0 || f.hash(u, 17, z) > 0.055 + (f.noise(u * 0.09, 33, z * 0.09) > 0.1 ? 0.05 : 0)) return;
		if (outside(u, z) < 5 || road(u, z) < 5 || bank(u, z) < 3 || rock(u, z) < 1.5 || edge(u, z) < 3 || u < b - 20 && Math.abs(Math.abs(z) - 19) < 3 && Math.abs(u - 31) < 4) return;
		// Not two of them in one hole.
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 1; y < 4; y++) if (f.level.getBlockState(f.at(u + dx, top + y, z + dz)).is(net.minecraft.tags.BlockTags.LOGS)) return;
		if (f.hash(u, 18, z) < 0.12) {
			boulder(u, top, z);
			return;
		}
		int tall = 5 + (int) (f.hash(u, 19, z) * 4);
		for (int m = -1; m < 2; m += 2) tree(m, u, top + 1, z, tall);
	}

	private void boulder(int u, int y, int z) {
		double r = 1.3 + f.hash(u, 21, z) * 1.3;
		for (int m = -1; m < 2; m += 2) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int h = -1; h < 3; h++) if (Math.hypot(Math.hypot(dx, dz), h * 1.3) < r + f.noise((u + dx) * 0.5, h * 0.5, (z + dz) * 0.5) * 0.7) f.set(m * (u + dx), y + h, z + dz, f.look.id().equals("meadow") || f.look.id().equals("mushroom") ? "cobblestone mossy_cobblestone stone andesite" : f.look.rock());
	}

	private void leaf(int x, int y, int z, String block) {
		if (f.air(x, y, z)) f.set(x, y, z, block);
	}

	private void tree(int m, int u, int y, int z, int tall) {
		String id = f.look.id(), leaf = f.look.leaf();
		if (id.equals("snow")) {
			// Tall and narrow, with snow on it.
			tall += 4;
			for (int h = 2; h <= tall + 1; h++) {
				double r = h > tall ? 0.3 : (tall - h) * 0.32 * ((tall - h) % 2 == 0 ? 1 : 0.55) + 0.9;
				for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) if (Math.hypot(dx, dz) <= r) {
					leaf(m * (u + dx), y + h, z + dz, leaf);
					if (f.hash(u + dx, h, z + dz) < 0.5) leaf(m * (u + dx), y + h + 1, z + dz, "snow");
				}
			}
		} else if (id.equals("mushroom")) {
			int r = 3;
			boolean flat = f.hash(u, 22, z) < 0.5;
			for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
				double d = Math.hypot(dx, dz);
				if (d > r + 0.3) continue;
				if (flat) leaf(m * (u + dx), y + tall, z + dz, "brown_mushroom_block");
				else for (int h = 0; h < 3; h++) if (h == 2 ? d < 2.3 : d > 2.2) leaf(m * (u + dx), y + tall - 2 + h, z + dz, "red_mushroom_block");
			}
		} else {
			// A crown of a few clouds instead of one cube.
			int clouds = 3 + (int) (f.hash(u, 23, z) * 2);
			for (int i = 0; i < clouds; i++) {
				double angle = i * 2.4 + f.hash(u, 24, z) * 6, far = i == 0 ? 0 : 1.6 + f.hash(u, 25 + i, z) * 1.1, cx = Math.cos(angle) * far, cz = Math.sin(angle) * far, cy = tall - (i == 0 ? 0 : 1 + f.hash(u, 30 + i, z) * 1.6), r = i == 0 ? 2.5 : 2.1;
				for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) for (int h = -2; h <= 2; h++) if (Math.hypot(Math.hypot(dx - cx, dz - cz), h * (id.equals("desert") ? 1.9 : 1.25)) < r - f.hash(u + dx, h + 40, z + dz) * 0.5) {
					int at = y + (int) Math.round(cy) + h;
					leaf(m * (u + dx), at, z + dz, id.equals("nether") && f.hash(dx + u, at, dz + z) > 0.94 ? "shroomlight" : leaf);
				}
			}
		}
		for (int h = -1; h < tall; h++) if (h >= 0) f.note(Field.Good.WOOD, m * u, y + h, z, f.look.log());
	}

	// ------------------------------------------------------------------ the castle

	private boolean opening(int a, int z) {
		return a < FRONT + 3 && Math.abs(z) <= 2 || Math.abs(a) <= 1 && Math.abs(z) > WIDE - 3;
	}

	private void walls() {
		// The whole yard first, level and paved.
		for (int a = FRONT; a <= BACK; a++) for (int z = -WIDE; z <= WIDE; z++) {
			double path = Math.min(Math.abs(z) - 2.4, a > -3 ? Math.max(Math.abs(a) - 1.4, 0) : 9);
			boolean paved = path < 0.4 || Math.hypot(a, z) < 7.5 || a > 4;
			c(a, 0, z, Math.hypot(a, z) >= 6.6 && Math.hypot(a, z) < 7.5 ? st.dark : paved ? st.floor : f.look.id().equals("meadow") ? "grass_block*3 coarse_dirt dirt_path*2" : st.road);
			for (int h = 1; h < 9; h++) if (!f.air(s * (b + a), G + 1 + h, z)) f.set(s * (b + a), G + 1 + h, z, "air");
			walk(b + a, z, G + 1);
		}
		for (int a = FRONT; a <= BACK; a++) for (int z = -WIDE; z <= WIDE; z++) {
			int in = Math.min(Math.min(a - FRONT, BACK - a), WIDE - Math.abs(z));
			if (in > 2) continue;
			boolean open = opening(a, z);
			int along = in == a - FRONT || in == BACK - a ? z : a;
			for (int h = -3; h <= WALK; h++) {
				if (open && h > 0 && h < 5) continue;
				c(a, h, z, h < 2 ? st.dark : h == WALK ? in == 0 ? st.dark : st.floor : st.wall);
			}
			if (!open) walk(b + a, z, G + 1 + WALK);
			// A little further out on top than below, that is what makes it look like a castle.
			if (in > 0) continue;
			int oa = a == FRONT ? -1 : a == BACK ? 1 : 0, oz = z == -WIDE ? -1 : z == WIDE ? 1 : 0;
			for (int da = Math.min(0, oa); da <= Math.max(0, oa); da++) for (int dz = Math.min(0, oz); dz <= Math.max(0, oz); dz++) {
				if (da == 0 && dz == 0) continue;
				String way = da != 0 ? da < 0 ? "back" : "mid" : dz < 0 ? "south" : "north";
				c(a + da, WALK - 1, z + dz, st.stairs + "[facing=" + way + ",half=top]");
				c(a + da, WALK, z + dz, st.dark);
				c(a + da, WALK + 1, z + dz, st.wall);
				if (Math.floorMod(along, 3) != 0) c(a + da, WALK + 2, z + dz, Math.floorMod(along, 3) == 1 ? st.wall : st.slab);
				// Something to hold it.
				if (!open && Math.floorMod(along, 6) == 3 && Math.abs(along) > 4) for (int h = 1; h < WALK - 1; h++) c(a + da, h, z + dz, h == WALK - 2 ? st.stairs + "[facing=" + way + ",half=top]" : h < 3 ? st.dark : st.wall);
			}
			if (Math.floorMod(along, 6) == 0 && Math.abs(along) > 4 && !open && oa * oz == 0) c(a + 2 * oa, 4, z + 2 * oz, "air");
		}
		// Up to the walk behind the parapet, on both sides of the gate.
		for (int m = -1; m < 2; m += 2) for (int i = 0; i < WALK; i++) for (int a = FRONT + 3; a < FRONT + 5; a++) {
			int z = m * (6 + i);
			for (int h = 1; h <= i; h++) c(a, h, z, st.wall);
			c(a, i + 1, z, i == WALK - 1 ? st.floor : st.stairs + "[facing=" + (m > 0 ? "south" : "north") + "]");
			walk(b + a, z, G + 1 + i + 1);
		}
		for (int m = -1; m < 2; m += 2) for (int a = FRONT + 3; a < FRONT + 5; a++) {
			for (int h = 1; h < WALK; h++) c(a, h, m * 12, st.wall);
			c(a, WALK, m * 12, st.floor);
			walk(b + a, m * 12, G + 1 + WALK);
		}
		// The back doors.
		for (int m = -1; m < 2; m += 2) {
			for (int i = 0; i < 3; i++) for (int a = -1; a < 2; a += 2) c(a, 4, m * (WIDE - i), st.stairs + "[facing=" + ((a < 0) ? "mid" : "back") + ",half=top]");
			for (int a = -2; a <= 2; a += 4) c(a, 3, m * (WIDE + 1), team("wall_banner") + "[facing=" + (m < 0 ? "north" : "south") + "]");
			c(0, 4, m * (WIDE - 1), "lantern[hanging=true]");
		}
	}

	private void gate() {
		// Two towers with the way in between them.
		for (int m = -1; m < 2; m += 2) tower(FRONT + 1, m * 6, 3, 11, false);
		for (int a = FRONT - 1; a <= FRONT + 3; a++) for (int z = -3; z <= 3; z++) {
			boolean way = Math.abs(z) < 3;
			for (int h = 1; h <= 9; h++) {
				if (way && h < 6) c(a, h, z, "air");
				else c(a, h, z, h == 9 ? st.dark : st.wall);
			}
			c(a, 0, z, st.floor);
			if (way) walk(b + a, z, G + 1);
			if (a == FRONT - 1 || a == FRONT + 3) {
				c(a, 10, z, st.wall);
				if ((z & 1) == 1) c(a, 11, z, st.slab);
			}
		}
		for (int a = FRONT - 1; a <= FRONT + 3; a++) for (int m = -1; m < 2; m += 2) c(a, 5, m * 2, st.stairs + "[facing=" + (m < 0 ? "north" : "south") + ",half=top]");
		// The portcullis hangs up there, open.
		for (int z = -2; z <= 2; z++) c(FRONT, 5, z, "iron_bars[north=true,south=true]");
		c(FRONT + 1, 5, 0, "lantern[hanging=true]");
		for (int m = -1; m < 2; m += 2) {
			for (int h = 0; h < 2; h++) {
				c(FRONT - 2, 8, m * 2, team("wall_banner") + "[facing=mid]");
				c(FRONT - 3, 7, m * (5 + h * 2), team("wall_banner") + "[facing=mid]");
			}
			c(FRONT - 3, 3, m * 6, "wall_torch[facing=mid]");
		}
		c(FRONT - 2, 8, 0, team("wall_banner") + "[facing=mid]");
	}

	/** Round, with a parapet, or with a pointed roof. */
	private void tower(int a0, int z0, int r, int high, boolean pointed) {
		for (int a = -r - 1; a <= r + 1; a++) for (int z = -r - 1; z <= r + 1; z++) {
			double d = Math.hypot(a, z);
			if (d < r + 0.45) {
				for (int h = -3; h <= high; h++) {
					String block = h < 2 ? st.dark : h == high || h == high - 4 ? st.dark : st.wall;
					if (h > 6 && h < high - 1 && d < r - 0.6) block = "air";
					// Slits, some of them with light behind.
					if (d > r - 0.6 && (a == 0 || z == 0) && (h == high - 2 || h == 4 && r > 3)) block = "orange_stained_glass";
					c(a0 + a, h, z0 + z, block);
				}
				walk(b + a0 + a, z0 + z, 0);
			}
			if (d >= r - 0.5 && d < r + 1.45) {
				if (d >= r + 0.45) c(a0 + a, high - 1, z0 + z, Math.abs(a) > Math.abs(z) ? st.stairs + "[facing=" + (a > 0 ? "mid" : "back") + ",half=top]" : st.stairs + "[facing=" + (z > 0 ? "north" : "south") + ",half=top]");
				if (d >= r + 0.45) c(a0 + a, high, z0 + z, st.dark);
				if (d >= r + 0.45) {
					c(a0 + a, high + 1, z0 + z, st.wall);
					if ((a + z & 1) == 0) c(a0 + a, high + 2, z0 + z, st.slab);
				}
			}
		}
		if (!pointed) {
			c(a0, high + 1, z0, "campfire");
			return;
		}
		int tall = r * 2 + 1;
		for (int h = 0; h <= tall; h++) {
			double w = (r + 0.9) * (1 - h / (tall + 0.6));
			for (int a = -r - 1; a <= r + 1; a++) for (int z = -r - 1; z <= r + 1; z++) if (Math.hypot(a, z) <= w + 0.2) c(a0 + a, high + 2 + h, z0 + z, roof());
		}
		for (int h = 1; h < 4; h++) c(a0, high + 2 + tall + h, z0, "dark_oak_fence");
		// Cloth in the wind.
		for (int i = 1; i < 4; i++) for (int h = 2; h < 4; h++) if (i + h < 6) c(a0 + i, high + 2 + tall + h, z0, team("wool"));
	}

	private void towers() {
		for (int m = -1; m < 2; m += 2) {
			tower(FRONT + 1, m * (WIDE - 1), 4, 12, true);
			tower(BACK - 1, m * (WIDE - 1), 4, 12, true);
		}
	}

	/** The big house behind the bed. */
	private void keep() {
		int a0 = 6, a1 = 15, w = 8, high = 13;
		for (int a = a0; a <= a1; a++) for (int z = -w; z <= w; z++) {
			boolean shell = a == a0 || a == a1 || Math.abs(z) == w;
			for (int h = -2; h <= high; h++) c(a, h, z, !shell ? h == high || h == 0 ? st.floor : h > 0 ? "air" : st.dark : h < 2 || h == 7 || h == high ? st.dark : st.wall);
			walk(b + a, z, 0);
		}
		// Pillars, windows and the door, all of them deeper or further out than the wall.
		for (int z = -w; z <= w; z += 4) {
			for (int h = 1; h < high; h++) c(a0 - 1, h, z, h < 3 ? st.dark : h == high - 1 ? st.stairs + "[facing=back,half=top]" : st.wall);
			walk(b + a0 - 1, z, 0);
		}
		for (int z : new int[]{-6, -2, 2, 6}) for (int h : new int[]{3, 9}) {
			if (Math.abs(z) == 2 && h == 3) continue;
			c(a0, h, z, "yellow_stained_glass");
			c(a0, h + 1, z, "yellow_stained_glass");
			c(a0, h + 2, z, st.stairs + "[facing=back,half=top]");
			c(a0 - 1, h - 1, z, st.slab + "[type=top]");
			c(a0 + 1, h, z, "glowstone");
		}
		for (int z = -1; z <= 1; z++) for (int h = 1; h < 5 - Math.abs(z); h++) c(a0, h, z, st.wood + "_planks");
		for (int h = 1; h < 4; h++) for (int m = -1; m < 2; m += 2) c(a0, h, m * 2, "stripped_" + st.wood + "_log[axis=y]");
		c(a0 - 1, 2, 1, "wall_torch[facing=mid]");
		c(a0 - 1, 2, -1, "wall_torch[facing=mid]");
		// Long cloths in the colours of the house.
		for (int z : new int[]{-3, -1, 1, 3}) for (int h = 0; h < 3; h++) c(a0 - 1, 11 - h, z == 1 || z == -1 ? z : z, h == 2 && Math.abs(z) == 3 ? "air" : team("wool"));
		for (int h = 0; h < 4; h++) c(a0 - 1, 11 - h, 0, h == 3 ? team("wool") : h == 1 ? "gold_block" : team("wool"));
		for (int a = a0 - 1; a <= a1 + 1; a++) for (int z = -w - 1; z <= w + 1; z++) {
			if (a >= a0 && a <= a1 && Math.abs(z) <= w) continue;
			c(a, high, z, st.dark);
			c(a, high - 1, z, a < a0 ? st.stairs + "[facing=back,half=top]" : a > a1 ? st.stairs + "[facing=mid,half=top]" : st.stairs + "[facing=" + (z < 0 ? "south" : "north") + ",half=top]");
			c(a, high + 1, z, st.wall);
			if ((a + z & 1) == 0) c(a, high + 2, z, st.slab);
		}
		// A steep roof on top of it, along the front.
		for (int i = 0; i < 6; i++) for (int z = -w + 1; z <= w - 1; z++) for (int a = a0 + i; a <= a1 - i; a++) {
			boolean end = Math.abs(z) == w - 1;
			if (a == a0 + i || a == a1 - i || end || i == 4) c(a, high + 1 + i, z, end && a > a0 + i && a < a1 - i ? st.wall : roof());
		}
		for (int m = -1; m < 2; m += 2) for (int h = 0; h < 4; h++) c(a0 + 4, high + 6 + h, m * (w - 1), h < 1 ? st.wall : "dark_oak_fence");
		for (int m = -1; m < 2; m += 2) for (int i = 1; i < 4; i++) for (int h = 2; h < 4; h++) c(a0 + 4 + i, high + 6 + h, m * (w - 1), team("wool"));
	}

	private void yard() {
		String log = "stripped_" + st.wood + "_log[axis=y]", plank = st.wood + "_planks", slab = st.wood + "_slab", fence = st.wood + "_fence";
		// The smithy on one side of the bed, the store on the other, both under a roof.
		for (int m = -1; m < 2; m += 2) {
			for (int a = -4; a <= 4; a += 8) for (int z : new int[]{4, 9}) for (int h = 1; h < 4; h++) c(a, h, m * z, h < 3 ? log : fence);
			for (int a = -5; a <= 5; a++) for (int z = 3; z <= 10; z++) c(a, z < 5 || z > 8 ? 4 : 5, m * z, (z == 4 || z == 9 ? plank : z == 6 || z == 7 ? s < 0 ? "red_wool" : "blue_wool" : slab));
			for (int a = -4; a <= 4; a++) if ((a & 1) == 0) c(a, 4, m * 5, plank);
			for (int a = -3; a <= 3; a++) c(a, 1, m * 9, m < 0 ? a % 3 == 0 ? "blast_furnace[facing=south,lit=true]" : "cobblestone" : a % 2 == 0 ? "barrel[facing=up]" : "hay_block");
			for (int a = -3; a <= 3; a += 2) c(a, 2, m * 9, m < 0 ? "stone_brick_wall" : a == 1 ? "barrel[facing=north]" : "hay_block[axis=x]");
			c(0, 4, m * 7, "lantern[hanging=true]");
			for (int a = -4; a <= 4; a++) walk(b + a, m * 9, 0);
			// Beds for everybody, under cloth.
			for (int t = 0; t < 2; t++) {
				int az = m * (t == 0 ? 11 : 14), aa = -8 - t;
				tent(aa, az > 0 ? 12 : -12, t);
			}
		}
		// Something to hit and something to drink.
		for (int m = -1; m < 2; m += 2) {
			c(-6, 1, m * 9, fence);
			c(-6, 2, m * 9, "hay_block");
			c(-6, 3, m * 9, "carved_pumpkin[facing=mid]");
			walk(b - 6, m * 9, 0);
			c(6 - 1, 1, m * 11, "target");
			c(6 - 1, 2, m * 11, "target");
			walk(b + 5, m * 11, 0);
			// Fire on both sides of the way.
			c(-12, 1, m * 4, st.fence);
			c(-12, 2, m * 4, "campfire");
			walk(b - 12, m * 4, 0);
			c(-4, 1, m * 3, st.fence);
			c(-4, 2, m * 3, "lantern");
			walk(b - 4, m * 3, 0);
		}
	}

	private void tent(int a0, int z0, int t) {
		if (t > 0) return;
		for (int a = -3; a <= 3; a++) for (int i = 0; i < 3; i++) for (int m = -1; m < 2; m += 2) {
			int z = z0 + m * (2 - i);
			c(a0 + a, 1 + i, z, i == 2 ? (s < 0 ? "red_wool" : "blue_wool") : (a & 1) == 0 ? "white_wool" : team("wool"));
			walk(b + a0 + a, z, 0);
		}
	}

	private void bridges() {
		for (int i = 0; i < 3; i++) {
			int z0 = (i - 1) * FAR, from = ISLE[i] - 3, to = ISLE[i] + 9, w = i == 1 ? 3 : 2;
			boolean stone = i == 1;
			for (int u = from; u <= to; u++) for (int dz = -w - 1; dz <= w + 1; dz++) {
				int z = z0 + dz;
				boolean rail = Math.abs(dz) == w + 1;
				double t = (u - from) / (double) (to - from);
				boolean over = u > ISLE[i] - 1 && u < ISLE[i] + 8;
				for (int y = G + 1; y < G + 4; y++) if (!rail) f.set(s * u, y, z, "air");
				put(u, G, z, rail ? stone ? st.dark : "stripped_" + st.wood + "_log[axis=x]" : stone ? st.floor : st.wood + "_planks*4 stripped_" + st.wood + "_log[axis=z]");
				if (!rail) walk(u, z, G);
				else walk(u, z, 0);
				if (rail) {
					boolean post = Math.floorMod(u, 4) == 0;
					put(u, G + 1, z, stone ? post ? st.wall : st.fence : post ? "stripped_" + st.wood + "_log[axis=y]" : st.wood + "_fence[east=true,west=true]");
					if (post) put(u, G + 2, z, stone ? "lantern" : (u & 7) == 0 ? "lantern" : st.wood + "_slab");
				}
				if (!over) continue;
				// Arches of stone, or piles of wood.
				if (stone) {
					if (Math.floorMod(u - ISLE[i], 4) == 3) for (int y = G - 6; y < G; y++) put(u, y, z, st.dark);
					else if (Math.floorMod(u - ISLE[i], 4) != 1) put(u, G - 1, z, st.stairs + "[facing=" + (Math.floorMod(u - ISLE[i], 4) == 2 ? "back" : "mid") + ",half=top]");
				} else if (rail && Math.floorMod(u, 4) == 0) for (int y = G - 6; y < G; y++) put(u, y, z, "stripped_" + st.wood + "_log[axis=y]");
			}
		}
		// Stones to step on where the water is low.
		for (int m = -1; m < 2; m += 2) for (int u = 0; u < 7; u += 2) {
			int z = m * FAR / 2 + (u / 2 % 2 == 0 ? 0 : m);
			put(u, G - 1, z, "mossy_cobblestone cobblestone");
			walk(u, z, G - 1);
		}
	}

	private void quarry() {
		// Timber in front of the rock, and what has been brought out already.
		for (int m = -1; m < 2; m += 2) {
			int u = b + 3, z = m * 28, y = G + 1;
			for (int d = -2; d <= 2; d += 4) for (int h = 0; h < 4; h++) put(u + d, y + 1 + h, z, "stripped_" + st.wood + "_log[axis=y]");
			for (int d = -3; d <= 3; d++) put(u + d, y + 5, z, "stripped_" + st.wood + "_log[axis=x]");
			put(u, y + 4, z, "lantern[hanging=true]");
			for (int i = 0; i < 3; i++) {
				put(u - 5 - i % 2, y + 1 + i / 2, z + m * (i % 2), m > 0 ? "raw_iron_block" : "raw_gold_block");
				put(u + 5, y + 1, z + m * i, "barrel[facing=up]");
			}
			for (int d = -2; d <= 2; d += 4) walk(u + d, z, 0);
		}
	}

	/** What is left of a tower or a small temple, with something in it for whoever gets there first. */
	private void ruins() {
		int[][] spots = {{31, 19, 1}, {b - 22, 20, 0}, {b - 10, 47, 1}, {24, 50, 0}, {b + 14, 24, 0}};
		for (int m = -1; m < 2; m += 2) for (int[] p : spots) {
			int u0 = p[0], z0 = m * p[1], y = f.top(u0, z0);
			if (y == 0) continue;
			for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
				double d = Math.hypot(dx, dz);
				if (d > 3.4) continue;
				for (int h = 1; h < 6; h++) f.set(s * (u0 + dx), y + h, z0 + dz, "air");
				for (int h = -4; h <= 0; h++) put(u0 + dx, y + h, z0 + dz, h == 0 ? d > 2.4 ? st.dark : st.floor : st.wall);
				walk(u0 + dx, z0 + dz, y);
				int tall = d > 2.4 && (Math.abs(dx) == 2 && Math.abs(dz) == 2 || dx == 0 && dz == 3 * m || dx == 3 && dz == 0) ? 1 + (int) (f.hash(u0 + dx, 9, z0 + dz) * 5) : 0;
				for (int h = 1; h <= tall; h++) put(u0 + dx, y + h, z0 + dz, h == tall ? st.slab : st.wall);
				if (tall > 0) walk(u0 + dx, z0 + dz, 0);
			}
			f.chest(s * u0, y + 1, z0, p[2]);
		}
	}

	// ------------------------------------------------------------------ the three islands

	/** Around the light in the middle everybody can stand, the banners show whose it is. */
	void shrine(int i, int x0, int y, int z0) {
		for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
			double d = Math.hypot(dx, dz);
			if (d > 7.4) continue;
			for (int h = 1; h < 10; h++) f.set(x0 + dx, y + h, z0 + dz, "air");
			for (int h = -3; h <= 0; h++) keep(x0 + dx, y + h, z0 + dz, h < 0 ? st.wall : d > 6.5 ? st.dark : (int) (d + 0.5) % 3 == 0 ? st.dark : st.floor);
			walk2(x0 + dx, z0 + dz, y);
			if (d > 6.5) f.trims.get(i).add(f.at(x0 + dx, y, z0 + dz));
		}
		// A foot, four pillars, and light in between.
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			keep(x0 + dx, y - 1, z0 + dz, "iron_block");
			walk2(x0 + dx, z0 + dz, 0);
			if (dx != 0 && dz != 0) {
				for (int h = 0; h < 7; h++) keep(x0 + dx, y + 1 + h, z0 + dz, h == 0 || h == 6 ? st.dark : st.wall);
				keep(x0 + dx, y + 8, z0 + dz, "lantern");
				// On both sides of every corner.
				f.banners.get(i).add(new Field.Cloth(f.at(x0 + dx * 2, y + 5, z0 + dz), dx < 0 ? "west" : "east"));
				f.banners.get(i).add(new Field.Cloth(f.at(x0 + dx, y + 5, z0 + dz * 2), dz < 0 ? "north" : "south"));
			} else if (dx != 0 || dz != 0) {
				String way = dx < 0 ? "west" : dx > 0 ? "east" : dz < 0 ? "north" : "south", in = dx < 0 ? "east" : dx > 0 ? "west" : dz < 0 ? "south" : "north";
				keep(x0 + dx, y + 1, z0 + dz, st.stairs + "[facing=" + in + "]");
				keep(x0 + dx, y + 7, z0 + dz, st.stairs + "[facing=" + in + ",half=top]");
				keep(x0 + dx, y + 6, z0 + dz, st.dark);
				f.banners.get(i).add(new Field.Cloth(f.at(x0 + dx * 2, y + 7, z0 + dz * 2), way));
			}
		}
		keep(x0, y, z0, "beacon");
		f.lights.add(f.at(x0, y + 1, z0));
		for (int dx = -1; dx < 2; dx += 2) for (int dz = -1; dz < 2; dz += 2) {
			// Four more at the edge, so that one sees it from every side.
			for (int h = 1; h < 5; h++) keep(x0 + dx * 5, y + h, z0 + dz * 5, h < 4 ? h == 1 ? st.dark : st.wall : "lantern");
			walk2(x0 + dx * 5, z0 + dz * 5, 0);
			f.banners.get(i).add(new Field.Cloth(f.at(x0 + dx * 5, y + 3, z0 + dz * 6), dz < 0 ? "north" : "south"));
			f.banners.get(i).add(new Field.Cloth(f.at(x0 + dx * 6, y + 3, z0 + dz * 5), dx < 0 ? "west" : "east"));
		}
		f.spots.add(f.at(x0, y + 1, z0));
	}

	/** Comes back whatever happens to it. */
	private void keep(int x, int y, int z, String block) {
		put2(x, y, z, block);
		f.kept.put(f.at(x, y, z), f.level.getBlockState(f.at(x, y, z)));
	}

	private void put2(int x, int y, int z, String block) {
		s = 1;
		put(x, y, z, block);
	}

	private void walk2(int x, int z, int y) {
		s = 1;
		walk(x, z, y);
	}

	/** Gold, on the first island. */
	private void mine() {
		shrine(0, 0, G + 1, -FAR);
		int z0 = -FAR - 10;
		for (int dx = -7; dx <= 7; dx++) for (int dz = -4; dz <= 2; dz++) for (int h = 0; h < 9; h++) {
			double d = Math.hypot(Math.hypot(dx / 7.0, (dz + 1) / 4.2), h / 8.5) + f.noise(Math.abs(dx) * 0.3, h * 0.3, dz * 0.3) * 0.25;
			if (d > 0.95) continue;
			boolean hole = Math.abs(dx) < 2 && h > 0 && h < 4 && dz > -3;
			if (hole) put2(dx, G + 1 + h, z0 + dz, "air");
			else put2(dx, G + 1 + h, z0 + dz, f.noise(Math.abs(dx) * 0.45 + 7, h * 0.45, dz * 0.45) > 0.25 ? "gold_ore raw_gold_block*0.6" : "stone*3 andesite tuff cobblestone");
			if (!hole) walk2(dx, z0 + dz, 0);
		}
		for (int m = -1; m < 2; m += 2) for (int h = 1; h < 4; h++) put2(m * 2, G + 1 + h, z0 + 3, "stripped_" + st.wood + "_log[axis=y]");
		for (int dx = -3; dx <= 3; dx++) put2(dx, G + 5, z0 + 3, "stripped_" + st.wood + "_log[axis=x]");
		put2(0, G + 4, z0 + 2, "lantern[hanging=true]");
		for (int dz = -2; dz <= 3; dz++) put2(0, G + 2, z0 + dz, "rail[shape=north_south]");
		put2(0, G + 2, z0 - 3, "gold_block");
		put2(0, G + 3, z0 - 3, "raw_gold_block");
		for (int m = -1; m < 2; m += 2) {
			put2(m * 5, G + 2, z0 + 4, "raw_gold_block");
			put2(m * 6, G + 2, z0 + 4, m > 0 ? "barrel[facing=up]" : "raw_gold_block");
			put2(m * 6, G + 2, z0 + 5, "gold_block");
			for (int u = 5; u < 7; u++) walk2(m * u, z0 + 4, 0);
		}
	}

	/** The machine on the island in the middle, inside an old fortress. */
	private void siege() {
		shrine(1, 0, G + 2, 0);
		for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
			double d = Math.hypot(dx, dz);
			if (d <= 7.4 || d > 8.5) continue;
			put2(dx, G + 1, dz, st.dark);
			put2(dx, G + 2, dz, Math.abs(dx) > Math.abs(dz) ? st.stairs + "[facing=" + (dx > 0 ? "west" : "east") + "]" : st.stairs + "[facing=" + (dz > 0 ? "north" : "south") + "]");
			walk2(dx, dz, G + 2);
		}
		// What is left of the old wall. Good to hide behind.
		for (int dx = -14; dx <= 14; dx++) for (int dz = -14; dz <= 14; dz++) {
			double d = Math.hypot(dx, dz);
			if (d < 11.6 || d > 13.2 || Math.abs(dz) < 5) continue;
			int tall = (int) (3 + f.noise(Math.abs(dx) * 0.3, 70, dz * 0.3) * 5);
			for (int h = 0; h <= tall; h++) put2(dx, G + 1 + h, dz, h == tall && tall > 0 ? st.slab + "[type=bottom]" : h < 1 ? st.dark : st.wall);
			if (tall > 1) walk2(dx, dz, 0);
		}
		f.engine = f.at(0, G + 3, -10);
		String log = "stripped_" + st.wood + "_log";
		for (int dx = -3; dx <= 3; dx++) for (int m = -1; m < 2; m += 2) put2(dx, G + 2, -10 + m, log + "[axis=x]");
		for (int m = -1; m < 2; m += 2) for (int h = 0; h < 5; h++) {
			put2(0, G + 3 + h, -10 + m, log + "[axis=y]");
			if (h < 3) for (int e = -1; e < 2; e += 2) put2(e * (3 - h), G + 3 + h, -10 + m, st.wood + "_stairs[facing=" + (e > 0 ? "west" : "east") + "]");
		}
		for (int dx = -3; dx <= 3; dx++) for (int dz = -11; dz <= -9; dz++) walk2(dx, dz, 0);
	}

	/** Tents and fires for those who come back, on the last island. */
	private void barracks() {
		shrine(2, 0, G + 1, FAR);
		int z0 = FAR + 10, y = G + 1;
		for (int t = -1; t < 2; t++) for (int dz = -2; dz <= 2; dz++) for (int i = 0; i < 3; i++) for (int m = -1; m < 2; m += 2) {
			int x = t * 6 + m * (2 - i);
			if (Math.hypot(x, z0 + dz - FAR) > 13) continue;
			put2(x, y + i, z0 + dz, i == 2 ? st.wood + "_planks" : (dz & 1) == 0 ? "white_wool" : "yellow_wool");
			walk2(x, z0 + dz, 0);
		}
		for (int m = -1; m < 2; m += 2) {
			put2(m * 3, y + 1, z0 - 3, "campfire");
			walk2(m * 3, z0 - 3, 0);
			// Swords in a row, and somebody to hit with them.
			put2(m * 8, y + 1, z0 - 5, st.wood + "_fence");
			put2(m * 8, y + 2, z0 - 5, "hay_block");
			put2(m * 8, y + 3, z0 - 5, "carved_pumpkin[facing=" + (m > 0 ? "west" : "east") + "]");
			walk2(m * 8, z0 - 5, 0);
			for (int h = 1; h < 8; h++) put2(m * 9, y + h, z0 - 16, h < 7 ? "stripped_" + st.wood + "_log[axis=y]" : "lantern");
			walk2(m * 9, z0 - 16, 0);
		}
	}

	/** Lights along the roads, or nobody finds the way at night. */
	private void lamps() {
		for (int m = -1; m < 2; m += 2) for (int u = 16; u < b - 19; u += 7) for (int i = 0; i < 3; i++) {
			int z = (i - 1) * FAR + ((u / 7 & 1) == 0 ? 4 : -4), y = f.top(m * u, z);
			if (y == 0 || u > b - 24 && i != 1 || !f.air(m * u, y + 1, z)) continue;
			s = m;
			put(u, y + 1, z, st.fence);
			put(u, y + 2, z, st.wood + "_fence");
			put(u, y + 3, z, st.wood + "_fence");
			put(u, y + 4, z, "lantern");
			walk(u, z, 0);
		}
	}

	/** Where archers stand when their castle has to be defended: behind the parapet, on both sides of the gate. */
	List<BlockPos> ramparts(int side) {
		List<BlockPos> list = new ArrayList<>();
		for (int i = 0; i < 4; i++) for (int m = -1; m < 2; m += 2) list.add(f.at(side * (b + FRONT + 1), G + 2 + WALK, m * (10 + i)));
		return list;
	}
}
