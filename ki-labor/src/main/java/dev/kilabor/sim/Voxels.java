package dev.kilabor.sim;

import java.util.Arrays;

/** A small world in memory. Outside of it there is only air. */
public final class Voxels implements Grid {
	public final int w, h, d;
	private final byte[] cells;

	public Voxels(int w, int h, int d) {
		this.w = w;
		this.h = h;
		this.d = d;
		cells = new byte[w * h * d];
	}

	@Override
	public void clear() {
		Arrays.fill(cells, AIR);
	}

	@Override
	public byte get(int x, int y, int z) {
		return x < 0 || y < 0 || z < 0 || x >= w || y >= h || z >= d ? AIR : cells[(y * d + z) * w + x];
	}

	@Override
	public void set(int x, int y, int z, byte block) {
		if (x >= 0 && y >= 0 && z >= 0 && x < w && y < h && z < d) cells[(y * d + z) * w + x] = block;
	}

	public void copy(Voxels o) {
		System.arraycopy(o.cells, 0, cells, 0, cells.length);
	}

	public byte[] cells() {
		return cells;
	}
}
