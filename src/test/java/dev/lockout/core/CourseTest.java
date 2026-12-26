package dev.lockout.core;

import dev.lockout.core.Course.Shape;
import dev.lockout.core.Course.Step;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Nobody should have to find out in the air that a jump cannot be done. */
class CourseTest {
	/** Room to spare in blocks that the best jump leaves, per stage. */
	private static final double[] SPARE = {1.5, 0.6, 0.35, 0.2, 0.1};

	@Test
	void everyJumpCanBeDone() {
		for (int i = 1; i < Course.STEPS.size(); i++) {
			Step from = Course.STEPS.get(i - 1), to = Course.STEPS.get(i);
			int stage = to.shape() == Shape.PAD ? to.stage() - 1 : to.stage();
			double spare = spare(from, to);
			assertTrue(spare >= SPARE[stage], "jump " + i + " from " + from + " to " + to + " leaves " + spare);
		}
	}

	@Test
	void theStagesGetHarder() {
		double before = Double.MAX_VALUE;
		for (int stage = 0; stage < Course.STAGES; stage++) {
			double sum = 0;
			int count = 0;
			for (int i = 1; i < Course.STEPS.size(); i++) {
				if (Course.STEPS.get(i).stage() != stage || Course.STEPS.get(i).shape() == Shape.PAD) continue;
				sum += spare(Course.STEPS.get(i - 1), Course.STEPS.get(i)) + 2 * Course.STEPS.get(i).shape().half;
				count++;
			}
			assertTrue(count >= 8, "stage " + stage + " has only " + count + " steps");
			assertTrue(sum / count < before, "stage " + stage + " is not harder than the one before");
			before = sum / count;
		}
		assertEquals(Course.STAGES + 1, Course.PADS.size());
	}

	@Test
	void nothingIsInTheWay() {
		for (Step a : Course.STEPS) for (Step b : Course.STEPS) {
			if (a.y() >= b.y() || Math.abs(a.cx() - b.cx()) > a.shape().half + b.shape().half + 2 || Math.abs(a.cz() - b.cz()) > a.shape().half + b.shape().half + 2) continue;
			if (Math.abs(Course.STEPS.indexOf(a) - Course.STEPS.indexOf(b)) < 3) continue;
			assertTrue(b.y() - a.top() >= 4, a + " is too close below " + b);
		}
	}

	/** Runs from the far edge, jumps at the last moment, and tells by how much the feet are over the edge of the goal in time. */
	private static double spare(Step from, Step to) {
		double dx = to.cx() - from.cx(), dz = to.cz() - from.cz();
		double length = Math.hypot(dx, dz);
		double lean = Math.max(Math.abs(dx), Math.abs(dz)) / length;
		double leave = Math.min((from.shape().half + 0.3) / lean, length), land = length - (to.shape().half + 0.3) / lean;
		double best = Double.NEGATIVE_INFINITY;
		for (double start = -leave; start < -leave + 0.35; start += 0.02) {
			double at = start, speed = 0;
			while (true) {
				double next = speed + 0.1274;
				if (at + next + next * 0.546 + 0.1274 > leave) break;
				at += next;
				speed = next * 0.546;
			}
			double high = from.top(), up = 0.42;
			speed += 0.1274 + 0.2;
			boolean first = true;
			while (up > 0 || high + up >= to.top()) {
				high += up;
				up = (up - 0.08) * 0.98;
				at += speed;
				speed = speed * (first ? 0.546 : 0.91) + 0.0255;
				first = false;
			}
			if (high >= to.top()) best = Math.max(best, at - land);
		}
		return best;
	}
}
