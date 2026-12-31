package dev.kilabor.lab;

import dev.kilabor.learn.Policy;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.sim.Act;
import dev.kilabor.sim.Senses;

/** The three networks of a group. */
public enum Brain {
	FIGHT("Kampf"), MOVE("Bewegung"), PLAN("Strategie");

	public final String title;

	Brain(String title) {
		this.title = title;
	}

	public Policy create(long seed) {
		return this == PLAN ? new Policy(MacroSim.OBS, 128, MacroSim.HEADS, seed) : new Policy(Senses.SIZE, 128, Act.HEADS, seed);
	}
}
