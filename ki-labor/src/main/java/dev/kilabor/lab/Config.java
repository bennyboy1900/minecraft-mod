package dev.kilabor.lab;

import dev.kilabor.macro.Quest;
import dev.kilabor.sim.Kit;

/** Everything the player can set for a group. */
public final class Config {
	/** Most bots a group can have, all of them fit into one world. */
	public static final int MOST = 300;

	public String name = "Gruppe";
	/** What it is all about. Never changes once the group exists. */
	public Quest quest = Quest.SPEEDRUN;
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
	/** How much of each way to practise fighting, from 0 to 3. */
	public final int[] drill = new int[Drill.COUNT];
	/** Whether everything learned on one side counts for the other side as well. */
	public boolean mirror = true;
	public int kit = Kit.Preset.MIXED.ordinal();
	/** 0 adjusts itself, otherwise in hundred thousandths. */
	public int rate;
	/** How much a bot likes to try something else, in thousandths. */
	public int curiosity = 4;
	public boolean evolve = true, coach = true, league = true;
	/** Whether bots in a real world learn from what happens to them there. */
	public boolean learnLive = true;
	/** Learn from the best attempts of whoever is in first place. */
	public boolean copyBest = true;
	/** In how many of a hundred attempts a bot follows unusual ideas. */
	public int ideas = 8;
	/** In thousand experiences. */
	public int generation = 200;

	public Config() {
		for (Drill d : Drill.values()) drill[d.ordinal()] = d.usual;
		plan[Mode.PVP.ordinal()] = plan[Mode.MOVEMENT.ordinal()] = plan[Mode.SPEEDRUN.ordinal()] = 2;
		plan[Mode.BOSS.ordinal()] = plan[Mode.SURVIVAL.ordinal()] = 1;
	}

	/** Everything set so that it leads to this goal as fast as possible. */
	public Config(Quest quest) {
		this();
		this.quest = quest;
		if (quest == Quest.SPEEDRUN) return;
		java.util.Arrays.fill(plan, 0);
		plan[Mode.MOVEMENT.ordinal()] = 1;
		if (quest == Quest.PVP) {
			plan[Mode.PVP.ordinal()] = 3;
			kit = Kit.Preset.ALL.ordinal();
		} else {
			plan[Mode.SPEEDRUN.ordinal()] = 3;
			plan[Mode.PVP.ordinal()] = plan[Mode.BOSS.ordinal()] = 1;
		}
	}
}
