package dev.lockout.mole;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Where everything in the mining town stands. Client and server use the same numbers, x to the east, z to the south,
 * height 0 is where feet stand in the streets, {@link #DEEP} where they stand in the mine.
 */
public final class Town {
	public static final BlockPos ORIGIN = new BlockPos(0, 90, 24000);
	/** Feet in the mine. */
	public static final int DEEP = -18;
	/** Chunks everybody sees, whatever the server allows, so that the whole crater lies below the airship. */
	public static final int VIEW = 13;
	/** Deck of the airship the players gather on. */
	public static final int SKY = 62;

	/** @param deep whether it lies in the mine; the corners include the walls */
	public record Room(String id, boolean deep, int x0, int z0, int x1, int z1, List<int[]> doors) {
		public boolean holds(double x, double y, double z) {
			return deep == y < -6 && x >= x0 && x <= x1 + 1 && z >= z0 && z <= z1 + 1;
		}
	}

	private static List<int[]> doors(int... n) {
		List<int[]> list = new java.util.ArrayList<>();
		for (int i = 0; i < n.length; i += 4) list.add(new int[] {n[i], n[i + 1], n[i + 2], n[i + 3]});
		return list;
	}

	/** The order matters: the first one that holds a point gives it its name. Doors are x0, z0, x1, z1. */
	public static final List<Room> ROOMS = List.of(
			new Room("hall", false, -10, -38, 10, -20, doors(-1, -20, 1, -20)),
			new Room("engine", false, 26, -12, 46, 6, doors(26, -4, 26, -2, 35, 6, 37, 6)),
			new Room("smithy", false, 22, 17, 42, 33, doors(29, 17, 31, 17, 22, 24, 22, 26)),
			new Room("storage", false, 20, -38, 36, -24, doors(26, -24, 28, -24, 20, -32, 20, -30)),
			new Room("tower", false, 14, -18, 22, -10, doors()),
			new Room("bakery", false, -20, 12, -11, 21, doors()),
			new Room("library", false, -32, 14, -23, 25, doors()),
			new Room("weaver", false, -46, 10, -37, 19, doors()),
			new Room("clinic", false, -45, 26, -35, 36, doors()),
			new Room("chapel", false, -52, -9, -40, 3, doors(-40, -4, -40, -2)),
			new Room("barn", false, -36, -42, -24, -30, doors(-31, -30, -29, -30)),
			new Room("farm", false, -52, -42, -22, -12, doors()),
			new Room("lake", false, -21, 26, 13, 47, doors()),
			new Room("range", false, 38, -40, 52, -16, doors()),
			new Room("cavern", true, -8, -18, 24, 14, doors()),
			new Room("iron", true, -13, -44, 21, -23, doors()),
			new Room("station", true, 24, 5, 46, 23, doors()),
			new Room("grotto", true, -47, -20, -22, 5, doors()),
			new Room("pumps", true, -13, 16, 10, 37, doors()),
			new Room("tunnels", true, -96, -96, 95, 95, doors()),
			new Room("plaza", false, -13, -14, 13, 12, doors()),
			new Room("streets", false, -96, -96, 95, 95, doors()));

	/** Where moles slip into the ground: x, height, z. Each row is a network of its own. */
	public static final int[][][] HOLES = {
			{{-44, 0, -10}, {-22, 0, -27}, {-26, DEEP, -13}},
			{{13, 0, -22}, {38, 0, -20}, {18, DEEP, -34}, {24, 0, -7}},
			{{44, 0, 20}, {17, 0, 26}, {38, DEEP, 20}, {4, DEEP, 31}},
			{{-34, 0, 22}, {-9, 0, 23}, {-48, 0, 22}, {-3, DEEP, 4}}};

	/** The crossing point of the four networks lies nowhere: whoever wants to change has to walk. */
	public static int[] hole(int net, int index) {
		return HOLES[net][index];
	}

	// ---- places of work

	/** The railway to ride on, piece by piece in the direction of travel. */
	public static final int[][] LOOP = loop(new int[][] {{8, -5}, {8, -29}, {-30, -29}, {-30, -5}});

	private static int[][] loop(int[][] corners) {
		List<int[]> all = new java.util.ArrayList<>();
		for (int i = 0; i < corners.length; i++) {
			int[] a = corners[i], b = corners[(i + 1) % corners.length];
			int dx = Integer.signum(b[0] - a[0]), dz = Integer.signum(b[1] - a[1]);
			for (int x = a[0], z = a[1]; x != b[0] || z != b[1]; x += dx, z += dz) all.add(new int[] {x, z});
		}
		return all.toArray(int[][]::new);
	}

	public static final int[] BELL = {0, 1, 0}, TABLE = {0, 0, -28};
	public static final int[] SMELTER = {40, 1, 30}, BOILER = {41, 1, -3}, BREWER = {-37, 1, 34}, POST = {-24, 1, 16}, CRATES = {33, 0, -36};
	/** Where a crate can be wanted. */
	public static final int[][] DROPS = {{24, 0, 31}, {-26, 0, -40}, {-42, 0, 1}};
	/** Holes in the pipes along the north wall of the engine house. */
	public static final int[][] PIPES = {{31, 1, -10}, {36, 3, -10}, {41, 1, -10}};
	/** Redstone from the source to the lamp on the floor of the engine house. */
	public static final int[] FUSE_FROM = {29, 0, 3}, FUSE_TO = {29, 0, -4};
	/** Five switches of the lights, on the south wall of the engine house. */
	public static final int[][] SWITCHES = {{39, 1, 5}, {40, 1, 5}, {41, 1, 5}, {42, 1, 5}, {43, 1, 5}};
	public static final int[][] VALVES = {{-10, DEEP + 1, 26}, {-2, DEEP + 1, 34}, {6, DEEP + 1, 26}};
	/** Emergency valves against too much pressure. */
	public static final int[][] RELIEF = {{33, 1, -11}, {23, 1, 29}};
	/** Fans against gas. */
	public static final int[][] FANS = {{-34, DEEP + 1, -19}, {19, 1, -10}};
	public static final int[] RADIO = {-30, 1, 15};
	public static final int[][] CANDLES = {{-49, 1, -6}, {-49, 1, -4}, {-49, 1, -2}, {-49, 1, 0}, {-47, 1, -7}};
	public static final int[][] TARGETS = {{42, 2, -37}, {45, 4, -37}, {48, 2, -37}};
	public static final int[][] MAILBOXES = {{-10, 1, 18}, {-41, 1, 20}, {-34, 1, 31}, {-39, 1, 0}};
	public static final int[][] DIGS = {{-40, DEEP - 1, -10}, {-37, DEEP - 1, -4}, {-31, DEEP - 1, -2}, {-41, DEEP - 1, -5}};
	/** Track in the station: along x at one z. */
	public static final int RAIL_Z = 14, RAIL_FROM = 27, RAIL_TO = 42;
	public static final int[] RAIL_GAPS = {32, 35, 38};
	public static final int[] RAIL_LEVER = {27, DEEP + 1, 16};
	public static final int[] FIELD = {-47, -27, -29, -15};
	public static final int[] PEN = {-50, -40, -39, -31};
	/** Where the last ones alive get out: the cage under the winding tower. */
	public static final int[] CAGE = {18, 0, -14};
	/** Two walls that swing open for everybody who knows the book. */
	public static final int[] BOOK_LIBRARY = {-27, 1, 17}, BOOK_HALL = {4, 1, -36};
	public static final int[][][] SECRET = {{{-29, 0, 18}, {-28, 1, 18}}, {{5, 0, -35}, {5, 1, -34}}};
	/** Tunnels that may come down. */
	public static final int[][] CAVE_INS = {{8, -20}, {24, 9}, {-16, -4}, {1, 14}};

	private Town() {
	}

	public static BlockPos pos(int x, int y, int z) {
		return ORIGIN.offset(x, y, z);
	}

	public static BlockPos pos(int[] at) {
		return pos(at[0], at[1], at[2]);
	}

	/** Middle of a block, at its bottom. */
	public static Vec3 vec(double x, double y, double z) {
		return new Vec3(ORIGIN.getX() + 0.5 + x, ORIGIN.getY() + y, ORIGIN.getZ() + 0.5 + z);
	}

	public static Vec3 vec(int[] at) {
		return vec(at[0], at[1], at[2]);
	}

	/** The other way round: where something is, in the numbers of the town. */
	public static Vec3 local(Vec3 at) {
		return at.subtract(ORIGIN.getX() + 0.5, ORIGIN.getY(), ORIGIN.getZ() + 0.5);
	}

	public static boolean inside(Vec3 at) {
		return at.z < ORIGIN.getZ() + 1500 && at.z > ORIGIN.getZ() - 1500;
	}

	public static boolean inSky(Vec3 at) {
		return inside(at) && at.y > ORIGIN.getY() + SKY - 6;
	}

	public static Room room(Vec3 at) {
		Vec3 p = at.subtract(ORIGIN.getX(), ORIGIN.getY(), ORIGIN.getZ());
		for (Room room : ROOMS) if (room.holds(p.x, p.y, p.z)) return room;
		return ROOMS.getLast();
	}

	public static Room room(String id) {
		return ROOMS.stream().filter(r -> r.id().equals(id)).findFirst().orElse(null);
	}

	/** Seat at the round table, looking at its middle. */
	public static Vec3 seat(int index, int count) {
		double a = Math.PI * 2 * index / Math.max(1, count);
		return vec(TABLE[0] + Math.sin(a) * 6, 0, TABLE[2] + Math.cos(a) * 6);
	}

	public static float seatYaw(int index, int count) {
		return (float) Math.toDegrees(-Math.PI * 2 * index / Math.max(1, count)) + 180;
	}
}
