package dev.lockout.events;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * How a swarm gets somewhere. It rolls over floors, crawls along walls and ceilings, squeezes through every gap, pours down
 * cliffs, builds bridges and towers out of itself where there is nothing to hold on to, and may dig if it has to. It looks at
 * several goals at once and takes the one that is really the quickest to reach. Long ways are thought through over a few ticks.
 */
final class NanoPath {
	private static final int LIMIT = 14000;

	/** What a block is to somebody that small. */
	static final byte SOLID = 1, FLOOR = 2, WALL = 3, ROOF = 4, AIR = 5, WATER = 6, LEAVES = 7;

	/** @param near how many blocks before it is close enough, 1 for the neighbours @param extra what speaks against it, in blocks of detour */
	record Goal(BlockPos pos, double near, double extra) {
	}

	/** @param steps blocks to pass, the first one is the start @param goal which one it leads to, -1 if it only leads closer */
	record Way(List<BlockPos> steps, int goal) {
	}

	private final ServerLevel level;
	private final List<Goal> goals;
	/** What it costs to dig through a block, less than 0 if that is not allowed. */
	private final Digger dig;
	private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();
	private final Long2ByteOpenHashMap kinds = new Long2ByteOpenHashMap();
	private long[] spots = new long[2048];
	private float[] cost = new float[2048];
	private int[] from = new int[2048];
	private boolean[] done = new boolean[2048];
	private int count;
	private int[] heap = new int[1024];
	private float[] rank = new float[1024];
	private int size;
	private int seen;
	/** The best goal so far, what it costs, and the place next to it. */
	private int won = -1, end = -1;
	private double price = 1e9;
	/** The place that is closest to any goal. */
	private int best;
	private double closest, first;
	private Way way;
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), to = new BlockPos.MutableBlockPos(), side = new BlockPos.MutableBlockPos();

	@FunctionalInterface
	interface Digger {
		Digger NEVER = pos -> -1;

		float price(BlockPos pos);

		static Digger of(ServerLevel level, Predicate<BlockPos> may, float dear) {
			return pos -> may.test(pos) ? (2.5F + Math.max(0, level.getBlockState(pos).getDestroySpeed(level, pos)) * 1.3F) * dear : -1;
		}
	}

	NanoPath(ServerLevel level, BlockPos start, List<Goal> goals, Digger dig) {
		this.level = level;
		this.goals = goals;
		this.dig = dig;
		known.defaultReturnValue(-1);
		best = add(start.asLong(), 0, -1, start);
		closest = first = away(start);
	}

	// ------------------------------------------------------------------ the world, seen from below

	/** Whether something as small as a bot can be in this block. */
	static boolean open(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE)) return false;
		return state.is(BlockTags.LEAVES) || !state.isCollisionShapeFullBlock(level, pos) && !state.is(Blocks.LAVA_CAULDRON);
	}

	private static boolean firm(ServerLevel level, BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	static byte kind(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!open(level, pos)) return SOLID;
		if (state.is(BlockTags.LEAVES)) return LEAVES;
		if (!state.getFluidState().isEmpty()) return WATER;
		BlockPos.MutableBlockPos side = new BlockPos.MutableBlockPos();
		if (firm(level, pos) || firm(level, side.setWithOffset(pos, Direction.DOWN))) return FLOOR;
		for (Direction d : Direction.Plane.HORIZONTAL) if (firm(level, side.setWithOffset(pos, d))) return WALL;
		return firm(level, side.setWithOffset(pos, Direction.UP)) ? ROOF : AIR;
	}

	/** Whether the swarm can go straight across the floor from here to there, without following the blocks. */
	static boolean straight(ServerLevel level, Vec3 a, BlockPos b) {
		BlockPos start = BlockPos.containing(a);
		if (start.getY() != b.getY()) return false;
		double dx = b.getX() + 0.5 - a.x, dz = b.getZ() + 0.5 - a.z, l = Math.sqrt(dx * dx + dz * dz);
		if (l < 0.01) return true;
		double sx = -dz / l * 0.32, sz = dx / l * 0.32;
		BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
		long last = Long.MIN_VALUE;
		for (int s = -1; s <= 1; s += 2) for (double d = 0; d <= l; d += 0.3) {
			cell.set(a.x + dx * d / l + sx * s, b.getY(), a.z + dz * d / l + sz * s);
			if (cell.asLong() == last) continue;
			last = cell.asLong();
			if (kind(level, cell) != FLOOR) return false;
		}
		return true;
	}

	private byte look(BlockPos pos) {
		long key = pos.asLong();
		byte k = kinds.get(key);
		if (k != 0) return k;
		k = !level.isInWorldBounds(pos) || !level.isLoaded(pos) ? SOLID : kind(level, pos);
		// Nobody walks along the edge of lava without need.
		if (k != SOLID) for (Direction d : Direction.values()) {
			side.setWithOffset(pos, d);
			if (level.isLoaded(side) && level.getFluidState(side).is(FluidTags.LAVA)) {
				k = (byte) -k;
				break;
			}
		}
		kinds.put(key, k);
		return k;
	}

	/** @param axes 1 straight, 2 around a corner @param down whether it goes down, up is less than 0 */
	private float price(BlockPos pos, int axes, int down) {
		byte k = look(pos);
		float hot = k < 0 ? 4 : 0;
		float step = switch (Math.abs(k)) {
			case SOLID -> {
				float p = axes == 1 ? dig.price(pos) : -1;
				yield p < 0 ? -1 : 1 + p;
			}
			case FLOOR -> 1;
			case WALL -> down > 0 ? 1 : 1.25F;
			case ROOF -> 1.6F;
			case WATER -> 1.4F;
			case LEAVES -> 2;
			// Down is a waterfall, along is a bridge, up is a tower.
			default -> down > 0 ? axes == 1 ? 1 : 2.3F : down < 0 ? 3.4F : 2.3F;
		};
		return step < 0 ? -1 : (step + hot) * (axes == 1 ? 1 : 1.42F);
	}

	// ------------------------------------------------------------------ search

	/** Blocks to the closest goal. */
	private double away(BlockPos pos) {
		double d = 1e9;
		for (Goal g : goals) d = Math.min(d, Math.sqrt(pos.distSqr(g.pos)));
		return d;
	}

	/** What it will cost at least from here on. */
	private float guess(BlockPos pos) {
		double d = 1e9;
		for (Goal g : goals) d = Math.min(d, Math.max(0, Math.sqrt(pos.distSqr(g.pos)) - g.near) + g.extra);
		return (float) d * 1.2F;
	}

	/** Goes on thinking for this many blocks. @return whether it has made up its mind */
	boolean think(int blocks) {
		while (blocks-- > 0) {
			if (size == 0 || seen++ >= LIMIT || rank[0] >= price) {
				way = won >= 0 ? new Way(back(end), won) : closest < first - 1.5 ? new Way(back(best), -1) : null;
				return true;
			}
			int n = poll();
			if (done[n]) continue;
			done[n] = true;
			at.set(spots[n]);
			for (int i = 0; i < goals.size(); i++) {
				Goal g = goals.get(i);
				if (cost[n] + g.extra >= price || at.distSqr(g.pos) > g.near * g.near + 0.01) continue;
				price = cost[n] + g.extra;
				won = i;
				end = n;
			}
			double far = away(at);
			if (far < closest) {
				closest = far;
				best = n;
			}
			for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
				int axes = Math.abs(x) + Math.abs(y) + Math.abs(z);
				if (axes == 0 || axes == 3) continue;
				to.set(at.getX() + x, at.getY() + y, at.getZ() + z);
				long key = to.asLong();
				int old = known.get(key);
				if (old >= 0 && done[old]) continue;
				// Around a corner only if one of the two ways around it is free.
				if (axes == 2 && !corner(x, y, z)) continue;
				float step = price(to, axes, -y);
				if (step < 0) continue;
				float total = cost[n] + step;
				if (old < 0) add(key, total, n, to);
				else if (total < cost[old]) {
					cost[old] = total;
					from[old] = n;
					push(old, total + guess(to));
				}
			}
		}
		return false;
	}

	/** Null if there is none. */
	Way way() {
		return way;
	}

	private final BlockPos.MutableBlockPos edge = new BlockPos.MutableBlockPos();

	private boolean corner(int x, int y, int z) {
		return Math.abs(look(edge.set(at.getX() + x, at.getY() + (x == 0 ? y : 0), at.getZ()))) != SOLID
				|| Math.abs(look(edge.set(at.getX(), at.getY() + (x == 0 ? 0 : y), at.getZ() + z))) != SOLID;
	}

	private int add(long key, float total, int parent, BlockPos pos) {
		if (count == spots.length) {
			spots = Arrays.copyOf(spots, count * 2);
			cost = Arrays.copyOf(cost, count * 2);
			from = Arrays.copyOf(from, count * 2);
			done = Arrays.copyOf(done, count * 2);
		}
		int n = count++;
		spots[n] = key;
		cost[n] = total;
		from[n] = parent;
		known.put(key, n);
		push(n, total + guess(pos));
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
			heap = Arrays.copyOf(heap, size * 2);
			rank = Arrays.copyOf(rank, size * 2);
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
