package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Artillery that flies. The flying itself happens on the client. */
final class IronKit extends Kit {
	private static final int[] WAIT = {7, 0, 24, 150, 0};
	private final List<LivingEntity> locked = new ArrayList<>();
	private boolean left;
	private int shots;

	IronKit(Heroes run) {
		super(run, Hero.IRON);
	}

	@Override
	int wait(int power) {
		return WAIT[power];
	}

	@Override
	void passive() {
		run.multiply(p, Attributes.MOVEMENT_SPEED, 1.12);
		run.add(p, Attributes.KNOCKBACK_RESISTANCE, 0.5);
	}

	@Override
	float hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
		return amount * 0.55F;
	}

	@Override
	void tick() {
		if (mode.startsWith("fly") && run.time % 18 == 0) hear("jet", 0.22, mode.equals("fly_fast") ? 1.3 : 0.9);
		if (untouchable > run.time) for (Projectile shot : Heroes.shots(level(), middle(), 2.6, p)) {
			run.turnBack(this, shot, 1.1);
			hear("clank", 0.9, 0.9 + run.random.nextDouble() * 0.3);
		}
	}

	@Override
	void action(String what, int value) {
		if (what.equals("boom")) {
			hear("sonic", 1.4, 1);
			run.burst("sonic", middle(), 3);
			for (LivingEntity e : run.foes(this, p.position(), 4)) run.strike(this, e, 3, Heroes.out(p.position(), e, flat()).scale(0.8).add(0, 0.3, 0));
		} else if (what.equals("jets")) hear("thrust", 0.6, 1.2);
	}

	/** A shot out of the palm. */
	@Override
	boolean punch() {
		ServerLevel level = level();
		left = !left;
		Vec3 eye = p.getEyePosition(), look = look();
		LivingEntity e = run.aimed(this, 42, 0.07);
		Vec3 end = e != null ? e.getBoundingBox().getCenter() : Heroes.aim(this, 42);
		// Every fifth one comes out of both hands.
		boolean both = ++shots % 5 == 0;
		if (both) {
			act("iron_both", 12);
			run.beam(this, "palm_l", end, 9);
			run.beam(this, "palm_r", end, 9);
			hear("repulsor", 1.1, 0.7);
			run.burst("spark", end, 2);
			run.quake(end, 0.4);
			run.rest(this, Hero.PUNCH, 11);
		} else {
			act(left ? "iron_shot_l" : "iron_shot_r", 8);
			run.beam(this, left ? "palm_l" : "palm_r", end, 6);
		}
		hear("repulsor", 0.75, 0.95 + run.random.nextDouble() * 0.15);
		if (!p.onGround()) run.push(p, look.scale(both ? -0.4 : -0.14));
		run.farParticles(level, ParticleTypes.FIREWORK, end, 8, 0.1, 0.12);
		run.farParticles(level, ParticleTypes.EXPLOSION, end, 1, 0, 0);
		if (e != null) {
			run.strike(this, e, both ? 17 : 8, look.scale(both ? 1.9 : 0.7).add(0, both ? 0.4 : 0.22, 0), both ? 3 : 1);
			for (LivingEntity o : run.foes(this, end, both ? 3.2 : 2)) if (o != e) run.strike(this, o, both ? 8 : 3, Heroes.out(end, o, look).scale(0.4).add(0, 0.2, 0));
		} else if (end.distanceTo(eye) > 5 && end.distanceTo(eye) < 41.5) run.boom(this, level, end.subtract(look.scale(0.3)), both ? 2.1 : 1.15, false, 0.4);
		return !both;
	}

	// ------------------------------------------------------------------ missiles

	@Override
	boolean skill() {
		locked.clear();
		return false;
	}

	/** As long as the key is down one after the other is locked on. */
	@Override
	void skillHeld(int ticks) {
		if (run.time < ready[Hero.SKILL]) return;
		locked.removeIf(e -> !e.isAlive());
		if (ticks > 1 && ticks % 4 == 0 && locked.size() < 6) {
			LivingEntity e = run.aimed(this, 52, 0.34, o -> !locked.contains(o));
			if (e != null) {
				locked.add(e);
				run.hearOnly(p, "lock", 0.7, 0.9 + locked.size() * 0.12);
				run.marks(this, locked, 30);
			}
		}
		if (ticks % 10 == 0) {
			run.marks(this, locked, 30);
			act("iron_lock", 16);
		}
	}

	@Override
	void skillReleased(int ticks) {
		if (run.time < ready[Hero.SKILL]) return;
		if (ticks <= 5 && locked.isEmpty()) {
			// In a hurry: whoever is ahead right now.
			for (int i = 0; i < 6; i++) {
				LivingEntity e = run.aimed(this, 52, 0.45, o -> !locked.contains(o));
				if (e != null) locked.add(e);
			}
			run.marks(this, locked, 30);
		}
		run.rest(this, Hero.SKILL, 110);
		act("iron_missiles", 22);
		List<LivingEntity> targets = List.copyOf(locked);
		int shots = Math.max(2, targets.size());
		Vec3 aim = Heroes.aim(this, 48);
		for (int i = 0; i < shots; i++) {
			int n = i;
			run.later(i * 2, () -> {
				hear("missile", 0.8, 0.95 + n * 0.05);
				run.fresh.add(new Missile(n < targets.size() ? targets.get(n) : null, aim, n));
			});
		}
		locked.clear();
	}

	/** Looks for its own way around whatever is between it and the target, but it cannot turn on the spot. */
	private final class Missile implements Heroes.Move {
		final LivingEntity target;
		final int id = run.id();
		final ServerLevel level = level();
		Vec3 goal, at, way;
		int age;
		double speed = 0.55;

		Missile(LivingEntity target, Vec3 goal, int n) {
			this.target = target;
			this.goal = goal;
			double s = n % 2 == 0 ? 0.45 : -0.45;
			at = p.position().add(side().scale(s)).add(0, 1.75, 0);
			way = new Vec3(0, 0.8, 0).add(side().scale(s * (1.1 + run.random.nextDouble()))).add(look().scale(0.35)).normalize();
			if (Heroes.room(level, at, 3) < 2.5) way = look().add(side().scale(s)).normalize();
		}

		@Override
		public boolean tick() {
			age++;
			if (target != null && target.isAlive()) {
				// Where it will be, not where it was.
				double when = Math.min(12, target.distanceTo(p) / 3);
				goal = target.getBoundingBox().getCenter().add(target.getDeltaMovement().multiply(1, 0, 1).scale(when * 0.5));
			}
			speed = Math.min(1.25, speed + 0.045);
			if (age > 5) steer();
			Vec3 before = at;
			at = at.add(way.scale(speed));
			var wall = Heroes.wall(level, before, at);
			boolean near = false;
			for (LivingEntity e : Heroes.near(level, before.lerp(at, 0.5), 0.9)) near |= run.enemy(p, e);
			if (wall.getType() != HitResult.Type.MISS) at = wall.getLocation();
			run.fly(id, "missile", at, way);
			return near || wall.getType() != HitResult.Type.MISS || age > 110;
		}

		private void steer() {
			Vec3 to = goal.subtract(at);
			double far = to.length();
			Vec3 want = to.normalize();
			if (blocked(want, Math.min(far, 7))) {
				Vec3 side = want.cross(new Vec3(0, 1, 0));
				side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
				Vec3 up = side.cross(want).normalize(), best = null;
				double most = -9;
				for (int ring = 1; ring <= 3; ring++) for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4;
					Vec3 other = want.add(side.scale(Math.cos(a) * ring * 0.7)).add(up.scale(Math.sin(a) * ring * 0.7)).normalize();
					if (blocked(other, 6)) continue;
					double good = other.dot(want) + other.dot(way) * 0.6 + (Math.sin(a) > 0.5 ? 0.25 : 0);
					if (good > most) {
						most = good;
						best = other;
					}
				}
				if (best != null) want = best;
			}
			// So quick can it turn, and no quicker. Whoever jumps aside at the last moment gets away.
			double turn = far < 3.5 ? 0.12 : 0.3, angle = Math.acos(Math.clamp(way.dot(want), -1, 1));
			way = angle < turn ? want : way.lerp(want, turn / angle).normalize();
		}

		private boolean blocked(Vec3 dir, double far) {
			return Heroes.wall(level, at, at.add(dir.scale(far))).getType() != HitResult.Type.MISS;
		}

		@Override
		public void end() {
			run.flyEnd(id);
			if (age < 2) return;
			run.boom(IronKit.this, level, at.subtract(way.scale(0.3)), 2, false, 0);
			for (LivingEntity e : run.foes(IronKit.this, at, 3)) run.strike(IronKit.this, e, e == target ? 13 : 7, Heroes.out(at, e, way).scale(0.6).add(0, 0.5, 0), e == target ? 1 : 0);
		}
	}

	// ------------------------------------------------------------------ thrust and armour

	@Override
	boolean move() {
		Vec3 way = Vec3.ZERO;
		if (held(Hero.HOLD_LEFT)) way = way.subtract(side());
		if (held(Hero.HOLD_RIGHT)) way = way.add(side());
		boolean aside = way.lengthSqr() > 0.1;
		if (held(Hero.HOLD_BACK)) way = way.subtract(flat());
		if (held(Hero.HOLD_AHEAD) || way.lengthSqr() < 0.1) way = way.add(look());
		way = way.normalize();
		boolean ground = p.onGround();
		run.launch(p, way.scale(aside ? 1.5 : 1.9).add(0, ground ? 0.28 : 0.05, 0));
		untouchable = Math.max(untouchable, run.time + 6);
		CompoundTag tag = new CompoundTag();
		tag.putInt("ticks", 10);
		run.show(p, "hero_dash", tag);
		act(aside ? held(Hero.HOLD_LEFT) ? "iron_roll_l" : "iron_roll_r" : "iron_thrust", 12);
		hear("thrust", 1, 1);
		Set<UUID> hit = new HashSet<>();
		Vec3 dir = way;
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				for (LivingEntity e : run.foes(IronKit.this, middle(), 1.7)) if (hit.add(e.getUUID())) {
					run.strike(IronKit.this, e, 6, dir.multiply(1, 0, 1).scale(1.1).add(0, 0.4, 0), 2);
					hear("clank", 1, 0.8);
				}
				return ++age > 9;
			}
		});
		return true;
	}

	@Override
	boolean guard() {
		untouchable = run.time + 40;
		act("iron_guard", 40);
		run.cover(p, "field", 40);
		hear("field", 1, 1);
		hear("suit_done", 0.6, 1.2);
		return true;
	}

	// ------------------------------------------------------------------ the ray out of the chest

	@Override
	boolean ulti() {
		ServerLevel level = level();
		ulting = true;
		Vec3 home = p.position();
		double up = Math.min(2.2, Heroes.room(level, home.add(0, 1.9, 0), 3) - 0.3);
		Vec3 middle = home.add(0, Math.max(0, up), 0);
		run.hang(this, middle, 150);
		act("iron_charge", 24);
		run.film(this, "chest", 30, middle, null);
		hear("chest_charge", 1.2, 1);
		CompoundTag spark = new CompoundTag();
		spark.putInt("entity", p.getId());
		spark.putInt("ticks", 22);
		run.showAll("hero_gather", spark);
		run.fresh.add(new Heroes.Move() {
			int age;
			Vec3 last;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (age < 22) return false;
				if (age == 22) {
					act("iron_beam", 102);
					run.beam(IronKit.this, "chest", null, 100);
					hear("chest_beam", 1.6, 1);
				}
				Vec3 look = look(), from = p.position().add(0, 1.2, 0).add(look.scale(0.4)), end = from;
				// Whatever lives does not stop it.
				var wall = Heroes.wall(level, from, from.add(look.scale(56)));
				end = wall.getLocation();
				if (age % 2 == 0) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, end).inflate(1.6), e -> run.enemy(p, e))) {
					var box = e.getBoundingBox().inflate(0.9);
					if (!box.contains(from) && box.clip(from, end).isEmpty()) continue;
					run.ultiHit(IronKit.this, e, 5, look.scale(0.25).add(0, 0.08, 0));
					e.igniteForSeconds(5);
				}
				if (star != null) shake(star);
				if (wall.getType() != HitResult.Type.MISS) burn(end, look);
				run.push(p, Vec3.ZERO);
				return age >= 122;
			}

			/** The cut through the land: fire, small explosions, glowing ground. */
			private void burn(Vec3 end, Vec3 look) {
				if (age % 3 == 0) {
					run.boom(IronKit.this, level, end, 2.3, true, 0);
					BlockPos middle = BlockPos.containing(end);
					for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, -3, -3), middle.offset(3, 3, 3))) {
						BlockState state = level.getBlockState(pos);
						if (pos.distSqr(middle) > 11 || !state.isCollisionShapeFullBlock(level, pos) || !run.breaks(level, pos, state) || run.random.nextInt(3) > 0 || !level.getBlockState(pos.above()).canBeReplaced()) continue;
						run.place(level, pos.immutable(), (run.random.nextInt(4) == 0 ? Blocks.SHROOMLIGHT : Blocks.MAGMA_BLOCK).defaultBlockState(), 160 + run.random.nextInt(80));
					}
				}
				run.farParticles(level, ParticleTypes.LAVA, end, 6, 0.6, 0.2);
				// Between two frames the ray may have jumped far.
				if (last != null && last.distanceTo(end) > 3 && last.distanceTo(end) < 26 && age % 3 == 1) run.boom(IronKit.this, level, last.lerp(end, 0.5), 1.8, true, 0);
				last = end;
			}

			private void shake(LivingEntity e) {
				if (age % 4 == 0) run.farParticles(level, ParticleTypes.FLAME, e.getBoundingBox().getCenter(), 10, 0.4, 0.05);
			}

			@Override
			public void end() {
				run.beam(IronKit.this, "chest", null, 0);
				if (star != null && p.isAlive() && p.level() == level) finisher(level, home);
				else {
					run.finishStar(IronKit.this, null);
					run.hangOff(IronKit.this);
					ulting = false;
				}
			}
		});
		return true;
	}

	/** When it hangs at the top, and when it blows up. */
	private static final int TOP = 62, BANG = 76;

	/** The ray lifts it up, holds it there for a moment, and then it becomes a firework. */
	private void finisher(ServerLevel level, Vec3 home) {
		LivingEntity e = star;
		Vec3 begin = e.position();
		// Not further up than one can see, and never through a roof.
		double high = Math.max(0, Math.min(13, Heroes.room(level, begin.add(0, e.getBbHeight(), 0), 14) - 0.4));
		run.stage(this, (float) Math.toDegrees(Math.atan2(p.getX() - begin.x, begin.z - p.getZ())), 140);
		run.hang(this, p.position(), BANG + 24);
		// Below a low roof there is no sky to look up to: then from the side, with both of them in it.
		run.film(this, high < 7 ? "side" : "sky", BANG + 46, begin, e);
		act("iron_lift", BANG + 6);
		run.beam(this, "lift", begin, BANG);
		hear("lift", 1, 1);
		run.grip(e, null, Vec3.ZERO, 30, 5, BANG + 10);
		run.fresh.add(new Heroes.Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (age < BANG) {
					double t = Math.min(1, age / (double) TOP);
					run.carry(e, begin.add(0, high * t * t * (3 - 2 * t), 0), true);
					run.farParticles(level, age > TOP ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.FLAME, e.getBoundingBox().getCenter(), age > TOP ? 9 : 3, 0.35, 0.04);
					if (age == TOP) hear("lock", 1, 0.8);
				}
				if (age == BANG) {
					Vec3 at = e.getBoundingBox().getCenter();
					double wide = Math.min(2.4, 0.6 + high * 0.2);
					for (int i = 0; i < 6; i++) {
						Vec3 one = at.add(run.random.nextGaussian() * wide, run.random.nextGaussian() * wide * 0.5, run.random.nextGaussian() * wide);
						run.later(i * 3, () -> run.burst("firework", one, 1));
					}
					run.hear(level, p.position().lerp(at, 0.6), "finish", 1.4, 1.1);
					run.sound(level, at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 3, 0.8F);
					run.farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
					run.finishStar(IronKit.this, begin);
				}
				if (age == BANG + 20) {
					run.hangOff(IronKit.this);
					run.launch(p, new Vec3(0, -1, 0));
					act("fist_land", 34);
				}
				if (age > BANG + 20 && (p.onGround() || age > BANG + 44)) {
					run.hear(level, p.position(), "land", 1.2, 0.8);
					run.quake(p.position(), 0.6);
					run.dustRing(level, p.position(), 1.5, 26);
					act("fist_land_hold", 24);
					return true;
				}
				return false;
			}

			@Override
			public void end() {
				run.finishStar(IronKit.this, begin);
				run.hangOff(IronKit.this);
				ulting = false;
			}
		});
	}
}
