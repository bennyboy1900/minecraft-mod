package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Climbs, swings, and never lets anybody touch the ground. The climbing and swinging itself happens on the client. */
final class SpiderKit extends Kit {
	private static final int[] WAIT = {7, 26, 0, 34, 0};
	/** Whoever hangs on the web in the hand, and what else is stuck to it. */
	private Tow tow;
	private final Map<Integer, Integer> warned = new HashMap<>();

	SpiderKit(Heroes run) {
		super(run, Hero.SPIDER);
	}

	@Override
	int wait(int power) {
		return WAIT[power];
	}

	@Override
	void passive() {
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.3);
		run.add(p, Attributes.JUMP_STRENGTH, 0.16);
		run.multiply(p, Attributes.SNEAKING_SPEED, 1.6);
	}

	@Override
	float hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
		return amount * 0.75F;
	}

	@Override
	void tick() {
		if (run.time % 2 == 0) sense();
		if (mode.equals("swing") || mode.equals("soar")) fly();
		if (mode.equals("swing") && run.time % 9 == 0) hear("swing", 0.35, 0.9 + run.random.nextDouble() * 0.2);
	}

	private final Map<Integer, Integer> kicked = new HashMap<>();

	/** Both feet into whoever is in the way of a swing. */
	private void fly() {
		Vec3 v = p.getKnownMovement();
		if (v.length() < 0.7) return;
		for (LivingEntity e : run.foes(this, middle().add(v.scale(0.8)), 1.9)) {
			if (run.time - kicked.getOrDefault(e.getId(), -99) < 25) continue;
			kicked.put(e.getId(), run.time);
			act("spider_dive", 12);
			hear("hit", 1, 1.05);
			run.strike(this, e, 10, v.multiply(1, 0, 1).normalize().scale(1.5).add(0, 0.55, 0), 2);
			for (LivingEntity o : run.foes(this, e.position(), 2.5)) if (o != e) run.strike(this, o, 5, v.multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.4, 0));
			again(2);
			break;
		}
		if (kicked.size() > 40) kicked.values().removeIf(t -> run.time - t > 25);
	}

	/** Whatever flies towards the own body is noticed a moment before it hits. */
	private void sense() {
		Vec3 at = middle();
		for (Projectile shot : level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(26), e -> e.isAlive() && e.getOwner() != p)) {
			Vec3 v = shot.getDeltaMovement();
			if (v.lengthSqr() < 0.04 || run.time - warned.getOrDefault(shot.getId(), -99) < 40) continue;
			Vec3 to = at.subtract(shot.position());
			double when = to.dot(v) / v.lengthSqr();
			if (when < 0 || when > 17 || to.subtract(v.scale(when)).length() > 2.2 + when * 0.12) continue;
			warned.put(shot.getId(), run.time);
			CompoundTag tag = Run.at(shot.position());
			run.show(p, "hero_sense", tag);
			run.hearOnly(p, "sense", 0.8, 1);
			break;
		}
		if (warned.size() > 60) warned.values().removeIf(t -> run.time - t > 60);
	}

	// ------------------------------------------------------------------ fists

	/** Two punches, a kick, one that sends them up, and in the air it goes on. */
	@Override
	boolean punch() {
		if (tow != null) return false;
		LivingEntity e = run.aimed(this, 5.6, 0.65);
		boolean air = !p.onGround() && e != null && !e.onGround();
		if (air && combo < 3) again(3);
		int step = step(6, 26);
		if (!air && step > 3) again(step = 0);
		act("spider_" + step, step == 5 ? 12 : 9);
		if (step == 4) hear("web", 0.8, 1.2);
		run.sound(p, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 0.5F, 1.4F);
		if (e == null) return true;
		Vec3 flat = flat(), to = Heroes.out(p.position(), e, flat);
		if (e.distanceTo(p) > 2.4) run.launch(p, e.position().subtract(p.position()).scale(0.24).add(0, air ? 0.12 : 0.08, 0));
		LivingEntity who = e;
		int s = step;
		run.later(2, () -> {
			if (!who.isAlive() || who.level() != level()) return;
			hear(s >= 2 ? "hit" : "hit_light", 0.8, 0.95 + s * 0.05);
			switch (s) {
				case 0, 1 -> run.strike(this, who, 5, to.scale(0.12).add(0, 0.12, 0), 1);
				case 2 -> run.strike(this, who, 7, to.scale(0.3).add(0, 0.25, 0), 2);
				case 3 -> {
					// Up, and right behind it.
					run.strike(this, who, 7, new Vec3(0, 0.95, 0), 3);
					run.later(3, () -> run.launch(p, to.scale(0.1).add(0, 0.92, 0)));
				}
				case 4 -> {
					run.strike(this, who, 6, new Vec3(0, 0.16, 0), 1);
					hold(who, 14);
				}
				default -> {
					run.strike(this, who, 11, to.scale(0.5).add(0, -1.5, 0), 3);
					slam(who);
				}
			}
			if (s >= 3 && s < 5) floatOn(16);
		});
		return true;
	}

	/** Stays in the air for a moment so that the next blow can follow. */
	private void floatOn(int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("ticks", ticks);
		run.show(p, "hero_float", tag);
	}

	/** Threads from both sides keep somebody up in the air. */
	private void hold(LivingEntity e, int ticks) {
		if (run.holds(e) || !run.enemy(p, e) || e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) return;
		run.web(this, "hang", e.position().add(1.5, 6, 0.5), e, ticks);
		run.web(this, "hang", e.position().add(-1.2, 6, -0.8), e, ticks);
		run.cover(e, "web", ticks + 20);
		run.hold(e);
		e.setPermanentlyInvulnerable(false);
		run.later(ticks, () -> run.release(e));
	}

	private void slam(LivingEntity e) {
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!e.isAlive() || age > 30) return true;
				if (age < 5 || !e.onGround()) return false;
				ServerLevel level = (ServerLevel) e.level();
				run.hear(level, e.position(), "land", 1, 0.9);
				run.quake(e.position(), 0.6);
				run.dustRing(level, e.position(), 1.4, 18);
				for (LivingEntity o : run.foes(SpiderKit.this, e.position(), 3)) if (o != e) run.strike(SpiderKit.this, o, 4, Heroes.out(e.position(), o, Vec3.ZERO).scale(0.5).add(0, 0.35, 0));
				return true;
			}
		});
	}

	// ------------------------------------------------------------------ throwing webs

	/** Somebody hangs on the web and goes where the hero looks. */
	private final class Tow implements Heroes.Move {
		final LivingEntity prey;
		final double far;
		LivingEntity other;
		int age, free = -1;
		boolean over;

		Tow(LivingEntity prey) {
			this.prey = prey;
			far = Math.clamp(prey.distanceTo(p), 3.5, 11);
			run.web(SpiderKit.this, "tow", null, prey, 90);
			run.cover(prey, "web", 90);
		}

		@Override
		public boolean tick() {
			age++;
			if (over || !p.isAlive() || !prey.isAlive() || prey.level() != level() || age > 86) return true;
			if (free >= 0) return ++free > 24 || bounce();
			if (age < 4) return false;
			Vec3 want = p.getEyePosition().add(look().scale(far)).add(0, -prey.getBbHeight() / 2, 0), way = want.subtract(prey.position()).scale(0.34);
			if (way.length() > 1.6) way = way.normalize().scale(1.6);
			if (prey instanceof net.minecraft.server.level.ServerPlayer o) {
				if (age % 2 == 0) run.launch(o, way);
			} else {
				prey.setDeltaMovement(way);
				prey.needsSync = true;
				prey.resetFallDistance();
			}
			// Whoever is touched by it sticks to it.
			if (other == null && age > 6) for (LivingEntity e : run.foes(SpiderKit.this, prey.getBoundingBox().getCenter(), 1.9)) if (e != prey) {
				crash(e);
				return true;
			}
			return false;
		}

		void crash(LivingEntity e) {
			Vec3 at = prey.position().lerp(e.position(), 0.5).add(0, 1, 0);
			hear("web_wave", 0.9, 1.3);
			hear("hit", 1, 0.9);
			run.burst("web", at, 1.6);
			run.quake(at, 0.7);
			Vec3 d = Heroes.out(at, e, flat());
			run.strike(SpiderKit.this, prey, 12, d.scale(-0.6).add(0, 0.6, 0), 3);
			run.strike(SpiderKit.this, e, 12, d.scale(0.6).add(0, 0.6, 0), 3);
			run.cover(e, "web", 60);
			run.particles(level(), ParticleTypes.EXPLOSION, at, 1, 0, 0);
		}

		/** Let go of: against a wall it hurts. */
		boolean bounce() {
			if (!prey.horizontalCollision && !(prey.onGround() && free > 3)) {
				for (LivingEntity e : run.foes(SpiderKit.this, prey.getBoundingBox().getCenter(), 1.5)) if (e != prey) {
					crash(e);
					return true;
				}
				return false;
			}
			run.strike(SpiderKit.this, prey, 8, new Vec3(0, 0.3, 0), 2);
			run.dustRing(level(), prey.position(), 1, 12);
			run.quake(prey.position(), 0.4);
			hear("land", 0.8, 1.1);
			return true;
		}

		@Override
		public void end() {
			if (tow == this) tow = null;
			run.web(SpiderKit.this, "tow", null, prey, 0);
		}
	}

	@Override
	boolean skill() {
		if (tow != null) return false;
		LivingEntity e = run.aimed(this, 34, 0.16);
		act("spider_shoot", 10);
		hear("web", 1, 1);
		if (e != null) {
			hear("web_hit", 0.7, 1);
			tow = new Tow(e);
			run.fresh.add(tow);
			hit(2);
			return false;
		}
		Vec3 eye = p.getEyePosition();
		var wall = Heroes.wall(level(), eye, eye.add(look().scale(38)));
		run.web(this, "pull", wall.getLocation(), null, 14);
		if (wall.getType() == HitResult.Type.MISS) return true;
		// To the wall or on top of it.
		zip(wall.getLocation());
		return true;
	}

	private void zip(Vec3 to) {
		Vec3 way = to.subtract(p.getEyePosition());
		double far = way.length();
		run.launch(p, way.normalize().scale(Math.min(2.9, 0.5 + far * 0.13)).add(0, 0.25 + far * 0.008, 0));
		hear("web_pull", 0.9, 1);
		act("spider_zip", 16);
	}

	@Override
	void skillReleased(int ticks) {
		if (tow == null || tow.free >= 0) return;
		LivingEntity e = tow.prey;
		if (ticks <= 7) {
			// A short pull: the lighter one comes, and whoever runs ahead goes there.
			run.web(this, "tow", null, e, 8);
			if (held(Hero.HOLD_AHEAD) || e.getBbWidth() > 2.4) {
				zip(e.getBoundingBox().getCenter());
				kick(e);
				tow.over = true;
			} else {
				Vec3 way = p.position().add(flat().scale(1.8)).subtract(e.position());
				run.strike(this, e, 4, new Vec3(way.x * 0.17, 0.32 + Math.max(0, way.y) * 0.16, way.z * 0.17));
				hear("web_pull", 1, 1.1);
				act("spider_yank", 10);
				again(1);
				tow.over = true;
			}
			rest(24);
			return;
		}
		// A long one: thrown where the hero looks, or right into the next one there.
		LivingEntity next = run.aimed(this, 26, 0.3, o -> o != e);
		Vec3 way = next == null ? look().scale(2.1).add(0, 0.15, 0) : next.getBoundingBox().getCenter().subtract(e.getBoundingBox().getCenter()).scale(0.22).add(0, 0.08, 0);
		if (way.length() > 2.6) way = way.normalize().scale(2.6);
		if (next != null) run.web(this, "tow", null, next, 12);
		tow.free = 0;
		run.move(e, way.scale(1.25));
		hear("web_pull", 1, 0.8);
		act("spider_yank", 12);
		rest(26);
	}

	private void rest(int ticks) {
		run.rest(this, Hero.SKILL, ticks);
	}

	/** Feet first into whoever the web has pulled the hero to. */
	private void kick(LivingEntity e) {
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!e.isAlive() || age > 22 || !p.isAlive()) return true;
				if (p.getBoundingBox().inflate(1.2).intersects(e.getBoundingBox())) {
					act("spider_2", 9);
					hear("hit", 1, 1);
					run.strike(SpiderKit.this, e, 9, look().multiply(1, 0, 1).normalize().scale(1.1).add(0, 0.5, 0), 3);
					run.launch(p, new Vec3(0, 0.5, 0));
					again(2);
					return true;
				}
				return false;
			}
		});
	}

	@Override
	void action(String what, int value) {
		if (what.equals("flip")) {
			if (value == 1) act("spider_twist", 17);
			else if (value == 2) act("spider_star", 17);
			else act("spider_flip", 14);
			hear("flip", 0.7, 1);
		} else if (what.equals("roll")) {
			act("spider_roll", 12);
			hear("land", 0.4, 1.4);
		} else if (what.equals("thwip")) {
			hear("web", 0.7, 0.95 + run.random.nextDouble() * 0.15);
			act(value == 1 ? "spider_swing_l" : "spider_swing_r", 12);
		}
	}

	// ------------------------------------------------------------------ behind them

	@Override
	boolean guard() {
		LivingEntity e = Heroes.nearest(run.foes(this, p.position(), 7), p.position().add(flat().scale(1.5)));
		untouchable = run.time + 20;
		act("spider_back", 18);
		hear("flip", 0.9, 1);
		if (e == null) {
			run.launch(p, flat().scale(-0.7).add(0, 0.62, 0));
			return true;
		}
		Vec3 over = Heroes.out(p.position(), e, flat()), land = e.position().add(over.scale(1.9 + e.getBbWidth() / 2));
		Vec3 way = land.subtract(p.position());
		run.launch(p, new Vec3(way.x * 0.105, 0.55 + e.getBbHeight() * 0.09, way.z * 0.105));
		CompoundTag tag = new CompoundTag();
		tag.putInt("other", e.getId());
		tag.putInt("ticks", 24);
		run.show(p, "hero_face", tag);
		run.later(13, () -> {
			if (!e.isAlive() || !p.isAlive() || e.distanceTo(p) > 6) return;
			act("spider_2", 9);
			hear("hit", 1, 0.9);
			run.web(this, "tow", null, e, 5);
			run.strike(this, e, 10, over.scale(-0.35).add(0, 0.3, 0), 3);
			// From here on the next blow already sends it up.
			again(2);
		});
		return true;
	}

	// ------------------------------------------------------------------ everything in the web

	@Override
	boolean ulti() {
		ServerLevel level = level();
		double room = Heroes.room(level, p.position().add(0, 1.8, 0), 8);
		Vec3 home = p.position(), middle = home.add(0, Math.max(0.2, Math.min(5.5, room - 1.2)), 0);
		ulting = true;
		act("spider_ulti", 66);
		run.hang(this, middle, 72);
		run.film(this, "orbit", 66, middle.add(0, 1, 0), null);
		hear("web", 1, 0.8);
		CompoundTag star = Run.at(middle.add(0, 1, 0));
		ListTag ends = new ListTag();
		for (int i = 0; i < 8; i++) {
			double a = Math.PI * 2 * (i + 0.3) / 8, up = i % 2 == 0 ? 0.55 : 0.12;
			Vec3 from = middle.add(0, 1, 0), dir = new Vec3(Math.cos(a), up, Math.sin(a)).normalize();
			var wall = Heroes.wall(level, from, from.add(dir.scale(17)));
			ends.add(Run.at(wall.getLocation()));
		}
		star.put("ends", ends);
		star.putInt("entity", p.getId());
		star.putInt("ticks", 58);
		run.showAll("hero_star", star);
		for (int i = 0; i < 4; i++) run.later(i * 2, () -> hear("web", 0.7, 1.2));
		run.fresh.add(new Heroes.Move() {
			final List<LivingEntity> caught = new ArrayList<>();
			final Map<LivingEntity, Vec3> from = new HashMap<>();
			final Set<LivingEntity> hurt = new HashSet<>();
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (age == 9) for (LivingEntity e : run.foes(SpiderKit.this, middle, 17)) {
					if (caught.size() >= 26 || e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) continue;
					caught.add(e);
					from.put(e, e.position());
					int wait = caught.size() / 3;
					run.later(wait, () -> {
						run.web(SpiderKit.this, "tow", null, e, 48);
						run.cover(e, "cocoon", 60);
						if (caught.indexOf(e) % 3 == 0) run.hear(level, e.position(), "cocoon", 0.7, 0.9 + run.random.nextDouble() * 0.3);
					});
					if (!(e instanceof net.minecraft.server.level.ServerPlayer)) run.hold(e);
				}
				if (age > 14) for (int i = 0; i < caught.size(); i++) {
					LivingEntity e = caught.get(i);
					if (!e.isAlive()) continue;
					double a = i * 2.4 + Math.max(0, age - 34) * 0.12, t = Math.clamp((age - 14 - i % 5) / 14.0, 0, 1), k = Math.clamp((age - 40) / 9.0, 0, 1);
					double r = 4.6 - 3.1 * k * k + (i % 3) * 0.5 * (1 - k);
					Vec3 up = middle.add(Math.cos(a) * r, (i % 4 - 1) * 1.1 * (1 - k * 0.6) + 0.4, Math.sin(a) * r);
					t = 1 - (1 - t) * (1 - t);
					run.put(e, from.get(e).lerp(up, t));
				}
				if (age == 38) {
					hear("web_pull", 1, 0.6);
					run.cover(p, "cocoon", 12);
				}
				if (age < 50) return false;
				if (age == 50) {
					hear("web_wave", 1.4, 0.9);
					hear("finish", 1, 1);
					run.burst("web", middle.add(0, 1, 0), 5);
					run.quake(middle, 1.5);
					run.farParticles(level, ParticleTypes.EXPLOSION, middle.add(0, 1, 0), 6, 1.6, 0);
					for (LivingEntity e : caught) {
						run.release(e);
						if (!e.isAlive()) continue;
						Vec3 out = e.position().subtract(middle);
						out = (out.lengthSqr() < 0.1 ? look() : out.normalize());
						run.ultiHit(SpiderKit.this, e, 24, out.multiply(1, 0.3, 1).normalize().scale(2.4).add(0, 0.55, 0));
					}
					breeze(level, middle);
					if (star() != null) finisher(middle);
					else run.hangOff(SpiderKit.this);
				}
				return true;
			}

			private LivingEntity star() {
				return SpiderKit.this.star;
			}

			@Override
			public void end() {
				caught.forEach(run::release);
				if (SpiderKit.this.star == null) ulting = false;
			}
		});
		return true;
	}

	/** Leaves and glass do not survive the wave. */
	private void breeze(ServerLevel level, Vec3 at) {
		var pos = net.minecraft.core.BlockPos.containing(at);
		for (var b : net.minecraft.core.BlockPos.betweenClosed(pos.offset(-8, -5, -8), pos.offset(8, 5, 8))) {
			if (b.distSqr(pos) > 70) continue;
			var state = level.getBlockState(b);
			if (state.isAir() || state.getDestroySpeed(level, b) > 0.35 || !run.breaks(level, b, state) || !state.getFluidState().isEmpty()) continue;
			if (run.random.nextInt(3) == 0) run.smash(level, b.immutable(), Vec3.atCenterOf(b).subtract(at).normalize().scale(0.6).add(0, 0.3, 0), 1);
		}
	}

	/** When it hangs still, when the finger snaps, and when it flies. */
	private static final int STILL = 18, SNAP = 46, FLIES = 52;

	/** Upside down in front of the hero, one snap with the finger, and gone. */
	private void finisher(Vec3 middle) {
		ServerLevel level = level();
		LivingEntity e = star;
		run.stage(this, Heroes.open(level, middle, p.getYRot(), 16, 0), 160);
		Vec3 flat = flat(), begin = e.position(), spot = middle.add(flat.scale(2.1 + e.getBbWidth() / 2)).add(0, 0.9 - e.getBbHeight() / 2, 0);
		run.cover(e, "cocoon", 130);
		run.web(this, "ceiling", middle.add(0, Math.max(2.5, Heroes.room(level, middle.add(0, 1, 0), 9) + 1), 0), p, FLIES + 30);
		run.grip(e, null, Vec3.ZERO, 180, 0, FLIES + 10);
		run.hang(this, middle, 160);
		run.film(this, "side", FLIES + 2, middle.lerp(spot, 0.5).add(0, 0.9, 0), e);
		act("spider_finish", 120);
		hear("slow", 0.8, 1);
		run.fresh.add(new Heroes.Move() {
			int age;
			Heroes.Flight flight;

			@Override
			public boolean tick() {
				age++;
				if (e.isRemoved()) return true;
				if (age <= FLIES) {
					double t = Math.min(1, age / (double) STILL);
					// Lets it swing a little on its web, and stops that the moment the finger snaps.
					double sway = age > STILL && age < SNAP ? Math.sin((age - STILL) * 0.22) * 0.07 : 0;
					run.carry(e, begin.lerp(spot, t * t * (3 - 2 * t)).add(0, sway, 0), true);
					if (age == STILL) run.web(SpiderKit.this, "hang", e.position().add(0, Math.max(2, Heroes.room(level, e.position().add(0, e.getBbHeight(), 0), 8) + e.getBbHeight()), 0), e, FLIES - STILL);
					if (age == SNAP) hear("snap", 1.3, 1);
					return false;
				}
				if (flight == null) {
					hear("finish", 1.2, 1);
					run.burst("web", e.getBoundingBox().getCenter(), 3);
					run.quake(e.position(), 0.9);
					flight = run.new Flight(SpiderKit.this, e, 16);
					run.film(SpiderKit.this, "follow", 62, spot, e);
				}
				return flight.tick();
			}

			@Override
			public void end() {
				run.finishStar(SpiderKit.this, middle.add(flat.scale(1.5)));
				run.hangOff(SpiderKit.this);
				ulting = false;
			}
		});
	}
}
