package dev.kilabor.sim;

/** A minecart with TNT, ready to blow up as soon as a burning arrow hits it. */
public final class Cart {
	public Fighter by;
	public double x, y, z;
	public int age;
	/** Ticks until it blows up by itself, or -1. */
	public int fuse = -1;
	/** Belongs to the real game, bots only see it. */
	public boolean ghost;
	public boolean gone;
}
