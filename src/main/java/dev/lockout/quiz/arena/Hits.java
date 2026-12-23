package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Games in which players go for each other. */
final class Hits {
	private Hits() {
	}

	static final class Snowballs extends Game {
		private static final int[][] WALLS = {{-9, -5}, {7, -5}, {-9, 5}, {7, 5}, {-2, -9}, {-2, 9}, {-13, 0}, {11, 0}, {-3, -2}, {1, 2}};
		private final Map<Candidate, Integer> hits = new HashMap<>();
		private int melted;

		@Override
		public Stagecraft set() {
			return Sets.of("winter", "snowball", s -> s.step(() -> {
				for (int[] w : WALLS) {
					s.box(w[0], 0, w[1], w[0] + 2, 1, w[1], "snow_block*3 packed_ice");
					s.set(w[0] + 1, 2, w[1], "snow[layers=4]");
				}
				for (int[] h : new int[][] {{-7, -12}, {6, -12}, {-7, 11}, {6, 11}}) {
					s.box(h[0] - 1, 0, h[1] - 1, h[0] + 1, 0, h[1] + 1, "snow_block");
					s.set(h[0], 1, h[1], "snow_block");
				}
				s.disc(0, 0, 3, (x, z) -> s.set(x, -1, z, "packed_ice"));
				for (int[] m : new int[][] {{-15, -12}, {15, -12}, {-15, 12}, {15, 12}}) {
					s.box(m[0], 0, m[1], m[0], 1, m[1], "snow_block");
					s.set(m[0], 2, m[1], "carved_pumpkin[facing=" + (m[1] > 0 ? "north" : "south") + "]");
				}
			}));
		}

		@Override
		public int length() {
			return 20 * 70;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 14, 0);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "snowball*16 snowball*16");
		}

		@Override
		protected void run() {
			fence(18.5);
			for (Snowball ball : all(Snowball.class)) {
				Candidate from = owner(ball);
				for (Candidate c : alive()) {
					if (c == from || isSafe(c)) continue;
					ServerPlayer p = body(c);
					if (!touches(ball, p.getBoundingBox().inflate(0.22))) continue;
					Vec3 way = ball.getDeltaMovement();
					ball.discard();
					push(p, way, 0.42, 0.26);
					Props.puff(level, ParticleTypes.SNOWFLAKE, p.position().add(0, 1.2, 0), 26, 0.3, 0.15);
					feet(c, "block.snow.break", 1.1);
					if (from != null && allies(from, c)) break;
					protect(c, 12);
					add(c, -1);
					if (from != null) {
						add(from, 2);
						hits.merge(from, 1, Integer::sum);
					}
					break;
				}
			}
			if (age % 16 == 0) for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				if (p.getInventory().countItem(net.minecraft.world.item.Items.SNOWBALL) < 24) p.getInventory().add(item(level, "snowball*4"));
			}
			if (age % 6 == 0) Props.puff(level, ParticleTypes.SNOWFLAKE, at(0, 9, 0), 24, 9, 0.01);
			// Some of the cover goes, so nobody sits behind it until the end.
			if (age % 260 == 200 && melted < WALLS.length - 4) {
				int[] w = WALLS[(melted++ * 3 + 8) % WALLS.length];
				site.box(w[0], 0, w[1], w[0] + 2, 2, w[1], "air");
				Props.puff(level, ParticleTypes.SPLASH, at(w[0] + 1, 1, w[1]), 60, 0.8, 0.1);
				noise(w[0] + 1, 1, w[1], "block.fire.extinguish", 0.8, 1.2);
			}
		}

		@Override
		public void stat(Candidate c) {
			c.count("hits", hits.getOrDefault(c, 0));
		}
	}

	static final class Hill extends Game {
		@Override
		public Stagecraft set() {
			return Sets.of("fortress");
		}

		@Override
		public int length() {
			return 20 * 75;
		}

		@Override
		public String unit() {
			return "Sekunden";
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 13.5, 0.1);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "stick{knockback:1}");
		}

		@Override
		public boolean onAttack(Candidate c, ServerPlayer p, Entity target) {
			return target instanceof ServerPlayer t && !allies(c, show.of(t));
		}

		@Override
		protected boolean hurts(Candidate c, ServerPlayer p, DamageSource source) {
			return source.getEntity() instanceof ServerPlayer;
		}

		@Override
		protected void onHit(Candidate c, ServerPlayer p, DamageSource source, float damage) {
			p.setHealth(p.getMaxHealth());
		}

		@Override
		protected double floor() {
			return -9;
		}

		@Override
		protected void onDown(Candidate c, ServerPlayer p) {
			c.count("falls", 1);
			back(c, 50);
		}

		@Override
		protected void run() {
			if (age % 20 != 0) return;
			List<Candidate> top = alive().stream().filter(c -> {
				Vec3 me = local(body(c).position());
				return me.y > 4.5 && Math.hypot(me.x, me.z) < 3.6;
			}).toList();
			boolean one = top.size() == 1 || !top.isEmpty() && top.stream().allMatch(c -> allies(c, top.getFirst()));
			for (Candidate c : players) note(c, top.isEmpty() ? "Der Hügel ist frei" : one ? top.getFirst().name + " hält den Hügel" : "Umkämpft");
			if (!one) return;
			for (Candidate c : top) add(c, 1);
			Props.puff(level, ParticleTypes.HAPPY_VILLAGER, at(0, 6, 0), 12, 1.4, 0);
		}
	}

	static final class Potato extends Game {
		private Candidate holder;
		private int until, passed;

		@Override
		public Stagecraft set() {
			return Sets.of("kitchen", "potato", s -> s.step(() -> {
				Sets.rail(s, 15, 1, "white_concrete", "oak_fence");
				for (int[] p : new int[][] {{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) s.cylinder(p[0], p[1], 1.6, 0, 1, "brown_terracotta packed_mud");
				s.cylinder(0, 0, 2, 0, 0, "iron_block");
			}));
		}

		@Override
		public int length() {
			return 20 * 75;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 11, 0);
		}

		private void hand(Candidate c) {
			if (holder != null && body(holder) != null) {
				body(holder).getInventory().clearContent();
				body(holder).removeAllEffects();
			}
			holder = c;
			passed = age;
			if (c == null) return;
			ServerPlayer p = body(c);
			p.getInventory().clearContent();
			p.setItemSlot(EquipmentSlot.MAINHAND, item(level, "baked_potato"));
			p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 2000, 0, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.SPEED, 2000, 0, false, false));
			pop(c, "Du hast sie!", 0xFF7A2E);
			feet(c, "entity.item.pickup", 0.7);
			show.dirty();
		}

		@Override
		public boolean onAttack(Candidate c, ServerPlayer p, Entity target) {
			if (c != holder || !(target instanceof ServerPlayer t) || age - passed < 12) return false;
			Candidate to = show.of(t);
			if (to == null || isAway(to) || isSafe(to)) return false;
			// Whoever got rid of it cannot get it straight back.
			protect(c, 32);
			hand(to);
			push(t, t.position().subtract(p.position()), 0.3, 0.2);
			return false;
		}

		@Override
		protected void run() {
			fence(16);
			List<Candidate> here = alive();
			if (holder != null && (body(holder) == null || isAway(holder))) hand(null);
			if (holder == null) {
				if (here.size() < 2 || age - passed < 40) return;
				hand(show.pick(here));
				until = age + 20 * (11 + random.nextInt(9));
			}
			int left = until - age;
			if (age % Math.clamp(left / 14, 2, 20) == 0) noise(local(body(holder).position()).x, 1, local(body(holder).position()).z, "block.note_block.hat", 1.2, 1.9 - Math.min(1, left / 300.0));
			if (age % 3 == 0) Props.puff(level, left < 80 ? ParticleTypes.FLAME : ParticleTypes.SMOKE, body(holder).position().add(0, 2.2, 0), 3, 0.15, 0.02);
			if (age % 20 == 0) for (Candidate c : here) if (c != holder) add(c, 1);
			if (left > 0) return;
			Candidate c = holder;
			Vec3 at = body(c).position();
			Props.puff(level, ParticleTypes.EXPLOSION_EMITTER, at.add(0, 1, 0), 1, 0, 0);
			Props.sound(level, at, "entity.generic.explode", 1.4, 1.1);
			hand(null);
			add(c, -5);
			back(c, 50);
			show.crowd("laugh", 0.8);
		}

		@Override
		protected String goal(Candidate c) {
			return c == holder ? "Hau sie jemandem weiter!" : holder == null ? "" : holder.name + " hat die Kartoffel";
		}

		@Override
		protected List<String> goalIcons(Candidate c) {
			return c == holder ? List.of("baked_potato") : List.of();
		}
	}
}
