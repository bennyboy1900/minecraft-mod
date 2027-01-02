package dev.lockout.core;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * How a body flies on a web, and which place to hold on to is a good one. Every bow is flown through in advance, so that none of them
 * ends at an edge. Knows nothing about the game: whoever asks says where there is room.
 */
public final class Swing {
	/** What is solid and what is not. */
	public interface Space {
		/** Whether the body has room with its feet here. */
		boolean free(Vec3 feet);

		/** How far it is down to the ground, at most this far. */
		double under(Vec3 feet, double most);

		/** The first solid thing on a line, or null. */
		Vec3 hit(Vec3 from, Vec3 to);
	}

	/**
	 * A place to hold on to.
	 *
	 * @param clear whether the whole bow and the moment after it are free
	 * @param end   where the feet are when the hand has let go for a moment
	 */
	public record Bow(Vec3 anchor, boolean clear, double good, Vec3 end) {
	}

	/** The pull of the ground on the web and without it, how far past the middle the hand lets go, and the most blocks in a tick. */
	public static final double PULL = 0.082, AIR = 0.075, LET_GO = 0.64, FASTEST = 1.9;
	/** So many bows are flown through, no matter how many places there are. */
	private static final int TRIES = 10, LOW_TRIES = 4;

	private record Spot(Vec3 at, boolean real, double turn, double up, double good) {
	}

	private Swing() {
	}

	// ------------------------------------------------------------------ one tick

	/** The speed of this tick: a pendulum on a rope that is always tight. In the first moments it takes hold softly instead of with a jerk. */
	public static Vec3 pull(Vec3 eye, Vec3 speed, Vec3 anchor, double rope, int age) {
		double soft = age < 6 ? 0.3 + age * 0.12 : 1;
		Vec3 line = eye.add(speed).subtract(anchor);
		double far = line.length();
		if (far > rope && far > 1e-6) {
			Vec3 dir = line.scale(1 / far);
			double before = speed.length(), away = speed.dot(dir);
			if (away > 0) {
				// The fall turns into the bow, only a little of it is lost.
				Vec3 along = speed.subtract(dir.scale(away));
				if (along.length() > 0.05) speed = speed.lerp(along.normalize().scale(along.length() + (before - along.length()) * 0.75), soft);
			}
			Vec3 on = eye.add(speed).subtract(anchor);
			double over = on.length() - rope;
			if (over > 0) speed = speed.subtract(on.normalize().scale(Math.min(0.6 * soft, over * soft)));
		}
		return speed.length() > FASTEST ? speed.normalize().scale(FASTEST) : speed;
	}

	/** Close above the ground the rope gets shorter in time, not at the last moment. @param ground height of the floor */
	public static double tighten(double rope, double anchor, double ground, double eyes) {
		double low = anchor - ground - eyes - 1.1;
		return rope <= low ? rope : Math.max(Math.max(2.2, low), rope - Math.clamp((rope - low) * 0.2, 0.05, 0.5));
	}

	/** Whether this is the moment to let go. */
	public static boolean over(Vec3 eye, Vec3 speed, Vec3 anchor, double rope, int age) {
		Vec3 way = speed.multiply(1, 0, 1), out = eye.subtract(anchor).multiply(1, 0, 1);
		double past = way.lengthSqr() < 0.01 ? 0 : out.dot(way.normalize()) / Math.max(1, rope);
		return past > LET_GO && speed.y > 0 || eye.y > anchor.y - 0.8 || age > 14 && speed.y > 0 && speed.length() < 0.35 || age > 70;
	}

	/**
	 * The speed after letting go: as high as it was before, unless one looks up or down, and never against a ceiling.
	 *
	 * @param high  how much higher it should get
	 * @param pitch 1 looks up, -1 looks down
	 * @param room  free blocks over the head
	 */
	public static Vec3 leave(Vec3 speed, double high, double pitch, double room) {
		Vec3 way = speed.multiply(1, 0, 1);
		way = way.lengthSqr() < 1e-4 ? Vec3.ZERO : way.normalize().scale(Math.min(1.5, speed.horizontalDistance() * 1.06));
		double up = speed.y <= 0 ? speed.y * 0.9 : Math.clamp(Math.sqrt(2 * AIR * Math.max(0, high)), pitch < -0.15 ? 0 : 0.34, 0.98);
		// Whoever looks down wants to go down.
		if (pitch < -0.15) up = Math.min(up, 0.3 + pitch * 0.3);
		return new Vec3(way.x, Math.min(up, Math.sqrt(2 * AIR * Math.max(0, room - 0.5))), way.z);
	}

	/** Straight to a place without losing speed. */
	public static Vec3 dive(Vec3 speed, Vec3 feet, Vec3 to) {
		Vec3 way = to.subtract(feet);
		if (way.lengthSqr() < 1e-6) return speed;
		return speed.lerp(way.normalize().scale(Math.clamp(speed.length() + 0.04, 0.7, 1.45)), 0.3);
	}

	// ------------------------------------------------------------------ looking ahead

	private static boolean passes(Space s, Vec3 from, Vec3 to) {
		int parts = (int) Math.ceil(from.distanceTo(to) / 0.6);
		for (int i = 1; i <= parts; i++) if (!s.free(from.lerp(to, i / (double) parts))) return false;
		return true;
	}

	/** Free blocks over the head, also where the way leads in the next moments. */
	public static double room(Space s, Vec3 feet, double eyes, Vec3 speed) {
		double room = 20;
		for (int i = 0; i <= 2; i++) {
			Vec3 head = feet.add(speed.x * i * 4, eyes, speed.z * i * 4), hit = s.hit(head, head.add(0, 20, 0));
			if (hit != null) room = Math.min(room, hit.y - head.y - 0.2);
		}
		return room;
	}

	/** In how many ticks a body that just flies hits something, or -1. */
	public static int hits(Space s, Vec3 feet, Vec3 speed, int ticks) {
		for (int i = 1; i <= ticks; i++) {
			speed = speed.add(0, -AIR, 0);
			Vec3 next = feet.add(speed);
			if (s.under(feet, 1) < 0.5) return -1;
			if (!passes(s, feet, next)) return i;
			feet = next;
		}
		return -1;
	}

	/** In how many ticks the rest of a bow hits something, or -1. */
	public static int hits(Space s, Vec3 feet, double eyes, Vec3 speed, Vec3 anchor, double rope, int age, int ticks) {
		double ground = feet.y - s.under(feet, 24);
		for (int i = 1; i <= ticks; i++) {
			rope = tighten(rope, anchor.y, ground, eyes);
			speed = pull(feet.add(0, eyes, 0), speed.add(0, -PULL, 0), anchor, rope, age + i);
			Vec3 next = feet.add(speed);
			if (!passes(s, feet, next)) return i;
			feet = next;
			if (over(feet.add(0, eyes, 0), speed, anchor, rope, age + i)) return -1;
		}
		return -1;
	}

	/**
	 * Something big is in the way, but below its edge it goes on: a cave, a gate, a bridge.
	 *
	 * @param ahead  flat and of length 1
	 * @param down   how far the view points down, in radians
	 * @param wide   how far beside the view the opening may be, in radians
	 * @param reach  how far away the wall may be
	 * @param deep   how far below the feet the opening may be
	 * @return where to fly to next, or null
	 */
	public static Vec3 below(Space s, Vec3 feet, Vec3 ahead, double down, double wide, double reach, double deep) {
		double wall = -1;
		for (double d = 0.5; d <= reach; d += 0.75) if (!s.free(feet.add(ahead.scale(d)))) {
			wall = d;
			break;
		}
		if (wall < 0) return null;
		for (double drop = 0.5; drop <= deep; drop += 0.5) {
			if (Math.abs(Math.atan2(drop, wall + 0.5) - down) > wide) continue;
			boolean open = true;
			for (int k = 0; k <= 4 && open; k++) open = s.free(feet.add(ahead.scale(wall + k * 0.9)).subtract(0, drop, 0));
			if (!open) continue;
			// Not right along the edge where there is a little more room.
			if (s.free(feet.add(ahead.scale(wall)).subtract(0, drop + 0.5, 0)) && s.free(feet.add(ahead.scale(wall + 1.8)).subtract(0, drop + 0.5, 0))) drop += 0.5;
			Vec3 in = feet.add(ahead.scale(wall + 1.5)).subtract(0, drop, 0);
			if (passes(s, feet, in)) return in;
			// First down in front of it, then in.
			Vec3 before = feet.add(ahead.scale(Math.max(0, wall - 1))).subtract(0, drop, 0);
			if (before.distanceTo(feet) > 0.6 && passes(s, feet, before) && passes(s, before, in)) return before;
		}
		return null;
	}

	// ------------------------------------------------------------------ where to hold on to

	/**
	 * The best place for the next web.
	 *
	 * @param ahead flat and of length 1: where it should lead
	 * @param side  flat and of length 1: the side of the hand whose turn it is
	 * @param pitch 1 looks up, -1 looks down
	 * @param high  how much higher or lower than now the bow should end
	 * @return null where there is nothing at all
	 */
	public static Bow find(Space s, Vec3 feet, double eyes, Vec3 speed, Vec3 ahead, Vec3 side, double pitch, double high) {
		Vec3 eye = feet.add(0, eyes, 0);
		double rise = 43 + pitch * 14, ground = feet.y - s.under(feet, 60);
		List<Spot> spots = new ArrayList<>();
		for (double up = 10; up <= 82; up += 8) for (double turn : new double[]{12, 0, 26, -14, 42}) {
			Vec3 way = way(ahead, side, up, turn), at = s.hit(eye, eye.add(way.scale(46)));
			if (at == null) continue;
			double far = at.distanceTo(eye);
			if (far < 3 || at.y - eye.y < 1.4) continue;
			spots.add(new Spot(at, true, turn, up, -Math.abs(up - rise) * 0.03 - Math.abs(far - 16) * 0.05 - Math.abs(turn - 12) * 0.015 - Math.max(0, 7 - (at.y - ground)) * 0.2));
		}
		spots.sort(Comparator.comparingDouble(Spot::good).reversed());
		List<Spot> tries = new ArrayList<>(spots.subList(0, Math.min(TRIES, spots.size())));
		// Under a low roof only the flat ones work, and from far away they look like the worst.
		spots.stream().skip(TRIES).filter(p -> p.up < 34).limit(LOW_TRIES).forEach(tries::add);
		// Where there is nothing the web goes to the sky, somewhere everybody would swear a house stands.
		double far = 15 + Math.min(1.5, speed.horizontalDistance()) * 4;
		for (double up : new double[]{rise, rise + 16, rise - 12}) {
			Vec3 at = eye.add(way(ahead, side, up, 8).scale(far));
			if (s.hit(eye, at) == null) tries.add(new Spot(at, false, 8, up, 0));
		}
		Bow best = null;
		for (Spot p : tries) {
			Bow bow = fly(s, feet, eyes, speed, ahead, p, pitch, high);
			if (best == null || bow.good > best.good) best = bow;
		}
		return best;
	}

	private static Vec3 way(Vec3 ahead, Vec3 side, double up, double turn) {
		double a = Math.toRadians(up), t = Math.toRadians(turn);
		return ahead.scale(Math.cos(t)).add(side.scale(Math.sin(t))).scale(Math.cos(a)).add(0, Math.sin(a), 0);
	}

	/** Flies through a bow and through the moment after it. */
	private static Bow fly(Space s, Vec3 feet, double eyes, Vec3 speed, Vec3 ahead, Spot spot, double pitch, double high) {
		Vec3 at = feet, v = speed;
		double rope = spot.at.distanceTo(feet.add(0, eyes, 0)), ground = feet.y - s.under(feet, 24);
		int age = 0, hit = -1;
		boolean lands = false;
		while (hit < 0) {
			age++;
			if (age % 5 == 0) ground = at.y - s.under(at, 24);
			v = v.add(0, -PULL, 0);
			if (v.length() < 1.2) v = v.add(ahead.scale(0.045));
			rope = tighten(rope, spot.at.y, ground, eyes);
			v = pull(at.add(0, eyes, 0), v, spot.at, rope, age);
			Vec3 next = at.add(v);
			if (next.y < ground + 0.1) {
				lands = true;
				break;
			}
			if (!passes(s, at, next)) hit = age;
			else at = next;
			if (over(at.add(0, eyes, 0), v, spot.at, rope, age)) break;
		}
		int bow = age;
		if (hit < 0 && !lands) {
			v = leave(v, feet.y + high - at.y, pitch, room(s, at, eyes, v));
			for (int i = 0; i < 10 && hit < 0; i++) {
				v = v.add(0, -AIR, 0);
				Vec3 next = at.add(v);
				age++;
				if (next.y < ground + 0.1) break;
				if (!passes(s, at, next)) hit = age;
				else at = next;
			}
		}
		double good = Math.min(28, at.subtract(feet).dot(ahead)) * 0.22 - Math.abs(at.y - feet.y - high) * 0.1 - Math.abs(spot.turn - 12) * 0.012 + (spot.real ? 1.5 : 0);
		if (hit >= 0) good += -10 + hit * 0.15;
		if (lands) good -= 4;
		if (bow < 10) good -= 2;
		return new Bow(spot.at, hit < 0, good, at);
	}
}
