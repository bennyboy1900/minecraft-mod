package dev.kilabor.lab;

import dev.kilabor.sim.Task;

/** Everything that is measured separately. */
public enum Skill {
	DUEL("1 gegen 1", "iron_sword", Brain.FIGHT),
	TEAM("Teamkampf", "white_banner", Brain.FIGHT),
	FFA("Alle gegen alle", "totem_of_undying", Brain.FIGHT),
	BOSS("Monster und Bosse", "wither_skeleton_skull", Brain.FIGHT),
	RUN(Task.RUN), JUMP(Task.JUMP), BRIDGE(Task.BRIDGE), MLG(Task.MLG), CLUTCH(Task.CLUTCH), TOWER(Task.TOWER),
	SURVIVE("Überleben", "bread", Brain.PLAN),
	RESOURCE("Ressourcen", "raw_iron", Brain.PLAN),
	PROGRESS("Durchspielen", "dragon_head", Brain.PLAN),
	COOP("Zusammenarbeit", "bundle", Brain.PLAN);

	public static final int COUNT = values().length, MOVES = RUN.ordinal();
	public final String title, icon;
	public final Brain brain;

	Skill(String title, String icon, Brain brain) {
		this.title = title;
		this.icon = icon;
		this.brain = brain;
	}

	Skill(Task task) {
		this(task.title, task.icon, Brain.MOVE);
	}
}
