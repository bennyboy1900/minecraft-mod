package dev.kilabor.lab;

import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Ppo;
import dev.kilabor.learn.Rng;
import dev.kilabor.macro.Boost;
import dev.kilabor.macro.Deed;
import dev.kilabor.macro.Item;
import dev.kilabor.macro.Lore;
import dev.kilabor.macro.MacroSim;
import dev.kilabor.macro.Milestone;
import dev.kilabor.macro.Quest;
import dev.kilabor.macro.Survivor;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.MoveEnv;
import dev.kilabor.sim.Senses;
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

	/** Leaving out steps costs nothing, and doing them later does not pay twice. */
	@Test
	void stepsCanBeSkipped() {
		Survivor all = new Survivor(), fast = new Survivor();
		float slow = 0, quick = fast.reach(Milestone.CAST);
		for (Milestone m : List.of(Milestone.DIAMOND, Milestone.DIAMOND_PICK, Milestone.OBSIDIAN)) {
			slow += all.reach(m);
			assertTrue(fast.skipped[m.ordinal()]);
		}
		assertEquals(slow, quick, 0.001F);
		assertEquals(0, fast.reach(Milestone.DIAMOND));
		assertTrue(fast.done[Milestone.DIAMOND.ordinal()] && !fast.skipped[Milestone.DIAMOND.ordinal()]);
		fast.reach(Milestone.NETHER);
		assertTrue(fast.skipped[Milestone.ARMOR.ordinal()]);
		assertEquals(Milestone.NETHER.ordinal() + 1, fast.reached());
		assertFalse(fast.done[Milestone.PEARL.ordinal()] || fast.skipped[Milestone.PEARL.ordinal()]);
	}

	/** Lava, water and some stone are enough for a portal, and so is a ruin. */
	@Test
	void aPortalNeedsNoDiamonds() {
		for (boolean old : new boolean[]{false, true}) {
			boolean there = false;
			for (int life = 0; life < 60 && !there; life++) {
				MacroSim sim = new MacroSim(1, MacroSim.PROGRESS, new Rng(life));
				sim.move = sim.fight = 1;
				sim.reset();
				for (Deed d : List.of(Deed.CAST, Deed.REPAIR, Deed.PORTAL)) sim.lore.learn(d.ordinal(), "Mora", 1);
				Survivor s = sim.bots[0];
				s.inv[Item.WATER.ordinal()] = s.inv[Item.LIGHTER.ordinal()] = s.inv[Item.STONE_PICK.ordinal()] = 1;
				s.inv[Item.COBBLE.ordinal()] = 20;
				s.near[Survivor.Sight.LAVA.ordinal()] = 5;
				if (old) {
					s.near[Survivor.Sight.RUIN.ordinal()] = 5;
					s.ruinNeed = 2;
					s.ruinCry = 1;
				}
				sim.step(new int[]{(old ? Deed.REPAIR : Deed.CAST).ordinal()}, 0, 1);
				if (!s.frame) continue;
				sim.step(new int[]{Deed.PORTAL.ordinal()}, 0, 1);
				there = s.dim == Survivor.NETHER;
				assertTrue(s.done[(old ? Milestone.RUIN : Milestone.CAST).ordinal()]);
				assertTrue(s.skipped[Milestone.DIAMOND.ordinal()]);
			}
			assertTrue(there);
		}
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

	/** What whoever is in first place did is kept, survives a restart and is what the others learn from. */
	@Test
	void theBestAttemptIsKeptAndCopied(@TempDir Path dir) throws Exception {
		Config c = new Config();
		c.bots = 200;
		Group g = new Group("a", c, 1);
		g.begin();
		assertEquals(200, g.bots.length);
		assertEquals(200, java.util.Arrays.stream(g.bots).map(b -> b.name).distinct().count());
		int obs = g.policy[1].obs, heads = g.policy[1].heads.length, skill = Skill.BRIDGE.ordinal();
		float[] seen = new float[obs];
		java.util.Arrays.fill(seen, 0.5F);
		int[] did = new int[heads];
		did[0] = 2;
		for (int k = 1; k <= 5; k++) {
			Masters.Tape tape = new Masters.Tape(obs, heads);
			tape.begin(g.masters.wants(skill, k / 10F));
			for (int i = 0; i < 90; i++) tape.note(seen, 0, did, 0);
			assertTrue(g.masters.offer(skill, tape, k / 10F, 0.5F, g.bots[k], k, 7));
		}
		Store.write(dir, g);
		Group back = Store.read(dir);
		Masters.Run first = back.masters.first(Skill.BRIDGE);
		assertEquals(g.bots[5].name, first.who);
		assertEquals(90, first.steps);
		assertEquals(5, back.masters.count(Skill.BRIDGE));
		Ppo.Examples e = back.masters.draw(Brain.MOVE, obs, heads, 512, back.levels, new Rng(3));
		assertEquals(0.5F, e.x()[0], 0.001F);
		assertEquals(2, e.act()[0]);
		// Own experience without any reward: only the example can make the difference.
		Policy p = back.policy[1];
		Batch b = new Batch(16, 64, obs, heads);
		java.util.Arrays.fill(b.x, 0.5F);
		java.util.Arrays.fill(b.use, true);
		// At the beginning every option is as likely as any other.
		for (int h : p.heads) for (int i = 0; i < b.logp.length; i++) b.logp[i] -= (float) Math.log(h);
		float before = chance(p, seen);
		for (int i = 0; i < 30; i++) Ppo.update(p, List.of(b), 2, 1024, 0, 0, e, 0.05F, null, POOL, 2, new Rng(i));
		assertTrue(chance(p, seen) > before + 0.05F, before + " -> " + chance(p, seen));
	}

	/** How likely the first head picks the last option. */
	private static float chance(Policy p, float[] seen) {
		float[] y = p.actor.forward(seen, 0, p.actor.pass());
		double sum = Math.exp(y[0]) + Math.exp(y[1]) + Math.exp(y[2]);
		return (float) (Math.exp(y[2]) / sum);
	}

	/** The fast way of calculating has to give exactly the slope of the function. */
	@Test
	void slopesAreRight() {
		dev.kilabor.learn.Net n = new dev.kilabor.learn.Net(21, 13, 11, 5).init(new Rng(2), 1);
		Rng rng = new Rng(9);
		float[][] x = new float[8][21];
		for (float[] v : x) for (int i = 0; i < v.length; i++) v[i] = rng.chance(0.4) ? 0 : rng.gauss() * 0.5F;
		var pass = new dev.kilabor.learn.Net.Pass[8];
		float[] d = {1, -2, 0.5F, 0.3F, 1.5F};
		for (int i = 0; i < 8; i++) {
			pass[i] = n.pass();
			n.forward(x[i], 0, pass[i]);
			n.backward(pass[i], d);
		}
		var s = n.slopes();
		n.gather(pass, s);
		float[] g = new float[n.p.length];
		s.to(g);
		for (int k = 0; k < g.length; k += 7) {
			float old = n.p[k], h = 0.01F;
			n.p[k] = old + h;
			double up = loss(n, x, d);
			n.p[k] = old - h;
			double down = loss(n, x, d);
			n.p[k] = old;
			assertEquals((up - down) / (2 * h), g[k], 0.02, "weight " + k);
		}
	}

	private static double loss(dev.kilabor.learn.Net n, float[][] x, float[] d) {
		n.turn();
		double sum = 0;
		for (float[] v : x) {
			float[] y = n.forward(v, 0, n.pass());
			for (int i = 0; i < d.length; i++) sum += y[i] * d[i];
		}
		return sum;
	}

	/** Two of them face to face on flat ground, five blocks up is allowed. */
	private static DuelEnv ring(Kit.Preset kit, double apart) {
		DuelEnv e = new DuelEnv(new Voxels(DuelEnv.SIZE, 12, DuelEnv.SIZE), 2, 2, 0, new Rng(4));
		e.preset = kit;
		e.reset();
		e.arena.grid.fill(1, DuelEnv.FLOOR, 1, DuelEnv.SIZE - 2, 11, DuelEnv.SIZE - 2, dev.kilabor.sim.Grid.AIR);
		e.bots[0].place(13, DuelEnv.FLOOR, 5, 0);
		e.bots[1].place(13, DuelEnv.FLOOR, 5 + apart, 180);
		return e;
	}

	@Test
	void maceHitsHarderTheDeeperTheFall() {
		float[] lost = new float[2];
		for (int k = 0; k < 2; k++) {
			DuelEnv e = ring(Kit.Preset.MACE, 1);
			Fighter f = e.bots[0];
			f.select(Fighter.MACE);
			f.pitch = 50;
			if (k == 1) f.y += 6;
			f.sinceHit = 100;
			for (int t = 0; t < 40 && f.hits == 0; t++) {
				f.sinceHit = 100;
				f.hand = f.y < DuelEnv.FLOOR + 2 ? Fighter.ATTACK : Fighter.NONE;
				e.tick();
			}
			lost[k] = e.bots[1].taken;
			assertEquals(k, f.smashes);
			assertTrue(f.health > 19, "the blow catches the fall");
		}
		assertTrue(lost[1] > lost[0] * 3, lost[0] + " and " + lost[1]);
	}

	@Test
	void lungeCarriesFurtherThroughTheAir() {
		double[] way = new double[2];
		for (int k = 0; k < 2; k++) {
			DuelEnv e = ring(Kit.Preset.SPEAR, 18);
			Fighter f = e.bots[0];
			f.select(Fighter.SPEAR);
			f.sinceHit = 100;
			if (k == 1) f.y += 5;
			e.tick();
			f.hand = Fighter.ATTACK;
			e.tick();
			f.hand = Fighter.NONE;
			for (int t = 0; t < 12; t++) e.tick();
			assertEquals(1, f.lunges);
			way[k] = f.z - 5;
		}
		assertTrue(way[1] > 6 && way[1] > way[0] * 2, way[0] + " and " + way[1]);
	}

	@Test
	void burningArrowSetsOffTheMinecartAndTheTotemSaves() {
		DuelEnv e = ring(Kit.Preset.CART, 8);
		Fighter f = e.bots[0], o = e.bots[1];
		e.arena.put(f, o.x, o.y + 0.06, o.z - 1);
		f.select(Fighter.BOW);
		f.pitch = 7;
		o.health = 3;
		int before = o.totems;
		for (int t = 0; t < 60 && f.blasts == 0; t++) {
			f.hand = f.using < 22 ? Fighter.USE : Fighter.NONE;
			e.tick();
		}
		assertEquals(1, f.blasts);
		assertFalse(o.dead);
		assertEquals(before - 1, o.totems);
	}

	@Test
	void everyGoalKeepsItsOwnFiles(@TempDir Path folder) throws Exception {
		Lab lab = new Lab(folder);
		for (Quest q : Quest.values()) {
			Config c = new Config(q);
			c.name = q.title;
			lab.create(c);
		}
		lab.saveAll();
		try (var all = Files.list(folder.resolve("gruppen"))) {
			assertEquals(Quest.COUNT, all.count());
		}
		try (var all = Files.list(folder.resolve("gruppen"))) {
			for (Path p : all.toList()) {
				Group g = Store.read(p);
				assertEquals(g.config.quest.title, g.config.name);
				assertTrue(p.getFileName().toString().startsWith(g.config.quest.name().toLowerCase(java.util.Locale.ROOT)));
			}
		}
	}

	@Test
	void everyEffectHasASource() {
		int n = 0;
		for (Boost b : Boost.values()) n += b.effects.length;
		assertEquals(35, n);
		assertEquals(Milestone.FULL_NETHERITE, Quest.NETHERITE.path.getLast());
		assertEquals(Milestone.ALL_EFFECTS, Quest.EFFECTS.path.getLast());
	}

	/** Everything a bot sees in a mirrored world has to be what the mirror makes of it. */
	@Test
	void mirrorSwapsLeftAndRight() {
		Rng rng = new Rng(4);
		int seen = 0;
		for (int k = 0; k < 60; k++) {
			DuelEnv[] e = new DuelEnv[2];
			for (int i = 0; i < 2; i++) {
				e[i] = new DuelEnv(new Voxels(DuelEnv.SIZE, 12, DuelEnv.SIZE), 2, 2, 0, new Rng(k));
				e[i].preset = DuelEnv.ARTS[k % DuelEnv.ARTS.length];
				e[i].reset();
			}
			Fighter a = e[0].bots[0], b = e[0].bots[1];
			float x = rng.below(12) + 7.3F, z = rng.below(12) + 7.4F;
			a.place(x, 4, z, 90 * rng.below(4));
			b.place(x + rng.range(-4, 4), 4 + rng.range(0, 3), z + rng.range(-4, 4), rng.range(-180, 180));
			for (Fighter f : e[0].bots) {
				f.vx = rng.range(-0.3F, 0.3F);
				f.vz = rng.range(-0.3F, 0.3F);
				f.mx = f.vx;
				f.mz = f.vz;
				f.pitch = rng.range(-40, 60);
			}
			e[0].arena.put(b, a.x + rng.range(-3, 3), 4, a.z + rng.range(-3, 3));
			dev.kilabor.sim.Cart c = e[0].arena.carts.getFirst();
			e[1].arena.put(e[1].bots[1], DuelEnv.SIZE - c.x, c.y, c.z);
			for (int i = 0; i < 2; i++) {
				Fighter f = e[0].bots[i], g = e[1].bots[i];
				g.place(DuelEnv.SIZE - f.x, f.y, f.z, -f.yaw);
				g.pitch = f.pitch;
				g.vx = -f.vx;
				g.vz = f.vz;
				g.mx = g.vx;
				g.mz = g.vz;
			}
			for (int px = 0; px < DuelEnv.SIZE; px++) for (int y = 0; y < 12; y++) for (int pz = 0; pz < DuelEnv.SIZE; pz++) e[1].arena.grid.set(DuelEnv.SIZE - 1 - px, y, pz, e[0].arena.grid.get(px, y, pz));
			float[] one = new float[Senses.SIZE], two = new float[Senses.SIZE], flip = new float[Senses.SIZE];
			Senses.fill(one, 0, a, e[0].arena, e[0].goals[0]);
			Senses.fill(two, 0, e[1].bots[0], e[1].arena, e[1].goals[0]);
			dev.kilabor.sim.Mirror.senses(one, 0, flip);
			for (int i = 0; i < flip.length; i++) {
				assertEquals(two[i], flip[i], 0.02F, "input " + i);
				if (one[i] != flip[i]) seen++;
			}
			dev.kilabor.sim.Mirror.senses(flip, 0, two);
			assertArrayEquals(one, two);
		}
		assertTrue(seen > 500);
	}

	/** A hunter finds out how to beat a group that does not learn, and then plays in its league. */
	@Test
	void hunterJoinsTheLeagueAndIsSaved() throws Exception {
		Config c = new Config(dev.kilabor.macro.Quest.PVP);
		c.bots = 8;
		c.worlds = 2;
		c.generation = 20;
		c.drill[Drill.HUNT.ordinal()] = 3;
		c.kit = Kit.Preset.SWORD.ordinal();
		c.drill[Drill.LEAGUE.ordinal()] = 3;
		Group g = new Group("jagd", c, 3);
		g.begin();
		g.running = true;
		g.hunters.league.add(new Hunters.Hunter(g.policy[0].actor.copy(), 1, 0, 0.8F, 0.2F));
		g.hunters.changed = true;
		for (int i = 0; i < 12; i++) g.round(POOL, 2, List.of());
		assertTrue(g.hunters.rounds > 0, "nobody hunts");
		assertTrue(0.2F != g.hunters.league.getFirst().beaten, "nobody plays against the hunter");
		c.drill[Drill.VERSUS.ordinal()] = 3;
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("lab");
		Store.write(dir, g);
		Group h = Store.read(dir);
		assertEquals(1, h.hunters.league.size());
		assertArrayEquals(c.drill, h.config.drill);
		assertArrayEquals(g.master, h.master);
	}
}
