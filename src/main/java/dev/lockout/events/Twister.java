package dev.lockout.events;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Shape and wind of the tornado. The server moves creatures with it, every client its own player and the blocks that fly
 * around, and the shader core/tornado draws the same shape.
 */
public final class Twister {
	/** From the ground to the clouds. */
	public static final double HEIGHT = 78;
	/** Whoever gets up here is thrown out. */
	public static final double EXIT = 50;
	/** How far from the wall one begins to feel it. */
	public static final double REACH = 17;

	/** So far outside the wall it still gets hold of everything. */
	private static final double GRIP = 2.5;
	/** What pulls down players and mobs in every tick. */
	public static final double GRAVITY = 0.08;

	private Twister() {
	}

	/** Slim at the ground, wide in the middle and a funnel under the clouds. */
	public static double radius(double up) {
		double u = Math.clamp(up / HEIGHT, 0, 1);
		return 3 + 5 * u + 13 * u * u * u * u;
	}

	/** It bends in the middle, both ends stay where they are. */
	public static Vec3 spine(Vec3 foot, double up, double time) {
		double u = Math.clamp(up / HEIGHT, 0, 1), far = HEIGHT * u * (1 - u) * 0.24;
		return foot.add(Math.sin(time * 0.02 + up * 0.045) * far, up, Math.cos(time * 0.017 + up * 0.038) * far);
	}

	public static boolean inside(Vec3 foot, Vec3 at, double time) {
		double up = at.y - foot.y;
		return up > -3 && up < HEIGHT && spine(foot, up, time).subtract(at).horizontalDistance() < radius(up) + GRIP;
	}

	/** Around the middle, in the direction in which it turns. */
	public static Vec3 round(Vec3 foot, Vec3 at, double time) {
		Vec3 in = spine(foot, at.y - foot.y, time).subtract(at);
		double far = Math.max(0.3, in.horizontalDistance());
		return new Vec3(in.z / far, 0, -in.x / far);
	}

	/**
	 * What the wind adds to the movement within one tick.
	 *
	 * @param wide where in the funnel it wants to have something, 1 is the wall
	 * @param hold 1 for nothing to hold on to, less for somebody who ducks
	 */
	public static Vec3 pull(Vec3 foot, Vec3 at, Vec3 motion, double time, double wide, double hold) {
		double up = at.y - foot.y;
		if (up < -6 || up > HEIGHT) return Vec3.ZERO;
		Vec3 in = spine(foot, up, time).subtract(at).multiply(1, 0, 1);
		double far = Math.max(0.3, in.length()), wall = radius(up);
		Vec3 to = in.scale(1 / far), round = new Vec3(to.z, 0, -to.x);
		if (far < Math.max(1, wide) * wall + GRIP) {
			// Carried along: soon as fast as the wind, around the middle and upwards. The air brakes and the earth pulls, so it has to be a bit more than that.
			Vec3 wanted = round.scale(0.88 + 0.006 * up).add(to.scale(Math.clamp((far - wall * wide * 0.85) * 0.14, -0.25, 0.4))).add(0, 0.42 + 0.12 * Mth.sin((float) (time * 0.13)), 0);
			// And what is needed to stay on the round at that speed. Without it everybody would fly out of the side at once.
			double fast = motion.dot(round);
			return wanted.subtract(motion).multiply(0.22, 0.3, 0.22).add(to.scale(Math.min(0.35, fast * fast / Math.max(1, far)))).add(0, GRAVITY, 0);
		}
		double near = 1 - (far - wall) / REACH;
		if (near <= 0) return Vec3.ZERO;
		near *= near;
		return to.scale(0.13 * near).add(round.scale(0.05 * near)).add(0, near > 0.6 ? 0.05 * near : 0, 0).scale(hold);
	}
}
