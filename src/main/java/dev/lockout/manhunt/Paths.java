package dev.lockout.manhunt;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * Knows every spot of a battlefield where somebody can stand, and the way from one to the other: through the gate and
 * over the bridge, not through the wall and the river. The map is looked over again bit by bit, so new walls count.
 */
final class Paths {
	/** Ways that may be looked for in one tick. More of them wait. */
	private static final int MOST = 4, SPREAD = 26000;
	private final Field field;
	private final int r, w;
	/** Block that carries whoever stands there, or 0. */
	private final short[] floor;
	private final byte[] cost;
	private final boolean[] wet;
	private final int[] g, from, seen;
	private final long[] heap;
	/** What the ground was made of in a place built by hand, a few blocks deep, or null. */
	private final BlockState[][] land;
	private static final int DEEP = 8;
	private int stamp, size, next, left;

	/** A way, and how far somebody is on it. */
	static final class Way {
		int[] cells = {};
		int at;
		Vec3 to;
		int since = -9999;
		/** Whether it ends where it was supposed to. */
		boolean whole;
	}

	Paths(Field field) {
		this.field = field;
		r = field.reach;
		w = r * 2 + 1;
		floor = new short[w * w];
		cost = new byte[w * w];
		wet = new boolean[w * w];
		g = new int[w * w];
		from = new int[w * w];
		seen = new int[w * w];
		heap = new long[w * w * 2];
		for (int i = 0; i < floor.length; i++) look(i);
		for (int i = 0; i < floor.length; i++) hug(i);
		land = field.fort == null ? null : new BlockState[w * w][];
		if (land != null) for (int i = 0; i < land.length; i++) if (field.walk[i] > 0) {
			land[i] = new BlockState[DEEP];
			for (int k = 0; k < DEEP; k++) land[i][k] = field.level.getBlockState(under(i, k));
		}
	}

	private void look(int i) {
		int x = i / w - r, z = i % w - r;
		int hint = field.walk != null ? field.walk[i] : (int) field.ground(x, z).y - 1;
		floor[i] = 0;
		if (hint < 22) return;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		// Somebody may have built on it, or blown it up.
		for (int d : new int[]{0, 1, -1, -2, -3}) {
			int y = hint + d;
			if (!free(p, x, y + 1, z) || !free(p, x, y + 2, z)) continue;
			BlockState below = field.level.getBlockState(p.set(field.mid.getX() + x, y, field.mid.getZ() + z));
			boolean water = field.level.getFluidState(p).is(FluidTags.WATER);
			if (field.level.getFluidState(p).is(FluidTags.LAVA) || !water && below.getCollisionShape(field.level, p).isEmpty()) continue;
			if (below.is(net.minecraft.tags.BlockTags.CAMPFIRES) || below.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) return;
			// Whoever swims is on top of the water, not on the ground below.
			int top = y;
			while (top < y + 12 && field.level.getFluidState(p.set(field.mid.getX() + x, top + 1, field.mid.getZ() + z)).is(FluidTags.WATER)) top++;
			floor[i] = (short) top;
			wet[i] = water || top > y || !field.level.getFluidState(p.set(field.mid.getX() + x, y + 1, field.mid.getZ() + z)).isEmpty();
			return;
		}
	}

	private BlockPos under(int i, int k) {
		return new BlockPos(field.mid.getX() + i / w - r, field.walk[i] - k, field.mid.getZ() + i % w - r);
	}

	/** Holes fill up again from below, or after ten minutes there would be nothing but craters and no road left. */
	private void heal(int i) {
		if (land == null || land[i] == null) return;
		int done = 0;
		for (int k = DEEP - 1; k >= 0 && done < 2; k--) {
			BlockState was = land[i][k];
			// What has been dug for in the quarries stays gone.
			if (was.isAir() || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(was.getBlock()).getPath().endsWith("_ore")) continue;
			BlockPos p = under(i, k);
			BlockState is = field.level.getBlockState(p);
			if (is == was || !is.getCollisionShape(field.level, p).isEmpty() || is.getBlock() == was.getBlock()) continue;
			if (!field.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(p)).isEmpty()) return;
			field.level.setBlock(p, was, 2 | 16);
			done++;
		}
	}

	private boolean free(BlockPos.MutableBlockPos p, int x, int y, int z) {
		p.set(field.mid.getX() + x, y, field.mid.getZ() + z);
		BlockState s = field.level.getBlockState(p);
		return s.isAir() || s.getCollisionShape(field.level, p).isEmpty() && !field.level.getFluidState(p).is(FluidTags.LAVA) && !s.is(net.minecraft.world.level.block.Blocks.COBWEB) && !s.is(net.minecraft.tags.BlockTags.FIRE);
	}

	/** Nobody walks along a wall or an edge when there is room beside it. */
	private void hug(int i) {
		int x = i / w, z = i % w, more = wet[i] ? 34 : 0;
		if (floor[i] > 0) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			int o = (x + dx) * w + z + dz;
			if (x + dx < 0 || z + dz < 0 || x + dx >= w || z + dz >= w || floor[o] == 0 || Math.abs(floor[o] - floor[i]) > 2) more += 2;
		}
		cost[i] = (byte) Math.min(more, 60);
	}

	/** How high the ground is, a letter for every spot, for the report of a test. */
	String draw(int x0, int z0, int x1, int z1) {
		StringBuilder b = new StringBuilder();
		for (int z = z0; z <= z1; z++) {
			for (int x = x0; x <= x1; x++) {
				int i = (x + r) * w + z + r;
				b.append(floor[i] == 0 ? '#' : wet[i] ? '~' : (char) ('a' + Math.clamp(floor[i] - 110, 0, 25)));
			}
			b.append('\n');
		}
		return b.toString();
	}

	void tick() {
		left = MOST;
		for (int k = 0; k < 260; k++) {
			next = (next + 1) % floor.length;
			heal(next);
			if (field.walk == null || field.walk[next] > 0) look(next);
			hug(next);
		}
	}

	private int cell(double x, double z) {
		int cx = (int) Math.floor(x) - field.mid.getX() + r, cz = (int) Math.floor(z) - field.mid.getZ() + r;
		return cx < 0 || cz < 0 || cx >= w || cz >= w ? -1 : cx * w + cz;
	}

	Vec3 spot(int i) {
		return new Vec3(i / w - r + field.mid.getX() + 0.5, floor[i] + 1, i % w - r + field.mid.getZ() + 0.5);
	}

	/** The closest spot to that one where somebody can stand, or -1. */
	private int near(Vec3 at, int far) {
		int c = cell(at.x, at.z), best = -1;
		if (c < 0) return -1;
		double least = 1e9;
		for (int dx = -far; dx <= far; dx++) for (int dz = -far; dz <= far; dz++) {
			int x = c / w + dx, z = c % w + dz;
			if (x < 0 || z < 0 || x >= w || z >= w || floor[x * w + z] == 0) continue;
			double d = dx * dx + dz * dz + Math.abs(floor[x * w + z] + 1 - at.y) * 2.5;
			if (d >= least) continue;
			least = d;
			best = x * w + z;
		}
		return best;
	}

	/** That spot, or the closest one where feet fit, or null. */
	Vec3 stand(Vec3 at, int far) {
		int i = near(at, far);
		return i < 0 || Math.abs(floor[i] + 1 - at.y) > 5 ? null : spot(i);
	}

	private boolean step(int a, int b) {
		return floor[b] > 0 && floor[b] - floor[a] <= 1 && floor[a] - floor[b] <= 3;
	}

	/** Whether somebody can simply run there. */
	boolean straight(Vec3 a, Vec3 b) {
		int last = cell(a.x, a.z);
		if (last < 0 || floor[last] == 0 || Math.abs(floor[last] + 1 - a.y) > 1.6) return false;
		double dx = b.x - a.x, dz = b.z - a.z, far = Math.sqrt(dx * dx + dz * dz);
		int n = (int) (far * 2.5) + 1;
		double sx = far < 0.01 ? 0 : -dz / far * 0.32, sz = far < 0.01 ? 0 : dx / far * 0.32;
		for (int k = 1; k <= n; k++) {
			double x = a.x + dx * k / n, z = a.z + dz * k / n;
			int c = cell(x, z);
			if (c < 0 || c != last && !step(last, c) || wet[c] && !wet[last]) return false;
			// Shoulders have to fit as well.
			for (int m = -1; m < 2; m += 2) {
				int o = cell(x + sx * m, z + sz * m);
				if (o < 0 || floor[o] == 0 || floor[o] - floor[c] > 1) return false;
			}
			last = c;
		}
		return Math.abs(floor[last] + 1 - b.y) < 2.5;
	}

	/** Looks for a way. @return false when there was no time for it */
	boolean find(Way way, Vec3 a, Vec3 b, int now) {
		if (left <= 0) return false;
		left--;
		way.to = b;
		way.since = now;
		way.at = 0;
		way.cells = new int[0];
		way.whole = false;
		int start = near(a, 2), end = near(b, 4);
		if (start < 0) return true;
		int ex = end < 0 ? Math.clamp((int) Math.floor(b.x) - field.mid.getX() + r, 0, w - 1) : end / w, ez = end < 0 ? Math.clamp((int) Math.floor(b.z) - field.mid.getZ() + r, 0, w - 1) : end % w;
		stamp++;
		size = 0;
		g[start] = 0;
		from[start] = -1;
		seen[start] = stamp;
		push(guess(start, ex, ez), start);
		int best = start, least = guess(start, ex, ez), done = 0;
		while (size > 0 && done++ < SPREAD) {
			long top = pop();
			int c = (int) top, f = (int) (top >>> 32), h = guess(c, ex, ez);
			if (f > g[c] + h) continue;
			if (h < least) {
				least = h;
				best = c;
			}
			if (c == end) break;
			int x = c / w, z = c % w;
			for (int k = 0; k < 8; k++) {
				int dx = DX[k], dz = DZ[k];
				if (x + dx < 0 || z + dz < 0 || x + dx >= w || z + dz >= w) continue;
				int o = (x + dx) * w + z + dz;
				if (!step(c, o)) continue;
				if (k > 3 && (!step(c, x * w + z + dz) || !step(c, (x + dx) * w + z))) continue;
				int much = g[c] + (k > 3 ? 14 : 10) + cost[o] + Math.abs(floor[o] - floor[c]) * 4;
				if (seen[o] == stamp && g[o] <= much) continue;
				seen[o] = stamp;
				g[o] = much;
				from[o] = c;
				push(much + guess(o, ex, ez), o);
			}
		}
		way.whole = best == end;
		int n = 0;
		for (int c = best; c >= 0; c = from[c]) n++;
		way.cells = new int[n];
		for (int c = best; c >= 0; c = from[c]) way.cells[--n] = c;
		return true;
	}

	private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};

	private int guess(int c, int ex, int ez) {
		int dx = Math.abs(c / w - ex), dz = Math.abs(c % w - ez);
		return 10 * (dx + dz) - 6 * Math.min(dx, dz);
	}

	private void push(int f, int c) {
		if (size >= heap.length) return;
		long v = (long) f << 32 | c;
		int i = size++;
		while (i > 0 && heap[i - 1 >> 1] > v) {
			heap[i] = heap[i - 1 >> 1];
			i = i - 1 >> 1;
		}
		heap[i] = v;
	}

	private long pop() {
		long top = heap[0], v = heap[--size];
		int i = 0;
		while (i * 2 + 1 < size) {
			int k = i * 2 + 1;
			if (k + 1 < size && heap[k + 1] < heap[k]) k++;
			if (heap[k] >= v) break;
			heap[i] = heap[k];
			i = k;
		}
		heap[i] = v;
		return top;
	}

	/** Where to run now to get there, or null when that is simply straight ahead or nobody knows better. */
	Vec3 next(Way way, Vec3 at, Vec3 to, int now) {
		if (straight(at, to)) return null;
		boolean moved = way.to == null || way.to.distanceTo(to) > 3.5 + at.distanceTo(to) * 0.08;
		if (moved && now - way.since > (way.whole ? 8 : 70) || now - way.since > 140) find(way, at, to, now);
		if (way.cells.length == 0) return null;
		// No way at all. He digs or builds one.
		if (!way.whole) return null;
		// As far along the way as there is nothing in between.
		int best = -1, close = way.at;
		double least = 1e9;
		for (int i = Math.max(0, way.at - 4); i < Math.min(way.cells.length, way.at + 14); i++) {
			double d = spot(way.cells[i]).distanceToSqr(at);
			if (d < least) {
				least = d;
				close = i;
			}
		}
		way.at = close;
		if (least > 16 && now - way.since > 20) find(way, at, to, now);
		if (way.cells.length == 0 || !way.whole) return null;
		close = Math.min(close, way.cells.length - 1);
		for (int i = Math.min(way.cells.length - 1, close + 9); i > close; i -= i > close + 3 ? 2 : 1) if (straight(at, spot(way.cells[i]))) {
			best = i;
			break;
		}
		if (best < 0) best = Math.min(way.cells.length - 1, close + 1);
		// The end of it. From there on he has to see for himself.
		if (best == way.cells.length - 1 && spot(way.cells[best]).subtract(at).horizontalDistance() < 1.2) return null;
		return spot(way.cells[best]);
	}
}
