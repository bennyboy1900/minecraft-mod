package dev.lockout.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Fixed places in the stage dimension, shared by the builders, the match logic and the client renderers. */
public final class Stage {
	/** Raise this when a builder changes, so that existing worlds rebuild their stage. */
	public static final int VERSION = 2;

	public static final BlockPos LOBBY = new BlockPos(0, 64, 0);
	public static final Vec3 LOBBY_SPAWN = new Vec3(0.5, 65, 2.5);
	/** Centre of the settings wall surface. It faces south. */
	public static final Vec3 WALL = new Vec3(0.5, 70.5, -13.98);
	/** Centre of the board preview surface in the east wing. It faces west. */
	public static final Vec3 BOARD_WALL = new Vec3(37.98, 70.5, 0.5);
	public static final Vec3 SHOWCASE = new Vec3(27.5, 66.6, 0.5);
	public static final Vec3 TEAM_TOOLS = new Vec3(-36.98, 69.5, 0.5);

	/** Player management on the wall behind the spawn point. It faces north. */
	public static final Vec3 PLAYERS = new Vec3(0.5, 69.5, 14.98);

	public static final BlockPos ARENA = new BlockPos(0, 64, 400);
	public static final Vec3 ARENA_CENTER = new Vec3(0.5, 65, 400.5);
	/** Where the reward floats, relative to the top of the podium. */
	public static final Vec3 REWARD = ARENA_CENTER.add(0, 3.6, 0);
	public static final double DESK_RADIUS = 13;

	public static final int TEAMS = 12;

	private Stage() {
	}

	/** Twelve podiums in two rows in the west wing. */
	public static BlockPos podium(int team) {
		int row = team / 6;
		return new BlockPos(row == 0 ? -25 : -32, 65, -10 + (team % 6) * 4);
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
