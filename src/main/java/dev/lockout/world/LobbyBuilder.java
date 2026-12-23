package dev.lockout.world;

import dev.lockout.game.TeamColors;
import net.minecraft.server.level.ServerLevel;

/**
 * The lobby: a central hall with the settings wall in the north, the team wing in the west and the board wing in the
 * east. Coordinates are relative to {@link Stage#LOBBY}, y 0 is the floor.
 */
final class LobbyBuilder {
	private static final String FLOOR = "deepslate_tiles";
	private static final String DARK = "polished_deepslate";
	private static final String WALL = "deepslate_bricks";
	private static final String QUARTZ = "smooth_quartz";
	private static final String GOLD = "gold_block";
	private static final String LIGHT = "ochre_froglight";
	private static final String BLACK = "black_concrete";
	private final Painter p;

	private LobbyBuilder(ServerLevel level) {
		p = new Painter(level, Stage.LOBBY);
	}

	static void build(ServerLevel level) {
		LobbyBuilder b = new LobbyBuilder(level);
		b.shell();
		b.hall();
		b.settingsWall();
		b.teamWing();
		b.boardWing();
		b.lounge();
	}

	private void shell() {
		// Solid mass first, rooms are carved out of it. This keeps every wall two blocks thick.
		p.box(-41, -3, -19, 42, 17, 19, WALL);
		p.box(-15, 1, -15, 15, 13, 15, "air");
		p.box(-37, 1, -13, -18, 9, 13, "air");
		p.box(18, 1, -13, 37, 11, 13, "air");
		// Passages between hall and wings.
		p.box(-17, 1, -5, -16, 6, 5, "air");
		p.box(16, 1, -5, 17, 6, 5, "air");
		for (int side : new int[] {-1, 1}) {
			for (int x = 16; x <= 17; x++) {
				p.box(side * x, 7, -4, side * x, 7, 4, "air");
				p.box(side * x, 8, -4, side * x, 8, 4, QUARTZ);
				for (int z : new int[] {-6, 6}) p.box(side * x, 1, z, side * x, 8, z, "quartz_pillar");
				p.box(side * x, 0, -5, side * x, 0, 5, DARK);
				p.set(side * x, 0, -5, LIGHT);
				p.set(side * x, 0, 5, LIGHT);
			}
		}
	}

	private void hall() {
		p.box(-15, 0, -15, 15, 0, 15, FLOOR);
		// Inlaid floor: concentric squares leading from the spawn to the wall.
		for (int z = -13; z <= 13; z++) {
			p.set(-6, 0, z, DARK);
			p.set(6, 0, z, DARK);
			if (Math.floorMod(z, 4) == 1) {
				p.set(-6, 0, z, LIGHT);
				p.set(6, 0, z, LIGHT);
			}
		}
		p.box(-5, 0, -13, 5, 0, 13, "smooth_stone");
		p.columns(5, 0, 0, Painter.ring(0, 5.4), DARK);
		p.columns(5, 0, 0, Painter.ring(4.2, 5.2), GOLD);
		p.columns(5, 0, 0, Painter.ring(3.2, 4.2), BLACK);
		p.columns(3, 0, 0, Painter.ring(0, 1.5), LIGHT);
		p.columns(3, 0, 0, Painter.ring(1.5, 2.3), "black_stained_glass");
		// Corner pillars with light cores.
		for (int x : new int[] {-15, 15}) {
			for (int z : new int[] {-15, -9, 9, 15}) {
				p.box(x, 1, z, x, 13, z, "quartz_pillar");
				p.set(x, 1, z, "chiseled_quartz_block");
				p.set(x, 10, z, LIGHT);
			}
		}
		// Wall panelling with recessed gold line.
		for (int x : new int[] {-16, 16}) {
			for (int z = -14; z <= 14; z++) {
				if (Math.abs(z) <= 6) continue;
				p.box(x, 1, z, x, 2, z, DARK);
				p.set(x, 3, z, GOLD);
				p.box(x, 4, z, x, 9, z, "polished_blackstone_bricks");
				p.box(x, 10, z, x, 13, z, WALL);
			}
			p.box(x, 9, -8, x, 13, 8, "polished_blackstone_bricks");
			p.box(x, 10, -5, x, 10, 5, GOLD);
		}
		ceiling();
	}

	private void ceiling() {
		p.box(-15, 14, -15, 15, 14, 15, DARK);
		// Coffers: stepped frames with a lit back.
		for (int cx = -10; cx <= 10; cx += 10) {
			for (int cz = -10; cz <= 10; cz += 10) {
				p.box(cx - 3, 14, cz - 3, cx + 3, 14, cz + 3, "air");
				p.box(cx - 3, 15, cz - 3, cx + 3, 15, cz + 3, BLACK);
				p.box(cx - 2, 15, cz - 2, cx + 2, 15, cz + 2, "air");
				p.box(cx - 2, 16, cz - 2, cx + 2, 16, cz + 2, LIGHT);
				p.box(cx - 2, 15, cz, cx + 2, 15, cz, "yellow_stained_glass");
				p.box(cx, 15, cz - 2, cx, 15, cz + 2, "yellow_stained_glass");
				for (int i = -3; i <= 3; i++) {
					p.set(cx + i, 14, cz - 3, "quartz_slab[type=top]");
					p.set(cx + i, 14, cz + 3, "quartz_slab[type=top]");
					p.set(cx - 3, 14, cz + i, "quartz_slab[type=top]");
					p.set(cx + 3, 14, cz + i, "quartz_slab[type=top]");
				}
			}
		}
		for (int x : new int[] {-5, 5}) {
			for (int z : new int[] {-5, 5}) {
				p.box(x, 11, z, x, 13, z, "iron_chain[axis=y]");
				p.set(x, 10, z, "lantern[hanging=true]");
			}
		}
	}

	private void settingsWall() {
		// Frame around the black surface the client draws the settings on.
		p.box(-15, 1, -16, 15, 13, -16, WALL);
		p.box(-14, 1, -15, 14, 13, -15, "polished_blackstone");
		p.box(-13, 2, -15, 13, 10, -15, BLACK);
		p.box(-14, 1, -15, 14, 1, -15, QUARTZ);
		p.box(-14, 11, -15, 14, 11, -15, GOLD);
		p.box(-14, 1, -15, -14, 11, -15, GOLD);
		p.box(14, 1, -15, 14, 11, -15, GOLD);
		p.box(-13, 13, -15, 13, 13, -15, LIGHT);
		// A low step in front keeps players at a readable distance.
		p.box(-14, 1, -14, 14, 1, -14, "polished_deepslate_slab[type=bottom]");
		for (int x = -12; x <= 12; x += 6) p.set(x, 0, -13, LIGHT);
	}

	private void teamWing() {
		p.box(-37, 0, -13, -18, 0, 13, FLOOR);
		p.box(-37, 10, -13, -18, 10, 13, DARK);
		p.box(-30, 0, -13, -27, 0, 13, "smooth_stone");
		p.box(-29, 0, -13, -28, 0, 13, DARK);
		for (int z = -12; z <= 12; z += 4) p.box(-29, 0, z, -28, 0, z, LIGHT);
		for (int team = 0; team < Stage.TEAMS; team++) {
			String color = TeamColors.dye(team);
			var at = Stage.podium(team).subtract(Stage.LOBBY);
			int x = at.getX();
			int z = at.getZ();
			p.box(x - 1, 0, z - 1, x + 1, 0, z + 1, color + "_concrete");
			p.set(x, 0, z, "sea_lantern");
			p.box(x - 1, 1, z - 1, x + 1, 1, z + 1, "smooth_stone_slab[type=bottom]");
			p.set(x, 1, z, color + "_stained_glass");
			// Colour column in the ceiling so every podium has its own light.
			p.box(x, 10, z, x, 10, z, "sea_lantern");
			p.set(x, 9, z, color + "_stained_glass");
		}
		for (int team = 0; team < Stage.TEAMS; team++) {
			String color = TeamColors.dye(team);
			var at = Stage.podium(team).subtract(Stage.LOBBY);
			int wall = team < 6 ? -13 : 13;
			int x = -36 + (team % 6) * 3 + 1;
			p.box(x, 1, wall, x + 1, 1, wall, DARK);
			p.box(x, 4, wall < 0 ? wall - 1 : wall + 1, x + 1, 8, wall < 0 ? wall - 1 : wall + 1, color + "_concrete");
			p.set(x, 7, wall, color + "_wall_banner[facing=" + (wall < 0 ? "south" : "north") + "]");
			p.set(x + 1, 7, wall, color + "_wall_banner[facing=" + (wall < 0 ? "south" : "north") + "]");
		}
		p.box(-38, 1, -13, -38, 9, 13, "polished_blackstone_bricks");
		p.box(-38, 2, -7, -38, 8, 7, BLACK);
		p.box(-38, 9, -7, -38, 9, 7, GOLD);
	}

	private void boardWing() {
		p.box(18, 0, -13, 37, 0, 13, FLOOR);
		p.box(18, 12, -13, 37, 12, 13, DARK);
		for (int x = 20; x <= 36; x += 4) {
			p.set(x, 12, -9, LIGHT);
			p.set(x, 12, 9, LIGHT);
			p.set(x, 0, -11, LIGHT);
			p.set(x, 0, 11, LIGHT);
			p.box(x, 1, -14, x, 11, -14, "quartz_pillar");
			p.box(x, 1, 14, x, 11, 14, "quartz_pillar");
		}
		// The board ends one block below the ceiling.
		p.box(38, 1, -13, 38, 11, 13, "polished_blackstone_bricks");
		p.box(38, 2, -5, 38, 10, 5, BLACK);
		p.box(38, 1, -6, 38, 1, 6, QUARTZ);
		p.box(38, 2, -6, 38, 10, -6, GOLD);
		p.box(38, 2, 6, 38, 10, 6, GOLD);
		// Showcase podium for the rotating auction preview.
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				double d = Math.sqrt(x * x + z * z);
				if (d < 4.4) p.set(27 + x, 0, z, d > 3.4 ? GOLD : BLACK);
				if (d < 2.4) p.set(27 + x, 1, z, d > 1.5 ? "quartz_slab[type=bottom]" : "smooth_quartz");
				if (d < 0.9) p.set(27 + x, 1, z, LIGHT);
			}
		}
		p.box(27, 11, 0, 27, 11, 0, "end_rod[facing=down]");
	}

	/** Seats and plants behind the spawn point, so that the way back is not a bare wall. */
	private void lounge() {
		p.box(-14, 1, 15, 14, 2, 15, DARK);
		p.box(-14, 3, 15, 14, 3, 15, GOLD);
		p.box(-14, 4, 15, 14, 9, 15, "polished_blackstone_bricks");
		for (int side : new int[] {-1, 1}) {
			for (int x = 8; x <= 13; x++) p.set(side * x, 1, 14, "dark_oak_stairs[facing=south]");
			p.set(side * 7, 1, 14, "polished_deepslate");
			p.set(side * 7, 2, 14, "potted_flowering_azalea_bush");
			p.set(side * 14, 1, 14, "polished_deepslate");
			p.set(side * 14, 2, 14, "potted_flowering_azalea_bush");
			for (int x = 9; x <= 12; x += 3) p.set(side * x, 6, 14, "wall_torch[facing=north]");
		}
		// Frame for the screen with the player management.
		p.box(-6, 1, 15, 6, 9, 15, WALL);
		p.box(-6, 1, 15, 6, 1, 15, GOLD);
		p.box(-6, 10, 15, 6, 10, 15, GOLD);
		p.box(-6, 2, 15, 6, 9, 15, "black_concrete");
	}
}
