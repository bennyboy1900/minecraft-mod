package dev.lockout.quiz;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Somebody behind a desk: a player, or a friend of the editors who fills in when nobody else has time. */
public final class Candidate {
	/** Null for the ones the computer plays. */
	public final UUID id;
	public final String name;
	public final int team;
	public final int color;
	/** How often a computer candidate is right, 0 to 1. */
	public final double skill;
	/** Place in the half circle. */
	public int seat;
	public int points;
	public boolean online = true;
	/** Right answers in a row. */
	public int streak;
	/** Questions in a row without any sign of life. */
	public int asleep;
	/** Jokers that are left. */
	public boolean fifty = true, crowd = true, twice = true;
	/** The next right answer counts twice. */
	public boolean doubled;
	private final Map<String, Integer> stats = new HashMap<>();

	Candidate(UUID id, String name, int team, int color, double skill) {
		this.id = id;
		this.name = name;
		this.team = team;
		this.color = color;
		this.skill = skill;
	}

	public boolean bot() {
		return id == null;
	}

	public void count(String stat, int amount) {
		stats.merge(stat, amount, Integer::sum);
	}

	public void best(String stat, int value) {
		stats.merge(stat, value, Math::max);
	}

	public int stat(String stat) {
		return stats.getOrDefault(stat, 0);
	}

	public Map<String, Integer> stats() {
		return stats;
	}
}
