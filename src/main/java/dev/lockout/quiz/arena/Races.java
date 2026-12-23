package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Whoever is faster. */
final class Races {
	private Races() {
	}

	static final class Boats extends Game {
		private static final int GATES = 12, LAPS = 3;
		private final Map<Candidate, Entity> boats = new HashMap<>();
		private final Map<Candidate, Integer> passed = new HashMap<>();
		private int finished;

		@Override
		public Stagecraft set() {
			return Sets.of("icetrack");
		}

		@Override
		public int length() {
			return 20 * 90;
		}

		@Override
		public int par() {
			return GATES * LAPS;
		}

		@Override
		public String unit() {
			return "Tore";
		}

		/** Everybody on the same line, side by side. */
		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(-0.14 - index / 5 * 0.16, 16 + index % 5 * 2.1, 0.1);
		}

		@Override
		protected Vec3 look() {
			return new Vec3(30, 0, 20);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			Entity old = boats.remove(c);
			if (old != null) old.discard();
			double a = Math.max(0, passed.getOrDefault(c, 0)) * Math.PI * 2 / GATES - 0.14;
			Vec3 at = passed.containsKey(c) && passed.get(c) > 0 ? circle(a, 20, 0.1) : spawn(players.indexOf(c), players.size());
			float yaw = (float) Math.toDegrees(-Math.atan2(Math.cos(Math.atan2(at.x, at.z)), -Math.sin(Math.atan2(at.x, at.z))));
			String[] wood = {"oak", "spruce", "birch", "cherry", "mangrove", "acacia", "jungle", "dark_oak"};
			Entity boat = keep(Props.load(level, "{id:\"minecraft:" + wood[players.indexOf(c) % 8] + "_boat\"}", at(at.x, at.y, at.z), yaw));
			boat.setYRot(yaw);
			boats.put(c, boat);
			p.setYRot(yaw);
			p.startRiding(boat, true, true);
		}

		@Override
		protected void begin() {
			for (int i = 0; i < GATES; i++) {
				double a = i * Math.PI * 2 / GATES;
				for (double r : new double[] {14.6, 26}) {
					Vec3 p = circle(a, r, 0);
					showBlock(i == 0 ? "gold_block" : "light_blue_concrete", p.x, 0, p.z, 0.5, 3.4, 0.5);
					showBlock("sea_lantern", p.x, 3.4, p.z, 0.8, 0.8, 0.8);
				}
			}
		}

		@Override
		protected void run() {
			for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				Entity boat = boats.get(c);
				if (boat == null || !boat.isAlive()) {
					equip(c, p);
					continue;
				}
				if (p.getVehicle() != boat) p.startRiding(boat, true, true);
				int done = passed.getOrDefault(c, 0);
				if (done >= GATES * LAPS) continue;
				Vec3 me = local(boat.position());
				double angle = Math.atan2(me.x, me.z), want = (done + 1) * Math.PI * 2 / GATES;
				double off = Math.IEEEremainder(angle - want, Math.PI * 2);
				double r = Math.hypot(me.x, me.z);
				if (r > 13 && r < 28 && off > -0.02 && off < 0.6) {
					passed.put(c, done + 1);
					add(c, 1);
					if ((done + 1) % GATES == 0) {
						int lap = (done + 1) / GATES;
						pop(c, lap == LAPS ? "Ziel!" : "Runde " + (lap + 1), 0xFFC83D);
						if (lap == LAPS) {
							// The order in the finish decides, not only that somebody got there.
							add(c, Math.max(0, players.size() - finished++) * 2);
							show.crowd("cheer", 0.8);
						}
					}
				}
				note(c, "Runde " + Math.min(LAPS, passed.getOrDefault(c, 0) / GATES + 1) + " von " + LAPS);
				if (me.y < -3 || r < 11 || r > 29) equip(c, p);
			}
		}

		@Override
		public boolean over() {
			return finished >= players.size();
		}
	}

	static final class Carts extends Game {
		private record Thing(Entity e, int lane, int owner, boolean gold, double[] z) {
		}

		private final Map<Candidate, Entity> carts = new HashMap<>();
		private final Map<Candidate, double[]> lanes = new HashMap<>();
		private final List<Thing> things = new ArrayList<>();
		private final List<Entity> sleepers = new ArrayList<>();

		@Override
		public Stagecraft set() {
			return Sets.of("fair", "carts", s -> s.step(() -> {
				for (int x = -28; x <= 27; x++) for (int z = -26; z <= 18; z++) s.set(x, -1, z, "coarse_dirt podzol");
				for (int i = 0; i < 8; i++) for (int l = 0; l < 3; l++) for (int z = -26; z <= 18; z++) s.set(-27 + i * 7 + l * 2, 0, z, "rail[shape=north_south]");
				for (int i = 0; i <= 8; i++) for (int z = -26; z <= 18; z += 4) s.set(-29 + i * 7, 0, z, "ochre_froglight");
			}));
		}

		/** The middle of the three tracks of somebody. */
		private double middle(int index) {
			int first = (8 - players.size()) / 2;
			return -25 + (first + index % 8) * 7;
		}

		@Override
		public int length() {
			return 20 * 60;
		}

		@Override
		public int par() {
			return 45;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return new Vec3(middle(index), 0.1, 14);
		}

		@Override
		protected Vec3 look() {
			return new Vec3(0, 0, -400);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			Entity old = carts.remove(c);
			if (old != null) old.discard();
			int i = players.indexOf(c);
			Entity cart = keep(Props.load(level, "{id:\"minecraft:minecart\",NoGravity:1b,Invulnerable:1b}", at(middle(i), 0.1, 14), 90));
			carts.put(c, cart);
			lanes.put(c, new double[] {1, 1, 0});
			p.startRiding(cart, true, true);
		}

		@Override
		protected void run() {
			double speed = 0.34 + age / 3600.0;
			int gap = Math.max(9, 22 - age / 70);
			if (age % gap == 0) {
				// The same for everybody, that is only fair.
				int lane = random.nextInt(3), other = (lane + 1 + random.nextInt(2)) % 3;
				boolean two = random.nextInt(3) == 0;
				for (int i = 0; i < players.size(); i++) {
					double m = middle(i);
					things.add(new Thing(show("gold_ingot", m + (lane - 1) * 2, 0.8, -26, 1), lane, i, true, new double[] {-26}));
					things.add(new Thing(showBlock("tnt", m + (other - 1) * 2, 0.1, -26, 0.9, 0.9, 0.9), other, i, false, new double[] {-26}));
					if (two) things.add(new Thing(showBlock("tnt", m + (3 - lane - other - 1) * 2, 0.1, -26, 0.9, 0.9, 0.9), 3 - lane - other, i, false, new double[] {-26}));
				}
			}
			for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				Entity cart = carts.get(c);
				if (cart == null || !cart.isAlive()) {
					equip(c, p);
					continue;
				}
				if (p.getVehicle() != cart) p.startRiding(cart, true, true);
				double[] l = lanes.get(c);
				var keys = p.getLastClientInput();
				int way = keys.left() ? -1 : keys.right() ? 1 : 0;
				if (way != 0 && l[2] == 0) {
					double to = Math.clamp(l[1] + way, 0, 2);
					if (to != l[1]) feet(c, "entity.minecart.riding", 1.6);
					l[1] = to;
				}
				l[2] = way;
				l[0] += Math.clamp(l[1] - l[0], -0.25, 0.25);
				Vec3 at = at(middle(players.indexOf(c)) + (l[0] - 1) * 2, 0.1, 14);
				cart.setPos(at);
				cart.setDeltaMovement(Vec3.ZERO);
			}
			things.removeIf(t -> {
				t.z[0] += speed;
				Vec3 at = t.e.position();
				t.e.snapTo(at.x, at.y, at(0, 0, t.z[0]).z, t.e.getYRot(), 0);
				Candidate c = players.get(t.owner);
				double[] l = lanes.get(c);
				if (t.z[0] > 13.3 && t.z[0] < 14.7 && l != null && Math.abs(l[0] - t.lane) < 0.5 && !isAway(c)) {
					t.e.discard();
					if (t.gold) add(c, 2);
					else {
						add(c, -3);
						Props.puff(level, ParticleTypes.EXPLOSION, at, 3, 0.3, 0);
						Props.sound(level, at, "entity.generic.explode", 0.6, 1.3);
					}
					return true;
				}
				if (t.z[0] < 18) return false;
				t.e.discard();
				return true;
			});
			// Sleepers rush by underneath, that is what makes it feel fast.
			if (age % 8 == 0) sleepers.add(showBlock("spruce_planks", 0, -0.02, -26, 54, 0.05, 0.4));
			sleepers.removeIf(e -> {
				Vec3 at = e.position();
				e.snapTo(at.x, at.y, at.z + speed, 0, 0);
				if (local(e.position()).z < 18) return false;
				e.discard();
				return true;
			});
		}

		@Override
		protected String goal(Candidate c) {
			return "Links und rechts wechseln das Gleis";
		}
	}

	static final class Roofs extends Game {
		private static final int COUNT = 26;
		private final Map<Candidate, Integer> reached = new HashMap<>();

		private static Vec3 roof(int i) {
			double a = i * Math.PI * 2 / COUNT;
			double r = 14.5 + 2.5 * Math.sin(i * 2.1);
			// Up on one half of the circle and down on the other, so that it can go round forever.
			return new Vec3(Math.round(Math.sin(a) * r), 4 + Math.round(3.4 * (1 - Math.cos(a))), Math.round(Math.cos(a) * r));
		}

		@Override
		public Stagecraft set() {
			return Sets.of("market", "roofs", s -> s.step(() -> {
				String[] walls = {"white_terracotta", "yellow_terracotta", "light_blue_terracotta", "pink_terracotta"}, tops = {"dark_oak", "spruce", "brick", "mangrove"};
				for (int i = 0; i < COUNT; i++) {
					Vec3 p = roof(i);
					int x = (int) p.x, y = (int) p.y, z = (int) p.z;
					s.box(x - 1, 0, z - 1, x + 1, y - 2, z + 1, walls[i % 4]);
					s.box(x - 1, y - 1, z - 1, x + 1, y - 1, z + 1, tops[i % 4].equals("brick") ? "bricks" : tops[i % 4] + "_planks");
					s.set(x, Math.max(1, y - 3), z + 1, "yellow_stained_glass");
					if (i == 0) s.box(x - 1, y - 1, z - 1, x + 1, y - 1, z + 1, "gold_block");
				}
			}));
		}

		@Override
		public int length() {
			return 20 * 75;
		}

		@Override
		public int par() {
			return 40;
		}

		@Override
		public String unit() {
			return "Dächer";
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			int at = index < players.size() ? reached.getOrDefault(players.get(index), 0) : 0;
			return roof(at % COUNT);
		}

		@Override
		protected Vec3 look() {
			return new Vec3(16, 0, 10);
		}

		@Override
		protected double floor() {
			return 1.2;
		}

		@Override
		protected void onDown(Candidate c, ServerPlayer p) {
			c.count("falls", 1);
			back(c, 14);
		}

		@Override
		protected void run() {
			for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				if (!p.onGround()) continue;
				Vec3 me = local(p.position());
				int at = reached.getOrDefault(c, 0);
				for (int i = at + 1; i <= at + 3; i++) {
					Vec3 r = roof(i % COUNT);
					if (Math.abs(me.x - r.x) < 1.9 && Math.abs(me.z - r.z) < 1.9 && Math.abs(me.y - r.y) < 0.6) {
						reached.put(c, i);
						add(c, i - at);
						break;
					}
				}
			}
		}
	}
}
