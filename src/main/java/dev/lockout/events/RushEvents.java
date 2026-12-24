package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything about getting from here to there far too fast. */
final class RushEvents {
	private RushEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("body");
		g.add("no_limit", "golden_boots", "mixed", 3, 50, 1.2, "speed push", s -> !s.end(), NoLimit::new);
		g.add("dash", "wind_charge", "good", 3, 45, 1.2, "push sneak gravity", s -> true, Dash::new);
		g.add("wall_run", "ladder", "good", 3, 60, 1.2, "climb gravity", s -> s.grounded() && !s.end(), WallRun::new);
		return g.list;
	}

	// ------------------------------------------------------------------ no limit

	/** Faster with every step. Only a wall ends it, and then the wall ends too. */
	private static final class NoLimit extends Run {
		private static final int MOST = 260;
		private final Map<UUID, Integer> still = new HashMap<>();
		private final Map<UUID, Integer> hits = new HashMap<>();
		private final Set<UUID> boomed = new HashSet<>();

		private static double factor(int n) {
			return 1 + n / 20.0;
		}

		@Override
		protected void join(ServerPlayer p) {
			add(p, Attributes.STEP_HEIGHT, 1);
			p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, left() + 100, 0, false, false));
		}

		@Override
		protected void tick(ServerPlayer p) {
			softLanding(p, 80);
			Vec3 v = p.getKnownMovement().multiply(1, 0, 1);
			double speed = v.length();
			int n = number(p);
			boolean moving = speed > 0.12;
			int rest = moving ? 0 : still.getOrDefault(p.getUUID(), 0) + 1;
			still.put(p.getUUID(), rest);
			if (moving) n = Math.min(MOST, n + 1);
			else if (rest > 3) n = Math.max(0, n - 14);
			number(p, n);
			if (every(2)) multiply(p, Attributes.MOVEMENT_SPEED, factor(n));
			gauge(p, n / 5, MOST / 5);
			if (speed < 0.35) {
				if (n < 60) boomed.remove(p.getUUID());
				return;
			}
			ServerLevel level = p.level();
			if (speed > 1.15 && boomed.add(p.getUUID())) {
				CompoundTag tag = at(p.position().add(0, 0.9, 0));
				tag.putDouble("dx", v.x / speed);
				tag.putDouble("dz", v.z / speed);
				showAll("boom", tag);
				sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.6F, 1.3F);
				sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7F, 1.6F);
			}
			if (every(6)) sound(p, SoundEvents.ELYTRA_FLYING, (float) Math.min(0.5, speed * 0.2), (float) Math.min(2, 0.9 + speed * 0.5));
			if (speed > 0.7) {
				BlockState ground = level.getBlockState(under(p));
				if (!ground.isAir()) particles(level, dust(ground), p.position().add(0, 0.1, 0), (int) (speed * 7), 0.35, 0.2);
				BlockPos feet = under(p);
				if (!level.getFluidState(feet).isEmpty() || !level.getFluidState(p.blockPosition()).isEmpty()) {
					particles(level, inLava(level, feet) ? ParticleTypes.LAVA : ParticleTypes.SPLASH, p.position(), 30, 0.7, 0.4);
					if (every(4)) sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.5F, 1.4F);
				}
			}
			AABB swept = p.getBoundingBox().inflate(0.8).expandTowards(v.scale(-1));
			for (Mob mob : level.getEntitiesOfClass(Mob.class, swept)) {
				if (time - hits.getOrDefault(mob.getUUID(), -40) < 20) continue;
				hits.put(mob.getUUID(), time);
				push(mob, v.normalize().scale(0.8 + speed).add(0, 0.5 + speed * 0.3, 0));
				mob.hurtServer(level, p.damageSources().playerAttack(p), (float) (4 + speed * 8));
				sound(mob, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
				particles(level, ParticleTypes.EXPLOSION, mob.position().add(0, 0.8, 0), 1, 0, 0);
			}
		}

		/** The client knows best when it ran into something. */
		@Override
		protected void action(ServerPlayer p, String what, int value) {
			if (!what.equals("crash") || number(p) < 12) return;
			double speed = Math.min(value / 100.0, 0.28 * factor(number(p)) + 0.2);
			number(p, 0);
			still.put(p.getUUID(), 0);
			boomed.remove(p.getUUID());
			multiply(p, Attributes.MOVEMENT_SPEED, 1);
			ServerLevel level = p.level();
			Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()), at = p.position().add(ahead.scale(0.9)).add(0, 0.9, 0);
			CompoundTag tag = at(at);
			tag.putDouble("force", speed);
			showAll("crash", tag);
			launch(p, ahead.scale(-0.35 - speed * 0.35).add(0, 0.35 + Math.min(0.7, speed * 0.3), 0));
			softLanding(p, 120);
			if (speed < 0.75) {
				sound(p, SoundEvents.PLAYER_SMALL_FALL, 1, 0.7F);
				sound(p, SoundEvents.ANVIL_LAND, 0.3F, 0.7F);
				particles(level, ParticleTypes.CLOUD, at, 25, 0.4, 0.1);
				return;
			}
			float size = (float) Math.min(5.5, 1 + speed * 1.7);
			level.explode(null, at.x, at.y, at.z, size, speed > 2.2, Level.ExplosionInteraction.TNT);
			farParticles(level, ParticleTypes.LAVA, at, (int) (speed * 30), 0.6, 0.4);
			farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, (int) (speed * 14), 0.8, 0.08);
			sound(level, at, SoundEvents.GENERIC_EXPLODE, 3, (float) (1.1 - speed * 0.15));
			// It hurts, but the wall gets the worst of it.
			hurtBy(p, level.damageSources().flyIntoWall(), Math.min(Math.max(1, p.getHealth() - 2), speed * 2.4));
		}

		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.FLY_INTO_WALL) ? 0 : amount;
		}
	}

	// ------------------------------------------------------------------ dash

	/** Straight ahead in a blink, through enemies and through walls. */
	private static final class Dash extends Run {
		private static final double FAR = 9, WALL = 22;
		private final Map<UUID, Integer> ready = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			softLanding(p, 60);
			int wait = ready.getOrDefault(p.getUUID(), 0) - time;
			gauge(p, Math.clamp(12 - wait, 0, 12), 12);
			if (!sneaked(p) || wait > 0 || p.isPassenger()) return;
			ready.put(p.getUUID(), time + 12);
			go(p);
		}

		private boolean fits(ServerPlayer p, Vec3 at) {
			return p.level().noBlockCollision(p, p.getBoundingBox().move(at.subtract(p.position())).deflate(0.05, 0.02, 0.05));
		}

		private void go(ServerPlayer p) {
			ServerLevel level = p.level();
			Vec3 from = p.position(), dir = p.getLookAngle();
			// On foot nobody wants to dive into the floor.
			if (p.onGround() && dir.y < 0) dir = dir.multiply(1, 0, 1).normalize();
			Vec3 to = null;
			boolean wall = false;
			for (double d = 0.5; d <= WALL; d += 0.5) {
				Vec3 at = from.add(dir.scale(d));
				if (fits(p, at)) {
					if (d <= FAR || to == null || wall && to.distanceTo(from) < 0.5) to = at;
					if (d >= FAR) break;
				} else {
					// A step or a slope is not a wall.
					Vec3 up = null;
					for (double h = 0.5; h <= 1.5 && up == null; h += 0.5) if (fits(p, at.add(0, h, 0))) up = at.add(0, h, 0);
					if (up != null && d <= FAR) {
						from = from.add(0, up.y - at.y, 0);
						to = up;
						continue;
					}
					if (!wall) {
						wall = true;
						// What counts from here on is the far side.
						Vec3 beyond = beyond(p, from, dir, d);
						if (beyond != null) to = beyond;
						break;
					}
				}
			}
			from = p.position();
			if (to == null || to.distanceTo(from) < 0.6) {
				sound(p, SoundEvents.SHIELD_BLOCK.value(), 0.6F, 1.5F);
				return;
			}
			Vec3 way = to.subtract(from);
			int steps = (int) (way.length() * 2);
			BlockPos last = null;
			for (int i = 0; i <= steps; i++) {
				Vec3 at = from.add(way.scale(i / (double) steps)).add(0, 0.9, 0);
				BlockPos pos = BlockPos.containing(at);
				if (!pos.equals(last) && !level.getBlockState(pos).isAir()) {
					// Dust and noise of a breaking block, but the block stays.
					level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(level.getBlockState(pos)));
				}
				last = pos;
				particles(level, ParticleTypes.ELECTRIC_SPARK, at, 2, 0.15, 0.05);
			}
			for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(from, to).inflate(1.2, 1.6, 1.2))) {
				Vec3 rel = mob.position().subtract(from);
				double along = Math.clamp(rel.dot(way) / way.lengthSqr(), 0, 1);
				if (from.add(way.scale(along)).distanceTo(mob.position()) > 1.6) continue;
				mob.hurtServer(level, p.damageSources().playerAttack(p), 8);
				push(mob, way.normalize().scale(0.5).add(0, 0.35, 0));
				sound(mob, SoundEvents.PLAYER_ATTACK_SWEEP, 1, 1.3F);
				particles(level, ParticleTypes.SWEEP_ATTACK, mob.position().add(0, mob.getBbHeight() / 2, 0), 1, 0, 0);
			}
			CompoundTag tag = at(to);
			tag.put("from", at(from));
			tag.putInt("entity", p.getId());
			tag.putBoolean("wall", wall);
			showAll("dash", tag);
			p.teleportTo(to.x, to.y, to.z);
			launch(p, way.normalize().scale(0.55).add(0, 0.08, 0));
			sound(p, SoundEvents.BREEZE_CHARGE, 0.8F, 1.7F);
			sound(p, SoundEvents.TRIDENT_RIPTIDE_1, 0.7F, 1.6F);
		}

		/** First free place behind a wall. With a mountain in the way it is the one on top of it. */
		private Vec3 beyond(ServerPlayer p, Vec3 from, Vec3 dir, double start) {
			for (double d = start; d <= WALL; d += 0.5) if (fits(p, from.add(dir.scale(d)))) {
				// One more step, so that nobody ends up with the nose in the stone.
				Vec3 more = from.add(dir.scale(Math.max(d + 1, Math.min(FAR, d + 3))));
				return fits(p, more) ? more : from.add(dir.scale(d));
			}
			for (double h = 1; h <= 14; h++) if (fits(p, from.add(dir.scale(FAR)).add(0, h, 0))) return from.add(dir.scale(FAR)).add(0, h, 0);
			return null;
		}

		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			return source.is(DamageTypes.IN_WALL) ? 0 : amount;
		}
	}

	// ------------------------------------------------------------------ wall run

	/** Every wall is a road. So that there are enough of them, a course grows out of the ground. */
	private static final class WallRun extends Run {
		private static final int PARTS = 7, LONG = 8, HIGH = 8;
		private ServerLevel level;
		private BlockPos origin;
		private Direction ahead;
		private int built;
		private Vec3 goal;

		@Override
		protected void start() {
			ServerPlayer first = players().getFirst();
			level = first.level();
			ahead = first.getDirection();
			origin = first.blockPosition().relative(ahead, 3);
		}

		@Override
		protected void tick() {
			if (built < PARTS && every(5)) {
				wall(built++);
				if (built == PARTS) finishLine();
			}
			if (goal != null && every(10)) farParticles(level, ParticleTypes.END_ROD, goal.add(0, 1.5, 0), 6, 0.6, 0.05);
		}

		private void wall(int part) {
			Direction side = part % 2 == 0 ? ahead.getClockWise() : ahead.getCounterClockWise();
			BlockPos foot = origin.relative(ahead, part * (LONG - 1)).relative(side, 2);
			for (int along = 0; along < LONG; along++) for (int up = -3; up < HIGH; up++) {
				BlockPos pos = foot.relative(ahead, along).above(up);
				if (!level.getBlockState(pos).canBeReplaced()) continue;
				boolean edge = up == HIGH - 1 || along == 0 || along == LONG - 1;
				place(level, pos, state(edge ? "polished_blackstone_bricks" : up == 3 ? "pearlescent_froglight" : "smooth_quartz"), left() + 1);
			}
			Vec3 at = Vec3.atCenterOf(foot.relative(ahead, LONG / 2).above(3));
			farParticles(level, ParticleTypes.CLOUD, at, 60, 2, 0.05);
			sound(level, at, SoundEvents.PISTON_EXTEND, 1.5F, 0.7F + part * 0.08F);
			sound(level, at, named("block.deepslate_bricks.place"), 1.5F, 0.6F);
		}

		private void finishLine() {
			BlockPos middle = origin.relative(ahead, PARTS * (LONG - 1) + 4).above(4);
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				BlockPos pos = middle.offset(x, 0, z);
				if (level.getBlockState(pos).canBeReplaced()) place(level, pos, state(x == 0 && z == 0 ? "gold_block" : "polished_blackstone"), left() + 1);
			}
			goal = Vec3.atBottomCenterOf(middle.above());
			data.put("spot", at(goal));
			match.markDirty();
		}

		@Override
		protected void tick(ServerPlayer p) {
			softLanding(p, 60);
			if (goal != null && p.level() == level && !hasWon(p) && p.position().distanceTo(goal) < 2.2) {
				say(p, "goal");
				win(p, 2);
			}
		}

		/** @param value 1 wall on the right, -1 on the left, 0 let go, 2 pushed off */
		@Override
		protected void action(ServerPlayer p, String what, int value) {
			if (!what.equals("wall")) return;
			p.fallDistance = 0;
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", p.getId());
			tag.putInt("side", value == 2 ? 0 : value);
			showAll("lean", tag);
			if (value == 2) {
				sound(p, SoundEvents.BREEZE_JUMP, 0.5F, 1.6F);
				particles(p.level(), ParticleTypes.CLOUD, p.position().add(0, 0.3, 0), 10, 0.2, 0.05);
			} else if (value != 0) sound(p, named("block.stone.step"), 1, 1.2F);
		}

		/** Winning is no reason to stop. */
		@Override
		protected void endNow() {
		}
	}
}
