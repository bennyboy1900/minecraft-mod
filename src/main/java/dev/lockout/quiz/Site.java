package dev.lockout.quiz;

import dev.lockout.world.Painter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Random;

/**
 * A building site: blocks relative to a centre, put down in small steps, so that the server never stands still while the
 * show in front of the wall goes on.
 */
public final class Site {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;

	public final ServerLevel level;
	public final BlockPos origin;
	private final Painter painter;
	private final ArrayDeque<Runnable> steps = new ArrayDeque<>();
	private final int[] perm = new int[512];
	private int total;

	public interface Column {
		void at(int x, int z);
	}

	public Site(ServerLevel level, BlockPos origin, long seed) {
		this.level = level;
		this.origin = origin;
		painter = new Painter(level, origin);
		Random random = new Random(seed);
		for (int i = 0; i < 256; i++) perm[i] = i;
		for (int i = 255; i > 0; i--) {
			int j = random.nextInt(i + 1), t = perm[i];
			perm[i] = perm[j];
			perm[j] = t;
		}
		for (int i = 0; i < 256; i++) perm[256 + i] = perm[i];
	}

	// ---- steps

	public void step(Runnable step) {
		steps.add(step);
		total++;
	}

	/** One step for every slice from a to b, both included. */
	public void slices(int a, int b, java.util.function.IntConsumer action) {
		for (int i = a; i <= b; i++) {
			int n = i;
			step(() -> action.accept(n));
		}
	}

	/** @return true when nothing is left to do */
	public boolean work(long nanos) {
		long end = System.nanoTime() + nanos;
		while (!steps.isEmpty() && System.nanoTime() < end) steps.poll().run();
		if (steps.isEmpty()) total = 0;
		return steps.isEmpty();
	}

	public void finish() {
		while (!work(Long.MAX_VALUE / 4)) Thread.onSpinWait();
	}

	public boolean idle() {
		return steps.isEmpty();
	}

	public float progress() {
		return total == 0 ? 1 : 1 - steps.size() / (float) total;
	}

	// ---- blocks

	public BlockPos at(int x, int y, int z) {
		return origin.offset(x, y, z);
	}

	public Vec3 vec(double x, double y, double z) {
		return new Vec3(origin.getX() + 0.5 + x, origin.getY() + y, origin.getZ() + 0.5 + z);
	}

	public BlockState state(String block) {
		return painter.state(block);
	}

	public void set(int x, int y, int z, BlockState state) {
		BlockPos pos = at(x, y, z);
		if (pos.getY() > level.getMinY() && pos.getY() < level.getMaxY()) level.setBlock(pos, state, FLAGS);
	}

	/** Takes one block or a palette such as "stone*3 andesite". */
	public void set(int x, int y, int z, String block) {
		set(x, y, z, painter.state(pick(block, x, y, z)));
	}

	/** With neighbours noticing: for fences, panes, redstone and everything else that has to connect. */
	public void live(int x, int y, int z, String block) {
		level.setBlock(at(x, y, z), painter.state(block), Block.UPDATE_ALL);
	}

	public BlockState get(int x, int y, int z) {
		return level.getBlockState(at(x, y, z));
	}

	public boolean air(int x, int y, int z) {
		return get(x, y, z).isAir();
	}

	public void add(int x, int y, int z, String block) {
		if (air(x, y, z)) set(x, y, z, block);
	}

	public void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, block);
	}

	/** Only the four walls. */
	public void walls(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		box(x0, y0, z0, x1, y1, z0, block);
		box(x0, y0, z1, x1, y1, z1, block);
		box(x0, y0, z0, x0, y1, z1, block);
		box(x1, y0, z0, x1, y1, z1, block);
	}

	public void disc(double cx, double cz, double radius, Column column) {
		int r = (int) Math.ceil(radius) + 1;
		int ox = (int) Math.round(cx), oz = (int) Math.round(cz);
		for (int x = ox - r; x <= ox + r; x++) for (int z = oz - r; z <= oz + r; z++) {
			if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= radius * radius + 0.3) column.at(x, z);
		}
	}

	public void ring(double cx, double cz, double inner, double outer, Column column) {
		disc(cx, cz, outer, (x, z) -> {
			if ((x - cx) * (x - cx) + (z - cz) * (z - cz) > inner * inner + 0.3) column.at(x, z);
		});
	}

	public void cylinder(double cx, double cz, double radius, int y0, int y1, String block) {
		disc(cx, cz, radius, (x, z) -> {
			for (int y = y0; y <= y1; y++) set(x, y, z, block);
		});
	}

	/** A rough ball of leaves, rock or snow. */
	public void blob(double cx, double cy, double cz, double rx, double ry, double rz, String block) {
		for (int x = (int) Math.floor(cx - rx); x <= cx + rx; x++) for (int y = (int) Math.floor(cy - ry); y <= cy + ry; y++) for (int z = (int) Math.floor(cz - rz); z <= cz + rz; z++) {
			double d = sq((x - cx) / rx) + sq((y - cy) / ry) + sq((z - cz) / rz);
			if (d < 0.8 + 0.35 * noise(x * 0.4, y * 0.4, z * 0.4)) set(x, y, z, block);
		}
	}

	private static double sq(double v) {
		return v * v;
	}

	/** A block out of a palette. Nearby places prefer the same one, which reads as veins instead of noise. */
	public String pick(String palette, int x, int y, int z) {
		int bracket = palette.indexOf('[');
		if (palette.indexOf(' ') < 0 && (palette.indexOf('*') < 0 || bracket >= 0)) return palette;
		String[] parts = palette.split(" ");
		double[] weights = new double[parts.length];
		double sum = 0;
		for (int i = 0; i < parts.length; i++) {
			int star = parts[i].lastIndexOf('*');
			weights[i] = star < 0 ? 1 : Double.parseDouble(parts[i].substring(star + 1));
			if (star >= 0) parts[i] = parts[i].substring(0, star);
			sum += weights[i];
		}
		double value = Math.clamp((noise(x * 0.21, y * 0.33, z * 0.21) * 0.62 + 0.5) * 0.75 + hash(x, y, z) * 0.25, 0, 0.9999) * sum;
		for (int i = 0; i < parts.length; i++) if ((value -= weights[i]) < 0) return parts[i];
		return parts[parts.length - 1];
	}

	/** Always the same number from 0 to 1 for the same place. */
	public double hash(int x, int y, int z) {
		return perm[(perm[(perm[x & 255] + y) & 255] + z) & 255] / 256.0;
	}

	/** Smooth noise, about -1 to 1. */
	public double noise(double x, double y, double z) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
		double u = fade(x - xi), v = fade(y - yi), w = fade(z - zi), value = 0;
		for (int k = 0; k < 8; k++) {
			int dx = k & 1, dy = k >> 1 & 1, dz = k >> 2;
			value += (dx == 0 ? 1 - u : u) * (dy == 0 ? 1 - v : v) * (dz == 0 ? 1 - w : w) * hash(xi + dx, yi + dy, zi + dz);
		}
		return value * 2 - 1;
	}

	private static double fade(double t) {
		return t * t * (3 - 2 * t);
	}
}
