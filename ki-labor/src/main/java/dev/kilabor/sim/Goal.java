package dev.kilabor.sim;

/** Where a bot shall go, and where it goes on from there. */
public final class Goal {
	public int task = -1;
	public double x, y, z, nx, ny, nz;

	public void set(double x, double y, double z, double nx, double ny, double nz) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.nx = nx;
		this.ny = ny;
		this.nz = nz;
	}
}
