package dev.lockout.core;

import java.util.List;

/**
 * A bidding currency with nine steps.
 *
 * @param cap       highest total a team may accumulate over all won auctions
 * @param capRound  optional: highest total as a fraction of the round length in seconds
 * @param conflicts objective tags this handicap could make impossible
 */
public record HandicapDef(String id, String icon, String unit, List<Double> steps, double cap, double capRound,
		boolean chaos, boolean visionEffect, double weight, List<String> conflicts) {
	public HandicapDef {
		if (steps.size() != 9) throw new IllegalArgumentException(id + " needs nine steps");
		steps = List.copyOf(steps);
		conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
		if (weight <= 0) weight = 1;
	}

	/** @param strength multiplier of the host setting, never above the cap */
	public double value(int step, double strength) {
		double raw = steps.get(step) * strength;
		return "hearts".equals(unit) ? Math.max(0.5, Math.round(raw * 2) / 2.0) : Math.max(1, Math.round(raw));
	}

	public double limit(int roundSeconds) {
		return capRound > 0 ? Math.min(cap, capRound * roundSeconds) : cap;
	}

	/** Highest step a team can still afford, or -1. */
	public int maxStep(double already, double strength, int roundSeconds) {
		for (int step = 8; step >= 0; step--) {
			if (already + value(step, strength) <= limit(roundSeconds) + 1e-6) return step;
		}
		return -1;
	}
}
