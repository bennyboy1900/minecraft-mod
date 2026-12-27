package dev.lockout.events;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * How a swarm gets somewhere. It crawls along floors, walls and ceilings, squeezes through every gap, builds bridges and
 * towers out of itself where there is nothing to hold on to, and may dig if it has to.
 */
final class NanoPath {
	private static final int LIMIT = 3600;
	private static final float SOLID = -1;

	/** @param steps blocks to pass, the first one is the start @param whole false if this only leads closer */
	record Way(List<BlockPos> steps, boolean whole) {
	}

	private final ServerLevel level;
	private final Predicate<BlockPos> dig;
	private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();
	private final long[] spots = new long[LIMIT * 8];
	private final float[] cost = new float[LIMIT * 8];
	private final int[] from = new int[LIMIT * 8];
	private final boolean[] done = new boolean[LIMIT * 8];
	private int count;
	private int[] heap = new int[1024];
	private float[] rank = new float[1024];
	private int size;
	private final BlockPos.MutableBlockPos side = new BlockPos.MutableBlockPos();

	private NanoPath(ServerLevel level, Predicate<BlockPos> dig) {
		this.level = level;
		this.dig = dig;
		known.defaultReturnValue(-1);
	}

	/** Whether something as small as a bot can be in this block. */
	static boolean open(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE)) return false;
		return state.is(BlockTags.LEAVES) || !state.isCollisionShapeFullBlock(level, pos) && !state.is(net.minecraft.world.level.block.Blocks.LAVA_CAULDRON);
	}

	/** Something to hold on to next to this block. */
	static boolean held(ServerLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos side = new BlockPos.MutableBlockPos();
		if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return true;
		for (Direction d : Direction.values()) {
			side.setWithOffset(pos, d);
			if (!level.getBlockState(side).getCollisionShape(level, side).isEmpty()) return true;
		}
		return false;
	}

	/** @param near how many blocks before the target is close enough, 1 for its neighbours */
	static Way find(ServerLevel level, BlockPos start, BlockPos target, double near, Predicate<BlockPos> dig) {
		return new NanoPath(level, dig).search(start, target, near);
	}

	private Way search(BlockPos start, BlockPos target, double near) {
		int best = add(start.asLong(), 0, -1, start, target);
		double closest = Math.sqrt(start.distSqr(target)), first = closest;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), to = new BlockPos.MutableBlockPos();
		int seen = 0;
		while (size > 0 && seen++ < LIMIT) {
			int n = poll();
			if (done[n]) continue;
			done[n] = true;
			at.set(spots[n]);
			double far = Math.sqrt(at.distSqr(target));
			if (far < closest) {
				closest = far;
				best = n;
			}
			if (far <= near + 0.01) return new Way(back(n), true);
			for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
				int axes = Math.abs(x) + Math.abs(y) + Math.abs(z);
				if (axes == 0 || axes == 3) continue;
				to.set(at.getX() + x, at.getY() + y, at.getZ() + z);
				if (count >= spots.length - 1) break;
				// Around a corner only if one of the two ways around it is free.
				if (axes == 2 && !corner(at, x, y, z)) continue;
				float step = price(to, axes == 1);
				if (step < 0) continue;
				step *= axes == 1 ? 1 : 1.42F;
				long key = to.asLong();
				int old = known.get(key);
				float total = cost[n] + step;
				if (old >= 0) {
					if (done[old] || cost[old] <= total) continue;
					cost[old] = total;
					from[old] = n;
					push(old, total + guess(to, target));
				} else add(key, total, n, to, target);
			}
		}
		return closest < first - 1.5 ? new Way(back(best), false) : null;
	}

	private boolean corner(BlockPos at, int x, int y, int z) {
		boolean one = open(level, side.set(at.getX() + x, at.getY() + (x == 0 ? y : 0), at.getZ()));
		return one || open(level, side.set(at.getX(), at.getY() + (x == 0 ? 0 : y), at.getZ() + z));
	}

	private float price(BlockPos pos, boolean straight) {
		if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) return SOLID;
		if (!open(level, pos)) return straight && dig.test(pos) ? 5 : SOLID;
		if (!level.getFluidState(pos).isEmpty()) return 1.6F;
		return held(level, pos) ? 1 : 2.6F;
	}

	private static float guess(BlockPos a, BlockPos b) {
		return (float) Math.sqrt(a.distSqr(b)) * 1.15F;
	}

	private int add(long key, float total, int parent, BlockPos pos, BlockPos target) {
		int n = count++;
		spots[n] = key;
		cost[n] = total;
		from[n] = parent;
		known.put(key, n);
		push(n, total + guess(pos, target));
		return n;
	}

	private List<BlockPos> back(int n) {
		List<BlockPos> list = new ArrayList<>();
		for (; n >= 0; n = from[n]) list.add(BlockPos.of(spots[n]));
		Collections.reverse(list);
		return list;
	}

	private void push(int n, float r) {
		if (size == heap.length) {
			heap = java.util.Arrays.copyOf(heap, size * 2);
			rank = java.util.Arrays.copyOf(rank, size * 2);
		}
		int i = size++;
		while (i > 0) {
			int up = (i - 1) / 2;
			if (rank[up] <= r) break;
			heap[i] = heap[up];
			rank[i] = rank[up];
			i = up;
		}
		heap[i] = n;
		rank[i] = r;
	}

	private int poll() {
		int top = heap[0], n = heap[--size];
		float r = rank[size];
		int i = 0;
		while (true) {
			int c = i * 2 + 1;
			if (c >= size) break;
			if (c + 1 < size && rank[c + 1] < rank[c]) c++;
			if (rank[c] >= r) break;
			heap[i] = heap[c];
			rank[i] = rank[c];
			i = c;
		}
		heap[i] = n;
		rank[i] = r;
		return top;
	}
}
