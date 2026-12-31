package dev.kilabor.lab;

import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Ppo;
import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Item;
import dev.kilabor.macro.Lore;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.macro.Survivor;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.MoveEnv;
import dev.kilabor.sim.Sparring;
import dev.kilabor.sim.Task;
import dev.kilabor.sim.Voxels;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LabTest {
	private static final ExecutorService POOL = Executors.newFixedThreadPool(2);

	@AfterAll
	static void end() {
		POOL.shutdownNow();
	}

	/** The important one: bots have to become better only by trying. */
	@Test
	void walkingToAPlaceIsLearned() {
		Policy p = Brain.MOVE.create(5);
		int[] count = new int[2];
		List<Reflex.Match> all = new ArrayList<>();
		for (int i = 0; i < 64; i++) {
			MoveEnv e = new MoveEnv(new Voxels(MoveEnv.W, MoveEnv.H, MoveEnv.W), Skill.MOVES, new Rng(i * 77L));
			e.only = Task.RUN.ordinal();
			e.levels = s -> 0.05F;
			e.listener = (env, r) -> {
				synchronized (count) {
					count[0]++;
					if (r.success) count[1]++;
				}
			};
			all.add(new Reflex.Match(e, new int[]{i}));
		}
		Reflex reflex = new Reflex(all, 3);
		Rng rng = new Rng(4);
		float before = 0;
		for (int round = 0; round < 45; round++) {
			if (round == 6 || round == 38) {
				if (round == 6) before = count[1] / (float) Math.max(1, count[0]);
				count[0] = count[1] = 0;
			}
			Batch b = reflex.collect(p, 96, 0.99F, false, POOL, 2);
			Ppo.update(p, List.of(b), 2, 1024, 0.004F, 0, POOL, 2, rng);
		}
		float after = count[1] / (float) Math.max(1, count[0]);
		assertTrue(after > before + 0.3F, "from " + before + " to " + after);
	}

	@Test
	void onlyABuiltBridgeCounts() {
		MoveEnv e = new MoveEnv(new Voxels(MoveEnv.W, MoveEnv.H, MoveEnv.W), Skill.MOVES, new Rng(1));
		e.only = Task.BRIDGE.ordinal();
		e.levels = s -> 0.5F;
		boolean[] result = {true, false};
		e.listener = (env, r) -> {
			result[0] = r.success;
			result[1] = true;
		};
		e.reset();
		e.bots[0].place(e.goals[0].x, e.goals[0].y, e.goals[0].z, 0);
		for (int i = 0; i < 10 && !e.over; i++) e.step();
		assertTrue(result[1]);
		assertFalse(result[0], "Being on the other side without a bridge must not be a success");
	}

	@Test
	void exercisesGetHarderOnlyWithSuccess() {
		Levels l = new Levels();
		Rng rng = new Rng(2);
		int s = Skill.JUMP.ordinal();
		for (int i = 0; i < 4000; i++) l.note(s, l.draw(s, rng), false);
		assertTrue(l.level[s] < 0.02F);
		assertTrue(most(l, s, rng) < 0.25F, "Who fails stays with the easy ones");
		// This one manages everything up to the middle.
		for (int i = 0; i < 12000; i++) {
			float at = l.draw(s, rng);
			l.note(s, at, at < 0.5F);
		}
		assertEquals(0.5F, l.level[s], 0.08F);
		int near = 0;
		for (int i = 0; i < 1000; i++) if (Math.abs(l.draw(s, rng) - 0.5F) < 0.2F) near++;
		assertTrue(near > 400, "Mostly at the limit, but only " + near);
	}

	private static float most(Levels l, int s, Rng rng) {
		float m = 0;
		for (int i = 0; i < 300; i++) m = Math.max(m, l.draw(s, rng));
		return m;
	}

	@Test
	void partnerDoesNotLearnAndFightsEnd() {
		DuelEnv e = new DuelEnv(new Voxels(DuelEnv.SIZE, 12, DuelEnv.SIZE), 2, 2, Skill.DUEL.ordinal(), new Rng(3));
		int[] ended = new int[1];
		e.listener = (env, r) -> ended[0]++;
		Reflex.Match m = new Reflex.Match(e, new int[]{0, 0});
		m.partner = new Sparring(new Rng(8));
		Batch b = new Reflex(List.of(m), 1).collect(Brain.FIGHT.create(1), 1300, 0.99F, false, POOL, 1);
		assertTrue(ended[0] >= 2);
		boolean own = false;
		for (int t = 0; t < 1300; t++) {
			own |= b.use[b.index(0, t)];
			assertFalse(b.use[b.index(1, t)], "What the partner does must not be learned");
		}
		assertTrue(own);
	}

	@Test
	void everythingIsThereAfterARestart(@TempDir Path folder) throws Exception {
		Config c = new Config();
		c.name = "Gedächtnis";
		c.bots = 6;
		c.worlds = 1;
		c.generation = 10;
		Lab lab = new Lab(folder);
		Group g = lab.create(c);
		lab.start(g);
		long end = System.currentTimeMillis() + 60_000;
		while (g.last().number < 2 && System.currentTimeMillis() < end) Thread.sleep(50);
		lab.close();
		assertTrue(g.last().number >= 2, "No generation within a minute");

		Group r = Store.read(folder.resolve("gruppen").resolve(g.id));
		assertEquals("Gedächtnis", r.config.name);
		assertEquals(g.samples, r.samples);
		assertEquals(g.last().number, r.last().number);
		assertEquals(g.bots[3].name, r.bots[3].name);
		assertArrayEquals(g.bots[3].genes, r.bots[3].genes);
		for (int i = 0; i < 3; i++) assertArrayEquals(g.policy[i].actor.p, r.policy[i].actor.p);
		assertEquals(g.lore.finds, r.lore.finds);
		assertEquals(g.lore.failures, r.lore.failures);
		assertArrayEquals(g.levels.level, r.levels.level, 0.001F);
	}

	@Test
	void nobodyKnowsAnythingAtFirst() {
		Survivor s = new Survivor();
		s.inv[Item.LOG.ordinal()] = 5;
		Lore lore = s.lore;
		assertTrue(lore.finds.isEmpty());
		for (Deed d : List.of(Deed.WOOD, Deed.PLANKS, Deed.OBSIDIAN_BLOCK, Deed.BLAZES, Deed.ENDERMEN, Deed.PORTAL, Deed.FIND_FORTRESS)) assertFalse(lore.knows(d), d.name());

		Rng rng = new Rng(9);
		Lore.Option hit = null;
		for (int i = 0; i < 50 && hit == null; i++) {
			Lore.Option o = lore.pick(s, Deed.TRY_MIX, rng);
			if (o.hidden() >= 0) hit = o;
			else assertTrue(lore.miss(o) > 0, "The same dead end twice: " + o.text());
		}
		assertEquals(Deed.PLANKS.ordinal(), hit.hidden());
		assertTrue(lore.learn(hit.hidden(), "Mora", 1) > 0);
		assertTrue(lore.knows(Deed.PLANKS));
		assertEquals(0, lore.learn(hit.hidden(), "Karis", 2), "Only the first one discovers it");
	}

	@Test
	void whatIsUnknownCanNotBeDone() {
		MacroSim sim = new MacroSim(1, MacroSim.PROGRESS, new Rng(4));
		sim.reset();
		for (int i = 0; i < 30 && !sim.over; i++) sim.step(new int[]{Deed.WOOD.ordinal()}, 0, 1);
		assertEquals(0, sim.bots[0].has(Item.LOG));
		sim.lore.learn(Deed.WOOD.ordinal(), "Mora", 1);
		sim.reset();
		for (int i = 0; i < 30 && !sim.over && sim.bots[0].has(Item.LOG) == 0; i++) sim.step(new int[]{Deed.WOOD.ordinal()}, 0, 1);
		assertTrue(sim.bots[0].has(Item.LOG) > 0);
	}

	/** Without any hints a group finds its way from the first tree to iron. */
	@Test
	void aGroupFindsOutByItself() {
		Lore lore = new Lore();
		Rng rng = new Rng(11);
		for (int life = 0; life < 80_000 && !lore.knows(Deed.SMELT); life++) {
			MacroSim sim = new MacroSim(1, MacroSim.PROGRESS, new Rng(life));
			sim.lore = lore;
			sim.reset();
			while (!sim.over) sim.step(new int[]{rng.below(Deed.COUNT)}, 0, 1);
		}
		assertTrue(lore.knows(Deed.CRAFT_WOOD_PICK));
		assertTrue(lore.knows(Deed.IRON_ORE));
		assertTrue(lore.knows(Deed.SMELT));
	}

	@Test
	void aBrokenFileFallsBackToTheOneBefore(@TempDir Path folder) throws Exception {
		Config c = new Config();
		c.bots = 3;
		Lab lab = new Lab(folder);
		Group g = lab.create(c);
		lab.save(g);
		lab.save(g);
		Path file = folder.resolve("gruppen").resolve(g.id).resolve("gruppe.bin");
		byte[] all = Files.readAllBytes(file);
		Files.write(file, java.util.Arrays.copyOf(all, all.length / 3));
		assertEquals(3, Store.read(file.getParent()).config.bots);
	}
}
