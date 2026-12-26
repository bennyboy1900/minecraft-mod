package dev.lockout.mole;

import static dev.lockout.mole.Town.DEEP;

/** What makes the town a place to live in: blossom, light, a railway to ride on and the odd corners of the mine. */
final class Dressing {
	private final Canvas c;

	Dressing(Canvas canvas) {
		c = canvas;
	}

	// ------------------------------------------------------------------ below

	void below() {
		railway();
		garden();
		// The lift of the pump crew: up through the water into the lake, and down again.
		shaft(-9, 33, true);
		shaft(1, 34, false);
		silence();
	}

	/** One loop through the whole mine. The carts on it never stop, see Life. */
	private void railway() {
		int[][] way = Town.LOOP;
		for (int i = 0; i < way.length; i++) {
			int x = way[i][0], z = way[i][1];
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int k = 0; k < 4; k++) if (rock(x + dx, DEEP + k, z + dz)) {
				c.set(x + dx, DEEP + k, z + dz, "air");
				if (k == 0) c.set(x + dx, DEEP - 1, z + dz, "tuff*2 cobbled_deepslate*2 gravel*1.4 packed_mud*1.2 deepslate");
				if (k == 3) c.swap(x + dx, DEEP + 4, z + dz, "deepslate*3 tuff cobbled_deepslate");
			}
		}
		for (int i = 0; i < way.length; i++) {
			int[] at = way[i], from = way[(i + way.length - 1) % way.length], to = way[(i + 1) % way.length];
			for (int k = 0; k < 3; k++) c.set(at[0], DEEP + k, at[1], "air");
			boolean north = from[1] < at[1] || to[1] < at[1], south = from[1] > at[1] || to[1] > at[1], west = from[0] < at[0] || to[0] < at[0];
			boolean straight = north && south || !north && !south, power = straight && i % 9 == 4;
			String shape = north && south ? "north_south" : straight ? "east_west" : (north ? "north_" : "south_") + (west ? "west" : "east");
			c.set(at[0], DEEP - 1, at[1], power ? "redstone_block" : "gravel*2 packed_mud spruce_planks");
			c.set(at[0], DEEP, at[1], power ? "powered_rail[shape=" + shape + ",powered=true]" : "rail[shape=" + shape + "]");
			if (i % 10 == 0 && straight) {
				// Beams with a light, wherever the ceiling is low.
				boolean along = shape.equals("east_west");
				if (c.air(at[0], DEEP + 4, at[1])) continue;
				for (int s = -1; s <= 1; s++) c.add(along ? at[0] : at[0] + s, DEEP + 3, along ? at[1] + s : at[1], "stripped_spruce_log[axis=" + (along ? "z" : "x") + "]");
				for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 3; k++) c.add(along ? at[0] : at[0] + s, DEEP + k, along ? at[1] + s : at[1], k == 2 ? "lantern[hanging=true]" : "air");
			}
		}
	}

	private boolean rock(int x, int y, int z) {
		String id = c.get(x, y, z).getBlock().getDescriptionId();
		return id.endsWith("deepslate") || id.endsWith("tuff") || id.endsWith("basalt") || id.endsWith("calcite") || id.endsWith("stone") || id.endsWith("_ore") || id.endsWith("dirt");
	}

	/** The cave of the pumps has been warm and wet for years. */
	private void garden() {
		c.disc(-2, 26, 11, 10, (x, z) -> {
			if (!c.air(x, DEEP, z)) return;
			String floor = c.get(x, DEEP - 1, z).getBlock().getDescriptionId();
			boolean soil = floor.endsWith("tuff") || floor.endsWith("deepslate") || floor.endsWith("gravel") || floor.endsWith("mud");
			double v = c.hash(x, 61, z);
			if (soil) {
				c.set(x, DEEP - 1, z, "moss_block*4 clay rooted_dirt*0.6");
				if (v < 0.2) c.set(x, DEEP, z, "moss_carpet");
				else if (v < 0.34) c.set(x, DEEP, z, "short_grass*3 fern pink_petals[flower_amount=4]");
			}
			int top = DEEP;
			while (top < DEEP + 12 && c.air(x, top, z)) top++;
			if (top < DEEP + 4) return;
			c.swap(x, top, z, "moss_block*2 tuff deepslate");
			double w = c.hash(x, 62, z);
			if (w < 0.05) c.set(x, top - 1, z, "spore_blossom");
			else if (w < 0.24) {
				int length = Math.min(top - DEEP - 3, 1 + (int) (c.hash(x, 63, z) * 3));
				for (int k = 1; k <= length; k++) {
					boolean berries = c.hash(x, 70 + k, z) < 0.6;
					c.set(x, top - k, z, k == length ? "cave_vines[berries=" + berries + ",age=25]" : "cave_vines_plant[berries=" + berries + "]");
				}
			}
		});
		for (int[] a : new int[][] {{-9, 21}, {5, 21}, {-9, 28}, {5, 28}}) if (c.air(a[0], DEEP, a[1])) c.set(a[0], DEEP, a[1], "flowering_azalea azalea");
	}

	/** Water that carries, behind two open gates. */
	private void shaft(int x, int z, boolean up) {
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = DEEP; y <= -3; y++) {
			if (y > DEEP + 7) c.add(x + dx, y, z + dz, "glass");
			else if (dx != 0 || dz != 0) c.set(x + dx, y, z + dz, dx != 0 && dz != 0 ? "waxed_exposed_copper" : "light_blue_stained_glass");
		}
		c.set(x, DEEP - 1, z, up ? "soul_sand" : "magma_block");
		for (int y = DEEP; y <= -1; y++) c.set(x, y, z, "bubble_column[drag=" + !up + "]");
		for (int k = 0; k < 2; k++) c.set(x, DEEP + k, z - 1, "oak_fence_gate[facing=north,open=true]");
		c.box(x - 1, DEEP, z - 3, x + 1, DEEP + 2, z - 2, "air");
		for (int dx = -1; dx <= 1; dx++) for (int dz = -3; dz <= -2; dz++) c.set(x + dx, DEEP - 1, z + dz, "moss_block*3 clay");
		c.set(x, DEEP + 2, z - 1, up ? "sea_lantern" : "waxed_copper_block");
	}

	/** Something grows in the southern tunnel that listens. */
	private void silence() {
		c.disc(-22, 21, 5, 4, (x, z) -> {
			double v = c.hash(x, 81, z) + Math.hypot((x + 22) / 5.0, (z - 21) / 4.0) * 0.6;
			if (v > 0.95) return;
			if (c.air(x, DEEP, z)) c.swap(x, DEEP - 1, z, "sculk");
			for (int k = 0; k < 5; k++) if (rock(x, DEEP + k, z) && (c.air(x + 1, DEEP + k, z) || c.air(x - 1, DEEP + k, z) || c.air(x, DEEP + k, z + 1) || c.air(x, DEEP + k, z - 1) || c.air(x, DEEP + k - 1, z))) c.set(x, DEEP + k, z, "sculk");
		});
		c.add(-22, DEEP, 23, "sculk_catalyst");
		c.set(-21, DEEP - 1, 21, "sculk");
		c.set(-21, DEEP, 21, "sculk_shrieker[can_summon=false]");
		c.add(-24, DEEP, 20, "soul_lantern");
	}

	// ------------------------------------------------------------------ above

	void above() {
		table();
		garlands();
		patch();
		int grown = 0;
		int[][] places = {{13, 14}, {-13, -14}, {15, -16}, {-13, 20}, {11, 22}, {-20, 6}, {20, -20}, {-22, -14}, {24, 12}, {-20, 27}, {17, 30}, {-36, 7}, {52, -8}, {46, 22}, {-53, 12}, {14, -26}, {-14, -28}, {-32, -8}};
		for (int[] p : places) if (free(p[0], p[1], 2)) {
			cherry(p[0], p[1], 5 + (int) (c.hash(p[0], 91, p[1]) * 2));
			grown++;
		}
		if (grown < 5) Ground.warn("only " + grown + " cherries found a place");
		fire();
		portal();
		windmill(-64, -30);
	}

	/** Light wood and candles, so that everybody sees each other across the table. */
	private void table() {
		int tx = Town.TABLE[0], tz = Town.TABLE[2];
		c.disc(tx, tz, 4, 4, (x, z) -> {
			double d = Math.hypot(x - tx, z - tz);
			if (d >= 2.4 && d < 3.7) c.set(x, 0, z, d > 3.2 ? "stripped_spruce_log" : "spruce_planks");
		});
		int i = 0;
		for (int[] p : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) {
			if (!c.air(tx + p[0], 0, tz + p[1])) c.set(tx + p[0], 1, tz + p[1], i++ < 4 ? "candle[candles=" + (1 + i % 3) + ",lit=true]" : "flower_pot potted_poppy potted_cornflower");
		}
	}

	private void garlands() {
		for (int[] g : new int[][] {{-6, 6, 8}, {-6, 5, -8}}) {
			for (int x : new int[] {g[0], g[1]}) for (int k = 0; k < 6; k++) c.set(x, k, g[2], k == 0 ? "stone_brick_wall" : "dark_oak_fence");
			for (int x = g[0] + 1; x < g[1]; x++) {
				c.set(x, 5, g[2], "iron_chain[axis=x]");
				if (x % 3 == 0) c.set(x, 4, g[2], "lantern[hanging=true]");
			}
		}
	}

	private boolean free(int x, int z, int room) {
		for (int dx = -room; dx <= room; dx++) for (int dz = -room; dz <= room; dz++) {
			for (int k = 0; k < 6; k++) if (!c.air(x + dx, k, z + dz)) return false;
			if (Math.abs(dx) + Math.abs(dz) < 2 && !c.get(x + dx, -1, z + dz).getBlock().getDescriptionId().contains("grass_block")) return false;
		}
		return true;
	}

	/** Pumpkins behind a low fence, a scarecrow and a wagon full of hay. */
	private void patch() {
		for (int x = 6; x <= 12; x++) for (int z = 15; z <= 20; z++) {
			boolean edge = x == 6 || x == 12 || z == 15 || z == 20;
			c.set(x, 0, z, "air");
			if (edge) {
				if (x != 9 || z != 20) c.set(x, 0, z, "spruce_fence" + (z == 15 || z == 20 ? "[east=" + (x < 12 && (x != 8 || z != 20)) + ",west=" + (x > 6 && (x != 10 || z != 20)) + (x == 6 || x == 12 ? z == 15 ? ",south=true" : ",north=true" : "") + "]" : "[north=true,south=true]"));
				continue;
			}
			c.set(x, -1, z, "farmland[moisture=7]");
			double r = c.hash(x, 31, z);
			c.set(x, 0, z, r < 0.3 ? "pumpkin" : r < 0.42 ? "jack_o_lantern[facing=" + (r < 0.36 ? "south" : "west") + "]" : r < 0.8 ? "pumpkin_stem[age=7]" : "air");
		}
		// The scarecrow watches the plaza.
		c.set(9, -1, 17, "coarse_dirt");
		c.set(9, 0, 17, "dark_oak_fence");
		c.set(9, 1, 17, "hay_block");
		c.set(8, 1, 17, "dark_oak_fence[east=true]");
		c.set(10, 1, 17, "dark_oak_fence[west=true]");
		c.set(9, 2, 17, "carved_pumpkin[facing=north]");
		// The wagon.
		for (int x = 8; x <= 10; x++) {
			c.set(x, 0, 23, "spruce_slab[type=top]");
			c.set(x, 1, 23, x == 10 ? "pumpkin" : "hay_block[axis=x]");
		}
		for (int x : new int[] {8, 10}) for (int z : new int[] {22, 24}) c.set(x, 0, z, "spruce_trapdoor[facing=" + (z == 22 ? "north" : "south") + ",open=true,half=bottom]");
		c.set(7, 0, 23, "dark_oak_fence");
	}

	private void cherry(int x, int z, int tall) {
		for (int k = 0; k < tall; k++) c.set(x, k, z, "cherry_log");
		int side = c.hash(x, 92, z) < 0.5 ? 1 : -1;
		boolean alongX = c.hash(x, 93, z) < 0.5;
		int bx = alongX ? side : 0, bz = alongX ? 0 : side;
		for (int k = 1; k <= 2; k++) c.set(x + bx * k, tall - 2, z + bz * k, "cherry_log[axis=" + (alongX ? "x" : "z") + "]");
		c.set(x + bx * 2, tall - 1, z + bz * 2, "cherry_log");
		crown(x, tall + 1, z, 3.6, 2.3);
		crown(x + bx * 3, tall, z + bz * 3, 2.6, 1.7);
		c.disc(x, z, 4.5, 4.5, (px, pz) -> {
			double v = c.hash(px, 94, pz);
			if (v < 0.5 && c.air(px, 0, pz) && c.get(px, -1, pz).getBlock().getDescriptionId().contains("grass_block")) c.set(px, 0, pz, "pink_petals[flower_amount=" + (1 + (int) (v * 8)) + ",facing=" + (v < 0.25 ? "north" : "east") + "]");
		});
	}

	private void crown(int x, int y, int z, double wide, double high) {
		int r = (int) Math.ceil(wide), h = (int) Math.ceil(high);
		for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = -h; dy <= h; dy++) {
			double d = Math.hypot(Math.hypot(dx, dz) / wide, dy / high) + 0.16 * c.hash(x + dx, y + dy, z + dz);
			if (d > 1.05) continue;
			c.add(x + dx, y + dy, z + dz, "cherry_leaves[persistent=true]");
			// Some twigs hang down.
			if (dy == -1 && d > 0.7 && c.hash(x + dx, 95, z + dz) < 0.3) for (int k = 1; k <= 2; k++) c.add(x + dx, y + dy - k, z + dz, "cherry_leaves[persistent=true]");
		}
	}

	private void fire() {
		for (int[] p : new int[][] {{-16, 25}, {12, 24}, {-14, 27}, {15, 22}}) if (free(p[0], p[1], 3)) {
			c.disc(p[0], p[1], 2.4, 2.4, (x, z) -> c.set(x, -1, z, "coarse_dirt*2 gravel packed_mud"));
			c.set(p[0], 0, p[1], "campfire[lit=true]");
			for (int s : new int[] {-2, 2}) {
				c.set(p[0] + s, 0, p[1], "stripped_spruce_log[axis=z]");
				c.set(p[0], 0, p[1] + s, "stripped_spruce_log[axis=x]");
			}
			return;
		}
	}

	/** Somebody dug here before there was a town. */
	private void portal() {
		for (int[] p : new int[][] {{48, -10}, {-55, 12}, {50, 24}, {-50, 24}, {16, 38}, {18, 34}, {54, 0}}) if (free(p[0], p[1], 3)) {
			int x = p[0], z = p[1];
			c.disc(x, z, 3.2, 2.6, (px, pz) -> c.set(px, -1, pz, "netherrack*3 magma_block blackstone gravel"));
			for (int k = 0; k < 5; k++) for (int dx = -2; dx <= 1; dx++) {
				boolean rim = k == 0 || k == 4 || dx == -2 || dx == 1;
				if (rim && c.hash(x + dx, 97 + k, z) > 0.2) c.set(x + dx, k, z, "obsidian*2 crying_obsidian");
			}
			c.set(x + 2, 0, z + 1, "netherrack");
			c.set(x + 2, 1, z + 1, "fire");
			c.set(x - 3, 0, z - 1, "gold_block");
			return;
		}
	}

	/** On the edge of the crater, to be seen from everywhere. */
	private void windmill(int x, int z) {
		int y = 40;
		while (y > 0 && c.air(x, y, z)) y--;
		for (int k = -4; k <= 12; k++) {
			double r = 3.4 - Math.max(0, k) * 0.09;
			int h = y + k;
			c.disc(x, z, r, r, (px, pz) -> c.set(px, h, pz, "white_terracotta*3 calcite*2 stone_bricks*0.6"));
		}
		for (int k = 0; k < 4; k++) {
			double r = 3.6 - k * 0.95;
			int h = y + 13 + k;
			c.disc(x, z, r, r, (px, pz) -> c.set(px, h, pz, "dark_oak_planks spruce_planks"));
		}
		int hub = y + 10;
		c.box(x + 3, hub, z, x + 5, hub, z, "stripped_dark_oak_log[axis=x]");
		for (int s = 1; s <= 9; s++) for (int[] d : new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
			c.set(x + 5, hub + d[0] * s, z + d[1] * s, "stripped_spruce_log");
			if (s > 1) for (int w = 1; w <= 2; w++) c.set(x + 5, hub + d[0] * s, z + d[1] * (s - w), w == 1 && s % 3 == 0 ? "spruce_planks" : "white_wool");
		}
		c.set(x + 3, y + 4, z, "lantern");
		c.set(x + 3, y + 3, z, "stripped_dark_oak_log");
	}
}
