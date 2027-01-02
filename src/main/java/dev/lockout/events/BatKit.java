package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** No powers at all, but a belt. Gliding and the way along the cable happen on the client. */
final class BatKit extends Kit {
	private static final int[] WAIT = {13, 0, 16, 0, 0};
	private static final int[] GADGET = {110, 60, 140};
	private static final int NIGHT = 240;
	int belt;
	private final int[] beltReady = new int[3];
	private int stance = -1, night = -1;
	/** Middle of the smoke and until when it hangs there. Whoever stands in it sees nothing coming. */
	private Vec3 smoke;
	private int smokeUntil;

	BatKit(Heroes run) {
		super(run, Hero.BATMAN);
	}

	@Override
	int wait(int power) {
		return night >= 0 ? WAIT[power] / 2 : WAIT[power];
	}

	@Override
	void passive() {
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.25);
		run.add(p, Attributes.JUMP_STRENGTH, 0.12);
		run.multiply(p, Attributes.SNEAKING_SPEED, 1.7);
	}

	private boolean behind(LivingEntity e) {
		if (smoke != null && run.time < smokeUntil && e.position().distanceTo(smoke) < 6) return true;
		Vec3 to = e.position().subtract(p.position()).multiply(1, 0, 1);
		return to.lengthSqr() > 0.01 && Vec3.directionFromRotation(0, e.getYHeadRot()).dot(to.normalize()) > 0.35;
	}

	/** Four times as much from behind. */
	private boolean cut(LivingEntity e, double damage, Vec3 motion, int stop) {
		boolean back = behind(e);
		if (back) {
			run.particles(level(), ParticleTypes.ENCHANTED_HIT, e.getBoundingBox().getCenter(), 16, 0.3, 0.4);
			hear("slice", 0.5, 1.2);
		}
		double all = damage * (back ? 4 : 1);
		if (night >= 0) {
			run.ultiHit(this, e, all, motion);
			return true;
		}
		return run.strike(this, e, all, motion, back ? Math.max(2, stop) : stop);
	}

	@Override
	float deals(LivingEntity victim, DamageSource source, float amount) {
		return source.getDirectEntity() == p && source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) && !striking && behind(victim) ? amount * 4 : amount;
	}

	private boolean striking;

	@Override
	float hurt(DamageSource source, float amount) {
		Entity by = source.getEntity();
		if (stance > run.time && by != null && by != p) {
			counter(by, source.getDirectEntity());
			return 0;
		}
		return amount * 0.8F;
	}

	@Override
	void tick() {
		if (stance > run.time) for (Projectile shot : Heroes.shots(level(), middle(), 3, p)) {
			run.turnBack(this, shot, 1.9);
			hear("clank", 1, 1.3);
			act("bat_bat", 10);
			stance = run.time + 6;
			ready[Hero.GUARD] = run.time + 4;
			hit(4);
		}
		if (smoke != null && run.time < smokeUntil) fog();
		if (night >= 0) night();
		if (mode.equals("glide") && run.time % 30 == 0) hear("cape", 0.2, 0.8);
	}

	@Override
	void action(String what, int value) {
		if (what.equals("belt")) {
			belt = Math.clamp(value, 0, 2);
			run.hearOnly(p, "tap", 0.8, 1.3);
			showBelt();
		} else if (what.equals("boost")) {
			hear("cape", 1, 1);
			act("bat_boost", 14);
			run.dustRing(level(), p.position(), 0.8, 10);
		}
	}

	private void showBelt() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("belt", belt);
		run.show(p, "hero_belt", tag);
		int left = beltReady[belt] - run.time;
		run.cooldown(p, hero.power(Hero.SKILL), Math.max(1, left));
	}

	// ------------------------------------------------------------------ blades

	@Override
	boolean punch() {
		if (melee()) return false;
		left = !left;
		act(left ? "bat_throw_l" : "bat_throw_r", 10);
		hear("blade", 0.8, 0.95 + run.random.nextDouble() * 0.15);
		int blades = night >= 0 ? 3 : 1;
		List<LivingEntity> taken = new ArrayList<>();
		for (int i = 0; i < blades; i++) {
			LivingEntity e = run.aimed(this, 34, night >= 0 ? 0.5 : 0.22, o -> !taken.contains(o));
			if (e == null && !taken.isEmpty()) e = taken.get(i % taken.size());
			if (e != null) taken.add(e);
			double spread = blades == 1 ? left ? -0.35 : 0.35 : (i - 1) * 0.6;
			run.fresh.add(new Blade(e, look().add(side().scale(spread)).normalize()));
		}
		return true;
	}

	private boolean left;

	/** Close up there is no need for a blade: elbow, fist, a kick out of a turn, and one under the chin. */
	private boolean melee() {
		LivingEntity e = run.aimed(this, night >= 0 ? 6 : 4.2, 0.7);
		if (e == null) return false;
		int step = step(4, 30);
		act("bat_melee_" + step, 11);
		run.sound(p, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 0.5F, 1.1F);
		Vec3 to = Heroes.out(p.position(), e, flat());
		if (e.distanceTo(p) > 1.9) run.launch(p, e.position().subtract(p.position()).scale(0.25).add(0, 0.06, 0));
		run.later(step == 2 ? 4 : 2, () -> {
			if (!e.isAlive() || !p.isAlive() || e.distanceTo(p) > 6) return;
			hear(step > 1 ? "hit" : "hit_light", 0.9, 0.9 + step * 0.05);
			striking = true;
			switch (step) {
				case 0, 1 -> cut(e, 6, to.scale(0.1).add(0, 0.1, 0), 1);
				case 2 -> cut(e, 9, to.scale(1.1).add(0, 0.25, 0), 2);
				default -> {
					cut(e, 11, to.scale(0.25).add(0, 0.95, 0), 3);
					hear("cape", 0.6, 1.2);
				}
			}
			striking = false;
		});
		run.rest(this, Hero.PUNCH, step == 3 ? 13 : 8);
		return true;
	}

	/** Three targets, then home. */
	private final class Blade implements Heroes.Move {
		final int id = run.id();
		final ServerLevel level = level();
		final List<LivingEntity> done = new ArrayList<>();
		LivingEntity target;
		Vec3 at = p.getEyePosition().add(look().scale(0.5)).add(0, -0.25, 0), way;
		int age;
		boolean home;

		Blade(LivingEntity target, Vec3 way) {
			this.target = target;
			this.way = way;
		}

		@Override
		public boolean tick() {
			age++;
			if (!p.isAlive() || p.level() != level || age > 120) return true;
			if (target != null && !target.isAlive()) target = null;
			if (target == null && !home && age > 10) next();
			Vec3 goal = home ? p.getEyePosition().add(0, -0.3, 0) : target != null ? target.getBoundingBox().getCenter() : null;
			if (goal != null) {
				Vec3 want = goal.subtract(at).normalize();
				double turn = home ? 0.5 : 0.42, angle = Math.acos(Math.clamp(way.dot(want), -1, 1));
				way = angle < turn ? want : way.lerp(want, turn / angle).normalize();
			}
			Vec3 before = at;
			at = at.add(way.scale(1.35));
			var wall = Heroes.wall(level, before, at);
			if (wall.getType() != HitResult.Type.MISS && !home) {
				at = wall.getLocation().subtract(way.scale(0.1));
				run.particles(level, ParticleTypes.CRIT, at, 6, 0.05, 0.2);
				run.hear(level, at, "clank", 0.4, 1.6);
				home = target == null || age > 14;
				way = way.scale(-1).add(0, 0.4, 0).normalize();
			}
			run.fly(id, "blade", at, way);
			if (home) return at.distanceTo(p.getEyePosition()) < 1.6;
			for (double d = 0; d <= 1; d += 0.34) for (LivingEntity e : Heroes.near(level, before.lerp(at, d), 0.75)) {
				if (done.contains(e) || !run.enemy(p, e)) continue;
				done.add(e);
				run.hear(level, at, "blade_hit", 0.8, 0.95 + done.size() * 0.1);
				striking = true;
				cut(e, 7, way.multiply(1, 0, 1).scale(0.35).add(0, 0.18, 0), 1);
				striking = false;
				target = null;
				if (done.size() >= 3) home = true;
				else next();
				return false;
			}
			return false;
		}

		private void next() {
			target = run.foes(BatKit.this, at, 11).stream().filter(e -> !done.contains(e) && Heroes.wall(level, at, e.getBoundingBox().getCenter()).getType() == HitResult.Type.MISS).min(Comparator.comparingDouble(e -> e.distanceToSqr(at))).orElse(null);
			if (target == null && (age > 16 || !done.isEmpty())) home = true;
		}

		@Override
		public void end() {
			run.flyEnd(id);
			if (home && p.isAlive() && age < 119) run.hearOnly(p, "tap", 0.5, 1.7);
		}
	}

	// ------------------------------------------------------------------ belt

	/** The key opens the wheel when it is held, so the gadget comes when it is let go. */
	@Override
	boolean skill() {
		return false;
	}

	@Override
	void skillReleased(int ticks) {
		if (ticks > 6) return;
		if (run.time < beltReady[belt]) {
			run.hearOnly(p, "tap", 0.6, 0.6);
			return;
		}
		int wait = night >= 0 ? GADGET[belt] / 3 : GADGET[belt];
		beltReady[belt] = run.time + wait;
		run.cooldown(p, hero.power(Hero.SKILL), wait);
		act("bat_throw_r", 12);
		switch (belt) {
			case 0 -> smokeBomb();
			case 1 -> charge();
			default -> bats();
		}
	}

	/** Something thrown in a bow. */
	private abstract class Thrown implements Heroes.Move {
		final int id = run.id();
		final String kind;
		final ServerLevel level = level();
		Vec3 at = p.getEyePosition().add(look().scale(0.6)), way = look().scale(1.25).add(0, 0.18, 0);
		int age;

		Thrown(String kind) {
			this.kind = kind;
			hear("blade", 0.6, 0.7);
		}

		@Override
		public boolean tick() {
			age++;
			Vec3 before = at;
			way = way.add(0, -0.05, 0);
			at = at.add(way);
			var wall = Heroes.wall(level, before, at);
			LivingEntity body = Heroes.nearest(run.foes(BatKit.this, before.lerp(at, 0.5), 0.9), at);
			if (wall.getType() != HitResult.Type.MISS) at = wall.getLocation().subtract(way.normalize().scale(0.12));
			run.fly(id, kind, at, way.normalize());
			if (body == null && wall.getType() == HitResult.Type.MISS && age < 80) return false;
			land(body);
			return true;
		}

		abstract void land(LivingEntity on);

		@Override
		public void end() {
			run.flyEnd(id);
		}
	}

	private void smokeBomb() {
		run.fresh.add(new Thrown("bomb") {
			@Override
			void land(LivingEntity on) {
				smoke = at;
				smokeUntil = run.time + 150;
				run.hear(level, at, "smoke", 1.1, 1);
				run.burst("smoke", at, 5);
			}
		});
	}

	private void fog() {
		ServerLevel level = level();
		if (run.time % 2 == 0) for (int i = 0; i < 9; i++) {
			double a = run.random.nextDouble() * 6.28, r = Math.sqrt(run.random.nextDouble()) * 5;
			run.farParticles(level, i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE, smoke.add(Math.cos(a) * r, run.random.nextDouble() * 2.4, Math.sin(a) * r), 1, 0.3, 0.004);
		}
		if (run.time % 10 == 0) for (LivingEntity e : run.foes(this, smoke, 5.6)) {
			if (e instanceof Mob mob) mob.setTarget(null);
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 2, false, false));
			e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
		}
		if (p.position().distanceTo(smoke) < 5.6) p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 12, 0, false, false));
	}

	private void charge() {
		run.fresh.add(new Thrown("charge") {
			@Override
			void land(LivingEntity on) {
				Vec3 spot = at;
				Vec3 off = on == null ? null : at.subtract(on.position());
				int n = run.id();
				run.hear(level, at, "tap", 1, 0.7);
				run.fresh.add(new Heroes.Move() {
					int left = 34;
					Vec3 here = spot;

					@Override
					public boolean tick() {
						left--;
						if (on != null && on.isAlive()) here = on.position().add(off);
						run.fly(n, "charge", here, new Vec3(0, 1, 0));
						if (left % Math.max(3, left / 4) == 0) {
							run.hear(level, here, "beep", 0.7, 1 + (34 - left) * 0.02);
							run.farParticles(level, new net.minecraft.core.particles.DustParticleOptions(0xFF2020, 1.6F), here.add(0, 0.1, 0), 3, 0.03, 0);
						}
						return left <= 0;
					}

					@Override
					public void end() {
						run.flyEnd(n);
						if (left > 0) return;
						run.boom(BatKit.this, level, here, 3, false, 0);
						for (LivingEntity e : run.foes(BatKit.this, here, 4.4)) cut(e, e == on ? 14 : 8, Heroes.out(here, e, Vec3.ZERO).scale(1).add(0, 0.65, 0), e == on ? 2 : 0);
					}
				});
			}
		});
	}

	/** A cloud of bats that goes for whoever is ahead and takes the sight and the ground away. */
	private void bats() {
		ServerLevel level = level();
		int id = run.id();
		hear("bats", 1.2, 1);
		run.fresh.add(new Heroes.Move() {
			Vec3 at = p.getEyePosition().add(look().scale(1.5)), way = look();
			int age;

			@Override
			public boolean tick() {
				age++;
				LivingEntity e = Heroes.nearest(run.foes(BatKit.this, at, 14), at);
				Vec3 want = e == null ? age < 20 ? way : look() : e.getBoundingBox().getCenter().subtract(at);
				way = way.lerp(want.normalize(), 0.24).normalize();
				double far = e == null ? 9 : e.getBoundingBox().getCenter().distanceTo(at);
				Vec3 next = at.add(way.scale(Math.min(0.75, 0.1 + far * 0.3)));
				if (Heroes.wall(level, at, next).getType() == HitResult.Type.MISS) at = next;
				else way = way.add(0, 0.6, 0).normalize();
				if (age % 2 == 0) run.fly(id, "bats", at, way);
				if (age % 28 == 0) run.hear(level, at, "bats", 0.9, 1);
				if (age % 6 == 0) for (LivingEntity o : run.foes(BatKit.this, at, 3)) {
					run.strike(BatKit.this, o, 3, new Vec3(run.random.nextGaussian() * 0.12, 0.3, run.random.nextGaussian() * 0.12));
					o.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, false));
					o.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2, false, false));
				}
				return age > 110;
			}

			@Override
			public void end() {
				run.flyEnd(id);
			}
		});
	}

	// ------------------------------------------------------------------ hook

	@Override
	boolean move() {
		LivingEntity e = run.aimed(this, 42, 0.07);
		Vec3 eye = p.getEyePosition();
		var wall = Heroes.wall(level(), eye, eye.add(look().scale(42)));
		if (e == null && wall.getType() == HitResult.Type.MISS) {
			if (p.onGround()) return false;
			hear("hook", 0.5, 1.3);
			run.web(this, "cable", wall.getLocation(), null, 6);
			return true;
		}
		Vec3 to = e != null ? e.getBoundingBox().getCenter() : wall.getLocation();
		hear("hook", 1, 1);
		act("bat_hook", 40);
		run.web(this, "cable", to, e, 40);
		CompoundTag tag = Run.at(to);
		tag.putInt("other", e == null ? -1 : e.getId());
		run.show(p, "hero_zip", tag);
		run.later(5, () -> hear("hook_pull", 0.9, 1));
		if (e != null) run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				if (++age > 50 || !e.isAlive() || !p.isAlive()) return true;
				if (!p.getBoundingBox().inflate(1.3).intersects(e.getBoundingBox())) return false;
				act("bat_kick", 10);
				hear("hit", 1, 0.95);
				cut(e, 7, look().multiply(1, 0, 1).normalize().scale(1.1).add(0, 0.45, 0), 3);
				return true;
			}
		});
		return true;
	}

	// ------------------------------------------------------------------ counter

	@Override
	boolean guard() {
		stance = run.time + 13;
		ready[Hero.GUARD] = run.time + (night >= 0 ? 16 : 34);
		run.cooldown(p, hero.power(Hero.GUARD), night >= 0 ? 16 : 34);
		act("bat_guard", 13);
		run.sound(p, net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER, 0.8F, 1.2F);
		return true;
	}

	private void counter(Entity by, Entity direct) {
		stance = run.time + 4;
		untouchable = run.time + 12;
		ready[Hero.GUARD] = run.time + 6;
		run.cooldown(p, hero.power(Hero.GUARD), 6);
		hear("counter", 1.1, 1);
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		run.showAll("hero_parry", tag);
		if (direct instanceof Projectile shot) {
			run.turnBack(this, shot, 1.9);
			act("bat_bat", 10);
			return;
		}
		if (!(by instanceof LivingEntity e) || !run.enemy(p, e) || e.distanceTo(p) > 6) return;
		// The own blow lands in its back.
		act("bat_counter", 14);
		Vec3 out = Heroes.out(p.position(), e, flat());
		run.later(1, () -> {
			if (e.isAlive()) run.strike(this, e, 16, out.scale(1.3).add(0, 0.5, 0), 4);
		});
		CompoundTag face = new CompoundTag();
		face.putInt("other", e.getId());
		face.putInt("ticks", 8);
		run.show(p, "hero_face", face);
	}

	// ------------------------------------------------------------------ night falls

	@Override
	boolean ulti() {
		if (night >= 0) return false;
		ulting = true;
		night = 0;
		java.util.Arrays.fill(beltReady, 0);
		act("bat_night", 26);
		run.film(this, "low_front", 26, p.position().add(0, 1.2, 0), null);
		hear("night", 1.6, 1);
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("ticks", NIGHT);
		run.showAll("hero_night", tag);
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.6);
		return true;
	}

	private void night() {
		night++;
		ServerLevel level = level();
		if (night % 20 == 1) for (LivingEntity e : run.foes(this, p.position(), 24)) {
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, false));
			if (e instanceof Mob mob && run.random.nextInt(3) == 0) mob.setTarget(null);
		}
		if (star != null) {
			run.particles(level, ParticleTypes.SMOKE, star.getBoundingBox().getCenter(), 4, 0.4, 0.01);
			// Nobody else left: time to say good night.
			boolean last = run.foes(this, p.position(), 18).stream().noneMatch(e -> e != star);
			if (night > NIGHT || last && night > 60) {
				finisher(level);
				return;
			}
		}
		if (night <= NIGHT) return;
		over();
	}

	private void over() {
		night = -1;
		ulting = false;
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.25);
		CompoundTag tag = new CompoundTag();
		tag.putInt("ticks", 0);
		tag.putInt("entity", p.getId());
		run.showAll("hero_night", tag);
	}

	/** When he begins to tap, when it turns around, when he begins to cut, and when it notices. */
	private static final int TAPS = 20, TURNS = 42, CUTS = 74, FALLS = 102, LEAVES = 122;

	/** Suddenly behind it. A tap on the shoulder, it turns around, a cut. */
	private void finisher(ServerLevel level) {
		LivingEntity e = star;
		night = -1;
		Vec3 at = e.position();
		double low = e.getBbHeight() < 1.1 ? 1 : 0, off = 0.75 + e.getBbWidth() / 2;
		// Behind it, or wherever there is room for him to stand. Then it just looks the other way.
		var box = p.getDimensions(net.minecraft.world.entity.Pose.STANDING);
		float from = Heroes.open(level, at, e.getYRot(), 2, off + 1);
		Vec3 stand = null;
		for (int i = 0; i < 16 && stand == null; i++) {
			float yaw = from + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 22.5F;
			for (double up = 0; up < 1.6 && stand == null; up += 0.5) {
				Vec3 spot = at.subtract(Vec3.directionFromRotation(0, yaw).scale(off)).add(0, up, 0);
				if (!level.noCollision(p, box.makeBoundingBox(spot).deflate(0.02))) continue;
				stand = spot;
				from = yaw;
			}
		}
		if (stand == null) stand = p.position();
		float begin = from;
		e.setYRot(begin);
		e.setYBodyRot(begin);
		e.setYHeadRot(begin);
		e.needsSync = true;
		run.particles(level, ParticleTypes.LARGE_SMOKE, p.position().add(0, 1, 0), 30, 0.4, 0.05);
		hear("smoke", 0.8, 1.2);
		run.hang(this, p.position(), 6);
		Vec3 spot = stand;
		run.later(4, () -> {
			p.teleportTo(level, spot.x, spot.y, spot.z, java.util.Set.of(), begin, (float) (low * 25), true);
			run.stage(this, begin, LEAVES + 10);
			run.hang(this, spot, LEAVES);
			run.particles(level, ParticleTypes.LARGE_SMOKE, spot.add(0, 1, 0), 20, 0.3, 0.03);
			run.film(this, "side", LEAVES - 4, at.lerp(spot, 0.5).add(0, 0.5 + e.getBbHeight() * 0.35, 0), e);
		});
		hear("slow", 0.7, 0.8);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (e.isRemoved()) return true;
				if (age == TAPS) act(low > 0 ? "bat_tap_low" : "bat_tap", 22);
				// The finger touches it in these two moments of the movement.
				if (age == TAPS + 6 || age == TAPS + 12) {
					run.hear(level, at, "tap", 1.3, 0.9);
					run.particles(level, ParticleTypes.CRIT, at.add(0, e.getBbHeight() * 0.85, 0), 2, 0.1, 0.02);
				}
				if (age > TURNS && age <= TURNS + 16) {
					double t = (age - TURNS) / 16.0;
					float turn = begin + (float) (180 * t * t * (3 - 2 * t));
					e.setYRot(turn);
					e.setYBodyRot(turn);
					e.setYHeadRot(turn);
					e.needsSync = true;
				}
				if (age == CUTS) act(low > 0 ? "bat_slice_low" : "bat_slice", LEAVES - CUTS);
				if (age == CUTS + 10) {
					hear("slice", 1.4, 1);
					CompoundTag tag = Run.at(e.getBoundingBox().getCenter());
					tag.putString("kind", "slice");
					tag.putDouble("size", Math.max(1.2, e.getBbHeight()));
					tag.putDouble("yaw", begin);
					run.showAll("hero_burst", tag);
				}
				if (age == FALLS) {
					hear("finish", 1.1, 1);
					run.quake(at, 0.7);
					run.farParticles(level, ParticleTypes.LARGE_SMOKE, e.getBoundingBox().getCenter(), 40, 0.6, 0.06);
					run.farParticles(level, ParticleTypes.POOF, e.getBoundingBox().getCenter(), 20, 0.5, 0.04);
					run.finishStar(BatKit.this, at);
				}
				return age >= LEAVES;
			}

			@Override
			public void end() {
				run.finishStar(BatKit.this, at);
				run.hangOff(BatKit.this);
				over();
			}
		});
	}

	@Override
	void end() {
		if (night >= 0) over();
	}
}
