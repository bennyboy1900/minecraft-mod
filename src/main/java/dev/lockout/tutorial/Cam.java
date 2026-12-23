package dev.lockout.tutorial;

import net.minecraft.world.phys.Vec3;

/** One camera move, relative to the middle of the film set. Pure data, so that server and client can share the script. */
public final class Cam {
	public record View(Vec3 position, Vec3 target, float fov, float roll) {
	}

	private interface Path {
		Vec3 at(double t);
	}

	private final Path position;
	private final Path target;
	private float fovFrom = 60;
	private float fovTo = 60;
	private float rollFrom;
	private float rollTo;
	private boolean linear;

	private Cam(Path position, Path target) {
		this.position = position;
		this.target = target;
	}

	private static Path line(Vec3 a, Vec3 b) {
		return t -> a.lerp(b, t);
	}

	/** Straight move. The first three numbers are the start, the next three the end, then the same for the point it looks at. */
	public static Cam fly(double... n) {
		Vec3 to = new Vec3(n[6], n[7], n[8]);
		return new Cam(line(new Vec3(n[0], n[1], n[2]), new Vec3(n[3], n[4], n[5])), line(to, n.length > 9 ? new Vec3(n[9], n[10], n[11]) : to));
	}

	/** Through any number of points, given as x, y, z, always looking from the first to the second look point. */
	public static Cam glide(Vec3 lookFrom, Vec3 lookTo, double... points) {
		int count = points.length / 3;
		return new Cam(t -> {
			double s = Math.clamp(t, 0, 1) * (count - 1);
			int i = Math.min((int) s, count - 2);
			double u = s - i;
			return spline(point(points, i - 1), point(points, i), point(points, i + 1), point(points, i + 2), u);
		}, line(lookFrom, lookTo));
	}

	private static Vec3 point(double[] points, int i) {
		int k = Math.clamp(i, 0, points.length / 3 - 1) * 3;
		return new Vec3(points[k], points[k + 1], points[k + 2]);
	}

	private static Vec3 spline(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u) {
		double u2 = u * u;
		double u3 = u2 * u;
		return a.scale(-0.5 * u3 + u2 - 0.5 * u).add(b.scale(1.5 * u3 - 2.5 * u2 + 1)).add(c.scale(-1.5 * u3 + 2 * u2 + 0.5 * u)).add(d.scale(0.5 * u3 - 0.5 * u2));
	}

	/** Around a point. Angles in degrees, 0 is south of it, 90 is east. */
	public static Cam orbit(double x, double y, double z, double radiusFrom, double radiusTo, double angleFrom, double angleTo, double highFrom, double highTo) {
		Vec3 center = new Vec3(x, y, z);
		return new Cam(t -> {
			double a = Math.toRadians(angleFrom + (angleTo - angleFrom) * t);
			double r = radiusFrom + (radiusTo - radiusFrom) * t;
			return center.add(Math.sin(a) * r, highFrom + (highTo - highFrom) * t, Math.cos(a) * r);
		}, t -> center);
	}

	public Cam fov(double from, double to) {
		fovFrom = (float) from;
		fovTo = (float) to;
		return this;
	}

	public Cam roll(double from, double to) {
		rollFrom = (float) from;
		rollTo = (float) to;
		return this;
	}

	/** The same move somewhere else. */
	public Cam moved(double x, double y, double z) {
		Vec3 by = new Vec3(x, y, z);
		Cam cam = new Cam(t -> position.at(t).add(by), t -> target.at(t).add(by));
		return cam.fov(fovFrom, fovTo).roll(rollFrom, rollTo);
	}

	/** Constant speed instead of starting and stopping softly. */
	public Cam linear() {
		linear = true;
		return this;
	}

	/** @param t 0 at the start of the move, 1 at its end */
	public View at(double t) {
		t = Math.clamp(t, 0, 1);
		// Mostly even, with soft ends: a camera that stands still at a cut looks like a mistake.
		double s = linear ? t : 0.65 * t + 0.35 * t * t * (3 - 2 * t);
		return new View(position.at(s), target.at(s), (float) (fovFrom + (fovTo - fovFrom) * s), (float) (rollFrom + (rollTo - rollFrom) * s));
	}
}
