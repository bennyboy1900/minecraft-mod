package dev.lockout.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TracksTest {
	private static final String LIFT = "fffff" + "u".repeat(18) + "fff";

	/** Hills, and here and there a block nobody may go through. */
	private static Tracks.World world(boolean blocks) {
		return new Tracks.World() {
			@Override
			public int floor(int x, int z) {
				return land(x, z) - 24;
			}

			@Override
			public int land(int x, int z) {
				return blocks ? 70 + (int) (Math.sin(x / 23.0) * 8 + Math.cos(z / 31.0) * 8) : 64;
			}

			@Override
			public int ceiling() {
				return 300;
			}

			@Override
			public boolean blocked(int x, int y, int z) {
				return blocks && y < 200 && Math.floorMod(x, 60) < 3 && Math.floorMod(z, 60) < 3 && Math.abs(x) + Math.abs(z) > 90;
			}
		};
	}

	private static Tracks.Track alone(int dir) {
		return new Tracks(world(false)).begin(0, 64, 0, dir, LIFT, (x, z) -> 64);
	}

	@Test
	void goesWhereTheEyesGo() {
		for (int yaw = -180; yaw < 180; yaw += 15) for (int dir = 0; dir < 4; dir++) {
			Tracks.Track t = alone(dir);
			for (int i = 0; i < 40; i++) assertTrue(t.steer(yaw, 0));
			Tracks.Rail a = t.rails().getLast();
			for (int i = 0; i < 80; i++) assertTrue(t.steer(yaw, 0));
			Tracks.Rail b = t.rails().getLast();
			double went = Math.toDegrees(Math.atan2(-(b.x() - a.x()), b.z() - a.z()));
			double off = Math.abs(((went - yaw) % 360 + 540) % 360 - 180);
			assertTrue(off < 5, "looked " + yaw + " went " + went);
			assertEquals(a.y(), b.y(), 1);
		}
	}

	@Test
	void climbsAndFallsWithTheEyes() {
		for (int yaw : new int[]{0, 45, 100}) {
			Tracks.Track t = alone(0);
			int before = t.y();
			for (int i = 0; i < 60; i++) t.steer(yaw, 1);
			assertTrue(t.y() > before + 35, "up " + (t.y() - before));
			before = t.y();
			for (int i = 0; i < 40; i++) t.steer(yaw, -1);
			assertTrue(t.y() < before - 20, "down " + (t.y() - before));
		}
	}

	/** In, through and out of every rail without a gap. */
	private static void connected(List<Tracks.Rail> rails) {
		for (int i = 1; i < rails.size(); i++) {
			Tracks.Rail a = rails.get(i - 1), b = rails.get(i);
			assertEquals(i, b.index());
			assertEquals(a.out(), b.dir());
			assertTrue(a.kind() != 'u' || b.kind() != 'd', "a peak without a block to lean on");
			assertEquals(a.x() + Tracks.stepX(a.out()), b.x());
			assertEquals(a.z() + Tracks.stepZ(a.out()), b.z());
			assertEquals(a.y() + (a.kind() == 'u' ? 1 : 0), b.y() + (b.kind() == 'd' ? 1 : 0));
		}
	}

	@Test
	void neverCrossEachOther() {
		assertTrue(crowd(5) <= 0.03);
	}

	/** Some may be caught in the end when all of them want to be in the same place all the time, but still nobody crosses anybody. */
	@Test
	void neverCrossEachOtherInACrush() {
		assertTrue(crowd(1) <= 0.35);
	}

	/** @return how many had to end their ride early */
	private static double crowd(int back) {
		AtomicInteger stuck = new AtomicInteger(), rides = new AtomicInteger();
		LongStream.range(0, 8).parallel().forEach(seed -> IntStream.of(2, 4, 8).parallel().forEach(players -> {
			Random random = new Random(seed);
			Tracks.World world = world(true);
			Tracks tracks = new Tracks(world);
			List<Tracks.Track> all = new ArrayList<>();
			float[] yaw = new float[players];
			double[] grade = new double[players];
			for (int i = 0; i < players; i++) {
				// Everybody in one heap, and all start the same way.
				int x = random.nextInt(5), z = random.nextInt(5);
				Tracks.Track t = tracks.begin(x, world.land(x, z), z, (int) (seed % 4), LIFT, world::land);
				assertNotNull(t);
				all.add(t);
			}
			boolean[] over = new boolean[players];
			for (int step = 0; step < 700; step++) for (int i = 0; i < players; i++) {
				if (over[i]) continue;
				Tracks.Track t = all.get(i);
				if (random.nextInt(15) == 0) {
					// Now and then straight back into the crowd.
					Tracks.Rail r = t.rails().getLast();
					yaw[i] = random.nextInt(back + 1) == 0 ? (float) Math.toDegrees(Math.atan2(r.x(), -r.z())) : yaw[i] + random.nextInt(-120, 121);
					grade[i] = random.nextInt(3) - 1;
				}
				if (step > 500 && t.ramp()) over[i] = true;
				else if (!t.steer(yaw[i], step > 500 ? t.home() : grade[i])) {
					over[i] = true;
					stuck.incrementAndGet();
				}
				Tracks.Rail r = t.rails().getLast();
				if (r.index() % 6 == 0) t.pillar(r, r.y() - 30);
			}
			for (boolean o : over) if (!o) stuck.incrementAndGet();
			rides.addAndGet(players);
			for (int i = 0; i < players; i++) {
				List<Tracks.Rail> mine = all.get(i).rails();
				connected(mine);
				for (Tracks.Rail r : mine) assertTrue(!world.blocked(r.x(), r.y(), r.z()));
				for (int j = 0; j <= i; j++) for (Tracks.Rail a : mine) for (Tracks.Rail b : all.get(j).rails()) {
					if (i == j && Math.abs(a.index() - b.index()) < 15) continue;
					assertTrue(Math.abs(a.x() - b.x()) > Tracks.BESIDE || Math.abs(a.z() - b.z()) > Tracks.BESIDE || Math.abs(a.y() - b.y()) > Tracks.ABOVE, a + " " + b);
				}
			}
		}));
		System.out.println(stuck + " of " + rides + " rides ended early");
		return stuck.get() / (double) rides.get();
	}
}
