package dev.kilabor.mc;

import dev.kilabor.lab.Bot;
import dev.kilabor.lab.Brain;
import dev.kilabor.lab.Config;
import dev.kilabor.lab.Group;
import dev.kilabor.lab.Masters;
import dev.kilabor.lab.Mode;
import dev.kilabor.lab.Skill;
import dev.kilabor.lab.Snapshot;
import dev.kilabor.lab.Whim;
import dev.kilabor.learn.Batch;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Policy;
import dev.kilabor.learn.Rng;
import dev.kilabor.sim.Act;
import dev.kilabor.sim.Arrow;
import dev.kilabor.sim.BossEnv;
import dev.kilabor.sim.Cart;
import dev.kilabor.sim.DuelEnv;
import dev.kilabor.sim.Env;
import dev.kilabor.sim.Fighter;
import dev.kilabor.sim.Kit;
import dev.kilabor.sim.Mob;
import dev.kilabor.sim.MoveEnv;
import dev.kilabor.sim.Senses;
import dev.kilabor.sim.Voxels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Exercises that take place in front of everybody's eyes, in the arena dimension. Up to three hundred bots at the same time. */
public final class ArenaSession implements Session {
	static final int HEIGHT = 60;
	private static final int STEPS = 64, BUILD = 5000, SIGHT = 150;
	/** What thinking may cost in each tick, so that the game stays smooth no matter how many there are. */
	private static final double BUDGET = 26e6;

	/** What is played.
	 * @param mode null for a bit of everything: movement, fights and monsters side by side
	 * @param skill null for everything that belongs to the mode
	 * @param level difficulty from 0 to 1, below 0 as hard as the bots can take
	 * @param own generation that plays, null for the newest
	 * @param rival generation of the opponents, null for the same
	 * @param pace how many times faster than real time they practise
	 * @param versus somebody else to fight against, null if they stay among themselves */
	public record Setup(Mode mode, Skill skill, int bots, float level, Kit.Preset kit, Snapshot own, Snapshot rival, int pace, Versus versus) {
		public Setup(Mode mode, Skill skill, int bots, float level, Kit.Preset kit, Snapshot own, Snapshot rival, int pace) {
			this(mode, skill, bots, level, kit, own, rival, pace, null);
		}
	}

	/** Two bots that fight each other, as often as somebody wants to see it.
	 * @param bot of the group that is shown first
	 * @param group where the other one is from
	 * @param foe the other one
	 * @param kit what the other one has */
	public record Versus(int bot, Group group, int foe, Kit.Preset kit) {
	}

	/** Victories of both sides, only if somebody else is there. */
	public final java.util.concurrent.atomic.AtomicInteger[] score = {new java.util.concurrent.atomic.AtomicInteger(), new java.util.concurrent.atomic.AtomicInteger(), new java.util.concurrent.atomic.AtomicInteger()};

	/** Who is behind the numbers of a place. */
	private Bot who(Plot p, int i) {
		Bot[] all = crowd(i).bots;
		return all[p.bot[i] % all.length];
	}

	private Group crowd(int i) {
		return setup.versus != null && i == 1 ? setup.versus.group : group;
	}

	/** Everybody who uses the same network, and what they experience. */
	private final class Crew {
		final Brain brain;
		int slots, step, version;
		Batch batch;

		Crew(Brain brain) {
			this.brain = brain;
		}

		void start() {
			if (batch != null) return;
			batch = new Batch(slots, STEPS, Senses.SIZE, Act.HEADS.length);
			step = 0;
			version = group.policy[brain.ordinal()].updates;
		}

		void flush() {
			for (Plot p : plots) if (p.crew == this) for (int i = 0; i < p.bot.length; i++)
				if (p.env.active[i] && !p.env.over && !p.building) Senses.fill(batch.tail, (p.first + i) * batch.obs, p.env.bots[i], p.env.arena, p.env.goals[i]);
			int n = 0;
			for (boolean u : batch.use) if (u) n++;
			group.liveSamples += n;
			group.inbox.add(new Group.Live(brain, batch, version));
			Live.lab().work(group);
			batch = null;
		}
	}

	private final class Plot {
		final Env env;
		final McGrid grid;
		/** In time lapse the bots practise in memory, and the world shows it. */
		final Voxels memory;
		final BlockPos origin;
		final int[] bot;
		final Crew crew;
		final int first;
		final Net.Pass pass;
		final Rng dice = new Rng(rng.next());
		final float[] scratch = new float[Senses.SIZE];
		final int[] act = new int[Act.HEADS.length];
		final BotEntity[] body;
		final Map<Fighter, Entity> mobs = new HashMap<>();
		final Map<Arrow, Entity> arrows = new HashMap<>();
		final Map<Cart, Entity> carts = new HashMap<>();
		final List<BlockPos> rails = new ArrayList<>();
		boolean building, renewed;
		/** Whether somebody is close enough to see it. */
		boolean seen = true;
		final Masters.Tape[] tape;
		final Whim whim = new Whim(25);
		/** The first bot follows unusual ideas this time. */
		boolean idea;
		int rest;
		volatile boolean cheer;

		Plot(Env env, McGrid grid, Voxels memory, BlockPos origin, int[] bot, Crew crew) {
			this.env = env;
			this.grid = grid;
			this.memory = memory;
			this.origin = origin;
			this.bot = bot;
			this.crew = crew;
			first = crew.slots;
			crew.slots += bot.length;
			pass = group.live[crew.brain.ordinal()].pass();
			body = new BotEntity[bot.length];
			tape = new Masters.Tape[bot.length];
			for (int i = 0; i < tape.length; i++) tape[i] = new Masters.Tape(Senses.SIZE, Act.HEADS.length);
		}
	}

	private final Group group;
	public final Setup setup;
	private final ServerLevel level;
	private final List<Plot> plots = new ArrayList<>();
	private final List<Crew> crews = new ArrayList<>();
	private final int gap;
	private final boolean lapse;
	/** Time lapse, can be changed while it is running. 1 means that this session keeps to real time for good. */
	public volatile int pace;
	private final Rng rng = new Rng(System.nanoTime());
	private final BlockPos base;
	/** For each bot, more for harder exercises. Whoever has most is in first place. */
	private final float[] points;
	private double cost;
	/** How much faster than real time it really is, if there are too many for the wish. */
	public volatile float real;
	private long time;
	public final java.util.concurrent.atomic.AtomicInteger attempts = new java.util.concurrent.atomic.AtomicInteger(), successes = new java.util.concurrent.atomic.AtomicInteger();

	public ArenaSession(Group group, Setup setup, ServerLevel level, BlockPos base) {
		this.group = group;
		this.setup = setup;
		this.level = level;
		this.base = base;
		points = new float[group.bots.length];
		lapse = setup.pace > 1;
		pace = setup.pace;
		int bots = Math.clamp(setup.bots, 1, Config.MOST);
		if (setup.mode == null) {
			gap = 48;
			// Half of them move, a third fights each other and the rest fights monsters.
			int moves = Math.max(1, bots / 2), boss = bots / 6, fights = (bots - moves - boss) / 2 * 2;
			moves = bots - boss - fights;
			Crew legs = new Crew(Brain.MOVE), fists = new Crew(Brain.FIGHT);
			crews.add(legs);
			int used = 0;
			// Mixed up, so that something different happens everywhere.
			while (used < bots) {
				float m = moves / (float) (moves + fights + boss + 1e-6F), r = rng.unit();
				if (moves > 0 && r < m || fights + boss == 0) {
					add(Mode.MOVEMENT, 1, used++, legs, bots);
					moves--;
				} else if (fights > 0 && (boss == 0 || rng.chance(0.6))) {
					add(Mode.PVP, 2, used, fists, bots);
					used += 2;
					fights -= 2;
				} else {
					add(Mode.BOSS, 1, used++, fists, bots);
					boss--;
				}
			}
			if (fists.slots > 0) crews.add(fists);
		} else {
			boolean moves = setup.mode == Mode.MOVEMENT;
			gap = moves ? 48 : setup.skill == Skill.FFA ? 120 : setup.mode == Mode.BOSS ? 40 : 32;
			Crew crew = new Crew(moves ? Brain.MOVE : Brain.FIGHT);
			crews.add(crew);
			int used = 0;
			while (used < bots) {
				int n = moves || setup.mode == Mode.BOSS ? 1 : setup.skill == Skill.FFA ? Math.max(2, bots) : setup.mode == Mode.TEAM || setup.skill == Skill.TEAM ? Math.min(6, Math.max(4, bots - used)) : 2;
				add(setup.mode, n, used, crew, bots);
				used += n;
			}
		}
		for (Plot p : plots) {
			prepare(p);
			if (lapse) p.renewed = true;
		}
	}

	private void add(Mode mode, int n, int used, Crew crew, int bots) {
		int k = plots.size(), wide = (int) Math.ceil(Math.sqrt(setup.mode == null ? bots * 0.85 : bots / (double) n));
		wide = Math.clamp(wide, 1, 20);
		BlockPos origin = base.offset(k % wide * gap, 0, k / wide * gap);
		columns = wide;
		McGrid grid = new McGrid(level, origin, Live.block(group.config.color), rng.below(McGrid.THEMES));
		Voxels memory = null;
		Env env;
		if (mode == Mode.MOVEMENT) {
			if (lapse) memory = new Voxels(MoveEnv.W, MoveEnv.H, MoveEnv.W);
			env = new MoveEnv(lapse ? memory : grid, Skill.MOVES, new Rng(rng.next()));
		} else if (mode == Mode.BOSS) {
			if (lapse) memory = new Voxels(36, 24, 36);
			env = new BossEnv(lapse ? memory : grid, 1, Skill.BOSS.ordinal(), new Rng(rng.next()));
		} else {
			boolean all = setup.skill == Skill.FFA;
			// Everybody against everybody happens in one place.
			int size = all ? Math.min(110, DuelEnv.SIZE + n * 2 / 5) : DuelEnv.SIZE;
			if (lapse) memory = new Voxels(size, 12, size);
			DuelEnv d = new DuelEnv(lapse ? memory : grid, n, all ? n : 2, (all ? Skill.FFA : n > 2 ? Skill.TEAM : Skill.DUEL).ordinal(), size, new Rng(rng.next()));
			d.preset = setup.kit;
			if (setup.versus != null) d.other = setup.versus.kit;
			d.choose = group::art;
			env = d;
		}
		int[] who = new int[n];
		for (int i = 0; i < n; i++) who[i] = setup.versus == null ? (used + i) % group.bots.length : i == 0 ? setup.versus.bot : setup.versus.foe;
		Plot p = new Plot(env, grid, memory, origin, who, crew);
		env.pace = group.config.pace;
		env.levels = s -> setup.level < 0 ? group.levels.draw(s, p.dice) : setup.level;
		env.listener = (e, r) -> {
			attempts.incrementAndGet();
			if (setup.versus != null && r.bot == 0) score[r.draw ? 2 : r.success ? 0 : 1].incrementAndGet();
			boolean odd = p.idea && r.bot == 0;
			if (r.success) {
				successes.incrementAndGet();
				p.cheer = true;
				synchronized (points) {
					if (who[r.bot] < points.length) points[who[r.bot]] += (0.25F + r.level) * (1 + r.time / 100F);
				}
			}
			// Only what the newest networks do says something about the group.
			if (setup.own == null && (setup.rival == null || e.bots[r.bot].team == 0) && setup.level < 0) {
				if (odd) group.experiments.incrementAndGet();
				else group.ended(who[r.bot], r);
				if (r.success) group.shine(p.tape[r.bot], who[r.bot], r);
			}
		};
		if (!lapse) env.arena.watcher = new dev.kilabor.sim.Arena.Watcher() {
			@Override
			public void hurt(Fighter who, Fighter by, float amount) {
				show(p, who, by);
			}

			@Override
			public void shot(Arrow arrow) {
				shoot(p, arrow);
			}

			@Override
			public void burst(double x, double y, double z, dev.kilabor.sim.Arena.Burst kind) {
				Gear.burst(level, x + p.origin.getX(), y + p.origin.getY(), z + p.origin.getZ(), kind);
			}
		};
		plots.add(p);
	}

	private int columns = 1;

	/** How much room it takes from west to east. */
	int width() {
		return Math.min(columns, plots.size()) * gap;
	}

	private void show(Plot p, Fighter who, Fighter by) {
		int i = p.env.index(who);
		Entity e = i >= 0 ? p.body[i] : p.mobs.get(who);
		int j = by == null ? -1 : p.env.index(by);
		var source = j >= 0 && p.body[j] != null ? level.damageSources().mobAttack(p.body[j]) : level.damageSources().generic();
		if (e instanceof BotEntity b) b.flash(source);
		else if (e != null) level.broadcastDamageEvent(e, source);
	}

	private void shoot(Plot p, Arrow a) {
		if (a.fire) return;
		var e = (a.wind ? EntityTypes.WIND_CHARGE : EntityTypes.ARROW).create(level, EntitySpawnReason.EVENT);
		if (e == null) return;
		e.setPos(a.x + p.origin.getX(), a.y + p.origin.getY(), a.z + p.origin.getZ());
		e.setDeltaMovement(a.vx, a.vy, a.vz);
		e.setNoGravity(true);
		e.noPhysics = true;
		if (a.flame) e.setRemainingFireTicks(100);
		if (e instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
		level.addFreshEntity(e);
		p.arrows.put(a, e);
	}

	/** What the next attempt is about. */
	private void draw(Plot p) {
		for (int i = 0; i < p.bot.length; i++) p.env.bots[i].genes = who(p, i).genes;
		if (p.env instanceof MoveEnv m) m.only = setup.skill != null ? setup.skill.ordinal() - Skill.MOVES : group.task(p.dice);
	}

	/** Everything is in place, the attempt can begin. */
	private void start(Plot p) {
		p.env.reset();
		p.idea = learning() && p.dice.chance(group.config.ideas / 100F);
		boolean want = learning() && group.config.copyBest && group.worth(p.env, p.dice);
		for (int i = 0; i < p.tape.length; i++) {
			p.tape[i].begin(want && (setup.rival == null || p.env.bots[i].team == 0));
			p.tape[i].idea = p.idea && i == 0;
		}
	}

	private void prepare(Plot p) {
		clear(p);
		draw(p);
		if (lapse) {
			start(p);
			return;
		}
		p.grid.fresh();
		p.grid.plan();
		start(p);
		p.grid.commit();
		p.building = true;
	}

	private void clear(Plot p) {
		for (Entity e : p.mobs.values()) e.discard();
		for (Entity e : p.arrows.values()) e.discard();
		p.mobs.clear();
		p.arrows.clear();
		for (Entity e : p.carts.values()) e.discard();
		p.carts.clear();
		for (BlockPos r : p.rails) if (level.getBlockState(r).is(Blocks.RAIL)) level.setBlock(r, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
		p.rails.clear();
	}

	private Net own(Crew c) {
		return setup.own != null && setup.own.nets != null ? setup.own.nets[c.brain.ordinal()] : group.live[c.brain.ordinal()];
	}

	private Net rival(Crew c) {
		return setup.rival != null && setup.rival.nets != null && c.brain == Brain.FIGHT ? setup.rival.nets[c.brain.ordinal()] : null;
	}

	private boolean learning() {
		return group.config.learnLive && setup.own == null && setup.level < 0;
	}

	/** All bots of a place look, think and press keys. */
	private void decide(Plot p, int step) {
		Net own = own(p.crew), rival = rival(p.crew);
		Batch b = p.crew.batch;
		for (int i = 0; i < p.bot.length; i++) {
			if (!p.env.active[i]) continue;
			boolean other = rival != null && p.env.bots[i].team != 0;
			if (b != null && !other) {
				int k = b.index(p.first + i, step);
				Senses.fill(b.x, k * b.obs, p.env.bots[i], p.env.arena, p.env.goals[i]);
				float[] y = own.forward(b.x, k * b.obs, p.pass);
				boolean odd = p.idea && i == 0;
				if (odd) p.whim.bend(y, Act.HEADS, p.dice);
				b.logp[k] = Policy.sample(Act.HEADS, y, p.dice, false, b.act, k * b.heads);
				b.use[k] = !odd;
				p.tape[i].note(b.x, k * b.obs, b.act, k * b.heads);
				b.gamma[k] = 0.99F;
				Act.apply(p.env.bots[i], b.act, k * b.heads);
				if (!lapse) p.env.bots[i].sensible(p.env.arena);
			} else {
				Senses.fill(p.scratch, 0, p.env.bots[i], p.env.arena, p.env.goals[i]);
				float[] y = (other ? rival : own).forward(p.scratch, 0, p.pass);
				if (lapse) {
					Policy.sample(Act.HEADS, y, p.dice, false, p.act, 0);
					Act.apply(p.env.bots[i], p.act, 0);
				} else {
					Act.calm(p.env.bots[i], y, p.dice, p.act);
					p.env.bots[i].sensible(p.env.arena);
				}
				// An attempt with gaps is no example for anybody.
				if (!other) p.tape[i].begin(false);
			}
		}
	}

	private void remember(Plot p, int step) {
		Batch b = p.crew.batch;
		if (b == null) return;
		for (int i = 0; i < p.bot.length; i++) {
			int k = b.index(p.first + i, step);
			b.reward[k] = p.env.reward[i];
			b.done[k] = p.env.done[i];
		}
	}

	@Override
	public void tick() {
		if (lapse) {
			lapse();
			return;
		}
		int budget = BUILD;
		boolean decide = time++ % Act.TICKS == 0, learn = learning();
		if (decide && learn) for (Crew c : crews) c.start();
		look();
		for (Plot p : plots) {
			// Real blocks only exist near somebody who watches, everything else waits.
			if (!p.seen) continue;
			p.grid.fresh();
			if (p.building) {
				budget -= p.grid.build(Math.max(0, budget));
				if (!p.grid.ready()) continue;
				p.building = false;
				spawn(p);
			}
			if (p.env.over) {
				if (--p.rest <= 0) prepare(p);
				continue;
			}
			if (decide) {
				decide(p, p.crew.step);
				java.util.Arrays.fill(p.env.reward, 0);
				java.util.Arrays.fill(p.env.done, (byte) 0);
			}
			p.env.tick();
			if (!decide || p.env.over) remember(p, p.crew.step);
			sync(p);
			if (p.env.over) p.rest = 14;
		}
		if (!decide) for (Crew c : crews) if (c.batch != null && ++c.step >= STEPS) {
			while (group.inbox.size() > 12) group.inbox.poll();
			c.flush();
		}
	}

	/** Many decisions in one tick, for all places at the same time on several processor cores. */
	private void lapse() {
		boolean learn = learning();
		// Nobody runs far ahead of what can be learned from. Until then they only show what they can.
		boolean wait = learn && group.inbox.size() >= 8;
		for (Crew c : crews) wait &= c.batch == null;
		if (wait) learn = false;
		boolean record = learn;
		if (learn) for (Crew c : crews) c.start();
		// The pace counts ticks, a decision holds for two of them.
		int decisions = wait ? 1 : Math.max(1, pace / Act.TICKS);
		if (learn) for (Crew c : crews) decisions = Math.min(decisions, STEPS - c.step);
		if (cost > 0) decisions = Math.max(1, Math.min(decisions, (int) (BUDGET / cost)));
		int n = decisions;
		real = n * Act.TICKS;
		long from = System.nanoTime();
		plots.parallelStream().forEach(p -> {
			for (int k = 0; k < n; k++) {
				if (p.env.over) {
					draw(p);
					start(p);
					p.renewed = true;
				}
				int step = p.crew.step + k;
				decide(p, step);
				p.env.step();
				if (record) remember(p, step);
			}
		});
		double each = (System.nanoTime() - from) / (double) n;
		cost += (each - cost) * (cost == 0 ? 1 : 0.1);
		if (learn) for (Crew c : crews) if ((c.step += n) >= STEPS) c.flush();
		time++;
		// Places near somebody who watches are drawn first.
		List<Plot> order = new ArrayList<>(plots);
		var players = level.players();
		if (!players.isEmpty()) {
			Vec3 eye = players.getFirst().getCamera().position();
			order.sort(java.util.Comparator.comparingDouble(p -> p.origin.distToCenterSqr(eye)));
		}
		look();
		int budget = BUILD * 2;
		for (Plot p : order) {
			if (!p.seen) continue;
			p.grid.fresh();
			budget -= p.grid.show(p.memory, Math.max(0, budget));
			if (p.renewed) {
				p.renewed = false;
				clear(p);
				spawn(p);
			}
			sync(p);
		}
	}

	/** Bodies and blocks far away from everybody only cost time. The bots there go on practising in memory. */
	private void look() {
		if (time % 10 != 1) return;
		for (Plot p : plots) {
			boolean seen = false;
			for (var player : level.players()) {
				Vec3 eye = player.getCamera().position();
				double dx = p.origin.getX() + 18 - eye.x, dz = p.origin.getZ() + 18 - eye.z;
				seen |= dx * dx + dz * dz < SIGHT * SIGHT;
			}
			if (p.seen == seen) continue;
			p.seen = seen;
			if (seen) p.renewed = true;
			else if (lapse) {
				clear(p);
				for (int i = 0; i < p.body.length; i++) if (p.body[i] != null) {
					p.body[i].discard();
					p.body[i] = null;
				}
			}
		}
	}

	private void spawn(Plot p) {
		for (int i = 0; i < p.bot.length; i++) {
			Fighter f = p.env.bots[i];
			BotEntity b = p.body[i];
			if (b == null || b.isRemoved()) {
				Bot bot = who(p, i);
				b = p.body[i] = new BotEntity(level, bot.name, team(p, i), p.bot[i]);
				b.virtual = true;
				int at = i;
				b.struck = (source, amount) -> {
					// A real player joins in.
					if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player && !p.env.over)
						p.env.bots[at].hurt(p.env.arena, null, amount, player.getX() - p.origin.getX(), player.getZ() - p.origin.getZ(), false);
				};
				b.show(new Vec3(f.x + p.origin.getX(), f.y + p.origin.getY(), f.z + p.origin.getZ()), f.yaw);
				level.addFreshEntity(b);
			}
			b.appear();
			b.wear(f.kit);
			b.hold(f);
			b.follow(f, p.origin.getX(), p.origin.getY(), p.origin.getZ());
		}
		for (Fighter f : p.env.arena.fighters) if (f instanceof Mob m) {
			var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(Mob.IDS[m.kind]));
			Entity e = type.create(level, EntitySpawnReason.EVENT);
			if (e == null) continue;
			if (e instanceof net.minecraft.world.entity.Mob mob) {
				mob.setNoAi(true);
				mob.setPersistenceRequired();
			}
			e.setPermanentlyInvulnerable(true);
			e.setNoGravity(true);
			e.addTag(Live.TAG);
			e.snapTo(m.x + p.origin.getX(), m.y + p.origin.getY(), m.z + p.origin.getZ(), m.yaw, 0);
			level.addFreshEntity(e);
			p.mobs.put(f, e);
		}
	}

	private int team(Plot p, int i) {
		if (setup.versus != null) return i == 0 ? 0xFF5AA9FF : 0xFFFF6B5E;
		return p.bot.length == 2 || p.env.bots[i].team > 1 ? group.config.color : p.env.bots[i].team == 0 ? 0xFF5AA9FF : 0xFFFF6B5E;
	}

	private void sync(Plot p) {
		if (p.cheer) {
			p.cheer = false;
			for (Fighter f : p.env.bots) if (!f.dead) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, f.x + p.origin.getX(), f.y + p.origin.getY() + 1, f.z + p.origin.getZ(), 10, 0.4, 0.6, 0.4, 0);
		}
		for (int i = 0; i < p.bot.length; i++) {
			Fighter f = p.env.bots[i];
			BotEntity b = p.body[i];
			if (b == null) continue;
			if (f.dead) {
				b.vanish();
				continue;
			}
			b.follow(f, p.origin.getX(), p.origin.getY(), p.origin.getZ());
			b.hold(f);
		}
		for (Map.Entry<Fighter, Entity> m : p.mobs.entrySet()) {
			Fighter f = m.getKey();
			Entity e = m.getValue();
			if (f.dead) {
				if (!e.isRemoved()) {
					level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 0.7, e.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
					e.discard();
				}
				continue;
			}
			float turn = f.kind == Mob.DRAGON ? 180 : 0;
			e.setPos(f.x + p.origin.getX(), f.y + p.origin.getY(), f.z + p.origin.getZ());
			e.setYRot(f.yaw + turn);
			e.setYHeadRot(f.yaw + turn);
			e.setXRot(f.pitch);
			if (e instanceof net.minecraft.world.entity.monster.Creeper c) c.setSwellDir(((Mob) f).swelling() ? 1 : -1);
		}
		p.arrows.entrySet().removeIf(a -> {
			if (a.getKey().gone) a.getValue().discard();
			else {
				a.getValue().setPos(a.getKey().x + p.origin.getX(), a.getKey().y + p.origin.getY(), a.getKey().z + p.origin.getZ());
				a.getValue().setDeltaMovement(a.getKey().vx, a.getKey().vy, a.getKey().vz);
			}
			return a.getKey().gone;
		});
		for (int[] r : p.env.arena.rails) {
			BlockPos at = p.origin.offset(r[0], r[1], r[2]);
			if (p.rails.contains(at)) continue;
			p.rails.add(at);
			if (level.getBlockState(at).isAir()) level.setBlock(at, Blocks.RAIL.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
		}
		for (Cart c : p.env.arena.carts) if (!c.gone && !p.carts.containsKey(c)) {
			LabCart e = new LabCart(level, c.x + p.origin.getX(), c.y + p.origin.getY(), c.z + p.origin.getZ(), true);
			e.setNoGravity(true);
			level.addFreshEntity(e);
			p.carts.put(c, e);
		}
		p.carts.entrySet().removeIf(c -> {
			if (!c.getKey().gone) return false;
			c.getValue().discard();
			// In time lapse nobody else tells about it.
			if (lapse) Gear.burst(level, c.getValue().getX(), c.getValue().getY(), c.getValue().getZ(), dev.kilabor.sim.Arena.Burst.TNT);
			return true;
		});
	}

	/** Attempts so far and how many of them worked out. */
	public String result() {
		if (setup.versus != null) return who(plots.getFirst(), 0).name + " " + score[0] + " : " + score[1] + " " + who(plots.getFirst(), 1).name + (score[2].get() == 0 ? "" : ", " + score[2] + " unentschieden");
		int n = attempts.get();
		return n == 0 ? "" : n + " Versuche, " + Math.round(successes.get() * 100F / n) + " % geschafft";
	}

	/** Pushes the bot, to see what it does about it. */
	public void shove(int bot) {
		for (Plot p : plots) for (int i = 0; i < p.bot.length; i++) if ((bot < 0 || p.bot[i] == bot) && !p.env.over && !p.env.bots[i].dead) {
			double a = rng.range(0, 6.28F);
			p.env.bots[i].vx += Math.cos(a) * 0.9;
			p.env.bots[i].vz += Math.sin(a) * 0.9;
			p.env.bots[i].vy = 0.5;
		}
	}

	@Override
	public Group group() {
		return group;
	}

	@Override
	public String title() {
		if (setup.versus != null) return "Bot gegen Bot";
		return setup.skill != null ? setup.skill.title : setup.mode == null ? "Trainingslager" : setup.mode.title;
	}

	@Override
	public ServerLevel level() {
		return level;
	}

	@Override
	public void close() {
		for (Plot p : plots) {
			for (BotEntity b : p.body) if (b != null) b.discard();
			clear(p);
			p.grid.remove();
		}
	}

	@Override
	public Bag bag(int at) {
		View v = views().get(at);
		for (Plot p : plots) {
			if (at < p.bot.length) return Bag.of(p.body[at], v, Gear.pockets(level, p.env.bots[at]), -1, -1);
			at -= p.bot.length;
		}
		return null;
	}

	@Override
	public List<View> views() {
		List<View> out = new ArrayList<>();
		for (Plot p : plots) for (int i = 0; i < p.bot.length; i++) {
			Fighter f = p.env.bots[i];
			String doing = p.env instanceof MoveEnv m ? m.task.title + ", Stufe " + Math.clamp((int) (m.level * dev.kilabor.lab.Levels.STEPS) + 1, 1, dev.kilabor.lab.Levels.STEPS) : p.env instanceof BossEnv b ? "gegen " + Group.mob(b.level) : f.dead ? "ausgeschieden" : p.env instanceof DuelEnv d ? "Kampf mit " + (i == 0 ? d.kind : d.rivals).title : "Kampf";
			out.add(new View(p.bot[i], who(p, i).name, p.body[i] == null || p.body[i].isRemoved() ? -1 : p.body[i].getId(), f.health / f.maxHealth, doing + (p.idea && i == 0 ? " (probiert Neues)" : ""), p.env.sum[i], f.dead,
					setup.versus != null ? score[i].get() : points[p.bot[i] % points.length], new Vec3(f.x + p.origin.getX(), f.y + p.origin.getY(), f.z + p.origin.getZ()), crowd(i)));
		}
		return out;
	}

	@Override
	public Vec3 overview() {
		int n = plots.size(), w = Math.min(columns, n), d = (n + columns - 1) / columns;
		double size = plots.getFirst().env instanceof MoveEnv ? 40 : 28;
		// Close enough to recognize the bots in front, the others are behind them.
		double cx = ((w - 1) * gap + size) / 2;
		return new Vec3(base.getX() + cx, HEIGHT + 12 + Math.clamp(Math.max(w, d), 1, 4) * 11, base.getZ() - 6 - Math.clamp(w, 1, 3) * 6);
	}
}
