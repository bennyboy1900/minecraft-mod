package dev.kilabor.lab;

import dev.kilabor.learn.Net;

/** A generation as it was: how good it was and, as long as it is kept, its networks. */
public final class Snapshot {
	public final int number;
	public long samples, tries;
	/** Seconds of training up to here. */
	public long seconds;
	/** From 0 to 1, measured in an exam that is always the same. -1 if it was not measured. */
	public final float[] score = new float[Skill.COUNT];
	public float elo, success, survival, milestones;
	public final float[] level = new float[Skill.COUNT];
	/** Null as long as they are only on the disk. */
	public volatile Net[] nets;
	/** How often the group beats it by now. */
	public volatile float beaten = 0.5F;
	public boolean kept;
	public boolean pinned;

	public Snapshot(int number) {
		this.number = number;
	}
}
