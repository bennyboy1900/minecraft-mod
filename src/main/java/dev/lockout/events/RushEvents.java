package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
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
		g.add("no_limit", "golden_boots", "mixed", 3, 80, 1.2, "speed push", s -> !s.end(), NoLimit::new);
		g.add("dash", "wind_charge", "good", 3, 45, 1.2, "push sneak gravity", s -> true, Dash::new);
		g.add("wall_run", "ladder", "good", 3, 60, 1.2, "climb gravity", s -> s.grounded() && !s.end(), WallRun::new);
		return g.list;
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
