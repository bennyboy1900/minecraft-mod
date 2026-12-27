package dev.lockout.events;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whoever goes limp has to come to rest on the ground, in one piece. */
class DollTest {
	private static final double FAR = 1000;

	private static List<AABB> floor(AABB in) {
		List<AABB> list = new java.util.ArrayList<>();
		for (int x = (int) Math.floor(in.minX); x < in.maxX; x++) for (int z = (int) Math.floor(in.minZ); z < in.maxZ; z++) for (int y = (int) Math.floor(in.minY); y < in.maxY; y++) if (y < height(x)) list.add(new AABB(x, y, z, x + 1, y + 1, z + 1));
		return list;
	}

	/** Flat, then stairs going down, then flat again. */
	private static int height(int x) {
		return x < 1000 ? 64 : Math.max(58, 64 - (x - 999));
	}

	static Doll person(Vector3d feet, Quaterniond turn) {
		double px = 0.9375 / 16;
		Function<Vector3d, Vector3d> to = v -> turn.transform(v.mul(px)).add(feet);
		Doll d = new Doll(to.apply(new Vector3d(0, 18, 0)), turn, new Vector3d(4, 6, 2).mul(px));
		d.limb(to.apply(new Vector3d(0, 28, 0)), turn, new Vector3d(4, 4, 4).mul(px), to.apply(new Vector3d(0, 24, 0)), new Vector3d(0, 1, 0), 0.8, new Quaterniond(), 0.4);
		for (int s = -1; s <= 1; s += 2) {
			d.limb(to.apply(new Vector3d(6 * s, 18, 0)), turn, new Vector3d(2, 6, 2).mul(px), to.apply(new Vector3d(5 * s, 22, 0)), new Vector3d(s, -0.3, 0.4), 1.7, new Quaterniond(), 0.8);
			d.limb(to.apply(new Vector3d(2 * s, 6, 0)), turn, new Vector3d(2, 6, 2).mul(px), to.apply(new Vector3d(2 * s, 12, 0)), new Vector3d(0.15 * s, -1, 0.35), 1.15, new Quaterniond(), 0.9);
		}
		return d;
	}

	private static double loose(Doll d) {
		double most = 0;
		for (Doll.Part p : d.limbs) {
			// The distance between both middles can never be more than both ways to the joint.
			most = Math.max(most, p.at.distance(d.trunk.at) - p.half.length() - d.trunk.half.length());
		}
		return most;
	}

	@Test
	void comesToRest() {
		Random random = new Random(5);
		for (int i = 0; i < 40; i++) {
			Doll d = person(new Vector3d(FAR - 40 + random.nextDouble(), 64, 0.5), new Quaterniond().rotationY(random.nextDouble() * 6));
			d.push(new Vec3(random.nextGaussian() * 0.3, i % 2 == 0 ? -1.5 : 0.4, random.nextGaussian() * 0.3));
			d.spin(new Vec3(random.nextGaussian() * 0.2, 0, random.nextGaussian() * 0.2));
			for (int t = 0; t < 100; t++) {
				d.tick(DollTest::floor, null);
				assertTrue(loose(d) < 0.05, "torn apart by " + loose(d) + " at " + t);
			}
			double y = d.trunk.at.y - 64;
			assertTrue(y > 0.05 && y < 0.8, "run " + i + " lies at " + y);
			assertTrue(d.speed().length() < 0.03, "run " + i + " still moves with " + d.speed().length());
			assertTrue(d.trunk.spin.length() < 0.08, "run " + i + " still turns with " + d.trunk.spin.length());
			for (Doll.Part p : d.limbs) assertTrue(p.at.y > 64.02, "run " + i + " limb in the ground at " + p.at.y);
			assertTrue(d.grounded);
		}
	}

	@Test
	void fallsDownStairs() {
		Doll d = person(new Vector3d(FAR - 0.6, 64, 0.5), new Quaterniond().rotationY(Math.PI / 2));
		d.push(new Vec3(0.45, 0.25, 0));
		for (int t = 0; t < 120; t++) d.tick(DollTest::floor, null);
		assertTrue(d.trunk.at.y < 62.5, "stuck at " + d.trunk.at);
	}

	/** One down, one ahead, for forty blocks. */
	@Test
	void rollsDownTheWholeMountain() {
		Function<AABB, List<AABB>> mountain = in -> {
			List<AABB> list = new java.util.ArrayList<>();
			for (int x = (int) Math.floor(in.minX); x < in.maxX; x++) for (int z = (int) Math.floor(in.minZ); z < in.maxZ; z++) list.add(new AABB(x, -9, z, x + 1, top(x), z + 1));
			return list;
		};
		for (int i = 0; i < 12; i++) {
			Doll d = person(new Vector3d(0.5, 40, 0.5), new Quaterniond().rotationY(i * 0.6));
			int moved = 0, ticks = 0;
			double most = 0;
			for (int still = 0; ticks < 700 && still < 40; ticks++) {
				double x = d.trunk.at.x;
				d.slope(new Vec3(d.grounded ? (top(x - 2) - top(x + 2)) / 4 : 0, 0, 0));
				if (ticks == 0) d.spin(new Vec3(0, 0, -0.2));
				d.tick(mountain, null);
				most = Math.max(most, d.trunk.spin.length());
				still = d.speed().length() < 0.05 ? still + 1 : 0;
			}
			System.out.println("mountain " + i + ": " + d.trunk.at + " after " + ticks + " spin " + most);
			assertTrue(d.trunk.at.y < 2 && ticks < 700, "run " + i + " stuck at " + d.trunk.at + " after " + ticks);
		}
	}

	private static double top(double x) {
		return Math.clamp(40 - Math.floor(x), 0, 40);
	}

	@Test
	void doesNotGoThroughWallsFast() {
		for (int i = 0; i < 20; i++) {
			Doll d = person(new Vector3d(FAR - 6, 90 + i * 0.37, 0.5), new Quaterniond().rotationY(i));
			d.push(new Vec3(0, -4, 0));
			for (int t = 0; t < 60; t++) d.tick(DollTest::floor, null);
			assertTrue(d.trunk.at.y > 64, "fell through to " + d.trunk.at.y);
		}
	}
}
