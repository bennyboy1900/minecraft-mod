package dev.lockout.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Fixed places in the stage dimension, shared by the builders, the match logic and the client renderers. */
public final class Stage {
	/** Raise this when a builder changes, so that existing worlds rebuild their stage. */
	public static final int VERSION = 3;

	public static final BlockPos LOBBY = new BlockPos(0, 64, 0);
	public static final Vec3 LOBBY_SPAWN = new Vec3(0.5, 65, 2.5);
	/** Centre of the settings wall surface in the north of the island. It faces south. */
	public static final Vec3 WALL = new Vec3(0.5, 70.5, -15.98);
	/** Centre of the board preview surface in the east. It faces west. */
	public static final Vec3 BOARD_WALL = new Vec3(29.98, 70.5, 0.5);
	public static final Vec3 SHOWCASE = new Vec3(20.5, 66.6, 0.5);
	/** Team tools in the west. They face east. */
	public static final Vec3 TEAM_TOOLS = new Vec3(-28.98, 69.5, 0.5);

	/** Player management on the wall behind the spawn point. It faces north. */
	public static final Vec3 PLAYERS = new Vec3(0.5, 69.5, 22.98);

	public static final BlockPos ARENA = new BlockPos(0, 64, 400);
	public static final Vec3 ARENA_CENTER = new Vec3(0.5, 65, 400.5);
	/** Where the reward floats, relative to the top of the podium. */
	public static final Vec3 REWARD = ARENA_CENTER.add(0, 3.6, 0);
	public static final double DESK_RADIUS = 13;

	public static final int TEAMS = 12;

	/** Whoever falls this far below the lobby is brought back up. */
	public static final double FALL = LOBBY.getY() - 14;

	/** Clockwise around the middle, x and z from there and the height of the pedestal. The ways to the four walls stay open. */
	private static final int[][] PODIUMS = {{11, -6, 0}, {18, -8, 1}, {14, 6, 1}, {21, 10, 0}, {14, 14, 2}, {8, 11, 0},
			{-7, 12, 1}, {-13, 15, 0}, {-12, 7, 2}, {-20, 10, 1}, {-18, -9, 0}, {-11, -7, 1}};

	private Stage() {
	}

	/** The glass block that stands for a team, on a pedestal of its own. */
	public static BlockPos podium(int team) {
		int[] at = PODIUMS[team];
		return LOBBY.offset(at[0], 1 + at[2], at[1]);
	}

	/** Desk centre on the southern half circle, seen from above. */
	public static Vec3 desk(int index, int count) {
		double angle = deskAngle(index, count);
		return ARENA_CENTER.add(Math.sin(angle) * DESK_RADIUS, 0, Math.cos(angle) * DESK_RADIUS);
	}

	/** 0 points south, positive angles go east. */
	public static double deskAngle(int index, int count) {
		if (count <= 1) return 0;
		double spread = Math.toRadians(Math.min(150, 26 * (count - 1)));
		return -spread / 2 + spread * index / (count - 1);
	}
}
