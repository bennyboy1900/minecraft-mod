package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The slime that eats everything. Climbing and creeping happen on the client. */
final class VenomKit extends Kit {
	private static final int[] WAIT = {9, 90, 0, 120, 0};
	private int puddle = -1, shield = -1;
	private final List<Projectile> caught = new ArrayList<>();

	VenomKit(Heroes run) {
		super(run, Hero.VENOM);
	}

	@Override
	int wait(int power) {
		return WAIT[power];
	}

	@Override
	void passive() {
		puddle = -1;
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.3);
		run.add(p, Attributes.JUMP_STRENGTH, 0.22);
		run.add(p, Attributes.STEP_HEIGHT, 0.5);
		run.multiply(p, Attributes.SCALE, hero.size);
	}

	@Override
	float hurt(DamageSource source, float amount) {
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypes.SONIC_BOOM)) {
			flinch();
			return amount * 2;
		}
		if (puddle >= 0) return amount * 0.25F;
		return amount * 0.6F;
	}

	private void flinch() {
		if (run.time % 10 != 0) return;
		act("venom_flinch", 14);
		hear("screech", 0.8, 1.3);
	}

	/** A bell or a note block close by. */
	void noise(Vec3 at) {
		if (at.distanceTo(p.position()) > 14 || asleep() || ulting) return;
		act("venom_flinch", 26);
		hear("screech", 1, 1.3);
		run.quake(p.position(), 0.7);
		p.hurtServer(level(), level().damageSources().sonicBoom(p), 2.5F);
		if (puddle >= 0) moveReleased(0);
	}

	@Override
	void tick() {
		if (run.time % 12 == 0 && !p.isOnFire()) p.heal(1);
		if (shield > run.time) shield();
		if (puddle >= 0) creep();
	}

	// ------------------------------------------------------------------ claws

	/** The arm gets long and comes in a bow. */
	@Override
	boolean punch() {
		if (puddle >= 0) return false;
		int next = step(4, 30);
		if (next == 3) {
			LivingEntity e = run.aimed(this, 7, 0.8, o -> o.getBbWidth() < 2 && !(o instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon));
			if (e != null) {
				bite(e);
				return false;
			}
			again(next = 0);
		}
		int step = next;
		act("venom_" + step, 13);
		hear("claw", 0.9, 0.9 + run.random.nextDouble() * 0.2);
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("step", step);
		run.showAll("hero_claw", tag);
		run.later(3, () -> {
			Vec3 look = look(), eye = p.getEyePosition(), side = side().scale(step == 0 ? -0.4 : step == 1 ? 0.4 : 0);
			boolean any = false;
			for (LivingEntity e : run.foes(this, eye, 6.4)) {
				Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
				if (to.length() > 2 && to.normalize().dot(look) < (step == 2 ? 0.8 : 0.35) || !p.hasLineOfSight(e)) continue;
				run.strike(this, e, step == 2 ? 13 : 9, step == 2 ? look.multiply(1, 0, 1).normalize().scale(1.4).add(0, 0.5, 0) : side.add(look.scale(0.25)).add(0, 0.25, 0), any ? 0 : 2);
				run.particles(level(), ParticleTypes.SQUID_INK, e.getBoundingBox().getCenter(), 4, 0.2, 0.03);
				any = true;
			}
			if (any) hear("hit", 0.8, 0.9);
		});
		return true;
	}

	/** Pulled close by a tentacle, and then the big mouth. Whatever it takes it keeps. */
	private void bite(LivingEntity e) {
		act("venom_bite", 24);
		run.rest(this, Hero.PUNCH, 24);
		hear("slime", 1, 1.2);
		run.web(this, "tentacle0", null, e, 12);
		boolean holds = !(e instanceof net.minecraft.server.level.ServerPlayer);
		if (holds) run.hold(e);
		Vec3 from = e.position();
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!e.isAlive() || !p.isAlive() || p.level() != e.level()) return true;
				if (holds) run.put(e, from.lerp(p.position().add(flat().scale(1.25)).add(0, 0.35, 0), Math.min(1, age * age / 49.0)));
				else if (age == 2) run.launch((net.minecraft.server.level.ServerPlayer) e, p.position().subtract(e.position()).scale(0.3).add(0, 0.2, 0));
				if (age != 11) return age > 15;
				hear("screech", 0.7, 0.8);
				hear("hit", 1.1, 0.8);
				run.burst("slime", e.getBoundingBox().getCenter(), 0.8);
				run.quake(p.position(), 0.4);
				p.heal(6);
				if (holds) run.release(e);
				run.strike(VenomKit.this, e, 19, flat().scale(1.3).add(0, 0.5, 0), 3);
				return true;
			}

			@Override
			public void end() {
				if (holds && age != 11) run.release(e);
			}
		});
	}

	// ------------------------------------------------------------------ tentacles

	@Override
	boolean skill() {
		if (puddle >= 0) return false;
		List<LivingEntity> prey = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			LivingEntity e = run.aimed(this, 18, 0.95, o -> !prey.contains(o) && !(o instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon));
			if (e != null) prey.add(e);
		}
		act("venom_tentacles", 40);
		hear("slime", 1.2, 0.9);
		hear("screech", 0.6, 1.1);
		for (int i = 0; i < 4; i++) run.web(this, "tentacle" + i, i < prey.size() ? null : p.getEyePosition().add(look().scale(6)).add(side().scale((i - 1.5) * 2)), i < prey.size() ? prey.get(i) : null, 40);
		if (prey.isEmpty()) return true;
		ServerLevel level = level();
		run.fresh.add(new Heroes.Move() {
			final Map<LivingEntity, Vec3> from = new HashMap<>();
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (age == 6) for (LivingEntity e : prey) {
					if (!e.isAlive()) continue;
					from.put(e, e.position());
					if (!(e instanceof net.minecraft.server.level.ServerPlayer)) run.hold(e);
					run.hear(level, e.position(), "web_hit", 0.6, 0.7);
				}
				Vec3 middle = p.getEyePosition().add(look().scale(6)).add(0, 1.4, 0);
				if (age > 6) for (int i = 0; i < prey.size(); i++) {
					LivingEntity e = prey.get(i);
					if (!e.isAlive() || !from.containsKey(e)) continue;
					double t = Math.min(1, (age - 6) / 12.0), k = Math.clamp((age - 26) / 4.0, 0, 1), a = i * Math.PI / 2 + 0.5;
					// First apart like a bow being drawn, then together.
					Vec3 wide = middle.add(side().scale(Math.cos(a) * 4.4 * (1 - k * 0.92))).add(0, Math.sin(a) * 2.4 * (1 - k * 0.9), 0);
					run.put(e, from.get(e).lerp(wide, t * t * (3 - 2 * t)));
				}
				if (age < 30) return false;
				hear("gather", 1.4, 1);
				hear("smash", 1.1, 1);
				run.quake(middle, 1.1);
				run.burst("slime", middle, 2.4);
				run.farParticles(level, ParticleTypes.EXPLOSION, middle, 2, 0.5, 0);
				for (int i = 0; i < prey.size(); i++) {
					LivingEntity e = prey.get(i);
					run.release(e);
					double a = i * Math.PI / 2 + 0.5;
					if (e.isAlive()) run.strike(VenomKit.this, e, 12 + prey.size() * 3, side().scale(Math.cos(a) * 0.7).add(look().multiply(1, 0, 1).scale(0.4)).add(0, 0.55, 0), i == 0 ? 3 : 0);
				}
				prey.clear();
				return true;
			}

			@Override
			public void end() {
				prey.forEach(run::release);
			}
		});
		return true;
	}

	// ------------------------------------------------------------------ puddle

	@Override
	boolean move() {
		if (puddle >= 0) return false;
		puddle = 0;
		hear("slime", 1, 0.8);
		// Through every gap.
		run.multiply(p, Attributes.SCALE, 0.16);
		run.multiply(p, Attributes.SNEAKING_SPEED, 3);
		slime(1.6, 400);
		return false;
	}

	private void slime(double r, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putDouble("r", r);
		tag.putInt("ticks", ticks);
		run.showAll("hero_slime", tag);
	}

	/** Standing still it runs apart, on the move it stays together. */
	private double wide;

	private void creep() {
		puddle++;
		boolean moves = p.getKnownMovement().horizontalDistance() > 0.06 || Math.abs(p.getKnownMovement().y) > 0.1;
		double goal = Math.min(8, 1.6 + puddle * 0.09);
		if (moves) goal = Math.min(goal, 3);
		wide = puddle < 3 ? 1.6 : wide + Math.clamp(goal - wide, -0.22, 0.14);
		if (puddle % 3 == 0) slime(wide, 60);
		if (puddle % 26 == 0) hear("spread", 0.7, 0.9 + run.random.nextDouble() * 0.2);
		if (puddle % 10 == 0) for (LivingEntity e : run.foes(this, p.position(), wide)) {
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 3, false, false));
			run.strike(this, e, 1, Vec3.ZERO);
		}
	}

	@Override
	void moveReleased(int ticks) {
		if (puddle < 0) return;
		ServerLevel level = level();
		double r = wide + 0.8;
		boolean big = puddle > 12;
		puddle = -1;
		Vec3 middle = p.position();
		hear("gather", big ? 1.3 : 0.6, 1);
		slime(0, 6);
		if (big) {
			run.quake(middle, 0.9);
			run.burst("slime", middle.add(0, 0.6, 0), 1 + r * 0.25);
			for (LivingEntity e : run.foes(this, middle, r)) {
				Vec3 way = middle.subtract(e.position());
				run.strike(this, e, 9, way.multiply(1, 0, 1).scale(0.3).add(0, 0.5, 0), 0);
			}
			level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(r)).forEach(i -> run.push(i, middle.subtract(i.position()).scale(0.22).add(0, 0.2, 0)));
			int torn = 0;
			for (int i = 0; i < 160 && torn < 6 + r * 2; i++) {
				double a = run.random.nextDouble() * 6.28, d = Math.sqrt(run.random.nextDouble()) * r;
				BlockPos pos = Heroes.floor(level, middle.x + Math.cos(a) * d, middle.y, middle.z + Math.sin(a) * d, 3, 3);
				if (pos == null || d < 1.4) continue;
				BlockState state = level.getBlockState(pos);
				if (state.getDestroySpeed(level, pos) > 0.65 || state.is(net.minecraft.world.level.block.Blocks.FARMLAND)) continue;
				if (run.smash(level, pos, middle.subtract(Vec3.atCenterOf(pos)).scale(0.16).add(0, 0.42, 0), 0.65)) torn++;
			}
		}
		// Up out of the middle of it.
		run.multiply(p, Attributes.SCALE, hero.size);
		run.multiply(p, Attributes.SNEAKING_SPEED, 1);
		if (Heroes.room(level, middle.add(0, 0.2, 0), 2.3) < 2.2) squeezeOut(level, middle);
		run.launch(p, p.getKnownMovement().multiply(0.8, 0, 0.8).add(0, big ? 1.25 : 0.4, 0));
		act("venom_rise", 18);
		wide = 1.6;
	}

	/** In a narrow place the slime makes itself room. */
	private void squeezeOut(ServerLevel level, Vec3 at) {
		double w = 0.36;
		run.clear(level, new net.minecraft.world.phys.AABB(at.x - w, at.y + 0.05, at.z - w, at.x + w, at.y + 2.15, at.z + w), null, 5);
	}

	// ------------------------------------------------------------------ shield

	@Override
	boolean guard() {
		if (puddle >= 0) return false;
		shield = run.time + 60;
		act("venom_shield", 60);
		run.cover(p, "wall", 60);
		hear("slime", 1.2, 0.7);
		return true;
	}

	private void shield() {
		Vec3 look = look(), at = p.getEyePosition().add(look.scale(1.4));
		for (Projectile shot : Heroes.shots(level(), at, 2.3, p)) {
			if (caught.contains(shot)) continue;
			caught.add(shot);
			hear("web_hit", 0.8, 0.7);
			Vec3 stuck = at.subtract(shot.position()).scale(0.5).add(shot.position());
			shot.setPos(stuck.x, stuck.y, stuck.z);
			shot.setDeltaMovement(0, 0, 0);
			shot.setNoGravity(true);
			shot.needsSync = true;
		}
		for (LivingEntity e : run.foes(this, at, 1.6)) if (run.time % 8 == 0) run.strike(this, e, 2, look.multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.25, 0));
		if (shield - run.time > 1) {
			for (Projectile shot : caught) if (shot.isAlive()) {
				shot.setDeltaMovement(0, 0, 0);
				shot.needsSync = true;
			}
			return;
		}
		spit();
	}

	private void spit() {
		int n = 0;
		for (Projectile shot : caught) {
			if (!shot.isAlive()) continue;
			shot.setNoGravity(false);
			run.later(n++ * 2, () -> {
				run.turnBack(this, shot, 2);
				hear("web", 0.7, 0.7);
			});
		}
		if (n > 0) act("venom_spit", 12);
		caught.clear();
		shield = -1;
	}

	// ------------------------------------------------------------------ all of this is mine

	@Override
	boolean ulti() {
		ServerLevel level = level();
		if (puddle >= 0) moveReleased(0);
		ulting = true;
		puddle = -1;
		Vec3 home = p.position();
		BlockPos ground = Heroes.floor(level, home.x, home.y + 0.5, home.z, 0, 12);
		Vec3 middle = ground == null ? home : Vec3.atBottomCenterOf(ground.above());
		run.hang(this, middle, 80);
		run.film(this, "above", 74, middle, null);
		run.multiply(p, Attributes.SCALE, 0.16);
		hear("spread", 1.6, 0.8);
		hear("screech", 0.8, 0.8);
		run.fresh.add(new Heroes.Move() {
			final Map<LivingEntity, Vec3> held = new HashMap<>();
			Vec3 chosen;
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				double r = Math.min(15, 2 + age * 0.62);
				if (age <= 56 && age % 2 == 0) slime(r, 60);
				if (age % 20 == 10 && age < 60) hear("spread", 1.2, 0.7 + age * 0.004);
				if (age < 56 && age % 3 == 0) for (LivingEntity e : run.foes(VenomKit.this, middle, r)) {
					if (held.containsKey(e) || e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) continue;
					held.put(e, e.position());
					if (!(e instanceof net.minecraft.server.level.ServerPlayer)) run.hold(e);
					e.setPermanentlyInvulnerable(false);
					run.cover(e, "hands", 70 - age);
					run.hear(level, e.position(), "web_hit", 0.8, 0.6);
				}
				if (age == 56) {
					hear("gather", 1.8, 0.8);
					slime(1, 12);
				}
				if (age > 56) held.forEach((e, at) -> {
					if (e.isAlive()) run.put(e, at.lerp(middle.add(0, 0.4, 0), Math.min(1, Math.pow((age - 56) / 8.0, 2))));
				});
				if (age < 65) return false;
				if (age == 65) {
					Vec3 up = middle.add(0, 1, 0);
					run.hear(level, up, "slam", 1.6, 0.9);
					hear("screech", 1.6, 0.75);
					run.quake(middle, 1.5);
					run.burst("slime", up, 5);
					run.farParticles(level, ParticleTypes.EXPLOSION, up, 5, 1.2, 0);
					double room = Heroes.room(level, middle.add(0, 0.1, 0), 5);
					run.multiply(p, Attributes.SCALE, Math.clamp(room / 1.9, 1, 2.3));
					slime(0, 6);
					run.hang(VenomKit.this, middle, 26);
					act("venom_giant", 26);
					for (LivingEntity e : held.keySet()) {
						run.release(e);
						if (!e.isAlive()) continue;
						double a = run.random.nextDouble() * 6.28;
						run.ultiHit(VenomKit.this, e, 30, new Vec3(Math.cos(a) * 1.3, 0.9, Math.sin(a) * 1.3));
					}
					if (star != null) {
						// Everybody else has gone into the slime. Nothing of them lies in the picture.
						for (LivingEntity e : held.keySet()) if (e != star && !e.isAlive() && !(e instanceof net.minecraft.server.level.ServerPlayer)) e.discard();
						// The one that is left lands right in front of it, and the camera stays with both.
						chosen = star.position();
						run.stage(VenomKit.this, Heroes.open(level, middle, p.getYRot(), 7, 0), DONE + 30);
						run.film(VenomKit.this, "feast", DONE + 12, middle, star);
					}
				}
				if (chosen != null && star != null && star.isAlive()) {
					double t = Math.min(1, (age - 65) / 9.0), far = p.getBbWidth() * 0.5 + star.getBbWidth() * 0.5 + 0.3;
					run.carry(star, chosen.lerp(middle.add(flat().scale(far)), t).add(0, Math.sin(Math.PI * t) * 0.6, 0), true);
				}
				return age >= (star != null ? 77 : 84);
			}

			@Override
			public void end() {
				held.keySet().forEach(run::release);
				// Once it stands again there is no slime left to hide, and the body would only flicker.
				if (age < 65) slime(0, 1);
				if (star != null && p.isAlive() && p.level() == level) finisher(level, middle);
				else {
					run.finishStar(VenomKit.this, null);
					run.hangOff(VenomKit.this);
					ulting = false;
					run.later(60, () -> run.multiply(p, Attributes.SCALE, hero.size));
				}
			}
		});
		return true;
	}

	/** When the teeth close, when it goes down, and when everything is over. The way there is drawn by the clients. */
	private static final int FEED = 26, BITE = 36, GULP = 54, DONE = 84;

	/** In one piece: taken with both hands, lifted to the face, and head first into the mouth. */
	private void finisher(ServerLevel level, Vec3 home) {
		LivingEntity e = star;
		Vec3 front = home.add(flat().scale(p.getBbWidth() * 0.5 + e.getBbWidth() * 0.5 + 0.3));
		run.hang(this, home, DONE + 4);
		act("venom_swallow", DONE);
		run.eat(e, p, DONE + 10);
		hear("slime", 1, 0.7);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (star != null && e.isAlive()) run.carry(e, front, true);
				if (age == 15) hear("screech", 0.8, 0.8);
				if (age == FEED) hear("slime", 1, 0.9);
				if (age == BITE) {
					hear("hit", 1.3, 0.65);
					run.quake(home, 0.4);
				}
				if (age == GULP) {
					hear("swallow", 1.5, 1);
					// What it had on it simply lies there.
					run.finishStar(VenomKit.this, front.add(0, 0.1, 0));
				}
				return age >= DONE;
			}

			@Override
			public void end() {
				run.finishStar(VenomKit.this, front);
				run.hangOff(VenomKit.this);
				run.multiply(p, Attributes.SCALE, hero.size);
				ulting = false;
			}
		});
	}
	@Override
	void end() {
		for (Projectile shot : caught) shot.setNoGravity(false);
		caught.clear();
	}
}
