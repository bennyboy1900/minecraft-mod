package dev.lockout.mole;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** Knows every place in the town where somebody can stand, and the way from one to another. */
final class Nav {
	private static final int LOW = -20, HIGH = 10, SIDE = Canvas.REACH * 2, TALL = HIGH - LOW;
	/** Height of the feet above the bottom of the cell in sixteenths, or -1 where nobody can stand. */
	private final byte[] floor = new byte[SIDE * SIDE * TALL];
	private static final int[][] WAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

	Nav(Canvas canvas) {
		Map<BlockState, Byte> tops = new IdentityHashMap<>();
		Arrays.fill(floor, (byte) -1);
		for (int z = -Canvas.REACH; z < Canvas.REACH; z++) for (int x = -Canvas.REACH; x < Canvas.REACH; x++) for (int y = LOW; y < HIGH; y++) {
			int here = top(tops, canvas.get(x, y, z)), below = top(tops, canvas.get(x, y - 1, z));
			int feet = here > 0 && here <= 9 ? here : here == 0 && below == 16 ? 0 : -1;
			if (feet < 0 || top(tops, canvas.get(x, y + 1, z)) != 0 || feet > 3 && top(tops, canvas.get(x, y + 2, z)) != 0) continue;
			floor[index(x, y, z)] = (byte) feet;
		}
		flood();
	}

	/** Forgets the tops of cupboards and everything else nobody gets to from the street. */
	private void flood() {
		boolean[] seen = new boolean[floor.length];
		java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
		open.add(new int[] {0, 0, 7});
		seen[index(0, 0, 7)] = true;
		while (!open.isEmpty()) {
			int[] at = open.poll();
			for (int i = 0; i < 4; i++) {
				int x = at[0] + WAYS[i][0], z = at[2] + WAYS[i][1], y = step(at[0], at[1], at[2], WAYS[i][0], WAYS[i][1]);
				if (y == Integer.MIN_VALUE || seen[index(x, y, z)]) continue;
				// Only where there is also a way back.
				if (step(x, y, z, -WAYS[i][0], -WAYS[i][1]) != at[1]) continue;
				seen[index(x, y, z)] = true;
				open.add(new int[] {x, y, z});
			}
		}
		for (int i = 0; i < floor.length; i++) if (!seen[i]) floor[i] = -1;
	}

	/** How high a block is to walk on, 0 for none; 99 stands for whatever is no floor and in the way, such as fences and fire. */
	private static int top(Map<BlockState, Byte> known, BlockState state) {
		return known.computeIfAbsent(state, s -> {
			if (s.isAir()) return (byte) 0;
			if (!s.getFluidState().isEmpty() || s.getLightEmission() > 0 && s.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock || s.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || s.is(net.minecraft.world.level.block.Blocks.IRON_TRAPDOOR)) return (byte) 99;
			var shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			if (shape.isEmpty()) return (byte) 0;
			// The lower half of stairs counts, so that a flight of them goes up in steps of half a block.
			double high = shape.max(Direction.Axis.Y);
			if (s.getBlock() instanceof net.minecraft.world.level.block.StairBlock) high = 1;
			else if (shape.max(Direction.Axis.X) - shape.min(Direction.Axis.X) < 0.9 || shape.max(Direction.Axis.Z) - shape.min(Direction.Axis.Z) < 0.9) return (byte) 99;
			return (byte) (high > 1 ? 99 : Math.max(1, Math.round(high * 16)));
		});
	}

	private static int index(int x, int y, int z) {
		return ((y - LOW) * SIDE + z + Canvas.REACH) * SIDE + x + Canvas.REACH;
	}

	private int feet(int x, int y, int z) {
		return x < -Canvas.REACH || x >= Canvas.REACH || z < -Canvas.REACH || z >= Canvas.REACH || y < LOW || y >= HIGH ? -1 : floor[index(x, y, z)];
	}

	boolean stands(int x, int y, int z) {
		return feet(x, y, z) >= 0;
	}

	/** The place to stand that is nearest to a point, or null. */
	int[] near(double x, double y, double z, int reach) {
		int cx = (int) Math.floor(x + 0.5), cy = (int) Math.floor(y + 0.01), cz = (int) Math.floor(z + 0.5);
		int[] best = null;
		double least = 1e9;
		for (int dy = -3; dy <= 2; dy++) for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
			if (!stands(cx + dx, cy + dy, cz + dz)) continue;
			double far = Math.hypot(cx + dx - x, cz + dz - z) + Math.abs(dy) * 1.6;
			if (far < least) {
				least = far;
				best = new int[] {cx + dx, cy + dy, cz + dz};
			}
		}
		return best;
	}

	/** Heights of the cell above, here or below that can be stepped onto, or a value that is far out of range. */
	private int step(int x, int y, int z, int dx, int dz) {
		int from = y * 16 + feet(x, y, z);
		for (int k = 1; k >= -3; k--) {
			int feet = feet(x + dx, y + k, z + dz);
			if (feet < 0) continue;
			int rise = (y + k) * 16 + feet - from;
			if (rise <= 17 && rise >= -48) return y + k;
			return Integer.MIN_VALUE;
		}
		return Integer.MIN_VALUE;
	}

	private record Node(int at, int cost) {
	}

	/** Places to walk along, in the numbers of the town, or null when there is no way. */
	List<Vec3> path(int[] from, int[] to) {
		if (from == null || to == null) return null;
		int start = index(from[0], from[1], from[2]), goal = index(to[0], to[1], to[2]);
		if (floor[start] < 0 || floor[goal] < 0) return null;
		int[] cost = new int[floor.length], back = new int[floor.length];
		Arrays.fill(cost, Integer.MAX_VALUE);
		cost[start] = 0;
		back[start] = -1;
		PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Integer.compare(a.cost, b.cost));
		open.add(new Node(start, 0));
		while (!open.isEmpty()) {
			Node node = open.poll();
			if (node.at == goal) return walk(back, goal);
			int x = node.at % SIDE - Canvas.REACH, z = node.at / SIDE % SIDE - Canvas.REACH, y = node.at / SIDE / SIDE + LOW;
			int here = cost[node.at];
			for (int i = 0; i < WAYS.length; i++) {
				int dx = WAYS[i][0], dz = WAYS[i][1], ny = step(x, y, z, dx, dz);
				if (ny == Integer.MIN_VALUE) continue;
				if (i >= 4 && (ny != y || step(x, y, z, dx, 0) != y || step(x, y, z, 0, dz) != y)) continue;
				int next = index(x + dx, ny, z + dz);
				// Keeps a little away from walls, that looks more like somebody who knows the way.
				int price = here + (i < 4 ? 10 : 14) + (ny != y ? 4 : 0) + (tight(x + dx, ny, z + dz) ? 5 : 0);
				if (price >= cost[next]) continue;
				cost[next] = price;
				back[next] = node.at;
				open.add(new Node(next, price + (int) (9.5 * Math.hypot(x + dx - to[0], z + dz - to[2]))));
			}
		}
		return null;
	}

	private boolean tight(int x, int y, int z) {
		for (int i = 0; i < 4; i++) if (step(x, y, z, WAYS[i][0], WAYS[i][1]) == Integer.MIN_VALUE) return true;
		return false;
	}

	private List<Vec3> walk(int[] back, int goal) {
		List<Vec3> way = new ArrayList<>();
		for (int at = goal; at >= 0; at = back[at]) {
			int x = at % SIDE - Canvas.REACH, z = at / SIDE % SIDE - Canvas.REACH, y = at / SIDE / SIDE + LOW;
			way.add(new Vec3(x, y + floor[at] / 16.0, z));
		}
		Collections.reverse(way);
		return way;
	}
}
