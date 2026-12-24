package dev.lockout.events;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The rails of the roller coaster. Server and client build the same curve from the same points and let the train roll
 * down it with the same sums, so nothing but the points has to be sent.
 */
public final class Track {
	/** Blocks between two samples. */
	public static final double GRID = 0.5;
	/** Half the width a cart can use. */
	public static final double WIDE = 2.1;
	public static final int FIRST_RING = 78;
	public static final int RING_GAP = 15;
	private static final Vec3 SKY = new Vec3(0, 1, 0);

	public record Ring(double s, double off) {
	}

	private final List<Vec3> knots = new ArrayList<>();
	private final List<Vec3> spots = new ArrayList<>();
	private final List<Vec3> ways = new ArrayList<>();
	private final List<Vec3> ups = new ArrayList<>();
	/** Segments that are already turned into samples. */
	private int done;
	private Vec3 last;
	private double rest;
	private boolean closed;
	/** The chain pulls until here. */
	public double lift;

	public List<Vec3> knots() {
		return knots;
	}

	public static Vec3 round(Vec3 v) {
		return new Vec3(Math.round(v.x * 16) / 16.0, Math.round(v.y * 16) / 16.0, Math.round(v.z * 16) / 16.0);
	}

	public void add(Vec3 knot) {
		knots.add(round(knot));
		while (done < knots.size() - 3) segment(done++);
	}

	/** No more points. The last one is where the train stops. */
	public void close() {
		if (closed) return;
		closed = true;
		int n = knots.size();
		knots.add(knots.get(n - 1).scale(2).subtract(knots.get(n - 2)));
		while (done < knots.size() - 3) segment(done++);
		knots.removeLast();
	}

	public boolean closed() {
		return closed;
	}

	private void segment(int i) {
		Vec3 a = knots.get(i), b = knots.get(i + 1), c = knots.get(i + 2), d = knots.get(i + 3);
		int steps = Math.max(8, (int) (b.distanceTo(c) / 0.05));
		for (int k = 0; k < steps; k++) {
			double t = k / (double) steps, t2 = t * t, t3 = t2 * t;
			Vec3 p = b.scale(2).add(c.subtract(a).scale(t)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(t2)).add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(t3)).scale(0.5);
			if (last == null) {
				last = p;
				rest = 0;
				sample(p);
				continue;
			}
			rest += p.distanceTo(last);
			last = p;
			if (rest < GRID) continue;
			rest -= GRID;
			sample(p);
		}
	}

	private void sample(Vec3 p) {
		int n = spots.size();
		spots.add(p);
		if (n == 0) {
			Vec3 way = knots.get(2).subtract(knots.get(1)).normalize();
			ways.add(way);
			ups.add(SKY);
			return;
		}
		Vec3 way = p.subtract(spots.get(n - 1)).normalize(), before = ways.get(n - 1);
		ways.add(way);
		// Carried along, so it also survives a loop.
		Vec3 up = ups.get(n - 1);
		up = up.subtract(way.scale(up.dot(way))).normalize();
		if (up.y > 0 && Math.abs(way.y) < 0.86) {
			// Leans into the curve.
			Vec3 bend = way.subtract(before).multiply(1, 0, 1).scale(1 / GRID);
			Vec3 want = SKY.add(bend.scale(9));
			want = want.subtract(way.scale(want.dot(way))).normalize();
			up = up.lerp(want, 0.09).normalize();
		}
		ups.add(up);
	}

	/** How far the finished rails reach. */
	public double length() {
		return Math.max(0, (spots.size() - 2) * GRID);
	}

	private Vec3 read(List<Vec3> list, double s) {
		if (list.isEmpty()) return Vec3.ZERO;
		double i = Math.clamp(s / GRID, 0, list.size() - 1.001);
		int n = (int) i;
		return list.get(n).lerp(list.get(Math.min(n + 1, list.size() - 1)), i - n);
	}

	public Vec3 spot(double s) {
		return read(spots, s);
	}

	public Vec3 way(double s) {
		return read(ways, s).normalize();
	}

	public Vec3 up(double s) {
		return read(ups, s).normalize();
	}

	/** To the right of somebody who sits in the train. */
	public Vec3 right(double s) {
		return way(s).cross(up(s)).normalize();
	}

	/** One tick. @return the new speed in blocks per tick */
	public double roll(double s, double v) {
		if (closed && s > length() - 34) return Math.max(0.1, Math.min(v, 0.16 + (length() - s) * 0.03));
		if (s < lift) return v + (0.58 - v) * 0.08;
		double slope = way(s).y;
		v += -slope * 0.034 - (v - 0.95) * 0.02;
		return Math.clamp(v, 0.62, 1.5);
	}

	/** Gold hangs where the rails are not too steep. */
	public Ring ring(int i, long seed) {
		Random r = new Random(seed * 31 + i / 3);
		int pattern = r.nextInt(4), k = i % 3;
		double side = r.nextBoolean() ? 1 : -1;
		double off = switch (pattern) {
			case 0 -> (k - 1) * side * 1.6;
			case 1 -> side * 1.6;
			case 2 -> k == 1 ? side * 1.5 : 0;
			default -> k % 2 == 0 ? side * 1.6 : -side * 1.6;
		};
		return new Ring(FIRST_RING + i * RING_GAP, off);
	}
}
