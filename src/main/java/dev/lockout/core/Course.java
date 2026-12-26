package dev.lockout.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The parkour above the spawn island. It winds clockwise around the island and up into the sky, in five stages from
 * wide steps to single blocks far apart. Coordinates are relative to the middle of the island, y 0 is its floor.
 */
public final class Course {
	/** What the players land on: half its width, and how high its top is above the lower edge of the block. */
	public enum Shape {
		PAD(2.5, 1), WIDE(1.5, 1), DOUBLE(1, 1), BLOCK(0.5, 1), SLAB(0.5, 0.5), WALL(0.25, 1.5), FENCE(0.125, 1.5), ROD(0.125, 1);

		public final double half;
		public final double high;

		Shape(double half, double high) {
			this.half = half;
			this.high = high;
		}
	}

	/** x, y and z name the block in the middle, for DOUBLE the one in the north-west. */
	public record Step(int x, int y, int z, Shape shape, int stage) {
		public double cx() {
			return shape == Shape.DOUBLE ? x + 1 : x + 0.5;
		}

		public double cz() {
			return shape == Shape.DOUBLE ? z + 1 : z + 0.5;
		}

		public double top() {
			return y + shape.high;
		}

		/** Free space between the edges of two steps. */
		public double gap(Step to) {
			double reach = shape.half + to.shape.half;
			return Math.hypot(Math.max(0, Math.abs(cx() - to.cx()) - reach), Math.max(0, Math.abs(cz() - to.cz()) - reach));
		}

		/** Whether somebody whose feet are at this place stands on it. */
		public boolean carries(double px, double py, double pz) {
			double reach = shape.half + 0.3;
			return Math.abs(px - cx()) <= reach && Math.abs(pz - cz()) <= reach && Math.abs(py - top()) < 0.1;
		}
	}

	/** Where a stage ends, how wide its gaps are and how much it climbs per jump. */
	private record Part(double angle, double radius, double[] gaps, double[] rises, Shape... shapes) {
	}

	public static final int STAGES = 5;
	private static final double START = -52;
	private static final Part[] PARTS = {
			new Part(43, 29, new double[] {1, 1.4}, new double[] {1}, Shape.WIDE),
			new Part(135, 26.5, new double[] {1.8, 2.1}, new double[] {1, 0, 1, 1}, Shape.DOUBLE),
			new Part(225, 26, new double[] {2.2, 2.5, 2.8}, new double[] {1, 1, 0.5, 1, 0}, Shape.BLOCK, Shape.SLAB, Shape.BLOCK),
			new Part(318, 24, new double[] {2.5, 2.2, 2.3}, new double[] {1, 0.5, 1, 0}, Shape.WALL, Shape.BLOCK, Shape.FENCE, Shape.WALL, Shape.ROD),
			new Part(560, 5, new double[] {2.8, 3.4, 2.8, 2.6}, new double[] {1, 0, 1, 1}, Shape.BLOCK, Shape.BLOCK, Shape.BLOCK, Shape.WALL)};

	/** Every step in order, with a pad before, between and after the stages. */
	public static final List<Step> STEPS = lay();
	/** The pads: the start, four checkpoints and the finish. */
	public static final List<Step> PADS = STEPS.stream().filter(s -> s.shape == Shape.PAD).toList();

	private Course() {
	}

	private static List<Step> lay() {
		List<Step> steps = new ArrayList<>();
		double angle = START;
		double radius = 31;
		steps.add(new Step(x(angle, radius), 0, z(angle, radius), Shape.PAD, 0));
		for (int stage = 0; stage < PARTS.length; stage++) {
			Part part = PARTS[stage];
			double from = angle;
			double wide = radius;
			for (int i = 0; ; i++) {
				Step last = steps.getLast();
				double near = Math.clamp((angle - from) / (part.angle - from), 0, 1);
				// The way swings a little to both sides, so that not every jump looks like the one before.
				double way = wide + (part.radius - wide) * near + Math.sin(i * 1.9) * (stage == 0 ? 0.6 : 1.3);
				boolean end = near >= 1;
				Step next = beyond(last, angle, way, end ? Shape.PAD : part.shapes[i % part.shapes.length], end ? stage + 1 : stage, end ? part.gaps[0] : part.gaps[i % part.gaps.length], part.rises[i % part.rises.length]);
				steps.add(next);
				angle = turn(next, angle);
				if (end) break;
			}
			radius = part.radius;
		}
		return List.copyOf(steps);
	}

	/** The first place along the way that leaves about the wanted gap. */
	private static Step beyond(Step last, double angle, double radius, Shape shape, int stage, double gap, double rise) {
		int y = (int) Math.floor(last.top() + rise - shape.high + 0.01);
		Step best = null;
		double error = Double.MAX_VALUE;
		for (double a = angle + 1; a < angle + 75; a += 0.5) {
			for (double r = radius - 1; r <= radius + 1; r += 0.5) {
				Step step = new Step(x(a, r), y, z(a, r), shape, stage);
				// Never wider than wanted by more than a hair: the gap decides how hard a jump is.
				double back = Math.max(0, 2.2 - Math.toRadians(turn(step, angle) - angle) * radius);
				double off = back * 5 + Math.abs(last.gap(step) - gap) + Math.abs(r - radius) * 0.1 + (last.gap(step) > gap + 0.1 ? 10 : 0);
				if (off < error - 1e-6) {
					error = off;
					best = step;
				}
			}
		}
		return best;
	}

	private static double turn(Step step, double before) {
		double angle = Math.toDegrees(Math.atan2(step.cx(), -step.cz()));
		while (angle < before - 180) angle += 360;
		return angle;
	}

	/** 0 degrees is north, the angle grows clockwise. */
	private static int x(double angle, double radius) {
		return (int) Math.round(Math.sin(Math.toRadians(angle)) * radius);
	}

	private static int z(double angle, double radius) {
		return (int) Math.round(-Math.cos(Math.toRadians(angle)) * radius);
	}
}
