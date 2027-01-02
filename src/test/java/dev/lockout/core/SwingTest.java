package dev.lockout.core;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwingTest {
	private static final double EYES = 1.62;
	private static final Vec3 EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);

	private interface Blocks {
		boolean solid(int x, int y, int z);
	}

	private record World(Blocks blocks) implements Swing.Space {
		@Override
		public boolean free(Vec3 feet) {
			for (int x = floor(feet.x - 0.3); x <= floor(feet.x + 0.3); x++) for (int y = floor(feet.y + 0.01); y <= floor(feet.y + 1.79); y++) for (int z = floor(feet.z - 0.3); z <= floor(feet.z + 0.3); z++) if (blocks.solid(x, y, z)) return false;
			return true;
		}

		@Override
		public double under(Vec3 feet, double most) {
			Vec3 hit = hit(feet.add(0, 0.05, 0), feet.subtract(0, most, 0));
			return hit == null ? most : feet.y - hit.y;
		}

		@Override
		public Vec3 hit(Vec3 from, Vec3 to) {
			int parts = (int) Math.ceil(from.distanceTo(to) / 0.05);
			for (int i = 0; i <= parts; i++) {
				Vec3 at = from.lerp(to, i / (double) parts);
				if (blocks.solid(floor(at.x), floor(at.y), floor(at.z))) return at;
			}
			return null;
		}

		private static int floor(double v) {
			return (int) Math.floor(v);
		}
	}

	/** A cliff at x = 12 that reaches up to the sky, with a cave at its foot that is so many blocks high. */
	private static World cliff(int high) {
		return new World((x, y, z) -> y < 60 || x >= 12 && y >= 60 + high);
	}

	/** Flies like the client does: keeps the opening until it is there, then flat and on. A wall takes the speed, more than a touch is too much. */
	private static Vec3 fly(World w, Vec3 feet, Vec3 speed, double down) {
		Vec3 to = null;
		int touched = 0;
		for (int i = 0; i < 60 && feet.x <= 16; i++) {
			if (to == null || feet.distanceTo(to) < Math.max(0.9, speed.length() * 0.8)) {
				boolean was = to != null;
				to = Swing.below(w, feet, EAST, was ? 0.6 : down, was ? 1.2 : 0.5, 18, 16);
				if (to == null && was) speed = EAST.scale(Math.clamp(speed.length(), 0.7, 1.2)).add(0, Math.max(speed.y * 0.3, -0.12), 0);
			}
			speed = to == null ? new Vec3(speed.x, Math.max(speed.y - 0.02, -0.1), speed.z) : Swing.dive(speed, feet, to);
			if (!w.free(feet.add(speed))) {
				assertTrue(++touched < 3, "hangs on something at " + feet);
				speed = new Vec3(0, w.free(feet.add(0, speed.y, 0)) ? Math.min(speed.y, -0.1) : 0, 0);
				to = null;
				down = 1;
			}
			feet = feet.add(speed);
		}
		return feet;
	}

	@Test
	void swingsOverOpenLand() {
		World w = new World((x, y, z) -> y < 60);
		Swing.Bow bow = Swing.find(w, new Vec3(0, 72, 0), EYES, new Vec3(0.7, -0.2, 0), EAST, SOUTH, 0, 0);
		assertNotNull(bow);
		assertTrue(bow.clear());
		assertTrue(bow.end().x > 14, "far ahead: " + bow.end());
		assertTrue(bow.end().y > 64, "and not down to the ground: " + bow.end());
	}

	@Test
	void goesInUnderTheEdge() {
		for (int high : new int[]{4, 6, 9}) for (double y : new double[]{64, 67, 70}) {
			if (y < 60 + high) continue;
			World w = cliff(high);
			double down = Math.atan2(y - 60 - high / 2.0, 12);
			Vec3 end = fly(w, new Vec3(0, y, 0.5), new Vec3(0.8, 0.1, 0), down);
			assertTrue(end.x > 16 && end.y < 60 + high, "cave of " + high + " from " + y + " ends at " + end);
		}
	}

	@Test
	void findsItAlsoRightAtTheWall() {
		// The wall has taken the speed already, as it does in the game.
		World w = cliff(5);
		Vec3 end = fly(w, new Vec3(11.2, 66, 0.5), new Vec3(0, -0.35, 0), 1);
		assertTrue(end.x > 16, "ends at " + end);
	}

	@Test
	void aWallWithoutAWayThroughIsAWall() {
		World w = new World((x, y, z) -> y < 60 || x >= 12);
		assertNull(Swing.below(w, new Vec3(0, 70, 0.5), EAST, 0.4, 0.5, 18, 16));
		Swing.Bow bow = Swing.find(w, new Vec3(0, 70, 0.5), EYES, new Vec3(0.8, 0, 0), EAST, SOUTH, 0, 0);
		assertNotNull(bow);
		assertFalse(bow.clear());
	}

	@Test
	void whoeverLooksElsewhereIsLeftAlone() {
		assertNull(Swing.below(cliff(4), new Vec3(0, 75, 0.5), EAST, -0.2, 0.5, 18, 16));
	}

	@Test
	void noticesTheEdgeBeforeItHits() {
		World w = cliff(5);
		assertTrue(Swing.hits(w, new Vec3(0, 72, 0.5), new Vec3(1, 0.3, 0), 20) > 0);
		assertEquals(-1, Swing.hits(new World((x, y, z) -> y < 60), new Vec3(0, 72, 0.5), new Vec3(1, 0.3, 0), 10));
	}

	@Test
	void swingsInsideOfACave() {
		World w = new World((x, y, z) -> y < 60 || y >= 72);
		Swing.Bow bow = Swing.find(w, new Vec3(0, 66, 0.5), EYES, new Vec3(0.7, -0.3, 0), EAST, SOUTH, 0, 0);
		assertNotNull(bow);
		assertTrue(bow.clear() && bow.anchor().y > 71, "holds on to the ceiling: " + bow);
		assertTrue(bow.end().x > 8);
	}

	@Test
	void letsGoSoThatTheHeadStaysFree() {
		Vec3 v = Swing.leave(new Vec3(1, 0.5, 0), 10, 0, 2);
		double y = 0, high = 0;
		for (double up = v.y; up > 0; up -= Swing.AIR) high = Math.max(high, y += up);
		assertTrue(high < 2.1, "gets " + high + " blocks higher");
		assertTrue(Swing.leave(new Vec3(1, 0.5, 0), 10, -0.8, 20).y < 0.1, "looking down goes down");
	}
}
