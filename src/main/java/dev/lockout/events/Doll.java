package dev.lockout.events;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A body without any strength in it: boxes that hang on each other by joints, fall, roll and stay lying on the blocks of the
 * world. The boxes are rigid, joints and contacts are solved by moving them directly (extended position based dynamics),
 * which stays calm even when somebody is thrown against a wall. Everything is in blocks and ticks.
 */
public final class Doll {
	private static final double GRAVITY = 0.08, FASTEST = 4;
	/** Nobody gets faster than this by rolling alone. */
	private static final double FAST = 1.1;
	/** Steps within one tick. Many small ones are what makes the joints stiff. */
	private static final int STEPS = 12;
	private static final double H = 1.0 / STEPS;
	private static final double FRICTION = 0.6, SLIDING = 0.22, BOUNCE = 0.3;
	/** How far something that is stuck in a wall gets out per step. */
	private static final double FREE = 0.012;

	/** One rigid box. */
	public static final class Part {
		public final Vector3d at = new Vector3d(), before = new Vector3d();
		public final Quaterniond turn = new Quaterniond(), turnBefore = new Quaterniond();
		public final Vector3d half;
		final Vector3d speed = new Vector3d(), spin = new Vector3d();
		private final Vector3d last = new Vector3d(), inertia;
		private final Quaterniond lastTurn = new Quaterniond();
		private final List<Vector3d> skin = new ArrayList<>();
		private final double light;

		// How it hangs on the trunk, both ends seen from the middle of their box.
		private Vector3d anchor, end;
		/** Middle of the cone it can move in, in the frame of the trunk, and its own long axis. */
		private Vector3d rest, axis;
		private double cone;
		/** Its turn against the trunk without any twist. */
		private Quaterniond neutral;

		private boolean wet;

		Part(Vector3d at, Quaterniond turn, Vector3d half, double density) {
			this.half = half;
			this.at.set(at);
			before.set(at);
			this.turn.set(turn).normalize();
			turnBefore.set(this.turn);
			double mass = Math.max(0.002, 8 * half.x * half.y * half.z * density), x = half.x * half.x, y = half.y * half.y, z = half.z * half.z;
			light = 1 / mass;
			// A little more than the truth, thin sticks would tremble otherwise.
			double third = mass / 3 * 1.4;
			inertia = new Vector3d(1 / (third * (y + z)), 1 / (third * (x + z)), 1 / (third * (x + y)));
			int nx = points(half.x), ny = points(half.y), nz = points(half.z);
			for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) for (int k = 0; k < nz; k++) {
				if (i > 0 && i < nx - 1 && j > 0 && j < ny - 1 && k > 0 && k < nz - 1) continue;
				skin.add(new Vector3d(half.x * (2.0 * i / (nx - 1) - 1), half.y * (2.0 * j / (ny - 1) - 1), half.z * (2.0 * k / (nz - 1) - 1)));
			}
		}

		private static int points(double half) {
			return Math.clamp((int) Math.ceil(2 * half / 0.34) + 1, 2, 5);
		}

		private Vector3d lever(Vector3d world) {
			Vector3d v = turn.transformInverse(world, new Vector3d());
			return turn.transform(v.mul(inertia));
		}

		/** How easily the point at this lever gives way in one direction. */
		private double gives(Vector3d r, Vector3d n) {
			Vector3d c = new Vector3d(r).cross(n);
			return light + c.dot(lever(c));
		}

		private void shift(Vector3d push, Vector3d r) {
			at.fma(light, push);
			rotate(lever(new Vector3d(r).cross(push)));
		}

		private void rotate(Vector3d by) {
			Quaterniond d = new Quaterniond(by.x, by.y, by.z, 0).mul(turn);
			turn.set(turn.x + 0.5 * d.x, turn.y + 0.5 * d.y, turn.z + 0.5 * d.z, turn.w + 0.5 * d.w).normalize();
		}

		private void kick(Vector3d push, Vector3d r) {
			speed.fma(light, push);
			spin.add(lever(new Vector3d(r).cross(push)));
		}

		private Vector3d speedAt(Vector3d r) {
			return new Vector3d(spin).cross(r).add(speed);
		}

		/** Between the last tick and this one. */
		public Vector3d at(double partial) {
			return new Vector3d(before).lerp(at, partial);
		}

		public Quaterniond turn(double partial) {
			return new Quaterniond(turnBefore).slerp(turn, partial);
		}
	}

	private record Contact(Part part, Vector3d r, Vector3d n, double into) {
	}

	/** What the water does to somebody, as the change of the speed in one tick, or null if there is none. */
	public interface Water {
		Vec3 at(Vec3 pos);
	}

	public final Part trunk;
	/** Head, arms and legs. */
	public final List<Part> limbs = new ArrayList<>();
	private final List<Part> all = new ArrayList<>();
	private final List<Contact> contacts = new ArrayList<>();
	/** Whether something carries it, and how hard it has just hit something. */
	public boolean grounded;
	public double impact;
	public Vec3 impactAt = Vec3.ZERO;
	private int age;
	/** On a slope the ground holds nobody. */
	private double friction = FRICTION;
	private int calm;
	private Vector3d mark;

	public Doll(Vector3d at, Quaterniond turn, Vector3d half) {
		trunk = new Part(at, turn, half, 1);
		all.add(trunk);
	}

	/**
	 * @param joint where it hangs on the trunk, in the world
	 * @param rest  middle of the cone it can move in, in the frame of the trunk
	 * @param cone  how far it can get away from there, in radians
	 */
	public Part limb(Vector3d at, Quaterniond turn, Vector3d half, Vector3d joint, Vector3d rest, double cone, Quaterniond neutral, double density) {
		Part p = new Part(at, turn, half, density);
		p.anchor = trunk.turn.transformInverse(new Vector3d(joint).sub(trunk.at));
		p.end = p.turn.transformInverse(new Vector3d(joint).sub(p.at));
		p.axis = new Vector3d(p.end).negate();
		if (p.axis.lengthSquared() < 1e-8) p.axis.set(0, 1, 0);
		p.axis.normalize();
		p.rest = new Vector3d(rest).normalize();
		p.cone = cone;
		p.neutral = new Quaterniond(neutral);
		limbs.add(p);
		all.add(p);
		return p;
	}

	// ------------------------------------------------------------------ from outside

	public Vec3 center() {
		return new Vec3(trunk.at.x, trunk.at.y, trunk.at.z);
	}

	/** How high the middle of the trunk is when it lies flat. */
	public double low() {
		return Math.min(trunk.half.x, Math.min(trunk.half.y, trunk.half.z));
	}

	public Vec3 speed() {
		return new Vec3(trunk.speed.x, trunk.speed.y, trunk.speed.z);
	}

	public void push(Vec3 by) {
		for (Part p : all) p.speed.add(by.x, by.y, by.z);
	}

	/** A blow: everything flies, and what has been hit flies first. */
	public void hit(Vec3 where, Vec3 by) {
		push(by);
		Part next = trunk;
		double nearest = Double.MAX_VALUE;
		Vector3d to = new Vector3d(where.x, where.y, where.z);
		for (Part p : all) {
			Vector3d in = p.turn.transformInverse(new Vector3d(to).sub(p.at));
			double far = Math.max(Math.abs(in.x) - p.half.x, Math.max(Math.abs(in.y) - p.half.y, Math.abs(in.z) - p.half.z));
			if (far >= nearest) continue;
			nearest = far;
			next = p;
		}
		Vector3d r = new Vector3d(to).sub(next.at);
		double reach = next.half.length();
		if (r.length() > reach) r.normalize(reach);
		next.kick(new Vector3d(by.x, by.y, by.z).mul(0.9 / next.light), r);
	}

	public void spin(Vec3 by) {
		Vector3d axis = new Vector3d(by.x, by.y, by.z);
		for (Part p : all) {
			p.spin.add(axis);
			p.speed.add(new Vector3d(axis).cross(new Vector3d(p.at).sub(trunk.at)));
		}
	}

	/** Moves everything without any speed. */
	public void carry(Vec3 by) {
		for (Part p : all) p.at.add(by.x, by.y, by.z);
	}

	/**
	 * Mountains are made of steps, and a body would stay lying on every single one. So it gets the pull that a smooth slope
	 * would have, and starts to roll. Whoever does not get anywhere for a while is left alone.
	 *
	 * @param down how far the ground goes down per block, in the direction in which it does
	 */
	public void slope(Vec3 down) {
		if (mark == null || mark.distanceSquared(trunk.at) > 0.36) {
			mark = new Vector3d(trunk.at);
			calm = 0;
		} else calm++;
		double steep = Math.min(1.6, down.horizontalDistance());
		friction = FRICTION;
		if (steep < 0.25 || calm > 26) return;
		friction = Math.max(SLIDING, FRICTION - (steep - 0.25) * 0.9);
		Vec3 way = down.multiply(1, 0, 1).normalize();
		double along = trunk.speed.x * way.x + trunk.speed.z * way.z, cos = 1 / Math.sqrt(1 + steep * steep);
		double pull = GRAVITY * steep * cos * Math.clamp(1 - along / FAST, 0, 1);
		push(new Vec3(way.x * cos, -steep * cos, way.z * cos).scale(pull));
		// Caught behind an edge while the mountain still goes on: over it.
		if (steep > 0.45 && calm % 7 == 6) push(new Vec3(way.x * 0.24, 0.3, way.z * 0.24));
		// Head over heels, as fast as it goes down.
		Vec3 axis = new Vec3(way.z, 0, -way.x);
		double turns = trunk.spin.x * axis.x + trunk.spin.z * axis.z, wanted = Math.min(0.42, 0.12 + along * 0.7);
		if (turns < wanted) spin(axis.scale(Math.min(0.09, (wanted - turns) * 0.35)));
	}

	/** Suddenly somewhere else. Nothing is drawn in between. */
	public void jump(Vec3 by) {
		carry(by);
		for (Part p : all) p.before.add(by.x, by.y, by.z);
	}

	/** Stays exactly as it is. */
	public void freeze() {
		for (Part p : all) {
			p.before.set(p.at);
			p.turnBefore.set(p.turn);
		}
	}

	/** Gently towards the place where it should be, for those who only watch. */
	public void lead(Vec3 goal, Vec3 motion) {
		Vec3 way = goal.subtract(center());
		if (way.lengthSqr() > 16) {
			jump(way);
			return;
		}
		double far = way.length(), slack = 0.12;
		if (far < slack) return;
		Vec3 pull = way.scale((far - slack) / far * 0.22).add(motion.subtract(speed()).scale(Math.min(0.35, far * 0.3)));
		push(pull);
	}

	// ------------------------------------------------------------------ one tick

	/** @param walls all boxes that somebody can run into within a space */
	public void tick(Function<AABB, List<AABB>> walls, Water water) {
		age++;
		grounded = false;
		impact = 0;
		double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
		for (Part p : all) {
			p.before.set(p.at);
			p.turnBefore.set(p.turn);
			if (p.speed.length() > FASTEST) p.speed.normalize(FASTEST);
			if (p.spin.length() > 2.5) p.spin.normalize(2.5);
			double big = p.half.length() + p.speed.length() + 0.3;
			x0 = Math.min(x0, p.at.x - big);
			y0 = Math.min(y0, p.at.y - big);
			z0 = Math.min(z0, p.at.z - big);
			x1 = Math.max(x1, p.at.x + big);
			y1 = Math.max(y1, p.at.y + big);
			z1 = Math.max(z1, p.at.z + big);
			Vec3 flow = water == null ? null : water.at(new Vec3(p.at.x, p.at.y, p.at.z));
			p.wet = flow != null;
			if (flow != null) {
				p.speed.mul(0.86).add(flow.x, flow.y, flow.z);
				p.spin.mul(0.86);
				grounded = true;
			}
		}
		List<AABB> near = walls.apply(new AABB(x0, y0, z0, x1, y1, z1));
		for (int i = 0; i < STEPS; i++) step(near);
		for (Part p : all) if (!p.at.isFinite() || !p.turn.isFinite()) {
			// Has never been seen, but nobody should vanish because of it.
			p.at.set(p.before);
			p.turn.set(p.turnBefore);
			p.speed.zero();
			p.spin.zero();
		}
	}

	private void step(List<AABB> walls) {
		contacts.clear();
		for (Part p : all) {
			p.last.set(p.at);
			p.lastTurn.set(p.turn);
			p.speed.mul(1 - 0.02 * H);
			p.spin.mul(1 - 0.05 * H);
			if (!p.wet) p.speed.y -= GRAVITY * H;
			p.at.fma(H, p.speed);
			p.rotate(new Vector3d(p.spin).mul(H));
		}
		for (Part p : limbs) {
			limit(p);
			joint(p);
		}
		for (Part p : all) collide(p, walls);
		for (Part p : limbs) joint(p);
		for (Part p : all) {
			p.speed.set(p.at).sub(p.last).div(H);
			Quaterniond d = new Quaterniond(p.turn).mul(new Quaterniond(p.lastTurn).conjugate());
			p.spin.set(d.x, d.y, d.z).mul((d.w < 0 ? -2 : 2) / H);
		}
		for (Contact c : contacts) bounce(c);
		for (Part p : limbs) tire(p);
	}

	private void joint(Part p) {
		Vector3d a = trunk.turn.transform(p.anchor, new Vector3d()), b = p.turn.transform(p.end, new Vector3d());
		Vector3d gap = new Vector3d(p.at).add(b).sub(trunk.at).sub(a);
		double far = gap.length();
		if (far < 1e-9) return;
		Vector3d n = gap.div(far, new Vector3d()), push = new Vector3d(n).mul(far / (trunk.gives(a, n) + p.gives(b, n)));
		trunk.shift(push, a);
		p.shift(push.negate(), b);
	}

	/** Neither arms through the back nor heads all the way round. */
	private void limit(Part p) {
		Vector3d goal = trunk.turn.transform(p.rest, new Vector3d()), is = p.turn.transform(p.axis, new Vector3d());
		double angle = goal.angle(is);
		if (angle > p.cone) {
			Vector3d n = new Vector3d(is).cross(goal);
			if (n.lengthSquared() > 1e-10) together(p, n.normalize(), Math.min(0.12, (angle - p.cone) * 0.6));
		}
		// The rest of the turn is a twist around its own axis.
		Quaterniond now = new Quaterniond(trunk.turn).conjugate().mul(p.turn).mul(new Quaterniond(p.neutral).conjugate());
		Vector3d own = p.neutral.transform(p.axis, new Vector3d());
		double twist = 2 * Math.atan2(now.x * own.x + now.y * own.y + now.z * own.z, now.w);
		if (twist > Math.PI) twist -= 2 * Math.PI;
		if (twist < -Math.PI) twist += 2 * Math.PI;
		if (Math.abs(twist) > 0.7) together(p, is, Math.clamp((Math.abs(twist) - 0.7) * -0.3 * Math.signum(twist), -0.06, 0.06));
	}

	/** Turns a limb around an axis, and the trunk the other way, as much as each of them weighs. */
	private void together(Part p, Vector3d n, double angle) {
		double a = n.dot(p.lever(new Vector3d(n))), b = n.dot(trunk.lever(new Vector3d(n)));
		Vector3d push = new Vector3d(n).mul(angle / (a + b));
		p.rotate(p.lever(new Vector3d(push)));
		trunk.rotate(trunk.lever(push.negate()));
	}

	/** Joints rub a little. For the first moment there is still some life in them. */
	private void tire(Part p) {
		Vector3d differ = new Vector3d(p.spin).sub(trunk.spin);
		double far = differ.length();
		if (far < 1e-9) return;
		Vector3d n = differ.div(far, new Vector3d());
		double stiff = age < 4 ? 0.5 : 0.1, a = n.dot(p.lever(new Vector3d(n))), b = n.dot(trunk.lever(new Vector3d(n)));
		Vector3d push = n.mul(-far * stiff * H / (a + b));
		p.spin.add(p.lever(new Vector3d(push)));
		trunk.spin.add(trunk.lever(push.negate()));
	}

	private void collide(Part p, List<AABB> walls) {
		double big = p.half.length();
		boolean near = false;
		for (AABB b : walls) if (p.at.x + big > b.minX && p.at.x - big < b.maxX && p.at.y + big > b.minY && p.at.y - big < b.maxY && p.at.z + big > b.minZ && p.at.z - big < b.maxZ) {
			near = true;
			break;
		}
		if (!near) return;
		for (Vector3d local : p.skin) {
			Vector3d r = p.turn.transform(local, new Vector3d()), at = new Vector3d(p.at).add(r);
			AABB in = inside(walls, at);
			if (in == null) continue;
			Vector3d was = p.lastTurn.transform(local, new Vector3d()).add(p.last), way = new Vector3d(at).sub(was);
			Vector3d n = new Vector3d();
			double deep = out(walls, in, at, was, n);
			if (deep <= 0) continue;
			double into = -way.dot(n);
			if (into < -1e-9 && deep > FREE) into = 0;
			deep = Math.min(deep, Math.max(0, into) + FREE);
			p.shift(new Vector3d(n).mul(deep / p.gives(r, n)), r);
			// Friction holds a point where it was, as well as the pressure allows.
			Vector3d slip = p.turn.transform(local, new Vector3d()).add(p.at).sub(was);
			slip.fma(-slip.dot(n), n);
			double far = slip.length();
			if (far > 1e-9) {
				Vector3d t = slip.div(far, new Vector3d());
				p.shift(t.mul(-Math.min(far, friction * deep) / p.gives(r, t)), r);
			}
			if (n.y > 0.5) grounded = true;
			double fast = into / H;
			if (fast > impact) {
				impact = fast;
				impactAt = new Vec3(at.x, at.y, at.z);
			}
			contacts.add(new Contact(p, r, n, fast));
		}
	}

	private static AABB inside(List<AABB> walls, Vector3d v) {
		for (AABB b : walls) if (v.x > b.minX && v.x < b.maxX && v.y > b.minY && v.y < b.maxY && v.z > b.minZ && v.z < b.maxZ) return b;
		return null;
	}

	/** The way out of a block: back through the side it came in, never into the next block. */
	private static double out(List<AABB> walls, AABB b, Vector3d at, Vector3d was, Vector3d n) {
		double best = Double.MAX_VALUE, deep = 0;
		for (int side = 0; side < 6; side++) {
			double far = switch (side) {
				case 0 -> b.maxY - at.y;
				case 1 -> at.y - b.minY;
				case 2 -> at.x - b.minX;
				case 3 -> b.maxX - at.x;
				case 4 -> at.z - b.minZ;
				default -> b.maxZ - at.z;
			};
			boolean came = switch (side) {
				case 0 -> was.y >= b.maxY;
				case 1 -> was.y <= b.minY;
				case 2 -> was.x <= b.minX;
				case 3 -> was.x >= b.maxX;
				case 4 -> was.z <= b.minZ;
				default -> was.z >= b.maxZ;
			};
			double cost = came ? far : far + 1;
			if (cost >= best) continue;
			double x = side == 2 ? -1 : side == 3 ? 1 : 0, y = side == 0 ? 1 : side == 1 ? -1 : 0, z = side == 4 ? -1 : side == 5 ? 1 : 0;
			if (inside(walls, new Vector3d(at.x + x * (far + 1e-3), at.y + y * (far + 1e-3), at.z + z * (far + 1e-3))) != null) continue;
			best = cost;
			deep = far;
			n.set(x, y, z);
		}
		return deep;
	}

	private void bounce(Contact c) {
		Vector3d v = c.part.speedAt(c.r);
		double now = v.dot(c.n), wanted = c.into > 0.22 ? c.into * BOUNCE : 0;
		// Getting out of a wall is no reason to fly away from it.
		if (now > wanted + 0.05 || now < wanted) c.part.kick(new Vector3d(c.n).mul((wanted - now) / c.part.gives(c.r, c.n)), c.r);
		c.part.spin.mul(1 - 0.02 * H * 12 / Math.max(1, contacts.size()));
	}
}
