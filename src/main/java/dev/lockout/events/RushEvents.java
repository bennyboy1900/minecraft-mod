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
import net.minecraft.world.entity.LivingEntity;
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
		g.add("no_limit", "golden_boots", "mixed", 3, 60, 1.2, "speed push", s -> !s.end(), NoLimit::new);
		g.add("dash", "wind_charge", "good", 3, 45, 1.2, "push sneak gravity", s -> true, Dash::new);
		g.add("wall_run", "ladder", "good", 3, 60, 1.2, "climb gravity", s -> s.grounded() && !s.end(), WallRun::new);
		return g.list;
	}

	// ------------------------------------------------------------------ no limit

	/** Faster with every step. Only a wall ends it, and then the wall ends too. */
	private static final class NoLimit extends Run {
		/** Blocks per tick at which something new happens: 80, 150, 220, 300 and 400 km/h. */
		private static final double[] STAGES = {1.15, 2.1, 3.05, 4.15, 5.55};
		private static final double WALK = 0.28;
		private final Map<UUID, Integer> still = new HashMap<>();
		private final Map<UUID, Integer> hits = new HashMap<>();
		private final Map<UUID, Integer> stages = new HashMap<>();

		/** 400 km/h after about twenty seconds, and it goes on from there. */
		private static double factor(int n) {
			return 1 + n / 20.0;
		}

		@Override
		protected void join(ServerPlayer p) {
			add(p, Attributes.STEP_HEIGHT, 1);
			p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, left() + 200, 0, false, false));
		}

		@Override
		protected void tick(ServerPlayer p) {
			softLanding(p, 80);
			ServerLevel level = p.level();
			Vec3 v = p.getKnownMovement().multiply(1, 0, 1);
			double speed = v.length();
			int n = number(p);
			boolean moving = speed > 0.12;
			// Faster than the world can load: wait for it, that is nobody's fault.
			boolean waiting = n > 100 && !level.hasChunkAt(BlockPos.containing(p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(16))));
			int rest = moving || waiting ? 0 : still.getOrDefault(p.getUUID(), 0) + 1;
			still.put(p.getUUID(), rest);
			if (moving && !waiting) n++;
			else if (rest > 3) n = Math.max(0, n - 14);
			number(p, n);
			if (every(2)) {
				multiply(p, Attributes.MOVEMENT_SPEED, factor(n));
				// Small hills are nothing at this speed.
				add(p, Attributes.STEP_HEIGHT, 1 + Math.clamp((speed - 1) * 0.8, 0, 4));
			}
			gauge(p, Math.min(n, 380) / 5, 76);
			if (speed < 0.35) {
				if (n < 60) stages.remove(p.getUUID());
				return;
			}
			int stage = 0;
			while (stage < STAGES.length && speed > STAGES[stage]) stage++;
			if (stage > stages.getOrDefault(p.getUUID(), 0)) {
				stages.put(p.getUUID(), stage);
				boom(p, level, v.scale(1 / speed), stage);
			}
			if (speed > 1.5 && every(4)) for (int ahead = 1; ahead <= 3; ahead++)
				level.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.ENDER_PEARL, net.minecraft.world.level.ChunkPos.containing(BlockPos.containing(p.position().add(v.scale(ahead * 14)))), 2);
			if (every(6)) sound(p, SoundEvents.ELYTRA_FLYING, (float) Math.min(0.9, speed * 0.2), (float) Math.min(2, 0.9 + speed * 0.3));
			if (speed > 0.7) {
				BlockState ground = level.getBlockState(under(p));
				if (!ground.isAir()) farParticles(level, dust(ground), p.position().add(0, 0.1, 0), (int) Math.min(60, speed * 10), 0.35 + speed * 0.12, 0.2 + speed * 0.1);
				BlockPos feet = under(p);
				if (!level.getFluidState(feet).isEmpty() || !level.getFluidState(p.blockPosition()).isEmpty()) {
					farParticles(level, inLava(level, feet) ? ParticleTypes.LAVA : ParticleTypes.SPLASH, p.position(), (int) (30 + speed * 25), 0.7 + speed * 0.2, 0.4);
					if (every(4)) sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.5F, 1.4F);
				}
			}
			if (speed > STAGES[1]) plough(p, level, v, speed);
			if (speed > STAGES[3] && p.onGround()) burn(level, p.position(), v);
			double wide = 0.8 + Math.max(0, speed - 2) * 0.7;
			AABB swept = p.getBoundingBox().inflate(wide, 0.8, wide).expandTowards(v.scale(-1));
			for (Mob mob : level.getEntitiesOfClass(Mob.class, swept)) {
				if (time - hits.getOrDefault(mob.getUUID(), -40) < 20) continue;
				hits.put(mob.getUUID(), time);
				push(mob, v.normalize().scale(Math.min(4, 0.8 + speed)).add(0, Math.min(2, 0.5 + speed * 0.3), 0));
				mob.hurtServer(level, p.damageSources().playerAttack(p), (float) (4 + speed * 8));
				sound(mob, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
				particles(level, ParticleTypes.EXPLOSION, mob.position().add(0, 0.8, 0), 1, 0, 0);
			}
		}

		/** Every stage breaks through another wall of air, and each one is louder. */
		private void boom(ServerPlayer p, ServerLevel level, Vec3 dir, int stage) {
			CompoundTag tag = at(p.position().add(0, 0.9, 0));
			tag.putDouble("dx", dir.x);
			tag.putDouble("dz", dir.z);
			tag.putInt("stage", stage);
			showAll("boom", tag);
			sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.6F + stage * 0.4F, 1.4F - stage * 0.12F);
			sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6F + stage * 0.15F, 1.7F - stage * 0.15F);
			if (stage > 2) sound(p, SoundEvents.GENERIC_EXPLODE, stage * 0.6F, 0.7F);
			for (Mob mob : mobs(level, p.position(), 3 + stage * 2)) push(mob, mob.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.4 + stage * 0.3).add(0, 0.3 + stage * 0.1, 0));
		}

		/** Leaves and bushes first, later whole trees. Only what is hard ends the run. */
		private void plough(ServerPlayer p, ServerLevel level, Vec3 v, double speed) {
			Vec3 dir = v.normalize(), side = new Vec3(-dir.z, 0, dir.x);
			boolean trees = speed > STAGES[2];
			int broken = 0;
			for (double d = 0; d < speed * 3 + 2; d += 0.8) for (int s = -1; s <= 1; s++) for (int up = 0; up < 4; up++) {
				BlockPos pos = BlockPos.containing(p.position().add(dir.scale(d)).add(side.scale(s)).add(0, up + 0.3, 0));
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || !state.is(net.minecraft.tags.BlockTags.LEAVES) && !(trees && state.is(net.minecraft.tags.BlockTags.LOGS))) continue;
				level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
				if (broken++ % 3 == 0) farParticles(level, dust(state), Vec3.atCenterOf(pos), 14, 0.5, 0.5);
				if (broken == 1) level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
			}
		}

		/** Two lines of fire that show where somebody has been. */
		private void burn(ServerLevel level, Vec3 at, Vec3 v) {
			Vec3 dir = v.normalize(), side = new Vec3(-dir.z, 0, dir.x);
			for (double back = 1.5; back < v.length() + 1.5; back++) for (int s = -1; s <= 1; s += 2) {
				BlockPos pos = BlockPos.containing(at.subtract(dir.scale(back)).add(side.scale(s * 0.9)).add(0, 0.2, 0));
				if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) place(level, pos, state("fire"), 60);
			}
		}

		/** The client knows best when it ran into something. */
		@Override
		protected void action(ServerPlayer p, String what, int value) {
			if (!what.equals("crash") || number(p) < 12) return;
			double speed = Math.min(value / 100.0, WALK * 1.15 * factor(number(p)) + 0.3);
			number(p, 0);
			still.put(p.getUUID(), 0);
			stages.remove(p.getUUID());
			multiply(p, Attributes.MOVEMENT_SPEED, 1);
			ServerLevel level = p.level();
			Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()), at = p.position().add(ahead.scale(0.9)).add(0, 0.9, 0);
			CompoundTag tag = at(at);
			tag.putDouble("force", speed);
			tag.putDouble("dx", ahead.x);
			tag.putDouble("dz", ahead.z);
			showAll("crash", tag);
			softLanding(p, 200);
			if (speed < 0.75) {
				launch(p, ahead.scale(-0.35 - speed * 0.35).add(0, 0.35 + speed * 0.3, 0));
				sound(p, SoundEvents.PLAYER_SMALL_FALL, 1, 0.7F);
				sound(p, SoundEvents.ANVIL_LAND, 0.3F, 0.7F);
				particles(level, ParticleTypes.CLOUD, at, 25, 0.4, 0.1);
				return;
			}
			impact(p, level, at, ahead, speed);
			launch(p, ahead.scale(-0.4 - Math.min(2, speed * 0.3)).add(0, 0.4 + Math.min(1.7, speed * 0.3), 0));
			// It hurts, but the wall gets the worst of it.
			hurtBy(p, level.damageSources().flyIntoWall(), Math.min(Math.max(1, p.getHealth() - 2), speed * 2.4));
		}

		/** A dent at 80 km/h, a crater at 200, and at 400 half the mountain is gone. */
		private void impact(ServerPlayer p, ServerLevel level, Vec3 at, Vec3 ahead, double speed) {
			double heavy = Math.min(speed, 9);
			// Some of the wall flies before the rest of it is gone.
			if (speed > 1.8) {
				int most = (int) Math.min(70, heavy * 12), reach = (int) Math.min(6, 1 + heavy);
				java.util.List<BlockPos> loose = new java.util.ArrayList<>();
				BlockPos middle = BlockPos.containing(at.add(ahead.scale(reach * 0.6)));
				for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -1, -reach), middle.offset(reach, reach, reach)))
					if (Fling.loose(level, pos, level.getBlockState(pos), 3) && !level.getBlockState(pos).hasBlockEntity()) loose.add(pos.immutable());
				java.util.Collections.shuffle(loose);
				for (BlockPos pos : loose.subList(0, Math.min(most, loose.size()))) {
					Vec3 away = Vec3.atCenterOf(pos).subtract(at).normalize();
					var block = Fling.tear(level, pos, away.scale(0.3 + random.nextDouble() * heavy * 0.12).add(ahead.scale(-0.25)).add(0, 0.5 + random.nextDouble() * (0.3 + heavy * 0.14), 0));
					block.dropItem = false;
					if (random.nextInt(3) == 0) block.igniteForSeconds(6);
				}
			}
			// Then one blast after the other eats its way into the wall.
			int blasts = speed < 2 ? 1 : (int) Math.min(6, 1 + heavy * 0.75);
			for (int i = 0; i < blasts; i++) {
				Vec3 there = at.add(ahead.scale(i * (2.5 + heavy * 0.45)));
				float size = (float) Math.min(11, 1 + speed * 1.7 - i * 0.6);
				double hole = speed < 1.8 ? 0 : 1 + heavy * 0.95 - i * 0.35;
				Runnable blast = () -> {
					level.explode(null, there.x, there.y, there.z, size, speed > 2.2, size > 5 ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.TNT);
					carve(level, there, hole);
				};
				if (i == 0) blast.run();
				else blasting.put(blast, time + i * 2);
			}
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, heavy * 7, heavy * 5, heavy * 7), e -> e != p && e.isAlive())) {
				double far = e.position().distanceTo(at) / (heavy * 3.5);
				if (far < 1) push(e, e.position().subtract(at).normalize().scale(heavy * 0.35 * (1 - far)).add(0, 0.4 + heavy * 0.12 * (1 - far), 0));
			}
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, (int) Math.min(14, 1 + heavy * 1.6), heavy * 0.7, 0);
			farParticles(level, ParticleTypes.LAVA, at, (int) (heavy * 45), 0.6 + heavy * 0.2, 0.4);
			farParticles(level, ParticleTypes.FLAME, at, (int) (heavy * 60), 0.5 + heavy * 0.15, 0.1 + heavy * 0.09);
			farParticles(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at, (int) (heavy * 22), 0.8 + heavy * 0.35, 0.05 + heavy * 0.012);
			farParticles(level, ParticleTypes.LARGE_SMOKE, at, (int) (heavy * 50), 1 + heavy * 0.3, 0.12);
			sound(level, at, SoundEvents.GENERIC_EXPLODE, (float) (3 + heavy), (float) Math.max(0.5, 1.1 - speed * 0.13));
			if (speed < 2) return;
			sound(level, at, SoundEvents.WARDEN_SONIC_BOOM, (float) (2 + heavy), 0.6F);
			sound(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, (float) (2 + heavy), 0.6F);
			sound(level, at, SoundEvents.WITHER_BREAK_BLOCK, (float) (1 + heavy * 0.5), 0.5F);
			if (speed > STAGES[3]) sound(level, at, SoundEvents.DRAGON_FIREBALL_EXPLODE, 9, 0.5F);
		}

		/** The game's own explosions hardly scratch stone, so the big ones get a real hole. Chests and bedrock stay. */
		private void carve(ServerLevel level, Vec3 middle, double radius) {
			if (radius <= 0) return;
			int r = (int) Math.ceil(radius) + 1;
			BlockPos center = BlockPos.containing(middle);
			for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
				BlockState state = level.getBlockState(pos);
				// Flat at the bottom, so that one can walk out of it, and ragged at the edges.
				double y = pos.getY() - center.getY();
				double far = Math.sqrt(pos.distSqr(center) + (y < 0 ? y * y * 1.5 : 0)) + random.nextDouble() * 1.3;
				if (far > radius || state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || state.getBlock().getExplosionResistance() > 100 || !state.getFluidState().isEmpty()) continue;
				if (random.nextInt(90) == 0) farParticles(level, dust(state), Vec3.atCenterOf(pos), 12, 0.6, 0.4);
				if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore")) level.destroyBlock(pos, true);
				else level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
			}
		}

		/** Blasts that are still to come. */
		private final Map<Runnable, Integer> blasting = new java.util.LinkedHashMap<>();

		@Override
		protected void tick() {
			for (Runnable blast : blasting.entrySet().stream().filter(e -> e.getValue() <= time).map(Map.Entry::getKey).toList()) {
				blasting.remove(blast);
				blast.run();
			}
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
		private final Set<BlockPos> changed = new java.util.LinkedHashSet<>();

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
			// First the way: hills, trees and houses step aside for as long as the walls stand.
			clear(part == 0 ? -3 : part * (LONG - 1), (part + 1) * (LONG - 1));
			for (int along = 0; along < LONG; along++) for (int up = -3; up < HIGH; up++) {
				BlockPos pos = foot.relative(ahead, along).above(up);
				if (level.getBlockState(pos).getDestroySpeed(level, pos) < 0) continue;
				boolean edge = up == HIGH - 1 || along == 0 || along == LONG - 1;
				put(pos, state(edge ? "polished_blackstone_bricks" : up == 3 ? "pearlescent_froglight" : "smooth_quartz"));
			}
			Vec3 at = Vec3.atCenterOf(foot.relative(ahead, LONG / 2).above(3));
			farParticles(level, ParticleTypes.CLOUD, at, 60, 2, 0.05);
			sound(level, at, SoundEvents.PISTON_EXTEND, 1.5F, 0.7F + part * 0.08F);
			sound(level, at, named("block.deepslate_bricks.place"), 1.5F, 0.6F);
		}

		private void put(BlockPos pos, BlockState state) {
			place(level, pos, state, left() + 1);
			changed.add(pos.immutable());
		}

		/** Everything between the two rows of walls. The ground below stays. */
		private void clear(int from, int to) {
			for (int along = from; along <= to; along++) for (int side = -2; side <= 2; side++) for (int up = 0; up < HIGH + 3; up++) {
				BlockPos pos = origin.relative(ahead, along).relative(ahead.getClockWise(), side).above(up);
				BlockState there = level.getBlockState(pos);
				if (there.isAir() || there.getDestroySpeed(level, pos) < 0 || changed.contains(pos)) continue;
				put(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				if (random.nextInt(6) == 0) farParticles(level, dust(there), Vec3.atCenterOf(pos), 6, 0.4, 0.1);
			}
		}

		/** Puts the hills back first, then makes sure that nobody is inside one. */
		@Override
		protected void stop() {
			changed.forEach(pos -> match.temp.back(level, pos));
			for (ServerPlayer p : match.online()) {
				softLanding(p, 100);
				if (p.level() == level) BodyEvents.free(p);
			}
		}

		private void finishLine() {
			clear(PARTS * (LONG - 1), PARTS * (LONG - 1) + 6);
			BlockPos middle = origin.relative(ahead, PARTS * (LONG - 1) + 4).above(4);
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				BlockPos pos = middle.offset(x, 0, z);
				put(pos, state(x == 0 && z == 0 ? "gold_block" : "polished_blackstone"));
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
