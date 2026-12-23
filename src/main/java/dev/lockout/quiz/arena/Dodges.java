package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Games in which one gets out of the way. */
final class Dodges {
	private Dodges() {
	}

	static final class Laser extends Game {
		private Entity low, high;
		private final List<Entity> walls = new ArrayList<>();
		private final List<double[]> moving = new ArrayList<>();
		private double turn, back;

		@Override
		public Stagecraft set() {
			return Sets.of("future", "laser", s -> Sets.disc(s, 15, -1, "black_concrete*2 gray_concrete"));
		}

		@Override
		public int length() {
			return 20 * 70;
		}

		@Override
		public int par() {
			return 50;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index + 0.5, count, 8);
		}

		private static Vec3 circle(double index, int count, double radius) {
			return Game.circle(index * Math.PI * 2 / count, radius, 0);
		}

		@Override
		protected void begin() {
			low = showBlock("red_stained_glass", 0, 0.15, 0, 0.35, 0.35, 0.35);
			high = showBlock("light_blue_stained_glass", 0, 1.5, 0, 0.35, 0.35, 0.35);
			place();
		}

		private void place() {
			Beams.place(low, this, 0, 0.15, 0, turn, 30, 0.35);
			Beams.place(high, this, 0, 1.5, 0, back, 30, 0.35);
		}

		@Override
		protected void run() {
			fence(15.5);
			clock();
			turn += 0.024 + age / 60000.0;
			if (age > 240) back -= 0.02 + age / 70000.0;
			place();
			// Bars that cross the room, one after the other.
			if (age > 420 && age % Math.max(40, 100 - age / 25) == 0) {
				boolean jump = random.nextBoolean();
				double a = random.nextInt(4) * Math.PI / 2;
				walls.add(showBlock(jump ? "red_stained_glass" : "light_blue_stained_glass", Math.sin(a) * 16, jump ? 0.15 : 1.5, Math.cos(a) * 16, 0.35, 0.35, 0.35));
				moving.add(new double[] {a, 16, jump ? 0.15 : 1.5});
				noise(Math.sin(a) * 16, 1, Math.cos(a) * 16, "block.beacon.activate", 1, 1.8);
			}
			for (int i = moving.size() - 1; i >= 0; i--) {
				double[] m = moving.get(i);
				m[1] -= 0.17 + age / 14000.0;
				Beams.place(walls.get(i), this, Math.sin(m[0]) * m[1], m[2], Math.cos(m[0]) * m[1], m[0], 30, 0.35);
				if (m[1] < -16) {
					walls.remove(i).discard();
					moving.remove(i);
				}
			}
			for (Candidate c : alive()) {
				if (isSafe(c)) continue;
				ServerPlayer p = body(c);
				Vec3 me = local(p.position());
				double h = p.getBbHeight();
				boolean hit = Math.hypot(me.x, me.z) > 0.8 && (Beams.touches(me, h, 0, 0, turn, 15, 0.15, 0.35) || age > 240 && Beams.touches(me, h, 0, 0, back, 15, 1.5, 0.35));
				for (double[] m : moving) hit |= Beams.touches(me, h, Math.sin(m[0]) * m[1], Math.cos(m[0]) * m[1], m[0], 15, m[2], 0.35);
				if (!hit) continue;
				protect(c, 30);
				add(c, -3);
				push(p, me, 0.4, 0.3);
				feet(c, "entity.generic.hurt", 1);
				Props.puff(level, ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 1, 0), 30, 0.3, 0.3);
			}
		}
	}

	static final class Anvils extends Game {
		private final List<Object[]> falling = new ArrayList<>();
		private final List<Entity> gems = new ArrayList<>();

		@Override
		public Stagecraft set() {
			return Sets.of("yard", "anvils", s -> Sets.disc(s, 13, -1, "smooth_stone*4 light_gray_concrete"));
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
			return circle(index, count, 8, 0);
		}

		@Override
		protected void run() {
			fence(13.5);
			clock();
			if (age % 40 == 0 && gems.size() < 4 + players.size()) {
				Vec3 p = circle(random.nextDouble() * 6.28, random.nextDouble() * 12, 0.5);
				gems.add(show("diamond", p.x, 0.5, p.z, 0.8));
			}
			int every = Math.max(2, 13 - age / 110);
			if (age % every == 0) {
				List<Candidate> here = alive();
				boolean aimed = !here.isEmpty() && random.nextInt(3) == 0;
				Vec3 p = aimed ? local(show.player(show.pick(here)).position()) : circle(random.nextDouble() * 6.28, Math.sqrt(random.nextDouble()) * 13, 0);
				falling.add(new Object[] {new double[] {p.x, 20, p.z, 0}, showBlock("red_stained_glass", p.x, 0.02, p.z, 1.7, 0.03, 1.7), showBlock("anvil", p.x, 20, p.z, 1.5, 1.5, 1.5)});
			}
			falling.removeIf(f -> {
				double[] m = (double[]) f[0];
				m[3] += 0.034;
				m[1] -= m[3];
				move((Entity) f[2], m[0], Math.max(0, m[1]), m[2]);
				if (m[1] > 0) return false;
				((Entity) f[1]).discard();
				((Entity) f[2]).discard();
				noise(m[0], 0, m[2], "block.anvil.land", 0.35, 0.8 + random.nextDouble() * 0.4);
				Props.puff(level, ParticleTypes.CLOUD, at(m[0], 0.2, m[2]), 10, 0.4, 0.05);
				for (Candidate c : alive()) {
					Vec3 me = local(body(c).position());
					if (isSafe(c) || Math.abs(me.x - m[0]) > 1.05 || Math.abs(me.z - m[2]) > 1.05 || me.y > 1.5) continue;
					protect(c, 30);
					add(c, -3);
					push(body(c), me.subtract(m[0], 0, m[2]), 0.5, 0.35);
				}
				return true;
			});
			gems.removeIf(g -> {
				for (Candidate c : alive()) if (body(c).position().distanceToSqr(g.position().subtract(0, 0.5, 0)) < 1.5) {
					add(c, 3);
					g.discard();
					return true;
				}
				return false;
			});
		}
	}
}
