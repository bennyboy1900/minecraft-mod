package dev.kilabor.sim;

public final class Arrow {
	public Fighter by;
	public double x, y, z, vx, vy, vz;
	public float power;
	public int age;
	/** Fireballs fly straight. */
	public boolean fire;
	public boolean gone;
	/** Belongs to the real game, bots only see it. */
	public boolean ghost;
}
