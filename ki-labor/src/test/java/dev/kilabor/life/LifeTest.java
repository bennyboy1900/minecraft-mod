package dev.kilabor.life;

import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class LifeTest {
	/** A flat world with one thing in it. */
	private static final class Flat implements Place {
		final java.util.Map<Long, Byte> blocks = new java.util.HashMap<>();

		private static long key(int x, int y, int z) {
			return (x + 512L) << 40 | (y + 512L) << 20 | z + 512L;
		}

		@Override
		public byte get(int x, int y, int z) {
			return blocks.getOrDefault(key(x, y, z), y < 0 ? Stuff.STONE : AIR);
		}

		@Override
		public void set(int x, int y, int z, byte b) {
			blocks.put(key(x, y, z), b);
		}
	}

	private static Life bot() {
		Life b = new Life();
		b.born(0.5, 0, 0.5, 0);
		return b;
	}

	private static int run(Life b, Place w, int most, java.util.function.BooleanSupplier until, int... keys) {
		int[] k = Arrays.copyOf(keys, Life.KEYS.length);
		int t = 0;
		while (t < most && !until.getAsBoolean()) {
			if (t % Life.HOLD == 0) b.press(k, 0);
			b.tick(w);
			t++;
		}
		return t;
	}

	@Test
	void miningTakesAsLongAsInTheGame() {
		// Ticks for a log by hand, stone with a wooden and with a stone pickaxe.
		Object[][] cases = {{Stuff.LOG, null, 60}, {Stuff.STONE, Thing.WOOD_PICK, 23}, {Stuff.STONE, Thing.STONE_PICK, 12}, {Stuff.IRON, Thing.STONE_PICK, 23}};
		for (Object[] c : cases) {
			Flat w = new Flat();
			Life b = bot();
			w.set(0, 1, 2, (Byte) c[0]);
			run(b, w, 3, () -> false);
			if (c[1] != null) b.give((Thing) c[1], 1);
			b.hand = (Thing) c[1];
			int t = run(b, w, 400, () -> b.dug > 0, 0, 0, 0, 0, 1);
			assertEquals((Integer) c[2], t, 1, Arrays.toString(c));
		}
	}

	@Test
	void nothingComesOutOfStoneWithoutAPickaxe() {
		Flat w = new Flat();
		Life b = bot();
		w.set(0, 1, 2, Stuff.STONE);
		run(b, w, 400, () -> b.dug > 0, 0, 0, 0, 0, 1);
		assertEquals(1, b.dug);
		assertEquals(0, b.has(Thing.COBBLE));
	}

	@Test
	void recipesOnlyWorkWithWhatTheyNeed() {
		Flat w = new Flat();
		Life b = bot();
		int planks = Recipe.PLANKS.ordinal() + 1, sticks = Recipe.STICKS.ordinal() + 1, pick = Recipe.WOOD_PICK.ordinal() + 1;
		run(b, w, 3, () -> false, 0, 0, 0, 0, 0, 0, planks);
		assertEquals(0, b.has(Thing.PLANKS));
		b.give(Thing.LOG, 2);
		run(b, w, 6, () -> false, 0, 0, 0, 0, 0, 0, planks);
		assertEquals(8, b.has(Thing.PLANKS));
		run(b, w, 3, () -> false, 0, 0, 0, 0, 0, 0, sticks);
		run(b, w, 3, () -> false, 0, 0, 0, 0, 0, 0, pick);
		assertEquals(0, b.has(Thing.WOOD_PICK), "Ohne Werkbank");
		w.set(2, 0, 0, Stuff.TABLE);
		run(b, w, 3, () -> false, 0, 0, 0, 0, 0, 0, pick);
		assertEquals(1, b.has(Thing.WOOD_PICK));
		assertEquals(3, b.has(Thing.PLANKS));
	}

	@Test
	void nobodySeesThroughWalls() {
		Flat w = new Flat();
		Life b = bot();
		for (int y = -1; y < 5; y++) for (int x = -9; x < 10; x++) for (int z = -9; z < 10; z++) if (y == 4 || y < 0 || Math.abs(x) == 9 || Math.abs(z) == 9) w.set(x, y, z, Stuff.STONE);
		float[] before = new float[Sight.SIZE], after = new float[Sight.SIZE];
		Sight.see(b, w, Task.DIAMOND, Double.NaN, 0, 0, before, 0);
		for (int x = -9; x < 10; x++) for (int y = 0; y < 4; y++) w.set(x, y, 10, Stuff.DIAMOND);
		Sight.see(b, w, Task.DIAMOND, Double.NaN, 0, 0, after, 0);
		assertArrayEquals(before, after);
		w.set(0, 1, 9, Stuff.AIR);
		Sight.see(b, w, Task.DIAMOND, Double.NaN, 0, 0, after, 0);
		assertFalse(Arrays.equals(before, after), "Durch ein Loch sieht man es");
	}

	@Test
	void everyPracticeWorldLetsSomebodyStand() {
		Rng r = new Rng(3);
		Patch p = new Patch();
		Life b = new Life();
		for (Task t : Task.ALL) for (int i = 0; i < 60; i++) {
			p.make(t, i % 2 == 0 && t == Task.WOOD, i / 59F, r, b);
			assertTrue(b.free(p, b.x, b.y, b.z), t + " " + i);
			if (t.led()) assertFalse(Double.isNaN(p.gx), t.toString());
			if (t == Task.FIGHT) assertFalse(p.ghouls.isEmpty());
		}
	}

	@Test
	void theyStartEmptyAndLearnToWalk() {
		Policy p = School.empty(5);
		School.Report r = new School.Report();
		float before = success(p);
		try (School s = new School(p, r, 128, 2, 5)) {
			for (int i = 0; i < 25; i++) s.update();
		}
		float after = success(p);
		assertTrue(before < 0.5F, "Kann am Anfang schon etwas: " + before);
		assertTrue(after > before + 0.25F, before + " -> " + after);
	}

	private static float success(Policy p) {
		Rng r = new Rng(9);
		var pass = p.actor.pass();
		float[] o = new float[Sight.SIZE];
		int[] k = new int[Life.KEYS.length];
		int won = 0;
		for (int i = 0; i < 150; i++) {
			Lesson l = new Lesson();
			l.begin(Task.WALK, false, 0.35F, r);
			while (!l.over) {
				l.see(o, 0);
				Policy.sample(p.heads, p.actor.forward(o, 0, pass), r, false, k, 0);
				l.act(k, 0);
			}
			if (l.won) won++;
		}
		return won / 150F;
	}

	@Test
	void trainingIsStillThereTheNextDay(@TempDir Path dir) throws Exception {
		Academy.open(dir, s -> {});
		Academy.start();
		long end = System.currentTimeMillis() + 60_000;
		while (Academy.generation() < 2 && System.currentTimeMillis() < end) Thread.sleep(50);
		Academy.close();
		int n = Academy.generation();
		long steps = Academy.report().steps;
		float[] p = Academy.now().net().p.clone();
		assertTrue(n >= 2);
		assertTrue(Academy.kept().contains(1));
		Academy.open(dir, s -> {});
		assertEquals(n, Academy.generation());
		assertEquals(steps, Academy.report().steps);
		assertEquals(Academy.history().size(), n);
		if (Academy.report().updates % Academy.ROUNDS == 0) assertArrayEquals(p, Academy.now().net().p);
		assertNotNull(Academy.old(1));
		assertNotNull(Academy.old(0));
	}
}
