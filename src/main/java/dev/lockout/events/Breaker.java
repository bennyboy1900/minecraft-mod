package dev.lockout.events;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Shape and force of the tsunami. No water of the game: the server and every client work out from the clock alone where the
 * wave is, so it is as smooth and as large as it has to be. The server moves creatures with it, every client its own player,
 * and the client draws the same shape.
 *
 * @param origin where the front is when the event begins, at the height of the ground
 * @param angle  the direction in which it runs
 */
public record Breaker(Vec3 origin, double angle) {
	/** From the ground to the crest. */
	public static final double HEIGHT = 25;
	/** Blocks per tick. */
	public static final double PACE = 0.8;
	/** How deep the land is under water right behind the wave, and how far behind it is dry again. */
	public static final double FLOOD = 5.5, TAIL = 340;
	/** So steep is the front: so many blocks from its foot to the crest. */
	public static final double STEEP = 7;
	/** Up to here behind the front one is still in the wave itself and not only in the flood. */
	public static final double CREST = 26;

	public Vec3 ahead() {
		return new Vec3(Math.sin(angle), 0, Math.cos(angle));
	}

	public Vec3 side() {
		return new Vec3(Math.cos(angle), 0, -Math.sin(angle));
	}

	/** Along the wave. */
	public double across(Vec3 at) {
		return at.subtract(origin).dot(side());
	}

	/** How far the front has run by now. */
	public static double front(double time) {
		return time * PACE;
	}

	/** The front is no straight line. */
	public static double bulge(double across, double time) {
		return 3.5 * Math.sin(across * 0.031 + time * 0.006) + 1.4 * Math.sin(across * 0.107 - time * 0.017 + 2);
	}

	/** How far the front is past this place. Less than 0: it is still to come. */
	public double behind(Vec3 at, double time) {
		return front(time) + bulge(across(at), time) - at.subtract(origin).dot(ahead());
	}

	/** Not equally high everywhere. */
	public static double crest(double across, double time) {
		return HEIGHT * (0.93 + 0.08 * Math.sin(across * 0.043 - time * 0.011) + 0.05 * Math.sin(across * 0.13 + time * 0.023));
	}

	/** Height of the water over the origin, so far behind the front. It ends below the ground when all has run off. */
	public static double height(double behind, double across, double time) {
		if (behind < 0) return -99;
		double top = crest(across, time);
		if (behind < STEEP) return top * Math.pow(behind / STEEP, 0.7);
		double left = behind < TAIL ? FLOOD * (1 - behind / TAIL) : (TAIL - behind) * 0.05;
		return left + (top - left) * Math.exp(-Math.pow((behind - STEEP) / 21, 1.4));
	}

	/** How much water there is over the feet of somebody here, less than 0 if none. */
	public double depth(Vec3 at, double time) {
		return origin.y + height(behind(at, time), across(at), time) - at.y;
	}

	/**
	 * What the water adds to the movement within one tick.
	 *
	 * @param floats how deep it lies in the water when nothing else happens
	 * @param pace   how fast the wave takes it along, 1 is as fast as the wave itself
	 * @param hold   1 for nothing to hold on to, less inside a house
	 * @param weight what pulls it down in every tick
	 */
	public Vec3 pull(Vec3 at, Vec3 motion, double time, double floats, double pace, double hold, double weight) {
		double depth = depth(at, time);
		if (depth <= 0) return Vec3.ZERO;
		double behind = behind(at, time), across = across(at);
		// In the wave everything runs with it, in the flood it only drifts.
		double wild = Math.clamp(1 - (behind - CREST * 0.6) / CREST, 0, 1), wet = Math.min(1, depth / 1.2);
		double fast = PACE * Mth.lerp(wild, 0.16 * Math.clamp(1 - behind / TAIL, 0, 1), pace);
		Vec3 round = side().scale(0.22 * wild * Math.sin(time * 0.17 + across * 0.3));
		Vec3 wanted = ahead().scale(fast).add(round);
		// Up to the surface, and at the beginning somewhat upside down.
		double rise = Math.clamp((depth - floats) * 0.13, -0.35, 0.42 + 0.1 * Math.sin(time * 0.21)) * (behind < 5 ? 0.35 : 1);
		double grip = Mth.lerp(wild, 0.07, 0.24) * wet * hold;
		double lift = depth < floats && wild < 0.2 ? 0 : (rise - motion.y) * 0.3 + weight;
		return new Vec3((wanted.x - motion.x) * grip, lift * wet, (wanted.z - motion.z) * grip);
	}
}
