package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Site;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Games in which everybody collects something. */
final class Hunts {
	private Hunts() {
	}

	private static String kind(Entity e) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
	}

	static final class Gladiators extends Game {
		private static final Map<String, Integer> WORTH = Map.of("zombie", 1, "husk", 1, "spider", 2, "skeleton", 2, "vindicator", 4, "wither_skeleton", 4, "ravager", 10);
		private final List<Mob> foes = new ArrayList<>();
		private int wave;

		@Override
		public Stagecraft set() {
			return Sets.of("colosseum");
		}

		@Override
		public int length() {
			return 20 * 85;
		}

		@Override
		public int par() {
			return 24;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, count == 1 ? 0 : 5, 0);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "iron_sword bow{power:1} arrow*32 shield iron_helmet iron_chestplate iron_leggings iron_boots cooked_beef*4");
		}

		@Override
		protected boolean hurts(Candidate c, ServerPlayer p, DamageSource source) {
			return !(source.getEntity() instanceof ServerPlayer);
		}

		@Override
		protected void onDown(Candidate c, ServerPlayer p) {
			back(c, 80);
			show.crowd("aww", 0.5);
		}

		@Override
		public void onKill(Candidate c, LivingEntity victim) {
			add(c, WORTH.getOrDefault(kind(victim), 1));
		}

		@Override
		protected void run() {
			fence(18.5);
			sweepItems();
			foes.removeIf(m -> !m.isAlive() || m.isRemoved());
			hunt(foes);
			if (foes.size() > players.size() && age % 400 != 0 || foes.size() > 34) return;
			if (age % 20 != 0) return;
			wave++;
			popAll("Welle " + wave, 0xFFC83D);
			show.crowd("cheer", 0.4);
			String[] kinds = {"zombie", "zombie", "spider", "skeleton", "husk", "vindicator", "wither_skeleton"};
			// As many for each head, whatever the number of players.
			int count = players.size() * Math.min(5, 2 + wave / 2);
			for (int i = 0; i < count; i++) {
				String kind = kinds[random.nextInt(Math.min(kinds.length, 1 + wave))];
				Vec3 gate = new Vec3[] {new Vec3(0, 0, -16), new Vec3(-16, 0, 0), new Vec3(16, 0, 0)}[i % 3];
				foes.add(foe(kind, gate.x + random.nextInt(5) - 2, 0, gate.z + random.nextInt(5) - 2));
			}
			if (wave == 6) foes.add(foe("ravager", 0, 0, -14));
		}
	}

	static final class Targets extends Game {
		private record Mark(Entity e, double[] at, int worth) {
		}

		private final List<Mark> marks = new ArrayList<>();
		private final Map<Candidate, Integer> hits = new HashMap<>();

		@Override
		public Stagecraft set() {
			return Sets.of("western", "gallery", s -> s.step(() -> {
				s.box(-20, 0, 9, 20, 0, 9, "stripped_spruce_wood");
				for (int x = -20; x <= 20; x += 5) s.box(x, 0, 10, x, 0, 14, "hay_block");
				for (int y = 0; y < 3; y++) {
					s.box(-20, y * 3, -9 - y * 3, 20, y * 3, -9 - y * 3, "spruce_planks");
					for (int x = -20; x <= 20; x++) s.set(x, y * 3 + 1, -10 - y * 3, "rail[shape=east_west]");
				}
			}));
		}

		@Override
		public int length() {
			return 20 * 60;
		}

		@Override
		public int par() {
			return 32;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return new Vec3((index - (count - 1) / 2.0) * 4.6, 0, 11);
		}

		@Override
		protected Vec3 look() {
			return new Vec3(0, 0, -400);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "bow{power:1} arrow*64 crossbow{quick_charge:3}");
		}

		private void arrive() {
			int row = random.nextInt(3);
			boolean left = random.nextBoolean();
			int kind = random.nextInt(10);
			double y = row * 3 + 1, z = -9 - row * 3, speed = (0.08 + random.nextDouble() * 0.07 + age / 14000.0) * (left ? 1 : -1);
			Entity e = kind == 0 ? showBlock("gold_block", left ? -20 : 20, y, z, 1.1, 1.1, 0.5) : kind == 1 ? show("villager_spawn_egg", left ? -20 : 20, y + 0.7, z, 1.7) : showBlock("target", left ? -20 : 20, y, z, 1.6, 1.6, 0.5);
			marks.add(new Mark(e, new double[] {left ? -20 : 20, y, z, speed, kind == 1 ? 0.7 : 0}, kind == 0 ? 3 : kind == 1 ? -2 : 1));
		}

		@Override
		protected void run() {
			for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				Vec3 me = local(p.position());
				if (me.z < 9.6) push(p, new Vec3(0, 0, 1), 0.4, 0.1);
				if (age % 60 == 0 && p.getInventory().countItem(Items.ARROW) < 32) p.getInventory().add(item(level, "arrow*32"));
			}
			if (age % Math.max(4, 16 - players.size() - age / 200) == 0 && marks.size() < 26) arrive();
			marks.removeIf(m -> {
				m.at[0] += m.at[3];
				move(m.e, m.at[0], m.at[1] + m.at[4], m.at[2]);
				if (Math.abs(m.at[0]) <= 20.5) return false;
				m.e.discard();
				return true;
			});
			for (Projectile shot : all(Projectile.class)) {
				Candidate c = owner(shot);
				if (c == null) continue;
				for (Mark m : marks) {
					Vec3 at = at(m.at[0], m.at[1], m.at[2]);
					if (!touches(shot, new AABB(at.x - 0.95, at.y - 0.15, at.z - 0.6, at.x + 0.95, at.y + 1.75, at.z + 0.6))) continue;
					shot.discard();
					m.e.discard();
					marks.remove(m);
					add(c, m.worth);
					if (m.worth > 0) hits.merge(c, 1, Integer::sum);
					Props.puff(level, m.worth == 3 ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.CRIT, at.add(0, 0.8, 0), 24, 0.4, 0.3);
					noise(m.at[0], m.at[1], m.at[2], m.worth < 0 ? "entity.villager.hurt" : "block.target.hit", 1.4, 1.1);
					break;
				}
			}
		}

		@Override
		public void stat(Candidate c) {
			c.count("hits", hits.getOrDefault(c, 0));
		}
	}

	static final class Chickens extends Game {
		private final Map<Entity, Entity> marked = new HashMap<>();
		private final List<Mob> flock = new ArrayList<>();

		@Override
		public Stagecraft set() {
			return Sets.of("coop", "hunt", s -> s.step(() -> {
				for (int[] h : new int[][] {{-9, -8}, {8, -9}, {-10, 7}, {9, 8}, {0, 0}, {-3, 12}, {3, -13}}) {
					s.box(h[0], 0, h[1], h[0] + 1, 0, h[1] + 1, "hay_block");
					s.set(h[0], 1, h[1], "hay_block");
				}
			}));
		}

		@Override
		public int length() {
			return 20 * 60;
		}

		@Override
		public int par() {
			return 20;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 6, 0);
		}

		@Override
		protected void begin() {
			for (int i = 0; i < 30 + players.size() * 2; i++) {
				Vec3 p = circle(random.nextDouble() * 6.28, 3 + random.nextDouble() * 13, 0);
				Mob m = mob("chicken", p.x, 0, p.z);
				if (i % 5 == 0) m.setBaby(true);
				flock.add(m);
			}
			for (int i = 0; i < 4 + players.size(); i++) mark();
		}

		private void mark() {
			Mob m = flock.get(random.nextInt(flock.size()));
			if (marked.containsKey(m)) return;
			Vec3 l = local(m.position());
			marked.put(m, show("nether_star", l.x, l.y + 1.3, l.z, 0.8));
		}

		@Override
		protected void run() {
			fence(18);
			sweepItems();
			if (marked.size() < 4 + players.size() && age % 10 == 0) mark();
			marked.forEach((m, star) -> {
				Vec3 l = local(m.position());
				move(star, l.x, l.y + m.getBbHeight() + 0.6, l.z);
			});
			if (age % 6 != 0) return;
			List<Candidate> here = alive();
			for (Mob m : flock) {
				ServerPlayer near = null;
				for (Candidate c : here) if (near == null || body(c).distanceToSqr(m) < near.distanceToSqr(m)) near = body(c);
				if (near == null || near.distanceToSqr(m) > 20) continue;
				Vec3 l = local(m.position()), away = m.position().subtract(near.position()).multiply(1, 0, 1).normalize().scale(6).yRot((float) (random.nextDouble() - 0.5));
				Vec3 goal = l.add(away);
				if (Math.hypot(goal.x, goal.z) > 17) goal = goal.scale(0.4);
				Vec3 to = at(goal.x, 0, goal.z);
				m.getNavigation().moveTo(to.x, to.y, to.z, marked.containsKey(m) ? 2 : 1.5);
			}
		}

		@Override
		public boolean onUse(Candidate c, ServerPlayer p, Entity target) {
			if (!(target instanceof Mob m) || !flock.contains(m)) return true;
			Entity star = marked.remove(m);
			Vec3 l = local(m.position());
			if (star == null) {
				add(c, -1);
				noise(l.x, 0, l.z, "entity.chicken.hurt", 1, 1);
				return true;
			}
			star.discard();
			add(c, 2);
			Props.puff(level, ParticleTypes.POOF, m.position(), 14, 0.2, 0.05);
			noise(l.x, 0, l.z, "entity.chicken.egg", 1, 1.3);
			Vec3 to = circle(random.nextDouble() * 6.28, 15, 0);
			Vec3 at = at(to.x, 0, to.z);
			m.teleportTo(at.x, at.y, at.z);
			return true;
		}
	}

	static final class Animals extends Game {
		private final List<Mob> herd = new ArrayList<>();
		private final Map<Mob, Candidate> home = new HashMap<>();

		@Override
		public Stagecraft set() {
			return Sets.of("farm", "pens", s -> s.step(() -> {
				String[] c = {"red", "blue", "yellow", "lime", "orange", "light_blue", "magenta", "white"};
				for (int i = 0; i < 8; i++) {
					Vec3 p = circle(i, 8, 16, 0);
					int px = (int) Math.round(p.x), pz = (int) Math.round(p.z);
					for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
						s.set(px + x, -1, pz + z, c[i] + "_concrete_powder");
						boolean edge = Math.abs(x) == 3 || Math.abs(z) == 3;
						boolean inside = Math.hypot(px + x, pz + z) < Math.hypot(px, pz) - 1.4;
						if (edge && !inside) s.live(px + x, 0, pz + z, "oak_fence");
					}
				}
			}));
		}

		@Override
		public int length() {
			return 20 * 75;
		}

		@Override
		public int par() {
			return 12;
		}

		/** The pens lie on a circle. With few players those are used that lie furthest apart. */
		private Vec3 pen(int index) {
			return circle((int) Math.round(index * 8.0 / players.size()) % 8, 8, 16, 0);
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return pen(index).scale(0.55);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "wheat*64 carrot*64 wheat_seeds*64");
		}

		@Override
		protected void begin() {
			String[] kinds = {"cow", "sheep", "pig", "chicken", "sheep", "pig", "chicken", "mooshroom"};
			for (int i = 0; i < 14 + players.size() * 5; i++) {
				Vec3 p = circle(random.nextDouble() * 6.28, random.nextDouble() * 6, 0);
				herd.add(mob(kinds[i % 8], p.x, 0, p.z));
			}
			for (int i = 0; i < players.size(); i++) {
				Vec3 p = pen(i);
				showText(players.get(i).name, p.x, 3.2, p.z, 2, players.get(i).color);
			}
		}

		@Override
		protected void run() {
			fence(20);
			sweepItems();
			if (age % 10 != 0) return;
			for (Mob m : herd) {
				if (home.containsKey(m)) continue;
				Vec3 l = local(m.position());
				for (int i = 0; i < players.size(); i++) {
					Vec3 p = pen(i);
					if (Math.abs(l.x - p.x) > 2.6 || Math.abs(l.z - p.z) > 2.6) continue;
					// Once inside it stays. Nobody can lure it out again.
					home.put(m, players.get(i));
					m.setNoAi(true);
					add(players.get(i), kind(m).equals("mooshroom") ? 4 : 2);
					Props.puff(level, ParticleTypes.HEART, m.position().add(0, 1.2, 0), 5, 0.3, 0);
					break;
				}
			}
			for (Mob m : herd) {
				if (home.containsKey(m)) continue;
				// They follow food more eagerly than usual, there is not much time.
				String likes = switch (kind(m)) {
					case "pig" -> "carrot";
					case "chicken" -> "wheat_seeds";
					default -> "wheat";
				};
				ServerPlayer best = null;
				for (Candidate c : alive()) {
					ServerPlayer p = body(c);
					if (p.distanceToSqr(m) < 80 && p.isHolding(Props.stack(likes).getItem()) && (best == null || p.distanceToSqr(m) < best.distanceToSqr(m))) best = p;
				}
				if (best != null) m.getNavigation().moveTo(best, 1.45);
			}
		}

		@Override
		public boolean onUse(Candidate c, ServerPlayer p, Entity target) {
			return true;
		}
	}

	static final class GoldRush extends Game {
		private static final Map<String, Integer> WORTH = Map.of("coal_ore", 1, "copper_ore", 2, "iron_ore", 3, "gold_ore", 5, "diamond_ore", 10);

		@Override
		public Stagecraft set() {
			return Sets.of("mine", "shafts", s -> s.step(() -> {
				for (int i = 0; i < 6; i++) dig(s, -17 + i * 6);
			}));
		}

		/** Every shaft holds exactly the same, only the way through it is one's own. */
		private static void dig(Site s, int x0) {
			java.util.Random r = new java.util.Random(7);
			for (int x = 0; x < 5; x++) for (int y = -3; y < 5; y++) for (int z = 0; z < 16; z++) {
				int roll = r.nextInt(100);
				String b = roll < 9 ? "coal_ore" : roll < 15 ? "copper_ore" : roll < 20 ? "iron_ore" : roll < 23 && z > 5 ? "gold_ore" : roll < 25 && (z > 10 || y < -1) ? "diamond_ore" : roll < 60 ? "stone" : roll < 80 ? "andesite" : "tuff";
				s.set(x0 + x, y, -z - 2, b);
			}
			s.box(x0 - 1, -3, -18, x0 - 1, 5, -1, "stripped_dark_oak_log dark_oak_planks");
			s.box(x0 + 5, -3, -18, x0 + 5, 5, -1, "stripped_dark_oak_log dark_oak_planks");
			s.box(x0 - 1, 5, -18, x0 + 5, 5, -1, "dark_oak_planks");
			s.box(x0 - 1, -3, -18, x0 + 5, 5, -18, "bedrock");
			s.box(x0 - 1, -4, -18, x0 + 5, -4, -1, "bedrock");
		}

		private int shaft(int index) {
			return -17 + ((6 - Math.min(6, players.size())) / 2 + index % 6) * 6;
		}

		@Override
		public int length() {
			return 20 * 60;
		}

		@Override
		public int par() {
			return 60;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return new Vec3(shaft(index) + 2, 0, 1);
		}

		@Override
		protected Vec3 look() {
			return new Vec3(0, 0, -400);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "iron_pickaxe{efficiency:3} torch*16 effect:night_vision:1");
		}

		@Override
		public GameType type() {
			return GameType.SURVIVAL;
		}

		@Override
		public boolean onBreak(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
			BlockPos l = local(pos);
			int x0 = shaft(players.indexOf(c));
			if (l.getX() < x0 || l.getX() > x0 + 4 || l.getZ() > -2 || l.getZ() < -17 || l.getY() < -3 || l.getY() > 4) return false;
			int worth = WORTH.getOrDefault(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), 0);
			if (worth > 0) add(c, worth);
			return true;
		}

		@Override
		protected void run() {
			sweepItems();
		}
	}

	static final class Builders extends Game {
		private static final String[] KIT = {"red_concrete", "yellow_concrete", "blue_concrete", "white_concrete"};
		private final List<BlockPos> plan = new ArrayList<>();
		private final List<String> colors = new ArrayList<>();
		private int phase, next, turn;

		@Override
		public Stagecraft set() {
			return Sets.of("yard", "plots", s -> s.step(() -> {
				for (int i = 0; i < 8; i++) {
					int x = -16 + i % 4 * 9, z = i < 4 ? -8 : 4;
					s.box(x - 1, -1, z - 1, x + 5, -1, z + 5, "yellow_concrete");
					s.box(x, -1, z, x + 4, -1, z + 4, "white_concrete light_gray_concrete");
				}
			}));
		}

		private int[] plot(int index) {
			int first = players.size() <= 4 ? (4 - players.size()) / 2 : 0;
			int i = first + index % 8;
			return new int[] {-16 + i % 4 * 9, i < 4 ? -8 : 4};
		}

		@Override
		public int length() {
			return 20 * 96;
		}

		@Override
		public int par() {
			return 34;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			int[] p = plot(index);
			return new Vec3(p[0] + 2, 0, p[1] + 6.5);
		}

		@Override
		protected Vec3 look() {
			return new Vec3(0, 0, -400);
		}

		@Override
		public GameType type() {
			return GameType.SURVIVAL;
		}

		private void draw(boolean on) {
			for (int i = 0; i < players.size(); i++) {
				int[] p = plot(i);
				site.box(p[0], 0, p[1], p[0] + 4, 5, p[1] + 4, "air");
				if (on) for (int k = 0; k < plan.size(); k++) site.set(p[0] + plan.get(k).getX(), plan.get(k).getY(), p[1] + plan.get(k).getZ(), colors.get(k));
			}
		}

		/** Something small and lopsided that one can still describe: a tower, a gate, stairs. */
		private void invent() {
			plan.clear();
			colors.clear();
			int kind = random.nextInt(4);
			for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 4; y++) {
				boolean in = switch (kind) {
					case 0 -> (x == 0 || x == 4) && z == 2 || y == 3 && z == 2;
					case 1 -> z == 2 && y <= x && x < 4;
					case 2 -> (x == 1 || x == 3) && (z == 1 || z == 3) && y < 2 || y == 2 && x > 0 && x < 4 && z > 0 && z < 4;
					default -> x == 2 && z == 2 || y == 1 && (x == 2 || z == 2) && x > 0 && x < 4 && z > 0 && z < 4;
				};
				if (!in) continue;
				plan.add(new BlockPos(x, y, z));
				colors.add(KIT[(y + (random.nextInt(4) == 0 ? 1 + random.nextInt(3) : kind)) % 4]);
			}
		}

		@Override
		protected void run() {
			if (age < next) return;
			switch (phase) {
				case 0 -> {
					invent();
					draw(true);
					popAll("Merken!", 0xFFC83D);
					next = age + 160;
				}
				case 1 -> {
					draw(false);
					popAll("Bauen!", 0x6BD65F);
					for (Candidate c : alive()) give(body(c), "red_concrete*64 yellow_concrete*64 blue_concrete*64 white_concrete*64 diamond_pickaxe{efficiency:5}");
					next = age + 20 * 34;
				}
				default -> {
					for (int i = 0; i < players.size(); i++) check(players.get(i), plot(i));
					for (Candidate c : alive()) body(c).getInventory().clearContent();
					draw(true);
					popAll("So sah es aus", 0xFFFFFF);
					next = age + 80;
					turn++;
				}
			}
			phase = phase == 2 ? 0 : phase + 1;
			show.dirty();
		}

		private void check(Candidate c, int[] p) {
			int right = 0, wrong = 0;
			for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 5; y++) {
				int k = plan.indexOf(new BlockPos(x, y, z));
				BlockState is = site.get(p[0] + x, y, p[1] + z);
				if (k >= 0 && is.equals(site.state(colors.get(k)))) right++;
				else if (!is.isAir()) wrong++;
			}
			add(c, Math.max(0, right * 2 - wrong));
		}

		private boolean own(Candidate c, BlockPos l) {
			int[] p = plot(players.indexOf(c));
			return phase == 2 && l.getX() >= p[0] && l.getX() <= p[0] + 4 && l.getZ() >= p[1] && l.getZ() <= p[1] + 4 && l.getY() >= 0 && l.getY() < 6;
		}

		@Override
		public boolean mayPlace(Candidate c, ServerPlayer p, BlockPos pos) {
			return own(c, local(pos));
		}

		@Override
		public boolean onBreak(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
			return own(c, local(pos));
		}

		@Override
		public boolean over() {
			return turn >= 2 && phase == 0;
		}

		@Override
		protected String goal(Candidate c) {
			return phase == 1 ? "Schau genau hin" : phase == 2 ? "Bau es nach" : "";
		}
	}

	static final class Fishing extends Game {
		private record Float(Entity e, int worth, double[] at) {
		}

		private final List<Float> swimming = new ArrayList<>();
		private final Map<Candidate, Float> caught = new HashMap<>();

		@Override
		public Stagecraft set() {
			return Sets.of("harbour");
		}

		@Override
		public int length() {
			return 20 * 70;
		}

		@Override
		public int par() {
			return 20;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 11.5, 0);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "fishing_rod");
		}

		private void drop() {
			int r = random.nextInt(12);
			String what = r == 0 ? "chest" : r < 4 ? "gold_ingot" : r < 10 ? new String[] {"cod", "salmon", "tropical_fish"}[r % 3] : "leather_boots";
			int worth = r == 0 ? 5 : r < 4 ? 3 : r < 10 ? 1 : 0;
			Vec3 p = circle(random.nextDouble() * 6.28, Math.sqrt(random.nextDouble()) * 8, 0);
			swimming.add(new Float(show(what, p.x, -0.1, p.z, 1), worth, new double[] {p.x, p.z, random.nextDouble() * 6.28}));
		}

		@Override
		protected void run() {
			fence(17);
			sweepItems();
			if (swimming.size() < 8 + players.size() * 3 && age % 6 == 0) drop();
			for (Float f : swimming) {
				f.at[2] += (random.nextDouble() - 0.5) * 0.3;
				f.at[0] += Math.sin(f.at[2]) * 0.035;
				f.at[1] += Math.cos(f.at[2]) * 0.035;
				if (Math.hypot(f.at[0], f.at[1]) > 8.6) f.at[2] += Math.PI;
				move(f.e, f.at[0], -0.1 + Math.sin((age + f.e.getId() * 7) * 0.12) * 0.08, f.at[1]);
			}
			for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				FishingHook hook = p.fishing;
				Float f = caught.get(c);
				if (hook == null || hook.isRemoved()) {
					// The line is in. Whatever was on the hook is on the pier now.
					if (f != null) {
						caught.remove(c);
						f.e.discard();
						if (f.worth > 0) add(c, f.worth);
						else pop(c, "Ein Stiefel", 0xB0B0B0);
						Props.puff(level, ParticleTypes.SPLASH, p.position().add(0, 1, 0), 20, 0.3, 0.1);
					}
					continue;
				}
				Vec3 l = local(hook.position());
				if (f != null) {
					move(f.e, l.x, l.y, l.z);
					continue;
				}
				if (l.y > 0.6) continue;
				for (Float s : swimming) if (Math.hypot(s.at[0] - l.x, s.at[1] - l.z) < 0.85) {
					caught.put(c, s);
					swimming.remove(s);
					pop(c, "Einholen!", 0xFFC83D);
					feet(c, "entity.fishing_bobber.splash", 1);
					break;
				}
			}
			for (Candidate c : alive()) if (body(c).isInWater() && age % 10 == 0) back(c, 10);
		}

		@Override
		protected String goal(Candidate c) {
			return caught.containsKey(c) ? "Einholen!" : "Ziel auf das, was schwimmt";
		}
	}

	static final class Potions extends Game {
		private record Recipe(String name, List<String> parts) {
		}

		private static final List<Recipe> RECIPES = List.of(new Recipe("Schnelligkeit", List.of("nether_wart", "sugar", "redstone")), new Recipe("Heilung", List.of("nether_wart", "glistering_melon_slice", "glowstone_dust")),
				new Recipe("Stärke", List.of("nether_wart", "blaze_powder", "redstone")), new Recipe("Nachtsicht", List.of("nether_wart", "golden_carrot", "redstone")), new Recipe("Unsichtbarkeit", List.of("nether_wart", "golden_carrot", "fermented_spider_eye")),
				new Recipe("Gift", List.of("nether_wart", "spider_eye", "redstone")), new Recipe("Feuerschutz", List.of("nether_wart", "magma_cream", "redstone")), new Recipe("Sprungkraft", List.of("nether_wart", "rabbit_foot", "glowstone_dust")),
				new Recipe("Langsamkeit", List.of("nether_wart", "sugar", "fermented_spider_eye")), new Recipe("Schaden", List.of("nether_wart", "spider_eye", "fermented_spider_eye")));
		private static final List<String> SHELF = List.of("nether_wart", "sugar", "redstone", "glistering_melon_slice", "glowstone_dust", "blaze_powder", "golden_carrot", "fermented_spider_eye", "spider_eye", "magma_cream", "rabbit_foot");
		private final Map<Candidate, Recipe> orders = new HashMap<>();
		private final Map<Candidate, List<String>> bags = new HashMap<>();
		private List<String> shelf = SHELF;

		private static BlockPos stand(int i) {
			Vec3 p = circle(i, SHELF.size(), 12.5, 0);
			return new BlockPos((int) Math.round(p.x), 0, (int) Math.round(p.z));
		}

		@Override
		public Stagecraft set() {
			return Sets.of("alchemy", "potions", s -> s.step(() -> {
				for (int i = 0; i < SHELF.size(); i++) {
					BlockPos p = stand(i);
					s.set(p.getX(), 0, p.getZ(), "polished_blackstone");
					s.set(p.getX(), 1, p.getZ(), "amethyst_block");
				}
				for (int[] c : new int[][] {{0, 0}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}}) s.set(c[0], 0, c[1], "water_cauldron[level=3]");
			}));
		}

		@Override
		public int length() {
			return 20 * 80;
		}

		@Override
		public int par() {
			return 21;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 5, 0);
		}

		@Override
		protected void begin() {
			shelf = new ArrayList<>(SHELF);
			Collections.shuffle(shelf, random);
			for (int i = 0; i < shelf.size(); i++) show(shelf.get(i), stand(i).getX(), 2.6, stand(i).getZ(), 1.1);
			for (Candidate c : players) order(c);
		}

		private void order(Candidate c) {
			Recipe old = orders.get(c);
			Recipe next;
			do next = show.pick(RECIPES); while (next == old);
			orders.put(c, next);
			bags.put(c, new ArrayList<>());
			show.dirty();
		}

		@Override
		public boolean onUseBlock(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
			BlockPos l = local(pos);
			List<String> bag = bags.get(c);
			Recipe want = orders.get(c);
			if (state.is(Blocks.WATER_CAULDRON)) {
				if (bag.size() < 3) return true;
				add(c, 3);
				Props.puff(level, ParticleTypes.WITCH, at(l.getX(), 1.2, l.getZ()), 40, 0.3, 0.2);
				noise(l.getX(), 1, l.getZ(), "block.brewing_stand.brew", 1.4, 1.1);
				p.getInventory().clearContent();
				order(c);
				return true;
			}
			for (int i = 0; i < shelf.size(); i++) if (stand(i).getX() == l.getX() && stand(i).getZ() == l.getZ()) {
				if (bag.size() >= 3) return true;
				if (want.parts.get(bag.size()).equals(shelf.get(i))) {
					bag.add(shelf.get(i));
					p.getInventory().add(Props.stack(shelf.get(i)));
					feet(c, "entity.item.pickup", 1 + bag.size() * 0.15);
				} else {
					add(c, -1);
				}
				show.dirty();
				return true;
			}
			return true;
		}

		@Override
		protected String goal(Candidate c) {
			Recipe r = orders.get(c);
			return r == null ? "" : bags.get(c).size() == 3 ? "Ab in den Kessel!" : "Trank: " + r.name;
		}

		@Override
		protected List<String> goalIcons(Candidate c) {
			Recipe r = orders.get(c);
			return r == null ? List.of() : r.parts.subList(bags.get(c).size(), 3);
		}
	}

	static final class Delivery extends Game {
		private static final String[][] STALLS = {{"bread", "Bäckerei"}, {"cod", "Fischstand"}, {"poppy", "Blumenladen"}, {"apple", "Obststand"}, {"book", "Buchladen"}, {"iron_sword", "Schmiede"}};
		private static final String[] CUSTOMERS = {"librarian", "farmer", "cleric", "armorer", "fisherman", "butcher"};
		private static final String[] NAMES = {"Frau Buch", "Bauer Heinz", "Bruder Trank", "Meister Blech", "Käpt'n Flosse", "Metzger Speck"};
		private final Map<Candidate, int[]> orders = new HashMap<>();
		private final Map<Candidate, Boolean> loaded = new HashMap<>();
		private final List<Entity> customers = new ArrayList<>();

		private static BlockPos stall(int i) {
			Vec3 p = circle(i * Math.PI / 3 + 0.3, 14.5, 0);
			return new BlockPos((int) Math.round(p.x), 0, (int) Math.round(p.z));
		}

		private static Vec3 customer(int i) {
			return circle(i * Math.PI / 3 + 0.82, 15.5, 0);
		}

		@Override
		public Stagecraft set() {
			return Sets.of("market", "stalls", s -> s.step(() -> {
				String[] wool = {"red", "blue", "magenta", "lime", "orange", "gray"}, wood = {"spruce", "warped", "cherry", "birch", "dark_oak", "crimson"};
				// To the left and right of what is on offer, and behind it.
				String[][] goods = {{"hay_block", "cake", "smoker"}, {"barrel[facing=up]", "sea_pickle[pickles=4,waterlogged=false]", "blue_ice"}, {"potted_poppy", "potted_blue_orchid", "flowering_azalea"}, {"melon", "carved_pumpkin", "composter[level=8]"}, {"bookshelf", "candle[candles=3,lit=true]", "lectern"}, {"smithing_table", "anvil", "blast_furnace[lit=true]"}};
				for (int i = 0; i < 6; i++) {
					BlockPos p = stall(i);
					int x = p.getX(), z = p.getZ();
					s.box(x - 1, 0, z - 1, x + 1, 0, z + 1, wood[i] + "_planks");
					for (int[] k : new int[][] {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
						s.set(x + k[0], 0, z + k[1], "stripped_" + wood[i] + (wood[i].equals("warped") || wood[i].equals("crimson") ? "_stem" : "_log"));
						s.box(x + k[0], 1, z + k[1], x + k[0], 3, z + k[1], wood[i] + "_fence");
					}
					// The players come from the middle of the square, so that side stays open.
					int outX = Math.abs(x) >= Math.abs(z) ? Integer.signum(x) : 0, outZ = outX == 0 ? Integer.signum(z) : 0;
					s.set(x + outZ, 1, z + outX, goods[i][0]);
					s.set(x - outZ, 1, z - outX, goods[i][1]);
					s.set(x + outX, 1, z + outZ, goods[i][2]);
					// A tent roof in three steps with a lamp below it.
					for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (Math.abs(a) + Math.abs(b) < 4) s.set(x + a, 4, z + b, Math.floorMod(outX == 0 ? a : b, 2) == 0 ? wool[i] + "_wool" : "white_wool");
					for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) s.set(x + a, 5, z + b, (outX == 0 ? a : b) == 0 ? wool[i] + "_wool" : "white_wool");
					s.set(x, 6, z, wool[i] + "_carpet");
					s.set(x, 3, z, "lantern[hanging=true]");
				}
			}));
		}

		@Override
		public int length() {
			return 20 * 75;
		}

		@Override
		public int par() {
			return 27;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index + 0, count, 6, 0);
		}

		@Override
		protected void begin() {
			for (int i = 0; i < 6; i++) {
				BlockPos p = stall(i);
				show(STALLS[i][0], p.getX(), 1.7, p.getZ(), 1.3);
				showText(STALLS[i][1], p.getX(), 6.7, p.getZ(), 2, 0xFFFFFF);
				Vec3 c = customer(i);
				Entity e = keep(Props.load(level, "{id:\"minecraft:villager\",NoAI:1b,Invulnerable:1b,VillagerData:{profession:\"minecraft:" + CUSTOMERS[i] + "\",level:3,type:\"minecraft:plains\"}}", at(c.x, 0, c.z), dev.lockout.quiz.Studio.yawTo(c, Vec3.ZERO)));
				customers.add(e);
				showText(NAMES[i], c.x, 2.7, c.z, 1.6, 0xFFE08A);
			}
			for (Candidate c : players) order(c);
		}

		/** Every order has the same length of way: the customer is always three or four places further on. */
		private void order(Candidate c) {
			int from = random.nextInt(6);
			orders.put(c, new int[] {from, (from + 2 + random.nextInt(2)) % 6});
			loaded.put(c, false);
			show.dirty();
		}

		@Override
		public boolean onUseBlock(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
			BlockPos l = local(pos);
			for (int i = 0; i < 6; i++) {
				BlockPos s = stall(i);
				if (Math.abs(l.getX() - s.getX()) > 1 || Math.abs(l.getZ() - s.getZ()) > 1 || l.getY() > 3) continue;
				if (loaded.get(c)) return true;
				if (orders.get(c)[0] == i) {
					loaded.put(c, true);
					p.getInventory().clearContent();
					p.getInventory().add(Props.stack(STALLS[i][0]));
					feet(c, "entity.item.pickup", 1);
					show.dirty();
				} else {
					add(c, -1);
				}
				return true;
			}
			return true;
		}

		@Override
		public boolean onUse(Candidate c, ServerPlayer p, Entity target) {
			int i = customers.indexOf(target);
			if (i < 0 || !loaded.get(c)) return true;
			if (orders.get(c)[1] == i) {
				add(c, 3);
				p.getInventory().clearContent();
				Props.puff(level, ParticleTypes.HAPPY_VILLAGER, target.position().add(0, 1.6, 0), 14, 0.4, 0);
				Props.sound(level, target.position(), "entity.villager.yes", 1, 1);
				order(c);
			} else {
				add(c, -1);
				Props.sound(level, target.position(), "entity.villager.no", 1, 1);
			}
			return true;
		}

		@Override
		protected String goal(Candidate c) {
			int[] o = orders.get(c);
			return o == null ? "" : loaded.get(c) ? "Bring es zu: " + NAMES[o[1]] : "Hol " + Facts.name(STALLS[o[0]][0]) + " (" + STALLS[o[0]][1] + ")";
		}

		@Override
		protected List<String> goalIcons(Candidate c) {
			int[] o = orders.get(c);
			return o == null ? List.of() : List.of(STALLS[o[0]][0]);
		}
	}
}
