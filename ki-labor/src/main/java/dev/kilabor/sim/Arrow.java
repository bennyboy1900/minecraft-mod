package dev.kilabor.sim;

public final class Arrow {
	public Fighter by;
	public double x, y, z, vx, vy, vz;
	public float power;
	public int age;
	/** Fireballs fly straight. */
	public boolean fire;
	/** An arrow that burns: it sets fire to whom it hits and makes minecarts with TNT explode. */
	public boolean flame;
	/** A wind charge. It hardly hurts, but throws everybody around. */
	public boolean wind;
	public boolean gone;
	/** Belongs to the real game, bots only see it. */
	public boolean ghost;
}
