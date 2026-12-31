package dev.kilabor.lab;

import dev.kilabor.macro.Quest;

/** What a group can train. Every mode exercises other skills, and a group can mix them as it likes. */
public enum Mode {
	SURVIVAL("Survival", "oak_sapling", "Ohne Items starten und so lange wie möglich überleben", Skill.SURVIVE),
	PVP("PvP", "iron_sword", "Gegen sich selbst und frühere Generationen kämpfen", Skill.DUEL, Skill.FFA),
	MOVEMENT("Bewegung", "feather", "Gelände, Parkour, Brücken, MLG, Clutch", Skill.RUN, Skill.JUMP, Skill.BRIDGE, Skill.MLG, Skill.CLUTCH, Skill.TOWER),
	RESOURCE("Rohstoffe", "raw_iron", "Um knappe Rohstoffe konkurrieren", Skill.RESOURCE),
	BOSS("Monster und Bosse", "wither_skeleton_skull", "Immer stärkere Monster bis zum Drachen", Skill.BOSS),
	SPEEDRUN("Speedrun", "ender_eye", "Vom ersten Holz bis zum Enderdrachen, immer schneller", Skill.PROGRESS),
	TEAM("Team", "white_banner", "Zusammen kämpfen und Items teilen", Skill.TEAM, Skill.COOP),
	FREE("Eigene Arenen", "crafting_table", "Kämpfe in deinen selbst gebauten Arenen", Skill.DUEL);

	public static final int COUNT = values().length;
	public final String title, icon, desc;
	public final Skill[] skills;

	/** Playing through means something else for every goal. */
	public String title(Quest q) {
		return this == SPEEDRUN && q.lives() ? q == Quest.SPEEDRUN ? title : q.title : title;
	}

	public String desc(Quest q) {
		return this == SPEEDRUN && q.lives() ? q.desc : desc;
	}

	public String icon(Quest q) {
		return this == SPEEDRUN && q.lives() ? q.icon : icon;
	}

	Mode(String title, String icon, String desc, Skill... skills) {
		this.title = title;
		this.icon = icon;
		this.desc = desc;
		this.skills = skills;
	}
}
