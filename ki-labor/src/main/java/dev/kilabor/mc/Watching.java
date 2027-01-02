package dev.kilabor.mc;

import dev.kilabor.lab.Group;
import dev.kilabor.learn.Net;
import dev.kilabor.learn.Rng;
import dev.kilabor.life.Academy;
import dev.kilabor.life.Brain;
import dev.kilabor.life.Ghoul;
import dev.kilabor.life.Lesson;
import dev.kilabor.life.Life;
import dev.kilabor.life.Patch;
import dev.kilabor.life.Sight;
import dev.kilabor.life.Stuff;
import dev.kilabor.life.Task;
import dev.kilabor.life.Thing;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Looks at what they have learned, in real blocks: either many practice worlds side by side, or whole runs out in the
 * open world. They play with the brain of the newest generation, which goes on learning in the background meanwhile, or
 * with that of an older one.
 */
public final class Watching implements Session {
	public static final String[] NAMES = {"Rudi", "Hilde", "Kalle", "Uschi", "Günni", "Gerda", "Manni", "Trude", "Horst", "Elke", "Bernd", "Moni", "Detlef", "Renate", "Jürgen", "Biggi", "Olaf", "Heidi", "Klausi", "Inge", "Ralle", "Sigi", "Wolle", "Gitti"};
	private static final int GAP = 5, BASE = 64, BUDGET = 9000;
	private static final byte GRASS = Stuff.COUNT, LOOSE = -1;

	/** What to look at.
	 * @param wild out in the open world
	 * @param task what they practise, null for a bit of everything
	 * @param runs whole runs from nothing instead of single tasks
	 * @param generation -1 for always the newest one */
	public record Plan(boolean wild, int bots, Task task, boolean runs, int generation) {
	}

	/** One of them, with everything that belongs to him. */
	public final class Pupil {
		public final int index;
		public final String name;
		public final Lesson lesson = new Lesson();
		public BotEntity body;
		/** The one he plays with in this attempt. */
		public Brain brain;
		private Net.Pass pass;
		private final int[] keys = new int[Life.KEYS.length];
		private final float[] seen = new float[Sight.SIZE];
		private final Rng rng;
		private int phase, rest, swings;
		private float health;
		public int tries, wins;
		/** Most steps he has ever done in one attempt, and after how many ticks. */
		public int most, mostAt;
		public String last = "";
		// Only in the practice worlds.
		private final BlockPos origin;
		private byte[] shown;
		private final IntArrayList queue = new IntArrayList();
		private int version, queued;
		private final List<Zombie> zombies = new ArrayList<>();
		// Only out in the open.
		private Wilds wilds;
		private BlockPos home;
		private int search;

		Pupil(int index, BlockPos origin) {
			this.index = index;
			this.origin = origin;
			name = NAMES[index % NAMES.length] + (index < NAMES.length ? "" : " " + (index / NAMES.length + 1));
			rng = new Rng(System.nanoTime() + index * 7919L);
		}

		public boolean ready() {
			return rest == 0 && body != null && (plan.wild ? wilds != null : queued >= queue.size());
		}

		private double ox() {
			return plan.wild ? 0 : origin.getX();
		}

		private double oy() {
			return plan.wild ? 0 : origin.getY();
		}

		private double oz() {
			return plan.wild ? 0 : origin.getZ();
		}

		private void think() {
			Brain b = plan.generation < 0 ? Academy.now() : fixed;
			if (b != brain) {
				brain = b;
				pass = b.net().pass();
			}
		}

		private void begin() {
			think();
			phase = swings = 0;
			if (plan.wild) {
				wander();
				return;
			}
			var r = Academy.report();
			Task t = plan.task;
			boolean runs = plan.runs;
			if (t == null && !runs) {
				List<Task> open = new ArrayList<>();
				for (Task o : Task.ALL) if (r.open(o)) open.add(o);
				t = open.get((index + tries) % open.size());
			}
			float hard = runs ? 1 : Math.max(0.15F, r.level(t));
			lesson.begin(runs ? Task.WOOD : t, runs, hard, rng);
			health = lesson.bot.health;
			clear();
			refresh(true);
		}

		/** Somewhere new in the open world, where there is ground to stand on. */
		private void wander() {
			wilds = null;
			if (home == null || search++ % 40 == 0) {
				BlockPos s = spot.offset(rng.below(61) - 30, 0, rng.below(61) - 30);
				home = s;
				level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(s), 4);
			}
			if (!level.hasChunkAt(home) || search % 10 != 9) return;
			BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home);
			if (!level.getFluidState(p.below()).isEmpty() || !level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
				home = null;
				return;
			}
			home = null;
			search = 0;
			lesson.bot.born(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, rng.range(-180, 180));
			lesson.patience = 3;
			appear(new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
			wilds = new Wilds(level, body);
			lesson.begin(wilds);
			health = 20;
		}

		private void appear(Vec3 at) {
			if (body == null || body.isRemoved() || body.level() != level) {
				body = new BotEntity(level, name, 0xFFFFFFFF, index);
				body.virtual = true;
				body.addTag(Live.TAG);
				body.struck = (source, amount) -> {
					if (!plan.wild || rest > 0 || source.getEntity() == null) return;
					lesson.bot.struck(amount, source.getEntity().getX(), source.getEntity().getZ());
				};
				body.show(at, lesson.bot.yaw);
				level.addFreshEntity(body);
			} else {
				body.appear();
				body.show(at, lesson.bot.yaw);
			}
		}

		// ---------------------------------------------------------- real blocks for a practice world

		private byte want(byte[] c, int i, boolean fresh) {
			byte b = c[i];
			if (b == 0 || b == Stuff.PLANT || b == Stuff.LEAVES || b == Stuff.LOG) return b;
			int x = i % Patch.W, z = i / Patch.W % Patch.W, y = i / (Patch.W * Patch.W), row = Patch.W, floor = Patch.W * Patch.W;
			boolean above = y == Patch.H - 1 || through(c[i + floor]);
			// Nobody ever sees what is buried on all sides, and there is a lot of it.
			if (!above && x > 0 && x < Patch.W - 1 && z > 0 && z < Patch.W - 1 && (y == 0 || !through(c[i - floor])) && !through(c[i - 1]) && !through(c[i + 1]) && !through(c[i - row]) && !through(c[i + row])) return 0;
			if (b == Stuff.GROUND && above && (fresh || shown[i] == GRASS)) return GRASS;
			return b;
		}

		private boolean through(byte b) {
			return b == 0 || b == Stuff.PLANT || b == Stuff.LEAVES || b == Stuff.WATER || b == Stuff.LAVA;
		}

		/** Works out which blocks are different from what stands there. */
		private void refresh(boolean fresh) {
			byte[] c = lesson.patch.cells();
			if (shown == null) shown = new byte[c.length];
			if (queued >= queue.size()) {
				queue.clear();
				queued = 0;
			}
			for (int i = 0; i < c.length; i++) {
				if (c[i] == 0 && shown[i] == 0) continue;
				byte w = want(c, i, fresh);
				if (w == shown[i]) continue;
				shown[i] = w;
				queue.add(i);
			}
			version = lesson.patch.version;
		}

		int build(int most) {
			int n = 0;
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			for (; n < most && queued < queue.size(); n++) {
				int i = queue.getInt(queued++);
				byte b = shown[i];
				level.setBlock(at.set(origin.getX() + i % Patch.W, origin.getY() + i / (Patch.W * Patch.W), origin.getZ() + i / Patch.W % Patch.W), b == GRASS ? Blocks.GRASS_BLOCK.defaultBlockState() : Things.state(b), McGrid.FLAGS);
			}
			return n;
		}

		private void clear() {
			for (Zombie z : zombies) z.discard();
			zombies.clear();
		}

		private void troop() {
			for (int i = 0; i < lesson.patch.ghouls.size(); i++) {
				Ghoul g = lesson.patch.ghouls.get(i);
				if (i >= zombies.size()) {
					Zombie z = new Zombie(EntityTypes.ZOMBIE, level);
					z.setNoAi(true);
					z.setSilent(true);
					z.setPersistenceRequired();
					z.addTag(Live.TAG);
					z.snapTo(g.x + ox(), g.y + oy(), g.z + oz(), g.yaw, 0);
					level.addFreshEntity(z);
					zombies.add(z);
				}
				Zombie z = zombies.get(i);
				if (z.isRemoved() || z.isDeadOrDying()) continue;
				z.setPos(g.x + ox(), g.y + oy(), g.z + oz());
				z.setYRot(g.yaw);
				z.setYHeadRot(g.yaw);
				z.setYBodyRot(g.yaw);
				if (g.hurt == 9) level.broadcastDamageEvent(z, level.damageSources().mobAttack(body));
				if (g.dead()) z.kill(level);
			}
		}

		// ---------------------------------------------------------- life

		void tick() {
			if (rest > 0) {
				if (--rest == 0) begin();
				return;
			}
			if (plan.wild && wilds == null) {
				wander();
				return;
			}
			if (!plan.wild && queued < queue.size()) return;
			Life b = lesson.bot;
			if (!plan.wild && (body == null || phase == 0 && b.age == 0)) appear(new Vec3(b.x + ox(), b.y + oy(), b.z + oz()));
			if (wilds != null) {
				wilds.tick(b.age);
				if (b.age % 20 == 0) level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(body.blockPosition()), 4);
			}
			if (phase == 0) {
				lesson.see(seen, 0);
				brain.decide(seen, pass, rng, keys);
				lesson.press(keys, 0);
			}
			int[] before = lesson.when.clone();
			lesson.tick();
			if (++phase == Life.HOLD || lesson.over) {
				phase = 0;
				lesson.settle();
			}
			body.follow(b, ox(), oy(), oz());
			if (wilds != null) wilds.cracks(b);
			else {
				if (b.broke != 0) level.levelEvent(2001, BlockPos.containing(b.ax + ox(), b.ay + oy(), b.az + oz()), net.minecraft.world.level.block.Block.getId(Things.state(b.broke)));
				level.destroyBlockProgress(body.getId(), BlockPos.containing(b.ax + ox(), b.ay + oy(), b.az + oz()), b.crack > 0 ? Math.min(9, (int) (b.crack * 10)) : -1);
				troop();
				if (lesson.patch.version != version) refresh(false);
			}
			if (b.health < health) body.flash(level.damageSources().generic());
			health = b.health;
			for (int i = 0; i < before.length; i++) if (before[i] == 0 && lesson.when[i] > 0) told(i);
			if (lesson.over) end();
		}

		private void told(int step) {
			news = new News(index, name, Task.RUN[step], lesson.when[step], System.nanoTime());
			int far = step + 1;
			if (far > most || far == most && lesson.when[step] < mostAt) {
				most = far;
				mostAt = lesson.when[step];
			}
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, body.getX(), body.getY() + 2.2, body.getZ(), 12, 0.4, 0.4, 0.4, 0);
		}

		private void end() {
			tries++;
			if (lesson.won) wins++;
			last = lesson.won ? "Geschafft!" : lesson.bot.dead ? "Gestorben" : "Zeit um";
			Vec3 p = body.position();
			if (lesson.won) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.x, p.y + 1.5, p.z, 25, 0.5, 0.7, 0.5, 0);
			else if (lesson.bot.dead) {
				level.sendParticles(ParticleTypes.POOF, p.x, p.y + 0.9, p.z, 20, 0.3, 0.6, 0.3, 0.02);
				body.vanish();
			}
			level.destroyBlockProgress(body.getId(), BlockPos.ZERO, -1);
			rest = plan.wild ? 80 : 30;
		}

		/** In words that somebody who watches understands. */
		public String doing() {
			if (rest > 0) return last;
			if (!ready()) return plan.wild ? "sucht einen Startplatz" : "bekommt eine neue Übungswelt";
			Life b = lesson.bot;
			String s = b.foe != null && b.keys[4] == 1 ? "schlägt zu" : b.crack > 0 ? "baut " + what(b.aim) + " ab" : b.cooks() ? "schmilzt Eisen" : b.water ? "schwimmt" : !b.ground ? b.fallen > 3 ? "fällt" : "springt" : b.sprint ? "rennt" : b.forward != 0 || b.strafe != 0 ? "läuft" : "schaut sich um";
			return lesson.task.words + " · " + s;
		}

		public List<ItemStack> items() {
			List<ItemStack> all = new ArrayList<>();
			for (Thing t : Thing.ALL) Bag.put(all, Things.item(t), lesson.bot.has(t));
			return all;
		}

		void close() {
			clear();
			if (body != null) body.discard();
			if (shown == null) return;
			java.util.Arrays.fill(lesson.patch.cells(), (byte) 0);
			for (int i = 0; i < shown.length; i++) if (shown[i] != 0) {
				shown[i] = 0;
				level.setBlock(new BlockPos(origin.getX() + i % Patch.W, origin.getY() + i / (Patch.W * Patch.W), origin.getZ() + i / Patch.W % Patch.W), Blocks.AIR.defaultBlockState(), McGrid.FLAGS);
			}
		}
	}

	private static String what(byte b) {
		return switch (b) {
			case Stuff.LOG -> "Holz";
			case Stuff.LEAVES -> "Blätter";
			case Stuff.STONE -> "Stein";
			case Stuff.GROUND -> "Erde";
			case Stuff.COAL -> "Kohle";
			case Stuff.IRON -> "Eisen";
			case Stuff.DIAMOND -> "einen Diamanten";
			case Stuff.PLANKS -> "Bretter";
			case Stuff.TABLE -> "eine Werkbank";
			case Stuff.FURNACE -> "einen Ofen";
			case Stuff.CHEST -> "eine Truhe";
			default -> "etwas";
		};
	}

	/** Somebody has reached something. */
	public record News(int bot, String name, Task task, int ticks, long when) {
	}

	public volatile News news;
	public final Plan plan;
	public final List<Pupil> pupils = new ArrayList<>();
	private final ServerLevel level;
	/** Null if they always play with the newest one. */
	private final Brain fixed;
	private final BlockPos spot;
	private final int columns;

	Watching(Plan plan, ServerLevel level, BlockPos spot) {
		this.plan = plan;
		this.level = level;
		this.spot = spot;
		fixed = plan.generation < 0 ? null : Academy.old(plan.generation);
		if (plan.generation >= 0 && fixed == null) throw new IllegalStateException("Generation " + plan.generation + " ist nicht mehr da");
		columns = (int) Math.ceil(Math.sqrt(plan.bots));
		for (int i = 0; i < plan.bots; i++) {
			Pupil p = new Pupil(i, new BlockPos(i % columns * (Patch.W + GAP), BASE, i / columns * (Patch.W + GAP)));
			pupils.add(p);
			p.think();
			p.rest = 1 + i % 20;
		}
	}

	@Override
	public Group group() {
		return null;
	}

	/** The generation they play with right now. */
	public int generation() {
		return fixed != null ? fixed.generation() : Academy.generation();
	}

	@Override
	public String title() {
		return (plan.wild ? "Testlauf" : plan.runs ? "Ganze Läufe" : plan.task == null ? "Training" : "Übung " + plan.task.title) + " · Generation " + generation();
	}

	@Override
	public void tick() {
		int left = BUDGET;
		for (Pupil p : pupils) {
			left -= p.build(Math.max(0, left));
			p.tick();
		}
	}

	@Override
	public void close() {
		for (Pupil p : pupils) p.close();
	}

	@Override
	public List<View> views() {
		List<View> all = new ArrayList<>();
		for (Pupil p : pupils) {
			Life b = p.lesson.bot;
			boolean run = p.lesson.run;
			String way = p.lesson.way();
			float points = run ? p.lesson.reached * 10 + p.lesson.progress() * 9 : p.tries == 0 ? 0 : 100F * p.wins / p.tries;
			Vec3 at = p.body == null ? plan.wild ? Vec3.atCenterOf(spot.above(20)) : Vec3.atCenterOf(p.origin.offset(Patch.W / 2, 20, Patch.W / 2)) : p.body.position();
			all.add(new View(p.index, p.name, p.body == null || p.body.isRemoved() ? -1 : p.body.getId(), Math.clamp(b.health / 20, 0, 1), p.doing(), p.lesson.progress(), p.rest > 0 && b.dead || p.body == null, points, at, null, way));
		}
		return all;
	}

	@Override
	public Bag bag(int at) {
		Pupil p = pupils.get(at);
		return Bag.of(p.body, views().get(at), p.items(), -1, -1);
	}

	@Override
	public ServerLevel level() {
		return level;
	}

	@Override
	public Vec3 overview() {
		if (plan.wild) return Vec3.atCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, spot).above(14));
		double w = columns * (Patch.W + GAP);
		return new Vec3(w / 2, BASE + 30 + w * 0.35, -6 - w * 0.12);
	}
}
