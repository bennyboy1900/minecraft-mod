package dev.kilabor.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.EmptyBlockGetter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * The sense of direction of a bot in a real world: a rough way from here to there, with digging and building where it
 * is needed. How the bot moves its legs along the way is up to its network.
 */
final class Path {
	/** One block further. First everything in {@code dig} has to go, then something has to be put at {@code place}. */
	record Step(BlockPos pos, List<BlockPos> dig, BlockPos place) {
		boolean plain() {
			return dig.isEmpty() && place == null;
		}
	}

	private static final class Node {
		final BlockPos pos;
		Node from;
		double cost = Double.MAX_VALUE, rank;
		List<BlockPos> dig = List.of();
		BlockPos place;
		boolean closed;

		Node(BlockPos pos) {
			this.pos = pos;
		}
	}

	private record Open(Node node, double rank) {
	}

	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	private final McGrid grid;
	private final int pick;
	private int blocks;
	final List<Step> steps = new ArrayList<>();
	/** Whether the way leads all the way there. */
	boolean complete;

	Path(McGrid grid, int pick, int blocks) {
		this.grid = grid;
		this.pick = pick;
		this.blocks = blocks;
	}

	static float hardness(BlockState s) {
		return s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	private boolean open(int x, int y, int z) {
		byte b = grid.get(x, y, z);
		return b == dev.kilabor.sim.Grid.AIR || b == dev.kilabor.sim.Grid.WATER || grid.top(x, y, z) < 0.2F && b != dev.kilabor.sim.Grid.LAVA;
	}

	/** Adds what digging away this block costs, or returns -1 if that is impossible or a bad idea. */
	private double dig(int x, int y, int z, List<BlockPos> list) {
		if (open(x, y, z)) return 0;
		BlockState s = grid.state(x, y, z);
		float h = hardness(s);
		if (h < 0 || h > 30 || grid.get(x, y, z) == dev.kilabor.sim.Grid.LAVA || lava(x, y, z)) return -1;
		if (s.requiresCorrectToolForDrops() && pick == 0 && h > 2.5F) return -1;
		list.add(new BlockPos(x, y, z));
		return 1.5 + h * (s.requiresCorrectToolForDrops() ? pick == 0 ? 9 : 3.0 / pick : 3);
	}

	private boolean lava(int x, int y, int z) {
		return grid.get(x, y + 1, z) == dev.kilabor.sim.Grid.LAVA || grid.get(x + 1, y, z) == dev.kilabor.sim.Grid.LAVA || grid.get(x - 1, y, z) == dev.kilabor.sim.Grid.LAVA
				|| grid.get(x, y, z + 1) == dev.kilabor.sim.Grid.LAVA || grid.get(x, y, z - 1) == dev.kilabor.sim.Grid.LAVA;
	}

	private boolean stand(int x, int y, int z) {
		float t = grid.top(x, y - 1, z);
		return t > 0.4F && t <= 1 || grid.get(x, y, z) == dev.kilabor.sim.Grid.WATER;
	}

	/** @param guess lower bound of the way that is left, in blocks */
	void find(BlockPos start, Predicate<BlockPos> goal, ToDoubleFunction<BlockPos> guess, int most) {
		Map<Long, Node> all = new HashMap<>();
		PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.rank, b.rank));
		Node first = new Node(start);
		first.cost = 0;
		all.put(start.asLong(), first);
		open.add(new Open(first, 0));
		Node best = first;
		double near = guess.applyAsDouble(start);
		int n = 0;
		while (!open.isEmpty() && n++ < most) {
			Node node = open.poll().node;
			if (node.closed) continue;
			node.closed = true;
			if (goal.test(node.pos)) {
				best = node;
				complete = true;
				break;
			}
			double left = guess.applyAsDouble(node.pos);
			if (left < near) {
				near = left;
				best = node;
			}
			expand(node, all, open, guess);
		}
		for (Node k = best; k.from != null; k = k.from) steps.add(new Step(k.pos, k.dig, k.place));
		Collections.reverse(steps);
		if (!complete && steps.size() > 40) steps.subList(40, steps.size()).clear();
	}

	private void offer(Node from, int x, int y, int z, double cost, List<BlockPos> dig, BlockPos place, Map<Long, Node> all, PriorityQueue<Open> open, ToDoubleFunction<BlockPos> guess) {
		BlockPos pos = new BlockPos(x, y, z);
		Node n = all.computeIfAbsent(pos.asLong(), k -> new Node(pos));
		double c = from.cost + cost;
		if (n.closed || c >= n.cost) return;
		n.cost = c;
		n.from = from;
		n.dig = dig;
		n.place = place;
		open.add(new Open(n, c + guess.applyAsDouble(pos) * 1.15));
	}

	private void expand(Node node, Map<Long, Node> all, PriorityQueue<Open> open, ToDoubleFunction<BlockPos> guess) {
		int x = node.pos.getX(), y = node.pos.getY(), z = node.pos.getZ();
		boolean wet = grid.get(x, y, z) == dev.kilabor.sim.Grid.WATER;
		for (int[] s : SIDES) {
			int nx = x + s[0], nz = z + s[1];
			// Straight ahead.
			List<BlockPos> dig = new ArrayList<>(2);
			double a = dig(nx, y + 1, nz, dig), b = dig(nx, y, nz, dig);
			if (a >= 0 && b >= 0) {
				if (stand(nx, y, nz)) offer(node, nx, y, nz, 1 + a + b + (wet ? 1.5 : 0), dig, null, all, open, guess);
				else {
					// Down as far as it does not hurt.
					for (int d = 1; d <= 3; d++) {
						if (!open(nx, y - d, nz)) break;
						if (stand(nx, y - d, nz)) {
							offer(node, nx, y - d, nz, 1 + a + b + d * 0.5, dig, null, all, open, guess);
							break;
						}
					}
					if (blocks > 0 && grid.get(nx, y - 1, nz) != dev.kilabor.sim.Grid.LAVA | blocks > 8) offer(node, nx, y, nz, 4 + a + b, dig, new BlockPos(nx, y - 1, nz), all, open, guess);
				}
			}
			// One up.
			if (grid.top(nx, y, nz) > 0.2F) {
				List<BlockPos> up = new ArrayList<>(3);
				double c = dig(x, y + 2, z, up), d = dig(nx, y + 2, nz, up), e = dig(nx, y + 1, nz, up);
				if (c >= 0 && d >= 0 && e >= 0 && stand(nx, y + 1, nz)) offer(node, nx, y + 1, nz, 1.6 + c + d + e, up, null, all, open, guess);
			}
			// One down through the ground, like stairs.
			List<BlockPos> down = new ArrayList<>(3);
			double f = dig(nx, y + 1, nz, down), g = dig(nx, y, nz, down), h = dig(nx, y - 1, nz, down);
			if (f >= 0 && g >= 0 && h > 0 && stand(nx, y - 1, nz)) offer(node, nx, y - 1, nz, 1.5 + f + g + h, down, null, all, open, guess);
		}
		// Nobody can build or jump up from the surface of water, only climb out at the side.
		if (wet ? grid.get(x, y + 1, z) == dev.kilabor.sim.Grid.WATER : blocks > 0) {
			List<BlockPos> up = new ArrayList<>(1);
			double c = dig(x, y + 2, z, up);
			if (c >= 0) offer(node, x, y + 1, z, (wet ? 1.5 : 4) + c, up, wet ? null : node.pos, all, open, guess);
		}
	}
}
