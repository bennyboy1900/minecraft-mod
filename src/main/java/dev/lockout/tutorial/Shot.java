package dev.lockout.tutorial;

import java.util.ArrayList;
import java.util.List;

/** One sentence of the narrator with the pictures that belong to it. The id names scene, voice file and caption. */
public final class Shot {
	/** @param tick from here on this camera is used */
	public record Cut(int tick, Cam cam) {
	}

	public record Shake(int tick, float strength) {
	}

	public final String id;
	public final int ticks;
	public final List<Cut> cuts = new ArrayList<>();
	public final List<Shake> shakes = new ArrayList<>();
	/** The big name of the mode appears over this one. */
	public boolean title;
	/** When the narrator starts, so that his words meet the pictures. */
	public int voice = 6;

	/** Nothing to see until this moment, and then all at once. */
	public int dark;

	Shot(String id, int ticks) {
		this.id = id;
		this.ticks = ticks;
	}

	Shot cut(int tick, Cam cam) {
		cuts.add(new Cut(tick, cam));
		return this;
	}

	Shot shake(int tick, double strength) {
		shakes.add(new Shake(tick, (float) strength));
		return this;
	}

	Shot title() {
		title = true;
		return this;
	}

	Shot dark(int tick) {
		dark = tick;
		return this;
	}

	Shot voice(int tick) {
		voice = tick;
		return this;
	}

	/** Camera at a moment of the shot, with fractions of ticks. */
	public Cam.View view(double tick) {
		int i = 0;
		while (i < cuts.size() - 1 && cuts.get(i + 1).tick <= tick) i++;
		Cut cut = cuts.get(i);
		int end = i < cuts.size() - 1 ? cuts.get(i + 1).tick : ticks;
		return cut.cam.at((tick - cut.tick) / (end - cut.tick));
	}

	public float shake(double tick) {
		float sum = 0;
		for (Shake s : shakes) if (tick >= s.tick) sum += s.strength * (float) Math.exp(-(tick - s.tick) / 7);
		return sum;
	}
}
