package dev.lockout.quiz;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The studio of the quiz: where everything stands, and how it is built. North is the screen with the gates behind it,
 * the desks stand in a half circle in the south, the audience around them. Client and server use the same numbers.
 *
 * <p>Behind the gates lies the backlot, a hall of exactly four by four chunks. The set of the next round is built there
 * while the gates are closed.
 */
public final class Studio {
	public static final int Z = 12000;
	/** Everything further out than this belongs to the quiz. */
	public static final int NEAR = 9000;
	public static final BlockPos ORIGIN = new BlockPos(0, 100, Z);
	/** Middle of the floor. The stage itself lies one block higher. */
	public static final Vec3 C = new Vec3(0.5, 100, Z + 0.5);
	public static final BlockPos HALL = new BlockPos(0, 100, Z - 64);
	/** Blocks from the middle of the hall to its walls. */
	public static final int HALL_REACH = 32;
	/** Chunks everybody gets, so that the far end of the hall is there for the cameras. */
	public static final int VIEW = 9;

	public static final double STAGE_RADIUS = 10.5, LIFT_RADIUS = 4.2, DESK_RADIUS = 14.6, SHELL = 38;
	public static final int CEILING = 36, WALL = -28;
	/** The big screen: middle, width and height in blocks. */
	public static final Vec3 SCREEN = C.add(0, 13.5, -24.6);
	public static final double SCREEN_WIDTH = 30, SCREEN_HEIGHT = 15;
	/** Half the width and the height of the opening behind it. */
	public static final double GATE = 15, GATE_HEIGHT = 19;
	/** How deep the platform in the middle can sink. */
	public static final double PIT = 8;
	/** Raise this when the building changes. */
	private static final int VERSION = 1;

	private static final double[] AISLES = {-84, -42, 0, 42, 84};
	private static final int ROWS = 6;

	/** A place in the audience. Yaw points to the stage. */
	public record Seat(Vec3 at, float yaw, int row, double angle) {
	}

	private Studio() {
	}

	public static boolean inside(Vec3 pos) {
		return pos.z > NEAR && pos.z < 18000;
	}

	/** Whether a place lies in the hall behind the gates. */
	public static boolean hall(Vec3 pos) {
		return inside(pos) && pos.z < Z + WALL - 4;
	}

	// ---- desks

	/** 0 is south, positive angles go east. */
	public static double deskAngle(int index, int count) {
		if (count <= 1) return 0;
		double spread = Math.toRadians(Math.min(152, 25 * (count - 1)));
		return -spread / 2 + spread * index / (count - 1);
	}

	public static Vec3 round(double angle, double radius, double height) {
		return C.add(Math.sin(angle) * radius, height, Math.cos(angle) * radius);
	}

	public static Vec3 desk(int index, int count) {
		return round(deskAngle(index, count), DESK_RADIUS, 1);
	}

	/** Where the candidate stands, behind the desk. */
	public static Vec3 place(int index, int count) {
		return round(deskAngle(index, count), DESK_RADIUS + 1.25, 1);
	}

	public static float yawTo(Vec3 from, Vec3 to) {
		return (float) Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
	}

	// ---- audience

	private static double rowRadius(int row) {
		return row < ROWS ? 21.6 + row * 1.9 : 31.2 + (row - ROWS) * 1.9;
	}

	private static int rowHeight(int row) {
		return row < ROWS ? 2 + row : 14 + (row - ROWS);
	}

	/** Always the same order: the first ones are the best seats for a small audience, spread over all stands. */
	public static List<Seat> seats() {
		List<Seat> list = new ArrayList<>();
		for (int row = 0; row < ROWS + 3; row++) {
			double radius = rowRadius(row) + 0.5;
			double step = Math.toDegrees(1.12 / radius);
			for (double a = -112; a <= 112; a += step) {
				double angle = a;
				if (java.util.Arrays.stream(AISLES).anyMatch(x -> Math.abs(x - angle) * Math.PI / 180 * radius < 1.4)) continue;
				Vec3 at = round(Math.toRadians(a), radius, rowHeight(row));
				if (at.z < C.z + WALL + 3) continue;
				list.add(new Seat(at, yawTo(at, C), row, a));
			}
		}
		java.util.Collections.shuffle(list, new Random(77));
		return list;
	}

	// ---- building

	private static final String FLOOR = "polished_blackstone*3 black_concrete*2";
	private static final String DARK = "polished_deepslate";
	private static final String NAVY = "blue_concrete";
	private static final String GOLD = "gold_block";
	private static final String WARM = "ochre_froglight";
	private static final String VIOLET = "pearlescent_froglight";
	private static final String WHITE = "smooth_quartz";
	private static final String PIPE = "polished_blackstone_bricks";

	public static boolean standing(ServerLevel level) {
		return level.getBlockState(ORIGIN.below(14 + VERSION)).is(net.minecraft.world.level.block.Blocks.LODESTONE);
	}

	/** Lines up all the work. The marker comes last, so half a studio is built again. */
	static void build(Site s) {
		s.slices(-40, 40, x -> {
			for (int z = WALL - 4; z <= 40; z++) {
				double d = Math.hypot(x, z);
				if (z < WALL ? Math.abs(x) > 34 : d > SHELL + 1.6) continue;
				shell(s, x, z, d);
			}
		});
		s.step(() -> stage(s));
		s.step(() -> crescent(s));
		s.slices(0, ROWS + 2, row -> stand(s, row));
		s.step(() -> aisles(s));
		s.step(() -> portal(s));
		s.step(() -> glass(s, 1));
		s.step(() -> glass(s, -1));
		s.step(() -> rig(s));
		s.step(() -> pillars(s));
		s.step(() -> hallShell(s));
		s.step(() -> lamps(s));
		s.step(() -> s.set(0, -14 - VERSION, 0, "lodestone"));
	}

	private static void shell(Site s, int x, int z, double d) {
		boolean passage = z < WALL;
		boolean edge = passage ? Math.abs(x) == 34 : d > SHELL - 0.4;
		if (!passage && z == WALL) {
			for (int y = -1; y <= CEILING; y++) s.set(x, y, z, y % 9 == 8 ? DARK : "black_concrete");
			return;
		}
		if (edge) {
			// Tall panels with dark seams, a gold line above the balcony.
			int part = (int) Math.floor(Math.toDegrees(Math.atan2(x, z)) / 7.5);
			for (int y = -1; y <= CEILING; y++) {
				String block = passage ? "black_concrete" : y == 22 ? GOLD : Math.floorMod(part, 2) == 0 ? NAVY : DARK;
				if (!passage && y > 23) block = "black_concrete";
				s.set(x, y, z, block);
			}
			return;
		}
		for (int y = 0; y < CEILING; y++) if (!s.air(x, y, z)) s.set(x, y, z, "air");
		s.set(x, CEILING, z, "black_concrete");
		s.set(x, -1, z, passage ? "polished_blackstone" : floor(d));
		s.set(x, -2, z, "black_concrete");
	}

	private static String floor(double d) {
		if (d > 18.6 && d < 19.6) return GOLD;
		if (d > 11.4 && d < 12.3) return VIOLET;
		if (d > 19.6 && d < 21) return NAVY;
		return FLOOR;
	}

	/** The round stage with the shaft of the lift, and the area of the host behind it. */
	private static void stage(Site s) {
		s.disc(0, 0, STAGE_RADIUS, (x, z) -> {
			double d = Math.hypot(x, z);
			String block = d <= LIFT_RADIUS + 0.2 ? "barrier" : d < 5.4 ? GOLD : d < 8.2 ? "black_concrete" : d < 9.2 ? "polished_blackstone" : WHITE;
			if (d > 8.2 && d < 9.2 && Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(x, z))), 30) < 8) block = WARM;
			s.set(x, 0, z, block);
		});
		s.ring(0, 0, STAGE_RADIUS, STAGE_RADIUS + 0.9, (x, z) -> s.set(x, 0, z, "smooth_quartz_slab[type=bottom]"));
		// The shaft.
		s.disc(0, 0, LIFT_RADIUS + 1.4, (x, z) -> {
			double d = Math.hypot(x, z);
			boolean wall = d > LIFT_RADIUS + 0.2;
			for (int y = -(int) PIT - 3; y < 0; y++) {
				s.set(x, y, z, wall ? (y % 3 == 0 ? "gray_concrete" : "black_concrete") : y == -(int) PIT - 3 ? "black_concrete" : "air");
			}
			if (wall && d < LIFT_RADIUS + 1.1 && Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(x, z))), 45) < 12) s.box(x, -7, z, x, -2, z, WARM);
		});
		// Host: a wide step in front of the screen, joined to the stage.
		for (int x = -19; x <= 19; x++) for (int z = -22; z <= -9; z++) {
			double front = -11.5 - x * x * 0.012;
			if (z > front && !(Math.abs(x) <= 3) || Math.hypot(x, z) <= STAGE_RADIUS + 0.2) continue;
			boolean rim = z + 1 > front && Math.abs(x) > 3 || Math.abs(x) == 19;
			s.set(x, 0, z, rim ? GOLD : z == -22 ? DARK : (x + z) % 7 == 0 ? "gray_concrete" : "black_concrete");
		}
		s.box(-17, 0, -23, 17, 0, -23, WHITE);
		s.box(-16, 0, -24, 16, 0, -24, WHITE);
	}

	/** A raised half circle for the desks. */
	private static void crescent(Site s) {
		s.ring(0, 0, 12.6, 18, (x, z) -> {
			double d = Math.hypot(x, z), a = Math.toDegrees(Math.atan2(x, z));
			if (Math.abs(a) > 92) return;
			boolean front = d < 13.4, back = d > 17.3, end = Math.abs(a) > 89;
			s.set(x, 0, z, front ? "smooth_quartz_slab[type=bottom]" : back || end ? GOLD : d < 14 ? WHITE : "black_concrete");
			if (front && Math.floorMod((int) Math.round(a), 12) == 0) s.set(x, -1, z, WARM);
		});
	}

	private static void stand(Site s, int row) {
		boolean upper = row >= ROWS;
		double inner = rowRadius(row), outer = SHELL - 0.4;
		int height = rowHeight(row);
		s.ring(0, 0, inner - 0.5, outer, (x, z) -> {
			double d = Math.hypot(x, z), a = Math.toDegrees(Math.atan2(x, z));
			if (Math.abs(a) > 114 || z < WALL + 2) return;
			boolean lip = d < inner + 0.45;
			int from = upper ? 12 : row == 0 ? 0 : height - 1;
			s.box(x, from, z, x, height - 1, z, lip ? DARK : PIPE);
			if (row == 0 && lip) {
				// The front of the lower stand is one long band of light.
				s.set(x, 0, z, "black_concrete");
				s.set(x, 1, z, Math.floorMod((int) Math.round(a / 3), 4) == 0 ? VIOLET : NAVY);
			}
			if (row == ROWS && lip) {
				s.set(x, 12, z, WARM);
				s.set(x, 13, z, NAVY);
				s.set(x, 14, z, "polished_blackstone_wall");
				s.set(x, 15, z, "smooth_quartz_slab[type=bottom]");
			}
			if (upper && d > inner + 1) s.set(x, 11, z, "black_concrete");
		});
	}

	/** Lit stairs through the stands. */
	private static void aisles(Site s) {
		for (double aisle : AISLES) for (int row = 1; row < ROWS; row++) {
			double a = Math.toRadians(aisle), r = rowRadius(row);
			for (double side = -0.6; side <= 0.6; side += 0.6) {
				int x = (int) Math.round(Math.sin(a) * r + Math.cos(a) * side), z = (int) Math.round(Math.cos(a) * r - Math.sin(a) * side);
				s.set(x, rowHeight(row) - 1, z, Math.abs(side) < 0.1 ? WARM : WHITE);
			}
		}
	}

	/** The gate: frames set into each other, with a line of light, like a theatre. */
	private static void portal(Site s) {
		int w = (int) GATE, h = (int) GATE_HEIGHT;
		s.box(-w, 0, WALL - 4, w, h, WALL, "air");
		s.box(-w, -1, WALL - 4, w, -1, WALL + 3, "polished_blackstone");
		// Nobody walks through: the arena and the studio stay apart.
		s.box(-w, 0, WALL - 3, w, h, WALL - 3, "barrier");
		for (int i = 0; i < 3; i++) {
			String block = i == 0 ? GOLD : i == 1 ? WARM : NAVY;
			int out = w + 1 + i;
			int z = WALL + (i == 1 ? 0 : 1);
			s.box(-out, 0, z, -out, h + 1 + i, z, block);
			s.box(out, 0, z, out, h + 1 + i, z, block);
			s.box(-out, h + 1 + i, z, out, h + 1 + i, z, block);
		}
		s.box(-w - 4, 0, WALL + 1, -w - 4, h + 5, WALL + 2, DARK);
		s.box(w + 4, 0, WALL + 1, w + 4, h + 5, WALL + 2, DARK);
		s.box(-w - 4, h + 4, WALL + 1, w + 4, h + 5, WALL + 2, DARK);
		// Passage behind it.
		s.box(-w - 1, 0, WALL - 4, -w - 1, h, WALL - 1, "gray_concrete");
		s.box(w + 1, 0, WALL - 4, w + 1, h, WALL - 1, "gray_concrete");
	}

	/** Windows into the hall on both sides of the gate. */
	private static void glass(Site s, int side) {
		for (int k = 21; k <= 25; k++) for (int y = 2; y <= 18; y++) {
			int x = k * side;
			boolean bar = y % 8 == 2;
			s.set(x, y, WALL, bar ? GOLD : "gray_stained_glass");
			s.set(x, y, WALL - 4, "gray_stained_glass");
		}
		s.box(20 * side, 1, WALL + 1, 20 * side, 19, WALL + 1, WHITE);
		s.box(26 * side, 1, WALL + 1, 26 * side, 19, WALL + 1, WHITE);
		s.box(20 * side, 19, WALL + 1, 26 * side, 19, WALL + 1, WHITE);
		s.box(20 * side, 1, WALL + 1, 26 * side, 1, WALL + 1, WARM);
	}

	/** The truss under the ceiling with its lamps, and the golden Q that gives the show its sign. */
	private static void rig(Site s) {
		for (int y : new int[] {27, 29}) {
			s.ring(0, 2, 15.6, 16.8, (x, z) -> s.set(x, y, z, "iron_block"));
			s.ring(0, 2, 24.6, 25.8, (x, z) -> {
				if (z > WALL + 1) s.set(x, y, z, "gray_concrete");
			});
		}
		for (int a = 0; a < 360; a += 10) {
			double r = Math.toRadians(a);
			for (double d : new double[] {16.2, 25.2}) {
				int x = (int) Math.round(Math.sin(r) * d), z = 2 + (int) Math.round(Math.cos(r) * d);
				if (z <= WALL + 1) continue;
				s.set(x, 28, z, a % 20 == 0 ? "iron_block" : "iron_bars");
				if (a % 30 == 0) for (int y = 30; y < CEILING; y++) s.set(x, y, z, "iron_chain[axis=y]");
				if (a % 20 == 10) {
					s.set(x, 26, z, "polished_blackstone");
					s.set(x, 25, z, d < 20 ? WARM : "sea_lantern");
				}
			}
		}
		// Spokes between the rings.
		for (int a = 0; a < 360; a += 45) for (double d = 17; d < 25; d += 0.7) {
			double r = Math.toRadians(a);
			int z = 2 + (int) Math.round(Math.cos(r) * d);
			if (z > WALL + 1) s.set((int) Math.round(Math.sin(r) * d), 28, z, "iron_block");
		}
		s.ring(0, 0, 5.6, 7.4, (x, z) -> {
			s.set(x, 25, z, GOLD);
			s.set(x, 24, z, WARM);
		});
		for (int i = 0; i < 6; i++) {
			s.box(3 + i, 25, 3 + i, 4 + i, 25, 3 + i, GOLD);
			s.box(3 + i, 24, 3 + i, 4 + i, 24, 3 + i, WARM);
		}
		for (int[] p : new int[][] {{6, 0}, {-6, 0}, {0, 6}, {0, -6}}) for (int y = 26; y < CEILING; y++) s.set(p[0], y, p[1], "iron_chain[axis=y]");
		s.ring(0, 0, 29, 37, (x, z) -> {
			if (z > WALL + 1 && Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(x, z))), 24) < 2) s.box(x, 24, z, x, 25, z, DARK);
		});
	}

	/** Columns between the stands and the gate. They carry vertical lines of light. */
	private static void pillars(Site s) {
		for (int side = -1; side <= 1; side += 2) {
			int x = 29 * side;
			s.box(x - 1, 0, WALL + 3, x + 1, 24, WALL + 5, DARK);
			s.box(x, 1, WALL + 6, x, 22, WALL + 6, WARM);
			s.box(x - 1, 0, WALL + 6, x - 1, 24, WALL + 6, GOLD);
			s.box(x + 1, 0, WALL + 6, x + 1, 24, WALL + 6, GOLD);
			for (int y = 24; y < CEILING; y++) s.box(x - 1, y, WALL + 3, x + 1, y, WALL + 5, "black_concrete");
		}
	}

	/** Walls around the hall. The floor belongs to every set itself. */
	private static void hallShell(Site s) {
		int z0 = HALL.getZ() - Z - 33, z1 = HALL.getZ() - Z + 32;
		for (int y = -28; y <= 40; y++) for (int i = -33; i <= 32; i++) {
			String block = "black_concrete";
			s.set(i, y, z0, block);
			s.set(-33, y, z0 + 33 + i, block);
			s.set(32, y, z0 + 33 + i, block);
			boolean open = y >= 0 && y <= 18 && (Math.abs(i) <= 15 || Math.abs(i) >= 21 && Math.abs(i) <= 25);
			if (!open) s.set(i, y, z1, block);
		}
		for (int x = -33; x <= 32; x++) for (int z = z0; z <= z1; z++) {
			s.set(x, 41, z, "black_concrete");
			s.set(x, -29, z, "black_concrete");
		}
	}

	private static void lamps(Site s) {
		for (int x = -30; x <= 30; x += 6) for (int z = -24; z <= 32; z += 6) {
			if (Math.hypot(x, z) < 34) s.add(x, 22, z, "light[level=11]");
			if (Math.hypot(x, z) < 20) s.add(x, 8, z, "light[level=11]");
		}
		for (int x = -14; x <= 14; x += 7) s.add(x, 6, -20, "light[level=12]");
	}
}
