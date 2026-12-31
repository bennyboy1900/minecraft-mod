package dev.kilabor.lab;

import dev.kilabor.sim.Kit;

/** Everything the player can set for a group. */
public final class Config {
	public String name = "Gruppe";
	public int color = 0xFF338CED;
	public int bots = 20;
	/** How many copies of the world run side by side. */
	public int worlds = 4;
	/** How much of each mode, 0 is off. */
	public final int[] plan = new int[Mode.COUNT];
	/** Times real time, 0 as fast as the computer can. */
	public int speed;
	/** How often each experience is learned from. */
	public int effort = 2;
	/** How fast bots walk, 1 is like a player. */
	public float pace = 1;
	public int kit = Kit.Preset.MIXED.ordinal();
	/** 0 adjusts itself, otherwise in hundred thousandths. */
	public int rate;
	/** How much a bot likes to try something else, in thousandths. */
	public int curiosity = 4;
	public boolean evolve = true, coach = true, league = true;
	/** Whether bots in a real world learn from what happens to them there. */
	public boolean learnLive = true;
	/** In thousand experiences. */
	public int generation = 200;

	public Config() {
		plan[Mode.PVP.ordinal()] = plan[Mode.MOVEMENT.ordinal()] = 2;
		plan[Mode.SPEEDRUN.ordinal()] = plan[Mode.BOSS.ordinal()] = plan[Mode.SURVIVAL.ordinal()] = 1;
	}
}
