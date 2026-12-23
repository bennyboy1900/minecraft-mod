package dev.lockout.quiz.lab;

import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Everything that can be tried out. One class for every kind of experiment, and many arrangements of each. */
public final class Experiments {
	private static final Map<String, Supplier<Experiment>> ALL = new LinkedHashMap<>();

	private Experiments() {
	}

	public static List<String> names(boolean machine) {
		return ALL.keySet().stream().filter(k -> k.startsWith("m_") == machine).toList();
	}

	public static Experiment create(String id) {
		Supplier<Experiment> make = ALL.get(id);
		if (make == null) return null;
		Experiment e = make.get();
		e.id = id;
		e.machine = id.startsWith("m_");
		return e;
	}

	private static String called(String type) {
		return "{entity.minecraft." + type + "}";
	}

	private static String egg(String type) {
		return type.equals("ender_dragon") ? "dragon_head" : type + "_spawn_egg";
	}

	/** Equips what cannot fight without it. */
	private static void arm(Mob mob, String type) {
		String item = switch (type) {
			case "skeleton", "stray", "bogged" -> "bow";
			case "pillager" -> "crossbow";
			case "vindicator" -> "iron_axe";
			case "wither_skeleton" -> "stone_sword";
			case "piglin_brute" -> "golden_axe";
			default -> "";
		};
		if (!item.isEmpty()) mob.setItemSlot(EquipmentSlot.MAINHAND, Props.stack(item));
		if (mob instanceof net.minecraft.world.entity.monster.cubemob.Slime slime) slime.setSize(3, true);
	}

	// ------------------------------------------------------------------ fights

	private static class Battle extends Experiment {
		final String a, b;
		final int na, nb;
		final List<Mob> left = new ArrayList<>(), right = new ArrayList<>();
		boolean started;

		Battle(String a, int na, String b, int nb) {
			this.a = a;
			this.b = b;
			this.na = na;
			this.nb = nb;
			question = "Wer gewinnt?";
			rules = na + "× " + called(a) + " gegen " + nb + "× " + called(b) + ". Nach 45 Sekunden ist es ein Unentschieden.";
			icon = "iron_sword";
			options = List.of(na + "× " + called(a), nb + "× " + called(b), "Unentschieden");
			icons = List.of(egg(a), egg(b), "white_banner");
			rows.add(new Row(called(a), egg(a), na, na));
			rows.add(new Row(called(b), egg(b), nb, nb));
		}

		@Override
		protected String theme() {
			return "colosseum";
		}

		@Override
		protected void place() {
			line(a, na, -8, -90, left);
			line(b, nb, 8, 90, right);
		}

		private void line(String type, int count, double x, float yaw, List<Mob> to) {
			for (int i = 0; i < count; i++) {
				int row = i / 6;
				Mob m = mob(type, x + Math.signum(x) * row * 2.2, 0, (i % 6 - Math.min(5, count - row * 6 - 1) / 2.0) * 2.6, yaw);
				arm(m, type);
				if (m.getAttribute(Attributes.FOLLOW_RANGE) != null) m.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(60);
				to.add(m);
			}
		}

		@Override
		public void go() {
			started = true;
			left.forEach(m -> m.setNoAi(false));
			right.forEach(m -> m.setNoAi(false));
		}

		@Override
		protected void run() {
			if (!started) return;
			left.removeIf(m -> !m.isAlive());
			right.removeIf(m -> !m.isAlive());
			rows.get(0).value = left.size();
			rows.get(1).value = right.size();
			if (age % 5 == 0) {
				attack(left, right);
				attack(right, left);
			}
			if (age % 40 == 0) all(ItemEntity.class).forEach(Entity::discard);
		}

		/** They would not all do this on their own. That is why the host says who fights against whom. */
		private void attack(List<Mob> who, List<Mob> whom) {
			for (Mob m : who) {
				if (m.getTarget() != null && m.getTarget().isAlive() && whom.contains(m.getTarget())) continue;
				Mob near = null;
				for (Mob o : whom) if (near == null || o.distanceToSqr(m) < near.distanceToSqr(m)) near = o;
				m.setTarget(near);
				if (near == null) continue;
				if (m instanceof net.minecraft.world.entity.NeutralMob angry) angry.setTimeToRemainAngry(1200);
				if (m instanceof net.minecraft.world.entity.monster.warden.Warden warden) rouse(warden, near);
				else if (m.getBrain() != null) m.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET, near);
			}
		}

		@Override
		public boolean finished() {
			return started && (left.isEmpty() || right.isEmpty());
		}

		@Override
		public int limit() {
			return 20 * 45;
		}

		@Override
		public int result() {
			return left.isEmpty() == right.isEmpty() ? 4 : left.isEmpty() ? 2 : 1;
		}

		@Override
		public String verdict() {
			return left.isEmpty() && right.isEmpty() ? "Niemand steht mehr." : left.isEmpty() ? right.size() + " von " + nb + " sind übrig." : right.isEmpty() ? left.size() + " von " + na + " sind übrig." : "Die Zeit ist um.";
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, 0);
		}
	}

	/** Without this it digs itself in after five seconds. */
	private static void rouse(net.minecraft.world.entity.monster.warden.Warden warden, Mob at) {
		warden.getBrain().setMemoryWithExpiry(net.minecraft.world.entity.ai.memory.MemoryModuleType.DIG_COOLDOWN, net.minecraft.util.Unit.INSTANCE, 1200);
		warden.increaseAngerAt(at, 150, false);
		warden.setAttackTarget(at);
	}

	/** One against as many as it takes. */
	private static final class Alone extends Experiment {
		final String hero, foe;
		final List<Mob> foes = new ArrayList<>();
		Mob one;
		int beaten;
		boolean started;

		Alone(String hero, String foe, int max, int start) {
			this.hero = hero;
			this.foe = foe;
			this.max = max;
			this.start = start;
			question = "Wie viele Gegner schafft er allein?";
			rules = "Einmal " + called(hero) + " gegen immer neue " + called(foe) + ". Fünf sind gleichzeitig da, Schluss ist spätestens nach 50 Sekunden.";
			icon = egg(hero);
			unit = "besiegt";
			rows.add(new Row(called(hero), egg(hero), 1, 1));
			rows.add(new Row(called(foe), egg(foe), 0, max));
		}

		@Override
		protected String theme() {
			return "colosseum";
		}

		@Override
		protected void place() {
			one = mob(hero, 0, 0, 0, 180);
			arm(one, hero);
			for (int i = 0; i < 5; i++) arrive(i);
		}

		private void arrive(int i) {
			double a = i * 1.2566 + 0.4;
			Mob m = mob(foe, Math.sin(a) * 9, 0, Math.cos(a) * 9, (float) Math.toDegrees(-a) + 180);
			arm(m, foe);
			if (started) m.setNoAi(false);
			foes.add(m);
		}

		@Override
		public void go() {
			started = true;
			one.setNoAi(false);
			foes.forEach(m -> m.setNoAi(false));
		}

		@Override
		protected void run() {
			if (!started) return;
			int gone = 0;
			for (int i = foes.size() - 1; i >= 0; i--) if (!foes.get(i).isAlive()) {
				foes.remove(i);
				gone++;
			}
			beaten += gone;
			for (int i = 0; i < gone && one.isAlive(); i++) arrive(random.nextInt(5));
			rows.get(0).value = one.isAlive() ? one.getHealth() / one.getMaxHealth() : 0;
			rows.get(1).value = beaten;
			if (age % 5 == 0) {
				for (Mob m : foes) m.setTarget(one);
				if (one.getTarget() == null || !one.getTarget().isAlive()) foes.stream().min(java.util.Comparator.comparingDouble(o -> o.distanceToSqr(one))).ifPresent(o -> {
					one.setTarget(o);
					if (one instanceof net.minecraft.world.entity.monster.warden.Warden warden) rouse(warden, o);
				});
			}
		}

		@Override
		public boolean finished() {
			return started && !one.isAlive() || beaten >= max;
		}

		@Override
		public int limit() {
			return 20 * 50;
		}

		@Override
		public int result() {
			return Math.min(max, beaten);
		}

		@Override
		public String verdict() {
			return one.isAlive() ? "Und er steht immer noch." : "Dann war Schluss.";
		}

		@Override
		public Vec3 focus() {
			return one.position().add(0, 1, 0);
		}
	}

	// ------------------------------------------------------------------ explosions

	/** Four walls at the same distance from the same bang. */
	private static final class Walls extends Experiment {
		final String[] blocks;
		final float power;
		final int[] standing = new int[4];
		int before;
		int boom = -1;

		Walls(float power, String bang, String... blocks) {
			this.blocks = blocks;
			this.power = power;
			question = "Welche Wand übersteht die Explosion am besten?";
			rules = "Vier gleich große Wände, gleicher Abstand. Stärke: " + bang + ".";
			icon = "tnt";
			for (String b : blocks) {
				options.add(Facts.name(b));
				icons.add(b);
				rows.add(new Row(Facts.name(b), b, 25, 25));
			}
			info = "Es zählt, wo am meisten Blöcke stehen bleiben. Bei Gleichstand stimmen beide.";
		}

		private int[] cell(int wall, int i) {
			int along = i % 5 - 2, y = i / 5, d = power >= 6 ? 6 : 4;
			return switch (wall) {
				case 0 -> new int[] {along, y, -d};
				case 1 -> new int[] {d, y, along};
				case 2 -> new int[] {along, y, d};
				default -> new int[] {-d, y, along};
			};
		}

		@Override
		protected void build(Site s) {
			for (int w = 0; w < 4; w++) for (int i = 0; i < 25; i++) {
				int[] c = cell(w, i);
				s.set(c[0], c[1], c[2], blocks[w]);
			}
			s.box(-8, -1, -8, 8, -1, 8, "obsidian");
		}

		@Override
		protected void place() {
			keep(Props.blockDisplay(level, "tnt", at(0, 0, 0), 1.6, 1.6, 1.6));
			for (int w = 0; w < 4; w++) {
				int[] c = cell(w, 22);
				text(Facts.name(blocks[w]), c[0], 6, c[2], 0xFFFFFF);
			}
			count();
		}

		private void count() {
			for (int w = 0; w < 4; w++) {
				standing[w] = 0;
				for (int i = 0; i < 25; i++) {
					int[] c = cell(w, i);
					if (!site.air(c[0], c[1], c[2])) standing[w]++;
				}
				rows.get(w).value = standing[w];
			}
		}

		@Override
		public void go() {
			boom = age + 50;
			noise(0, 1, 0, "entity.tnt.primed", 2, 1);
		}

		@Override
		protected void run() {
			if (boom < 0 || age < boom) return;
			if (age == boom) {
				things.getFirst().discard();
				// Without fire, and blocks that fly away leave nothing behind.
				Vec3 c = at(0, 1.2, 0);
				level.explode(null, c.x, c.y, c.z, power, false, Level.ExplosionInteraction.BLOCK);
			}
			all(ItemEntity.class).forEach(Entity::discard);
			count();
		}

		@Override
		public boolean finished() {
			return boom > 0 && age > boom + 50;
		}

		@Override
		public int result() {
			return best(new double[] {standing[0], standing[1], standing[2], standing[3]});
		}

		@Override
		public String verdict() {
			return "Es stehen noch " + standing[0] + ", " + standing[1] + ", " + standing[2] + " und " + standing[3] + " Blöcke.";
		}

		@Override
		public Vec3 focus() {
			return at(0, 2, 0);
		}
	}

	/** Three houses and a wolf of explosives. */
	private static final class Houses extends Experiment {
		final String[] walls;
		final double[] left = new double[3];
		final int[] built = new int[3];
		int boom = -1;

		Houses(String... walls) {
			this.walls = walls;
			question = "Welches Haus steht danach noch am besten da?";
			rules = "Drei gleich gebaute Häuser, in jedem ein TNT.";
			icon = "tnt";
			for (String w : walls) {
				options.add("Haus aus " + Facts.name(w));
				icons.add(w);
				rows.add(new Row(Facts.name(w), w, 1, 1));
			}
		}

		@Override
		protected String theme() {
			return "farm";
		}

		@Override
		protected void build(Site s) {
			for (int h = 0; h < 3; h++) {
				int x = -12 + h * 10;
				s.box(x, 0, -3, x + 4, 4, 1, walls[h]);
				s.box(x + 1, 0, -2, x + 3, 3, 0, "air");
				s.box(x + 2, 0, 1, x + 2, 1, 1, "air");
				s.set(x, 2, -1, "glass");
				s.set(x + 4, 2, -1, "glass");
				s.box(x + 1, 5, -3, x + 3, 5, 1, walls[h]);
			}
		}

		private int count(int h) {
			int n = 0, x = -12 + h * 10;
			for (int i = 0; i < 5; i++) for (int y = 0; y < 6; y++) for (int z = -3; z <= 1; z++) if (!site.air(x + i, y, z)) n++;
			return n;
		}

		@Override
		protected void place() {
			for (int h = 0; h < 3; h++) {
				built[h] = count(h);
				keep(Props.blockDisplay(level, "tnt", at(-10 + h * 10, 0, -1), 1, 1, 1));
				text("" + (h + 1), -10 + h * 10, 7, -1, 0xFFC83D);
			}
		}

		@Override
		public void go() {
			boom = age + 50;
			noise(0, 1, 0, "entity.tnt.primed", 2, 1);
		}

		@Override
		protected void run() {
			if (boom < 0 || age < boom) return;
			if (age == boom) for (int h = 0; h < 3; h++) {
				Vec3 c = at(-10 + h * 10, 1, -1);
				things.get(h * 2).discard();
				level.explode(null, c.x, c.y, c.z, 4, false, Level.ExplosionInteraction.BLOCK);
			}
			all(ItemEntity.class).forEach(Entity::discard);
			for (int h = 0; h < 3; h++) {
				left[h] = count(h) / (double) built[h];
				rows.get(h).value = left[h];
				rows.get(h).text = Math.round(left[h] * 100) + " %";
			}
		}

		@Override
		public boolean finished() {
			return boom > 0 && age > boom + 60;
		}

		@Override
		public int result() {
			return best(left);
		}

		@Override
		public Vec3 focus() {
			return at(0, 2, 0);
		}

		@Override
		public double wide() {
			return 21;
		}
	}

	/** Lit at one end. How far does it go? */
	private static final class Chain extends Experiment {
		final List<int[]> tnt = new ArrayList<>();
		final int seed;
		int gone, quietSince;
		boolean started;

		Chain(int seed, int amount) {
			this.seed = seed;
			question = "Wie viele TNT-Blöcke zünden?";
			rules = amount + " Blöcke TNT, nicht alle gleich weit auseinander. Wir zünden den ersten.";
			icon = "tnt";
			unit = "TNT";
			max = amount;
			start = amount / 2;
			java.util.Random r = new java.util.Random(seed);
			double a = 0, radius = 13;
			int x = -13, z = 6;
			for (int i = 0; i < amount; i++) {
				tnt.add(new int[] {x, z});
				// Mostly close enough for the next one, sometimes not quite.
				int gap = r.nextInt(100) < 80 ? 2 + r.nextInt(2) : 5 + r.nextInt(2);
				x += gap;
				if (x > 13) {
					x = -13;
					z -= 6;
				}
			}
			rows.add(new Row("Gezündet", "tnt", 0, amount));
		}

		@Override
		protected void build(Site s) {
			s.box(-16, -1, -20, 16, -1, 9, "obsidian");
			for (int[] t : tnt) s.set(t[0], 0, t[1], "tnt");
		}

		@Override
		public void go() {
			started = true;
			prime(tnt.getFirst());
		}

		private void prime(int[] t) {
			site.set(t[0], 0, t[1], "air");
			Vec3 p = at(t[0], 0, t[1]);
			level.addFreshEntity(new PrimedTnt(level, p.x, p.y, p.z, null));
			noise(t[0], 0, t[1], "entity.tnt.primed", 1.5, 1);
		}

		@Override
		protected void run() {
			if (!started) return;
			int now = (int) tnt.stream().filter(t -> site.air(t[0], 0, t[1])).count();
			if (now != gone || !all(PrimedTnt.class).isEmpty()) quietSince = age;
			gone = now;
			rows.getFirst().value = gone;
		}

		@Override
		public boolean finished() {
			return started && age - quietSince > 40;
		}

		@Override
		public int result() {
			return gone;
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, -2);
		}

		@Override
		public double wide() {
			return 22;
		}
	}

	/** TNT under something light. */
	private static final class Cannon extends Experiment {
		final int charge;
		final String shot;
		FallingBlockEntity ball;
		double far;
		int boom = -1, landed;

		Cannon(int charge, String shot, int max, int start) {
			this.charge = charge;
			this.shot = shot;
			this.max = max;
			this.start = start;
			question = "Wie weit fliegt der Block?";
			rules = charge + " TNT hinter einem Block " + Facts.name(shot) + ". Gemessen wird bis zur Landung, höchstens bis zur Wand.";
			icon = shot;
			unit = "Blöcke";
			rows.add(new Row("Weite", shot, 0, max));
		}

		@Override
		protected void build(Site s) {
			s.box(-2, 0, 19, 2, 3, 26, "obsidian");
			s.box(0, 1, 19, 0, 3, 25, "air");
			s.box(-1, 4, 19, 1, 4, 26, "obsidian");
			for (int z = 18; z > -30; z -= 5) s.box(-3, -1, z, 3, -1, z, "red_concrete");
		}

		@Override
		protected void place() {
			for (int z = 18; z > -30; z -= 5) text(18 - z + "", 4.5, 0.6, z, 0xFFFFFF);
			keep(Props.blockDisplay(level, shot, at(0, 1, 20), 0.98, 0.98, 0.98));
		}

		@Override
		public void go() {
			boom = age + 40;
			noise(0, 1, 20, "entity.tnt.primed", 2, 1);
		}

		@Override
		protected void run() {
			if (boom < 0 || age < boom) return;
			if (age == boom) {
				things.getLast().discard();
				ball = FallingBlockEntity.fall(level, pos(0, 1, 20), site.state(shot));
				ball.disableDrop();
				things.add(ball);
				for (int i = 0; i < charge; i++) {
					Vec3 p = at(0, 1.1, 22.2);
					level.explode(null, p.x, p.y, p.z, 4, false, Level.ExplosionInteraction.NONE);
				}
				// Vanilla knocks falling blocks away less than one would like, so the barrel does what barrels do.
				Vec3 v = ball.getDeltaMovement();
				ball.setDeltaMovement(0, Math.max(0.32, v.y), -Math.max(0.5, Math.abs(v.z)));
			}
			if (ball.isAlive()) {
				far = Math.max(far, 18 - local(ball.position()).z);
				landed = age;
			}
			rows.getFirst().value = Math.max(0, far);
			rows.getFirst().text = Math.max(0, Math.round(far)) + "";
		}

		@Override
		public boolean finished() {
			return boom > 0 && age > boom + 10 && age > landed + 25;
		}

		@Override
		public int result() {
			return Math.clamp(Math.round(far), 0, max);
		}

		@Override
		public Vec3 focus() {
			return ball != null && boom > 0 && age >= boom ? ball.position() : at(0, 1, 16);
		}
	}

	// ------------------------------------------------------------------ races

	private static final class Race extends Experiment {
		final String[] types;
		final List<Mob> runners = new ArrayList<>();
		final double[] times = new double[4];
		final boolean hurdles;
		boolean started;
		int go;

		Race(boolean hurdles, String... types) {
			this.types = types;
			this.hurdles = hurdles;
			question = "Wer ist zuerst im Ziel?";
			rules = hurdles ? "Vier Bahnen mit Hürden und Umwegen. Alle bekommen dasselbe Ziel." : "Vier gerade Bahnen, 30 Blöcke. Alle bekommen dasselbe Ziel.";
			icon = "golden_boots";
			for (String t : types) {
				options.add(called(t));
				icons.add(egg(t));
				rows.add(new Row(called(t), egg(t), 0, 1));
			}
			info = "Jeder läuft so schnell, wie er es von Natur aus kann.";
		}

		private int lane(int i) {
			return -9 + i * 6;
		}

		@Override
		protected String theme() {
			return "fair";
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 4; i++) {
				int x = lane(i);
				String c = new String[] {"red", "blue", "yellow", "lime"}[i] + "_concrete";
				s.box(x - 2, -1, -17, x + 2, -1, 16, "smooth_sandstone");
				for (int z = -17; z <= 16; z++) {
					s.set(x - 3, 0, z, c);
					s.set(x + 3, 0, z, c);
					s.set(x - 3, 1, z, "glass");
					s.set(x + 3, 1, z, "glass");
				}
				s.box(x - 2, -1, -14, x + 2, -1, -14, "white_concrete*1 black_concrete*1");
				if (hurdles) for (int z = 8, k = 0; z > -12; z -= 5, k++) {
					if (k % 2 == 0) s.box(x - 2, 0, z, x + (k % 4 == 0 ? 0 : 2), 1, z, "hay_block");
					else s.box(x - 2, 0, z, x + 2, 0, z, "hay_block");
				}
				s.box(x - 2, 0, 17, x + 2, 1, 17, c);
				s.box(x - 2, 0, -18, x + 2, 1, -18, c);
			}
		}

		@Override
		protected void place() {
			for (int i = 0; i < 4; i++) {
				Mob m = mob(types[i], lane(i), 0, 15, 180);
				m.setPermanentlyInvulnerable(true);
				runners.add(m);
				text(i + 1 + "", lane(i), 3, 16, 0xFFC83D);
			}
		}

		@Override
		public void go() {
			started = true;
			go = age;
			runners.forEach(m -> m.setNoAi(false));
		}

		@Override
		protected void run() {
			if (!started) return;
			for (int i = 0; i < 4; i++) {
				Mob m = runners.get(i);
				double way = Math.clamp((15 - local(m.position()).z) / 29, 0, 1);
				rows.get(i).value = Math.max(rows.get(i).value, way);
				if (times[i] == 0 && way >= 0.995) times[i] = age - go;
				if (times[i] > 0) rows.get(i).text = String.format(java.util.Locale.GERMAN, "%.1f s", times[i] / 20);
				if (age % 8 == 0) {
					Vec3 goal = at(lane(i), 0, -16.4);
					m.setTarget(null);
					m.getNavigation().moveTo(goal.x, goal.y, goal.z, 1);
				}
			}
		}

		@Override
		public boolean finished() {
			for (double t : times) if (t == 0) return false;
			return true;
		}

		@Override
		public int limit() {
			return 20 * 28;
		}

		@Override
		public int result() {
			double[] v = new double[4];
			for (int i = 0; i < 4; i++) v[i] = times[i] > 0 ? 10 - times[i] / 1000 : rows.get(i).value;
			return best(v);
		}

		@Override
		public Vec3 focus() {
			double z = 15;
			for (Mob m : runners) z = Math.min(z, local(m.position()).z);
			return at(0, 1, Math.max(-14, z + 3));
		}
	}

	/** Four tracks from the same hill. */
	private static final class Tracks extends Experiment {
		final String[] kinds;
		final List<Entity> carts = new ArrayList<>();
		final double[] times = new double[3];
		int go = -1;

		Tracks(String... kinds) {
			this.kinds = kinds;
			question = "Welche Strecke ist am schnellsten?";
			rules = "Drei Loren starten gleichzeitig, alle 32 Blöcke bis zum Ziel.";
			icon = "minecart";
			for (int i = 0; i < 3; i++) {
				options.add(switch (kinds[i]) {
					case "all" -> "Nur Antriebsschienen";
					case "half" -> "Jede vierte mit Antrieb";
					case "few" -> "Jede zehnte mit Antrieb";
					case "hill" -> "Start auf dem Hügel, kein Antrieb";
					default -> "Antrieb nur am Start";
				});
				icons.add(new String[] {"red_concrete", "yellow_concrete", "light_blue_concrete"}[i]);
				rows.add(new Row(options.get(i), icons.get(i), 0, 1));
			}
		}

		private int lane(int i) {
			return -7 + i * 7;
		}

		@Override
		protected String theme() {
			return "fair";
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 3; i++) {
				int x = lane(i);
				boolean hill = kinds[i].equals("hill");
				for (int z = 16; z >= -18; z--) {
					int y = hill ? Math.max(0, z - 10) : 0;
					s.box(x - 1, -1, z, x + 1, -1, z, icons.get(i));
					for (int k = 0; k < y; k++) s.set(x, k, z, "spruce_planks");
					int n = 16 - z;
					boolean power = switch (kinds[i]) {
						case "all" -> true;
						case "half" -> n % 4 == 0;
						case "few" -> n % 10 == 0;
						case "hill" -> false;
						default -> n < 3;
					};
					if (power) s.set(x, -1, z, "redstone_block");
					boolean slope = hill && z > 10;
					s.set(x, y, z, power ? "powered_rail[powered=true,shape=north_south]" : slope ? "rail[shape=ascending_south]" : "rail[shape=north_south]");
				}
				s.set(x, hill ? 6 : 0, 17, "iron_block");
				if (hill) for (int k = 0; k < 6; k++) s.set(x, k, 17, "spruce_planks");
				s.set(x, 0, -19, "iron_block");
				s.box(x - 1, -1, -16, x + 1, -1, -16, "white_concrete");
			}
		}

		@Override
		protected void place() {
			for (int i = 0; i < 3; i++) {
				Entity cart = keep(Props.load(level, "{id:\"minecraft:minecart\"}", at(lane(i), kinds[i].equals("hill") ? 6.1 : 0.1, 16), 0));
				carts.add(cart);
				keep(Props.blockDisplay(level, "iron_bars", at(lane(i), kinds[i].equals("hill") ? 5.6 : 0, 15), 1, 1, 0.2));
			}
			hold();
		}

		private void hold() {
			for (int i = 0; i < 3; i++) {
				Vec3 p = at(lane(i), kinds[i].equals("hill") ? 6.06 : 0.06, 16);
				carts.get(i).setPos(p);
				carts.get(i).setDeltaMovement(Vec3.ZERO);
			}
		}

		@Override
		public void go() {
			go = age;
			for (int i = 0; i < 3; i++) things.get(i * 2 + 1).discard();
			noise(0, 1, 14, "block.piston.contract", 1, 1);
			for (Entity cart : carts) cart.setDeltaMovement(0, 0, -0.12);
		}

		@Override
		protected void run() {
			if (go < 0) {
				hold();
				return;
			}
			for (int i = 0; i < 3; i++) {
				double way = Math.clamp((16 - local(carts.get(i).position()).z) / 32, 0, 1);
				rows.get(i).value = Math.max(way, rows.get(i).value);
				if (times[i] == 0 && way >= 0.99) times[i] = age - go;
				if (times[i] > 0) rows.get(i).text = String.format(java.util.Locale.GERMAN, "%.1f s", times[i] / 20);
			}
		}

		@Override
		public boolean finished() {
			return times[0] > 0 && times[1] > 0 && times[2] > 0;
		}

		@Override
		public int limit() {
			return 20 * 20;
		}

		@Override
		public int result() {
			double[] v = new double[3];
			for (int i = 0; i < 3; i++) v[i] = times[i] > 0 ? 10 - times[i] / 1000 : rows.get(i).value;
			return best(v);
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, 0);
		}

		@Override
		public double wide() {
			return 20;
		}
	}

	/** Four things let go at the same time. */
	private static final class Drop extends Experiment {
		final String[] what;
		final List<Entity> falling = new ArrayList<>();
		final double[] times = new double[4];
		int go = -1;

		Drop(String... what) {
			this.what = what;
			question = "Was landet zuerst?";
			rules = "Vier Dinge fallen gleichzeitig aus 26 Blöcken Höhe.";
			icon = "feather";
			for (String w : what) {
				options.add(name(w));
				icons.add(pic(w));
				rows.add(new Row(name(w), pic(w), 26, 26));
			}
		}

		private static String name(String w) {
			return w.startsWith("mob:") ? called(w.substring(4)) : w.startsWith("block:") ? Facts.name(w.substring(6)) : w.equals("arrow") ? "Pfeil" : w.equals("tnt") ? "Gezündetes TNT" : "Gegenstand: " + Facts.name(w);
		}

		private static String pic(String w) {
			return w.startsWith("mob:") ? egg(w.substring(4)) : w.startsWith("block:") ? w.substring(6) : w;
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 4; i++) {
				s.box(-7 + i * 4, -1, -2, -5 + i * 4, -1, 0, new String[] {"red", "blue", "yellow", "lime"}[i] + "_concrete");
				s.set(-6 + i * 4, 25, -1, "glass");
			}
			for (int y = 5; y <= 25; y += 5) s.box(-9, y, -3, 8, y, -3, "light_blue_stained_glass");
		}

		@Override
		protected void place() {
			for (int i = 0; i < 4; i++) {
				String w = what[i];
				Vec3 p = at(-6 + i * 4, 26, -1);
				Entity e;
				if (w.startsWith("mob:")) e = mob(w.substring(4), -6 + i * 4, 26, -1, 0);
				else if (w.startsWith("block:")) {
					FallingBlockEntity f = FallingBlockEntity.fall(level, pos(-6 + i * 4, 26, -1), site.state(w.substring(6)));
					f.disableDrop();
					e = keep(f);
				} else if (w.equals("arrow")) {
					e = keep(new Arrow(EntityTypes.ARROW, level));
					e.setPos(p);
					level.addFreshEntity(e);
				} else if (w.equals("tnt")) {
					e = keep(new PrimedTnt(level, p.x, p.y, p.z, null));
					((PrimedTnt) e).setFuse(4000);
					level.addFreshEntity(e);
				} else {
					ItemEntity item = new ItemEntity(level, p.x, p.y, p.z, Props.stack(w), 0, 0, 0);
					item.setNeverPickUp();
					e = keep(item);
					level.addFreshEntity(e);
				}
				e.setNoGravity(true);
				e.setDeltaMovement(Vec3.ZERO);
				falling.add(e);
			}
		}

		@Override
		public void go() {
			go = age;
			for (int i = 0; i < 4; i++) site.set(-6 + i * 4, 25, -1, "air");
			for (Entity e : falling) {
				e.setNoGravity(false);
				if (e instanceof Mob m) m.setNoAi(false);
			}
		}

		@Override
		protected void run() {
			for (int i = 0; i < 4; i++) {
				Entity e = falling.get(i);
				if (go < 0) {
					e.setPos(at(-6 + i * 4, 26, -1));
					e.setDeltaMovement(Vec3.ZERO);
					continue;
				}
				double y = e.isAlive() ? local(e.position()).y : 0;
				rows.get(i).value = Math.max(0, y);
				if (times[i] == 0 && y < 0.35) {
					times[i] = age - go;
					rows.get(i).text = String.format(java.util.Locale.GERMAN, "%.1f s", times[i] / 20);
				}
			}
		}

		@Override
		public boolean finished() {
			for (double t : times) if (t == 0) return false;
			return go > 0;
		}

		@Override
		public int limit() {
			return 20 * 15;
		}

		@Override
		public int result() {
			double[] v = new double[4];
			for (int i = 0; i < 4; i++) v[i] = times[i] > 0 ? -times[i] : -10000 - rows.get(i).value;
			return best(v);
		}

		@Override
		public Vec3 focus() {
			return at(0, go < 0 ? 24 : 9, -1);
		}

		@Override
		public double wide() {
			return 19;
		}
	}

	// ------------------------------------------------------------------ people who do not mind

	/** Three test persons and one height. */
	private static final class Fall extends Experiment {
		final String[] gear;
		final int height;
		final List<LivingEntity> people = new ArrayList<>();
		final double[] hearts = new double[3];
		int go = -1;

		Fall(int height, String... gear) {
			this.height = height;
			this.gear = gear;
			question = "Wer hat nach dem Sprung noch die meisten Herzen?";
			rules = "Drei Testpersonen springen aus " + height + " Blöcken Höhe.";
			icon = "feather";
			for (String g : gear) {
				options.add(label(g));
				icons.add(pic(g));
				rows.add(new Row(label(g), pic(g), 10, 10));
			}
		}

		private static String label(String g) {
			return switch (g) {
				case "none" -> "Ohne alles";
				case "feather" -> "Diamantstiefel mit Federfall IV";
				case "netherite" -> "Volle Netheritrüstung";
				case "prot" -> "Eisenrüstung mit Schutz IV";
				case "hay" -> "Landet im Heu";
				case "slime" -> "Landet auf Schleim";
				case "water" -> "Landet im Wasser";
				case "honey" -> "Landet auf Honig";
				case "powder" -> "Landet im Pulverschnee";
				case "bed" -> "Landet im Bett";
				case "slow" -> "Mit sanftem Fall";
				case "jump" -> "Mit Sprungkraft V";
				default -> g;
			};
		}

		private static String pic(String g) {
			return switch (g) {
				case "none" -> "player_head";
				case "feather" -> "diamond_boots";
				case "netherite" -> "netherite_chestplate";
				case "prot" -> "iron_chestplate";
				case "hay" -> "hay_block";
				case "slime" -> "slime_block";
				case "water" -> "water_bucket";
				case "honey" -> "honey_block";
				case "powder" -> "powder_snow_bucket";
				case "bed" -> "red_bed";
				case "slow" -> "phantom_membrane";
				default -> "rabbit_foot";
			};
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 3; i++) {
				int x = -6 + i * 6;
				s.box(x - 1, height - 1, -1, x + 1, height - 1, 1, "spruce_planks");
				for (int y = 0; y < height - 1; y++) s.set(x, y, 2, "iron_block");
				String pad = switch (gear[i]) {
					case "hay" -> "hay_block";
					case "slime" -> "slime_block";
					case "honey" -> "honey_block";
					case "powder" -> "powder_snow";
					case "water" -> "water";
					default -> "";
				};
				for (int dx = -1; dx <= 1; dx++) for (int dz = -5; dz <= -3; dz++) {
					if (pad.equals("water")) s.set(x + dx, -1, dz, "water");
					else if (!pad.isEmpty()) s.set(x + dx, 0, dz, pad);
					else s.set(x + dx, -1, dz, "red_concrete");
				}
				if (gear[i].equals("bed")) for (int dx = -1; dx <= 1; dx++) {
					s.set(x + dx, 0, -4, "red_bed[part=foot,facing=north]");
					s.set(x + dx, 0, -5, "red_bed[part=head,facing=north]");
				}
			}
		}

		@Override
		protected void place() {
			String[] skins = {"entity/player/wide/steve", "entity/player/slim/alex", "entity/player/wide/efe"};
			for (int i = 0; i < 3; i++) {
				LivingEntity p = keep(Props.dummy(level, skins[i], at(-6 + i * 6, height, 0), 180));
				people.add(p);
				switch (gear[i]) {
					case "feather" -> p.setItemSlot(EquipmentSlot.FEET, dev.lockout.quiz.arena.Game.item(level, "diamond_boots{feather_falling:4}"));
					case "netherite" -> wear(p, "netherite", "");
					case "prot" -> wear(p, "iron", "{protection:4}");
					case "slow" -> p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 2000));
					case "jump" -> p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.JUMP_BOOST, 2000, 4));
					default -> {
					}
				}
				hearts[i] = 10;
			}
		}

		private void wear(LivingEntity p, String kind, String magic) {
			p.setItemSlot(EquipmentSlot.HEAD, dev.lockout.quiz.arena.Game.item(level, kind + "_helmet" + magic));
			p.setItemSlot(EquipmentSlot.CHEST, dev.lockout.quiz.arena.Game.item(level, kind + "_chestplate" + magic));
			p.setItemSlot(EquipmentSlot.LEGS, dev.lockout.quiz.arena.Game.item(level, kind + "_leggings" + magic));
			p.setItemSlot(EquipmentSlot.FEET, dev.lockout.quiz.arena.Game.item(level, kind + "_boots" + magic));
		}

		@Override
		public void go() {
			go = age;
			for (int i = 0; i < 3; i++) {
				Vec3 p = at(-6 + i * 6, height, -4);
				people.get(i).snapTo(p.x, p.y, p.z, 180, 0);
				people.get(i).fallDistance = 0;
			}
			noise(0, height, 0, "entity.player.attack.sweep", 1, 0.8);
		}

		@Override
		protected void run() {
			if (go < 0) return;
			for (int i = 0; i < 3; i++) {
				LivingEntity p = people.get(i);
				hearts[i] = p.isAlive() ? p.getHealth() / 2.0 : 0;
				rows.get(i).value = hearts[i];
				rows.get(i).text = String.format(java.util.Locale.GERMAN, "%.1f", hearts[i]);
			}
		}

		@Override
		public boolean finished() {
			if (go < 0 || age < go + 60) return false;
			return age > go + 200 || people.stream().allMatch(p -> !p.isAlive() || p.onGround() || p.isInWater() || local(p.position()).y < 0.9);
		}

		@Override
		public int limit() {
			return 20 * 14;
		}

		@Override
		public int result() {
			return best(hearts);
		}

		@Override
		public Vec3 focus() {
			return go < 0 ? at(0, height, 0) : at(0, Math.max(3, people.stream().mapToDouble(p -> local(p.position()).y).max().orElse(3)), -3);
		}

		@Override
		public double wide() {
			return 14;
		}
	}

	/** Three weapons and three test persons. */
	private static final class Weapons extends Experiment {
		final String[] weapons, names;
		final List<LivingEntity> people = new ArrayList<>();
		final double[] damage = new double[3];
		final int shots;
		int go = -1;

		Weapons(int shots, String... pairs) {
			this.shots = shots;
			weapons = new String[] {pairs[0], pairs[2], pairs[4]};
			names = new String[] {pairs[1], pairs[3], pairs[5]};
			question = "Womit macht man den meisten Schaden?";
			rules = shots == 0 ? "Je ein Schlag mit voller Kraft gegen eine Testperson ohne Rüstung." : "Je ein voll gespannter Schuss gegen eine Testperson ohne Rüstung.";
			icon = weapons[0].replaceAll("[*{].*", "");
			for (int i = 0; i < 3; i++) {
				options.add(names[i]);
				icons.add(weapons[i].replaceAll("[*{].*", ""));
				rows.add(new Row(names[i], icons.get(i), 0, 20));
			}
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 3; i++) {
				s.box(-7 + i * 6, -1, -7, -5 + i * 6, -1, -5, "red_concrete");
				s.box(-7 + i * 6, -1, 3, -5 + i * 6, -1, 5, "blue_concrete");
			}
		}

		@Override
		protected void place() {
			for (int i = 0; i < 3; i++) {
				LivingEntity p = keep(Props.dummy(level, "entity/player/wide/noor", at(-6 + i * 6, 0, -6), 0));
				p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
				p.setHealth(100);
				p.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
				people.add(p);
			}
			for (int i = 0; i < 3; i++) {
				LivingEntity p = keep(Props.dummy(level, "entity/player/slim/kai", at(-6 + i * 6, 0, shots == 0 ? -4 : 4), 180));
				p.setItemSlot(EquipmentSlot.MAINHAND, dev.lockout.quiz.arena.Game.item(level, weapons[i]));
				people.add(p);
			}
		}

		@Override
		public void go() {
			go = age;
		}

		@Override
		protected void run() {
			if (go < 0) return;
			if ((age - go) % 30 == 10) {
				int i = (age - go) / 30;
				if (i < 3) hit(i);
			}
			for (int i = 0; i < 3; i++) {
				damage[i] = people.get(i).isAlive() ? 100 - people.get(i).getHealth() : 100;
				rows.get(i).value = damage[i];
				rows.get(i).of = Math.max(20, damage[i]);
				rows.get(i).text = damage[i] > 0 ? String.format(java.util.Locale.GERMAN, "%.1f Herzen", damage[i] / 2) : "";
			}
		}

		private void hit(int i) {
			LivingEntity victim = people.get(i), fighter = people.get(i + 3);
			var stack = fighter.getMainHandItem();
			if (shots == 0) {
				var source = level.damageSources().mobAttack(fighter);
				float base = 1;
				for (var e : stack.getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY).modifiers()) {
					if (e.attribute().is(Attributes.ATTACK_DAMAGE)) base += (float) e.modifier().amount();
				}
				base = net.minecraft.world.item.enchantment.EnchantmentHelper.modifyDamage(level, stack, victim, source, base);
				fighter.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
				victim.hurtServer(level, source, base);
				noise(-6 + i * 6, 1, -5, "entity.player.attack.strong", 1.4, 1);
			} else {
				// The same formula the bow itself uses: speed of a full draw, then what is written on the bow.
				Arrow arrow = new Arrow(level, fighter, Props.stack("arrow"), stack);
				Vec3 from = fighter.getEyePosition(), aim = victim.position().add(0, 1.2, 0).subtract(from);
				arrow.setPos(from.x, from.y - 0.1, from.z);
				arrow.shoot(aim.x, aim.y + 0.3, aim.z, stack.is(net.minecraft.world.item.Items.CROSSBOW) ? 3.15F : 3, 0);
				level.addFreshEntity(arrow);
				keep(arrow);
				noise(-6 + i * 6, 1, 4, "entity.arrow.shoot", 1.4, 1);
			}
		}

		@Override
		public boolean finished() {
			return go > 0 && age > go + 120;
		}

		@Override
		public int result() {
			return best(damage);
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, -2);
		}

		@Override
		public double wide() {
			return 11;
		}
	}

	/** Many arrows at once. */
	private static final class Volley extends Experiment {
		final String type, cover;
		final int people, arrows;
		final List<Mob> crowd = new ArrayList<>();
		int go = -1;

		Volley(String type, int people, int arrows, String cover) {
			this.type = type;
			this.people = people;
			this.arrows = arrows;
			this.cover = cover;
			question = "Wie viele stehen danach noch?";
			rules = people + "× " + called(type) + " und " + arrows + " Pfeile auf einmal." + (cover.isEmpty() ? "" : " Davor steht eine kleine Mauer.");
			icon = "arrow";
			unit = "übrig";
			max = people;
			start = people / 2;
			rows.add(new Row(called(type), egg(type), people, people));
		}

		@Override
		protected String theme() {
			return "colosseum";
		}

		@Override
		protected void build(Site s) {
			if (!cover.isEmpty()) for (int x = -7; x <= 7; x += 3) s.box(x, 0, -3, x + 1, 1, -3, cover);
		}

		@Override
		protected void place() {
			for (int i = 0; i < people; i++) {
				Mob m = mob(type, (i % 8 - 3.5) * 1.7, 0, -5 - i / 8 * 1.8, 0);
				crowd.add(m);
			}
		}

		@Override
		public void go() {
			go = age;
			for (int i = 0; i < arrows; i++) {
				Arrow a = new Arrow(EntityTypes.ARROW, level);
				a.setPos(at((random.nextDouble() - 0.5) * 16, 2 + random.nextDouble() * 3, 12 + random.nextDouble() * 4));
				a.shoot((random.nextDouble() - 0.5) * 0.12, 0.18 + random.nextDouble() * 0.2, -1, 1.25F, 4);
				a.setBaseDamage(7);
				level.addFreshEntity(a);
				keep(a);
			}
			noise(0, 2, 12, "entity.arrow.shoot", 2, 0.8);
			noise(3, 2, 12, "entity.arrow.shoot", 2, 0.9);
		}

		@Override
		protected void run() {
			crowd.removeIf(m -> !m.isAlive());
			rows.getFirst().value = crowd.size();
		}

		@Override
		public boolean finished() {
			return go > 0 && age > go + 80;
		}

		@Override
		public int result() {
			return crowd.size();
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, -5);
		}
	}

	// ------------------------------------------------------------------ animals

	private static final class Eggs extends Experiment {
		final int eggs;
		int go = -1, thrown;

		Eggs(int eggs, int max) {
			this.eggs = eggs;
			this.max = max;
			start = Math.max(1, eggs / 8);
			question = "Wie viele Küken schlüpfen?";
			rules = "Wir werfen " + eggs + " Eier. Reines Glück.";
			icon = "egg";
			unit = "Küken";
			info = "Im Schnitt schlüpft aus jedem achten Ei eins. Selten sind es gleich vier.";
			rows.add(new Row("Geworfen", "egg", 0, eggs));
			rows.add(new Row("Küken", "chicken_spawn_egg", 0, max));
		}

		@Override
		protected String theme() {
			return "coop";
		}

		@Override
		public void go() {
			go = age;
		}

		@Override
		protected void run() {
			if (go < 0) return;
			if (thrown < eggs && age % 2 == 0) {
				ThrownEgg egg = new ThrownEgg(EntityTypes.EGG, level);
				double a = random.nextDouble() * 6.28;
				egg.setPos(at(Math.sin(a) * 12, 4, Math.cos(a) * 12));
				egg.shoot(-Math.sin(a), 0.2, -Math.cos(a), 0.7F, 12);
				level.addFreshEntity(egg);
				thrown++;
				noise(Math.sin(a) * 12, 4, Math.cos(a) * 12, "entity.egg.throw", 0.5, 1);
			}
			rows.get(0).value = thrown;
			rows.get(1).value = result();
		}

		@Override
		public boolean finished() {
			return thrown >= eggs && all(ThrownEgg.class).isEmpty() && age > go + eggs * 2 + 50;
		}

		@Override
		public int result() {
			return Math.min(max, all(net.minecraft.world.entity.animal.chicken.Chicken.class).size());
		}
	}

	/** The gate opens, and somewhere behind it there is food. */
	private static final class Hungry extends Experiment {
		final String type;
		final int amount;
		final List<Mob> herd = new ArrayList<>();
		int go = -1, arrived;

		Hungry(String type, int amount, String food) {
			this.type = type;
			this.amount = amount;
			question = "Wie viele kommen in zehn Sekunden beim Futter an?";
			rules = amount + "× " + called(type) + ", ein schmales Tor und 24 Blöcke Weg.";
			icon = food;
			unit = "Tiere";
			max = amount;
			start = amount / 2;
			rows.add(new Row("Am Futter", egg(type), 0, amount));
		}

		@Override
		protected String theme() {
			return "farm";
		}

		@Override
		protected void build(Site s) {
			for (int x = -8; x <= 8; x++) for (int z = 5; z <= 15; z++) if (Math.abs(x) == 8 || z == 5 || z == 15) s.live(x, 0, z, "oak_fence");
			s.box(-3, 0, -17, 3, 0, -13, "hay_block");
			s.box(-4, -1, -12, 4, -1, -12, "white_concrete");
		}

		@Override
		protected void place() {
			for (int i = 0; i < amount; i++) {
				Mob m = mob(type, (i % 7 - 3) * 2, 0, 7 + i / 7 * 2, 180);
				m.setNoAi(false);
				herd.add(m);
			}
		}

		@Override
		public void go() {
			go = age;
			for (int x = -1; x <= 1; x++) site.live(x, 0, 5, "air");
			noise(0, 1, 5, "block.fence_gate.open", 1.5, 1);
		}

		@Override
		protected void run() {
			if (go < 0) {
				herd.forEach(m -> m.getNavigation().stop());
				return;
			}
			arrived = 0;
			for (int i = 0; i < herd.size(); i++) {
				Mob m = herd.get(i);
				if (local(m.position()).z < -11.4) {
					arrived++;
					continue;
				}
				if ((age + i) % 12 == 0) {
					Vec3 goal = at((i % 7 - 3) * 0.8, 0, -12.4);
					m.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.25);
				}
			}
			rows.getFirst().value = arrived;
		}

		@Override
		public boolean finished() {
			return go > 0 && age >= go + 200;
		}

		@Override
		public int result() {
			return arrived;
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, 0);
		}

		@Override
		public double wide() {
			return 18;
		}
	}

	// ------------------------------------------------------------------ redstone and nature

	private static final class Lamps extends Experiment {
		final String[] lines;
		final double[] times = new double[3];
		int go = -1;

		Lamps(String... lines) {
			this.lines = lines;
			question = "Welche Lampe leuchtet zuerst?";
			rules = "Drei Leitungen, alle 14 Blöcke lang. Der Strom kommt gleichzeitig.";
			icon = "redstone_lamp";
			for (int i = 0; i < 3; i++) {
				options.add(switch (lines[i]) {
					case "dust" -> "Nur Redstone";
					case "fast" -> "Verstärker auf Stufe 1";
					case "slow" -> "Verstärker auf Stufe 4";
					case "two" -> "Zwei Verstärker, Rest Redstone";
					default -> "Verstärker auf Stufe 2";
				});
				icons.add(lines[i].equals("dust") ? "redstone" : "repeater");
				rows.add(new Row(options.get(i), icons.get(i), 0, 1));
			}
		}

		private int lane(int i) {
			return -6 + i * 6;
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 3; i++) {
				int x = lane(i);
				s.set(x, 0, -8, "redstone_lamp");
				for (int k = 0; k < 14; k++) {
					int z = 6 - k;
					boolean wire = lines[i].equals("dust") || lines[i].equals("two") && k != 4 && k != 9;
					int delay = switch (lines[i]) {
						case "slow" -> 4;
						case "middle" -> 2;
						default -> 1;
					};
					s.live(x, 0, z, wire ? "redstone_wire" : "repeater[facing=south,delay=" + delay + "]");
				}
			}
		}

		@Override
		public void go() {
			go = age;
			for (int i = 0; i < 3; i++) site.live(lane(i), 0, 7, "redstone_block");
			noise(0, 1, 7, "block.lever.click", 2, 1);
		}

		@Override
		protected void run() {
			if (go < 0) return;
			for (int i = 0; i < 3; i++) if (times[i] == 0 && site.get(lane(i), 0, -8).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT)) {
				times[i] = Math.max(1, age - go);
				rows.get(i).value = 1;
				rows.get(i).text = String.format(java.util.Locale.GERMAN, "%.1f s", times[i] / 20);
				noise(lane(i), 1, -8, "block.note_block.pling", 1, 1 + i * 0.2);
			}
		}

		@Override
		public boolean finished() {
			return times[0] > 0 && times[1] > 0 && times[2] > 0;
		}

		@Override
		public int limit() {
			return 200;
		}

		@Override
		public int result() {
			double[] v = new double[3];
			for (int i = 0; i < 3; i++) v[i] = times[i] > 0 ? -times[i] : -999;
			return best(v);
		}

		@Override
		public Vec3 focus() {
			return at(0, 0, -1);
		}

		@Override
		public double wide() {
			return 12;
		}
	}

	/** Four things in the fire. */
	private static final class Burning extends Experiment {
		final String[] blocks;
		final double[] times = new double[4];
		int go = -1;

		Burning(String... blocks) {
			this.blocks = blocks;
			question = "Was ist zuerst verbrannt?";
			rules = "Vier gleich große Würfel, überall Feuer. Nach 30 Sekunden zählt, wovon am wenigsten übrig ist. Feuer macht, was es will.";
			icon = "flint_and_steel";
			for (String b : blocks) {
				String id = b.replaceAll("\\[.*", "");
				options.add(Facts.name(id));
				icons.add(id);
				rows.add(new Row(Facts.name(id), id, 27, 27));
			}
		}

		@Override
		protected String theme() {
			return "nether";
		}

		private int lane(int i) {
			return -10 + i * 6;
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 4; i++) {
				s.box(lane(i) - 1, -1, -3, lane(i) + 3, -1, 1, "netherrack");
				s.box(lane(i), 0, -2, lane(i) + 2, 2, 0, blocks[i]);
			}
		}

		@Override
		public void go() {
			go = age;
			var rules = level.getServer().getGameRules();
			for (int i = 0; i < 4; i++) light(i);
			noise(0, 1, 0, "item.flintandsteel.use", 2, 1);
		}

		private void light(int i) {
			for (int x = lane(i) - 1; x <= lane(i) + 3; x++) for (int y = 0; y <= 3; y++) for (int z = -3; z <= 1; z++) if (site.air(x, y, z) && random.nextInt(4) == 0) site.live(x, y, z, "fire");
		}

		@Override
		protected void run() {
			if (go < 0) return;
			if (age % 30 == 0) for (int i = 0; i < 4; i++) light(i);
			if (age % 4 != 0) return;
			for (int i = 0; i < 4; i++) {
				int n = 0;
				for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = -2; z <= 0; z++) {
					var state = site.get(lane(i) + x, y, z);
					if (!state.isAir() && !state.is(Blocks.FIRE)) n++;
				}
				rows.get(i).value = n;
				if (n == 0 && times[i] == 0) {
					times[i] = age - go;
					rows.get(i).text = "weg";
				}
			}
		}

		@Override
		public boolean finished() {
			for (double t : times) if (t > 0) return true;
			return false;
		}

		@Override
		public int limit() {
			return 20 * 30;
		}

		@Override
		public int result() {
			double[] v = new double[4];
			for (int i = 0; i < 4; i++) v[i] = -rows.get(i).value;
			return best(v);
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, -1);
		}
	}

	/** Water and lava on the same way. */
	private static final class Streams extends Experiment {
		final double[] times = new double[3];
		final String[] kinds;
		int go = -1;

		Streams(String... kinds) {
			this.kinds = kinds;
			question = "Was ist zuerst unten?";
			rules = "Drei Treppen mit je zehn Stufen, drei Flüssigkeiten.";
			icon = "water_bucket";
			for (String k : kinds) {
				options.add(switch (k) {
					case "water" -> "Wasser";
					case "lava" -> "Lava";
					default -> "Wasser über Seelensand";
				});
				icons.add(k.equals("lava") ? "lava_bucket" : k.equals("soul") ? "soul_sand" : "water_bucket");
				rows.add(new Row(options.getLast(), icons.getLast(), 0, 10));
			}
		}

		private int lane(int i) {
			return -6 + i * 6;
		}

		@Override
		protected void build(Site s) {
			for (int i = 0; i < 3; i++) for (int k = 0; k <= 11; k++) {
				int x = lane(i), z = 8 - k, y = 10 - k;
				for (int w = -1; w <= 1; w++) for (int yy = 0; yy <= Math.max(0, y); yy++) s.set(x + w, yy, z, w == 0 && kinds[i].equals("soul") && yy == y ? "soul_sand" : "stone_bricks");
				for (int w = -1; w <= 1; w += 2) s.box(x + w, Math.max(0, y), z, x + w, Math.max(1, y + 2), z, "glass");
				if (k == 11) s.box(x - 1, 0, z, x + 1, 1, z, "glass");
				s.box(x, Math.max(0, y) + 1, z, x, Math.max(0, y) + 2, z, "air");
				if (k == 0) s.box(x, y + 1, z + 1, x, y + 2, z + 1, "glass");
			}
		}

		@Override
		public void go() {
			go = age;
			for (int i = 0; i < 3; i++) {
				site.live(lane(i), 11, 8, kinds[i].equals("lava") ? "lava" : "water");
			}
			noise(0, 10, 8, "item.bucket.empty", 2, 1);
		}

		@Override
		protected void run() {
			if (go < 0) return;
			for (int i = 0; i < 3; i++) {
				int steps = 0;
				for (int k = 1; k <= 10; k++) if (!site.get(lane(i), 11 - k, 8 - k).getFluidState().isEmpty()) steps = k;
				rows.get(i).value = steps;
				if (steps == 10 && times[i] == 0) {
					times[i] = age - go;
					rows.get(i).text = String.format(java.util.Locale.GERMAN, "%.1f s", times[i] / 20);
				}
			}
		}

		@Override
		public boolean finished() {
			int done = 0;
			for (double t : times) if (t > 0) done++;
			return done >= 2 && age > go + 40;
		}

		@Override
		public int limit() {
			return 20 * 25;
		}

		@Override
		public int result() {
			double[] v = new double[3];
			for (int i = 0; i < 3; i++) v[i] = times[i] > 0 ? 100 - times[i] / 100 : rows.get(i).value;
			return best(v);
		}

		@Override
		public Vec3 focus() {
			return at(0, 4, 2);
		}
	}

	// ------------------------------------------------------------------ one lever, one surprise

	/** A dispenser and something in it. */
	private static final class Dispense extends Experiment {
		final String item;
		final int truth;
		int go = -1;
		/** What really happened, one bit for every answer. The expected answer only counts when nobody could tell. */
		int seen;

		private static final List<String> WAYS = List.of("Er schießt es ab", "Er setzt oder benutzt es", "Er wirft es nur aus", "Gar nichts");

		Dispense(String item, int truth, String info) {
			this.item = item;
			this.truth = truth;
			this.info = info;
			question = "Was macht der Werfer damit?";
			rules = "Im Werfer liegt: " + Facts.name(item) + ". Gleich kommt der Strom.";
			icon = item;
			options = WAYS;
			icons = List.of("arrow", "grass_block", "hopper", "barrier");
		}

		@Override
		protected void build(Site s) {
			s.box(-2, 0, -4, 2, 3, -4, "smooth_stone");
			s.set(0, 1, -4, "dispenser[facing=south]");
			// Fire needs something to stand on.
			s.box(-1, 0, -3, 1, 0, -3, "smooth_stone_slab[type=double]");
		}

		@Override
		protected void place() {
			if (level.getBlockEntity(pos(0, 1, -4)) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity box) box.setItem(4, Props.stack(item));
			keep(Props.itemDisplay(level, item, at(0, 5.4, -4), 2));
		}

		@Override
		public void go() {
			go = age;
			site.live(0, 0, -5, "redstone_block");
			site.live(0, 1, -5, "redstone_block");
		}

		@Override
		protected void run() {
			if (go < 0 || seen != 0) return;
			if (!all(net.minecraft.world.entity.projectile.Projectile.class).isEmpty()) seen = 1;
			else if (!all(ItemEntity.class).isEmpty()) seen = 4;
			else if (!all(net.minecraft.world.entity.item.PrimedTnt.class).isEmpty() || !all(net.minecraft.world.entity.vehicle.VehicleEntity.class).isEmpty() || !site.air(0, 1, -3)) seen = 2;
			else if (finished()) seen = 8;
		}

		@Override
		public boolean finished() {
			return go > 0 && age > go + 90;
		}

		@Override
		public int result() {
			if (seen != 0 && seen != 1 << truth) dev.lockout.Lockout.LOGGER.warn("Quiz: {} did something else than the books say, {} instead of {}", id, seen, 1 << truth);
			return seen == 0 ? 1 << truth : seen;
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, -2);
		}

		@Override
		public double wide() {
			return 8;
		}
	}

	/** Lightning strikes somebody. */
	private static final class Bolt extends Experiment {
		final String from;
		final int truth;
		int go = -1;
		/** What really happened, one bit for every answer. The expected answer only counts when nobody could tell. */
		int seen;

		Bolt(String from, int truth, String info, String... becomes) {
			this.from = from;
			this.truth = truth;
			this.info = info;
			question = "Was wird daraus, wenn der Blitz einschlägt?";
			rules = "Es trifft: " + called(from) + ".";
			icon = "lightning_rod";
			for (String b : becomes) {
				options.add(b.contains(" ") ? b : called(b));
				icons.add(b.contains(" ") ? "barrier" : egg(b));
			}
		}

		@Override
		protected void build(Site s) {
			s.cylinder(0, 0, 3, -1, -1, "copper_block");
			for (int[] p : new int[][] {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}}) s.box(p[0], 0, p[1], p[0], 5, p[1], "iron_block");
		}

		@Override
		protected void place() {
			mob(from, 0, 0, 0, 0);
		}

		@Override
		public void go() {
			go = age;
			var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
			Vec3 p = at(0, 0, 0);
			bolt.snapTo(p.x, p.y, p.z);
			level.addFreshEntity(bolt);
		}

		@Override
		protected void run() {
			if (go > 0 && age == go + 20) for (Mob m : all(Mob.class)) {
				boolean special = m instanceof net.minecraft.world.entity.monster.Creeper c && c.isPowered()
						|| m instanceof net.minecraft.world.entity.animal.cow.MushroomCow cow && cow.getVariant() == net.minecraft.world.entity.animal.cow.MushroomCow.Variant.BROWN;
				int index = options.indexOf(special ? options.get(truth) : "{" + m.getType().getDescriptionId() + "}");
				if (index >= 0) seen |= 1 << index;
			}
			if (go > 0 && age == go + 6) {
				for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) for (int y = 0; y < 3; y++) if (site.get(x, y, z).is(Blocks.FIRE)) site.set(x, y, z, "air");
				all(Mob.class).forEach(m -> {
					m.setNoAi(true);
					m.clearFire();
				});
			}
		}

		@Override
		public boolean finished() {
			return go > 0 && age > go + 70;
		}

		@Override
		public int result() {
			if (seen != 0 && seen != 1 << truth) dev.lockout.Lockout.LOGGER.warn("Quiz: {} did something else than the books say, {} instead of {}", id, seen, 1 << truth);
			return seen == 0 ? 1 << truth : seen;
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, 0);
		}

		@Override
		public double wide() {
			return 8;
		}
	}

	/** Two fluids or a fluid and a block meet. */
	private static final class Meet extends Experiment {
		final String first, second;
		final int truth;
		int go = -1;
		/** What really happened, one bit for every answer. The expected answer only counts when nobody could tell. */
		int seen;

		Meet(String text, String first, String second, int truth, String info, String... becomes) {
			this.first = first;
			this.second = second;
			this.truth = truth;
			this.info = info;
			question = "Was entsteht hier?";
			rules = text;
			icon = first.equals("lava") ? "lava_bucket" : first.equals("water") ? "water_bucket" : first;
			for (String b : becomes) {
				options.add(b.contains(" ") ? b : Facts.name(b));
				icons.add(b.contains(" ") ? "barrier" : b);
			}
		}

		@Override
		protected void build(Site s) {
			s.box(-3, 0, -2, 3, 0, 2, "smooth_stone");
			s.box(-2, 0, -1, 2, 0, 1, "air");
			s.box(-2, -1, -1, 2, -1, 1, second.equals("blue_ice") ? "soul_soil" : "smooth_stone");
			if (second.equals("blue_ice")) {
				s.set(1, 0, 0, "blue_ice");
			} else if (second.equals("falls")) {
				s.box(0, 1, 0, 0, 5, 0, "air");
				s.set(0, 0, 0, "water");
			} else if (!second.isEmpty()) {
				s.set(1, 0, 0, second);
			}
			s.box(-3, 1, -3, 3, 4, -3, "light_blue_stained_glass");
		}

		@Override
		public void go() {
			go = age;
			if (first.endsWith("powder")) {
				site.set(1, 5, 0, first);
				FallingBlockEntity.fall(level, pos(1, 5, 0), site.state(first));
			} else if (second.equals("falls")) {
				site.live(0, 5, 0, first);
			} else {
				site.live(-1, 0, 0, first);
				if (second.equals("lava")) site.live(1, 0, 0, "lava");
			}
			noise(0, 1, 0, "item.bucket.empty", 1.4, 1);
		}

		@Override
		protected void run() {
			if (!finished()) return;
			for (int x = -2; x <= 2; x++) for (int y = 0; y <= 5; y++) for (int z = -1; z <= 1; z++) {
				int index = icons.indexOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(site.get(x, y, z).getBlock()).getPath());
				if (index >= 0) seen |= 1 << index;
			}
		}

		@Override
		public boolean finished() {
			return go > 0 && age > go + 100;
		}

		@Override
		public int result() {
			if (seen != 0 && seen != 1 << truth) dev.lockout.Lockout.LOGGER.warn("Quiz: {} did something else than the books say, {} instead of {}", id, seen, 1 << truth);
			return seen == 0 ? 1 << truth : seen;
		}

		@Override
		public Vec3 focus() {
			return at(0, 0.6, 0);
		}

		@Override
		public double wide() {
			return 7;
		}
	}

	/** How much water fits into a sponge. */
	private static final class Sponge extends Experiment {
		final int depth;
		int before, go = -1;

		Sponge(int depth) {
			this.depth = depth;
			question = "Wie viele Wasserblöcke saugt ein Schwamm auf?";
			rules = "Ein Becken, zwölf mal zwölf Blöcke und " + depth + " tief. Ein einziger Schwamm.";
			icon = "sponge";
			unit = "Blöcke";
			max = 144 * depth;
			start = 40;
			info = "Ein Schwamm schafft bis zu 118 Blöcke, aber nur in sieben Blöcken Umkreis.";
			rows.add(new Row("Aufgesaugt", "wet_sponge", 0, 144));
		}

		@Override
		protected void build(Site s) {
			s.box(-7, 0, -7, 6, depth - 1, 6, "light_blue_stained_glass");
			s.box(-6, 0, -6, 5, depth - 1, 5, "water");
		}

		private int water() {
			int n = 0;
			for (int x = -6; x <= 5; x++) for (int z = -6; z <= 5; z++) for (int y = 0; y < depth; y++) if (site.get(x, y, z).getFluidState().isSource()) n++;
			return n;
		}

		@Override
		protected void place() {
			before = water();
			keep(Props.blockDisplay(level, "sponge", at(0, depth + 2, 0), 1, 1, 1));
		}

		@Override
		public void go() {
			go = age;
			things.getFirst().discard();
			site.live(0, depth - 1, 0, "sponge");
			taken = before - water();
			noise(0, 1, 0, "block.sponge.absorb", 2, 1);
		}

		private int taken;

		@Override
		protected void run() {
			if (go > 0) rows.getFirst().value = Math.min(taken, (age - go) * 4);
		}

		@Override
		public boolean finished() {
			return go > 0 && age > go + 60;
		}

		@Override
		public int result() {
			return taken;
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, 0);
		}
	}

	/** Items through a hopper, against the clock. */
	private static final class Funnel extends Experiment {
		final int seconds;
		int go = -1;

		Funnel(int seconds, int max) {
			this.seconds = seconds;
			this.max = max;
			start = max / 3;
			question = "Wie viele Gegenstände schafft ein Trichter in " + seconds + " Sekunden?";
			rules = "Oben eine volle Truhe, unten eine leere, dazwischen ein Trichter.";
			icon = "hopper";
			unit = "Stück";
			info = "Ein Trichter bewegt alle 8 Ticks einen Gegenstand, also zweieinhalb pro Sekunde.";
			rows.add(new Row("Unten angekommen", "chest", 0, max));
		}

		@Override
		protected void build(Site s) {
			s.set(0, 0, 0, "chest[facing=south]");
			s.set(0, 1, 0, "hopper[facing=down,enabled=true]");
			s.set(0, 2, 0, "chest[facing=south]");
			s.box(-1, 0, -1, 1, 3, -1, "smooth_stone");
		}

		@Override
		public void go() {
			go = age;
			if (level.getBlockEntity(pos(0, 2, 0)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) for (int i = 0; i < 9; i++) chest.setItem(i, Props.stack("diamond", 64));
		}

		private int count() {
			int n = 0;
			if (level.getBlockEntity(pos(0, 0, 0)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) for (int i = 0; i < chest.getContainerSize(); i++) n += chest.getItem(i).getCount();
			return n;
		}

		@Override
		protected void run() {
			if (go > 0 && age < go + seconds * 20) rows.getFirst().value = count();
		}

		@Override
		public boolean finished() {
			return go > 0 && age >= go + seconds * 20;
		}

		@Override
		public int limit() {
			return seconds * 20 + 40;
		}

		@Override
		public int result() {
			return (int) rows.getFirst().value;
		}

		@Override
		public Vec3 focus() {
			return at(0, 1, 0);
		}

		@Override
		public double wide() {
			return 7;
		}
	}

	private static void add(String id, Supplier<Experiment> make) {
		ALL.put(id, make);
	}

	private static void battle(String a, int na, String b, int nb) {
		add("battle_" + a + na + "_" + b + nb, () -> new Battle(a, na, b, nb));
	}

	static {
		battle("warden", 1, "iron_golem", 2);
		battle("warden", 1, "iron_golem", 5);
		battle("iron_golem", 1, "zombie", 14);
		battle("iron_golem", 2, "vindicator", 7);
		battle("iron_golem", 3, "ravager", 2);
		battle("iron_golem", 2, "hoglin", 5);
		battle("wolf", 8, "zombie", 6);
		battle("wolf", 10, "skeleton", 6);
		battle("polar_bear", 2, "wolf", 7);
		battle("wither_skeleton", 5, "zombie", 11);
		battle("vindicator", 4, "iron_golem", 1);
		battle("spider", 7, "zombie", 6);
		battle("skeleton", 6, "zombie", 8);
		battle("skeleton", 7, "spider", 7);
		battle("hoglin", 3, "ravager", 1);
		battle("piglin_brute", 3, "iron_golem", 2);
		battle("silverfish", 18, "vindicator", 3);
		battle("cave_spider", 9, "husk", 6);
		battle("pillager", 7, "iron_golem", 2);
		battle("enderman", 3, "iron_golem", 1);
		battle("ravager", 1, "zombie", 16);
		battle("endermite", 20, "wither_skeleton", 4);
		add("alone_golem_zombie", () -> new Alone("iron_golem", "zombie", 40, 10));
		add("alone_golem_skeleton", () -> new Alone("iron_golem", "skeleton", 30, 8));
		add("alone_golem_spider", () -> new Alone("iron_golem", "spider", 40, 12));
		add("alone_ravager_zombie", () -> new Alone("ravager", "zombie", 40, 10));
		add("alone_warden_zombie", () -> new Alone("warden", "zombie", 50, 20));
		add("alone_brute_zombie", () -> new Alone("piglin_brute", "zombie", 30, 8));
		add("alone_vindicator_husk", () -> new Alone("vindicator", "husk", 20, 5));
		add("walls_wood", () -> new Walls(4, "ein TNT", "oak_planks", "cobblestone", "glass", "dirt"));
		add("walls_stone", () -> new Walls(6, "ein geladener Creeper", "stone_bricks", "end_stone", "sandstone", "terracotta"));
		add("walls_rich", () -> new Walls(5, "ein Bett im Nether", "gold_block", "netherrack", "white_wool", "bricks"));
		add("walls_metal", () -> new Walls(7, "der Wither", "iron_block", "copper_block", "quartz_block", "white_concrete"));
		add("walls_soft", () -> new Walls(3, "ein Creeper", "hay_block", "packed_ice", "bookshelf", "white_wool"));
		add("walls_odd", () -> new Walls(4, "ein TNT", "slime_block", "melon", "sand", "deepslate"));
		add("walls_hard", () -> new Walls(6, "ein Endkristall", "cobbled_deepslate", "end_stone_bricks", "smooth_stone", "purpur_block"));
		add("walls_tricky", () -> new Walls(5, "ein Seelenanker", "water_cauldron", "enchanting_table", "gold_block", "oak_log"));
		add("houses_pigs", () -> new Houses("hay_block", "oak_planks", "bricks"));
		add("houses_modern", () -> new Houses("white_concrete", "glass", "quartz_block"));
		add("houses_cold", () -> new Houses("snow_block", "packed_ice", "deepslate_bricks"));
		add("houses_far", () -> new Houses("end_stone_bricks", "purpur_block", "netherrack"));
		add("houses_soft", () -> new Houses("white_wool", "cobblestone", "dirt"));
		add("chain_short", () -> new Chain(4, 16));
		add("chain_long", () -> new Chain(11, 24));
		add("chain_gap", () -> new Chain(23, 20));
		add("chain_wild", () -> new Chain(37, 28));
		add("cannon_one", () -> new Cannon(1, "sand", 45, 12));
		add("cannon_two", () -> new Cannon(2, "anvil", 45, 15));
		add("cannon_three", () -> new Cannon(3, "gravel", 45, 20));
		add("race_farm", () -> new Race(false, "cow", "pig", "sheep", "chicken"));
		add("race_wild", () -> new Race(false, "wolf", "fox", "cat", "ocelot"));
		add("race_monsters", () -> new Race(false, "zombie", "creeper", "skeleton", "spider"));
		add("race_odd", () -> new Race(false, "villager", "iron_golem", "enderman", "piglin"));
		add("race_nether", () -> new Race(false, "hoglin", "wither_skeleton", "zombified_piglin", "piglin_brute"));
		add("race_small", () -> new Race(false, "silverfish", "endermite", "chicken", "armadillo"));
		add("race_big", () -> new Race(false, "ravager", "polar_bear", "panda", "camel"));
		add("hurdles_farm", () -> new Race(true, "goat", "cow", "pig", "wolf"));
		add("hurdles_monsters", () -> new Race(true, "zombie", "vindicator", "husk", "skeleton"));
		add("hurdles_mix", () -> new Race(true, "horse", "donkey", "llama", "sheep"));
		add("tracks_power", () -> new Tracks("all", "half", "few"));
		add("tracks_hill", () -> new Tracks("hill", "few", "start"));
		add("tracks_mix", () -> new Tracks("half", "hill", "start"));
		add("drop_mix", () -> new Drop("feather", "block:anvil", "arrow", "mob:chicken"));
		add("drop_heavy", () -> new Drop("anvil", "block:sand", "mob:iron_golem", "tnt"));
		add("drop_animals", () -> new Drop("mob:cow", "mob:chicken", "mob:parrot", "egg"));
		add("drop_things", () -> new Drop("diamond", "arrow", "block:gravel", "mob:cat"));
		add("fall_gear", () -> new Fall(20, "none", "feather", "netherite"));
		add("fall_armor", () -> new Fall(22, "prot", "netherite", "feather"));
		add("fall_pads", () -> new Fall(30, "hay", "honey", "bed"));
		add("fall_soft", () -> new Fall(18, "bed", "hay", "prot"));
		add("fall_magic", () -> new Fall(21, "jump", "feather", "honey"));
		add("fall_wet", () -> new Fall(19, "bed", "jump", "honey"));
		add("weapons_axes", () -> new Weapons(0, "diamond_axe", "Diamantaxt", "netherite_sword", "Netheritschwert", "iron_sword{sharpness:3}", "Eisenschwert mit Schärfe III"));
		add("weapons_wood", () -> new Weapons(0, "wooden_axe", "Holzaxt", "iron_sword", "Eisenschwert", "stone_pickaxe{sharpness:1}", "Steinspitzhacke"));
		add("weapons_odd", () -> new Weapons(0, "trident", "Dreizack", "diamond_sword", "Diamantschwert", "mace", "Streitkolben"));
		add("weapons_gold", () -> new Weapons(0, "golden_axe", "Goldaxt", "golden_sword{sharpness:5}", "Goldschwert mit Schärfe V", "stone_axe", "Steinaxt"));
		add("bows_power", () -> new Weapons(1, "bow{power:1}", "Bogen mit Stärke I", "bow{power:3}", "Bogen mit Stärke III", "crossbow", "Armbrust"));
		add("bows_plain", () -> new Weapons(1, "bow", "Normaler Bogen", "crossbow{piercing:4}", "Armbrust mit Durchschuss", "bow{punch:2}", "Bogen mit Schlag II"));
		add("volley_zombies", () -> new Volley("zombie", 16, 60, ""));
		add("volley_wall", () -> new Volley("zombie", 16, 80, "cobblestone"));
		add("volley_chickens", () -> new Volley("chicken", 24, 50, ""));
		add("volley_cows", () -> new Volley("cow", 16, 60, "hay_block"));
		add("eggs_few", () -> new Eggs(32, 20));
		add("eggs_many", () -> new Eggs(80, 40));
		add("eggs_crazy", () -> new Eggs(160, 60));
		add("hungry_cows", () -> new Hungry("cow", 20, "wheat"));
		add("hungry_chickens", () -> new Hungry("chicken", 26, "wheat_seeds"));
		add("hungry_pigs", () -> new Hungry("pig", 20, "carrot"));
		add("hungry_sheep", () -> new Hungry("sheep", 22, "wheat"));
		add("lamps_one", () -> new Lamps("dust", "fast", "slow"));
		add("lamps_two", () -> new Lamps("two", "fast", "middle"));
		add("lamps_three", () -> new Lamps("middle", "two", "dust"));
		add("burning_home", () -> new Burning("oak_planks", "white_wool", "hay_block", "bookshelf"));
		add("burning_wood", () -> new Burning("oak_log", "oak_planks", "oak_leaves[persistent=true]", "coal_block"));
		add("burning_garden", () -> new Burning("hay_block", "target", "bee_nest", "dried_kelp_block"));
		add("streams", () -> new Streams("water", "lava", "soul"));

		add("m_arrow", () -> new Dispense("arrow", 0, "Pfeile, Schneebälle, Eier und Feuerkugeln werden verschossen."));
		add("m_snowball", () -> new Dispense("snowball", 0, "Pfeile, Schneebälle, Eier und Feuerkugeln werden verschossen."));
		add("m_fire", () -> new Dispense("fire_charge", 0, "Eine kleine Feuerkugel, wie bei der Lohe."));
		add("m_firework", () -> new Dispense("firework_rocket", 0, "Sie fliegt in die Richtung, in die der Werfer zeigt."));
		add("m_water", () -> new Dispense("water_bucket", 1, "Und beim nächsten Signal nimmt er das Wasser wieder auf."));
		add("m_tnt", () -> new Dispense("tnt", 1, "Er setzt es gleich gezündet."));
		add("m_flint", () -> new Dispense("flint_and_steel", 1, "Er zündet den Block davor an."));
		add("m_boat", () -> new Dispense("oak_boat", 2, "Nur auf Wasser setzt er es richtig hin. Hier fällt es einfach heraus."));
		add("m_diamond", () -> new Dispense("diamond", 2, "Alles, womit er nichts anfangen kann, wirft er aus."));
		add("m_pearl", () -> new Dispense("ender_pearl", 2, "Perlen wirft er nur aus. Schade eigentlich."));
		add("m_sword", () -> new Dispense("diamond_sword", 2, "Er haut nicht zu, er lässt es fallen."));
		add("m_pig", () -> new Bolt("pig", 1, "Ein Blitz macht aus dem Schwein einen Zombie-Piglin.", "hoglin", "zombified_piglin", "piglin", "Es bleibt ein Schwein"));
		add("m_villager", () -> new Bolt("villager", 2, "Aus Dorfbewohnern macht der Blitz Hexen.", "zombie_villager", "evoker", "witch", "vindicator"));
		add("m_mooshroom", () -> new Bolt("mooshroom", 0, "Rote Mooshrooms werden braun und umgekehrt.", "Eine braune Mooshroom", "cow", "ravager", "Gar nichts passiert"));
		add("m_creeper", () -> new Bolt("creeper", 3, "Ein geladener Creeper knallt doppelt so stark.", "Er explodiert sofort", "ghast", "skeleton", "Ein geladener Creeper"));
		add("m_obsidian", () -> new Meet("Links kommt Wasser, rechts steht eine Lavaquelle.", "water", "lava", 1, "Wasser auf stehender Lava ergibt Obsidian.", "cobblestone", "obsidian", "stone", "basalt"));
		add("m_stone", () -> new Meet("Lava fällt von oben auf Wasser.", "lava", "falls", 0, "Fließt Lava von oben auf Wasser, entsteht glatter Stein.", "stone", "cobblestone", "obsidian", "magma_block"));
		add("m_basalt", () -> new Meet("Lava fließt über Seelenerde, daneben liegt blaues Eis.", "lava", "blue_ice", 2, "Seelenerde darunter und blaues Eis daneben: So entsteht Basalt.", "blackstone", "obsidian", "basalt", "Das Eis schmilzt"));
		add("m_concrete", () -> new Meet("Trockenbeton fällt ins Wasser.", "yellow_concrete_powder", "water", 0, "Berührt Trockenbeton Wasser, wird er sofort hart.", "yellow_concrete", "yellow_terracotta", "sand", "Er löst sich auf"));
		add("m_sponge_flat", () -> new Sponge(1));
		add("m_sponge_deep", () -> new Sponge(3));
		add("m_hopper", () -> new Funnel(8, 60));
	}
}
