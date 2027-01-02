package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All monsters run twice as fast, and no wall keeps them out: they dig as fast as stone tools do, with nothing in their hands. */
final class BareHands extends Run {
	private static final int RADIUS = 40;
	/** What a player with a full set of stone tools would take. */
	private static final List<ItemStack> TOOLS = List.of(new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.STONE_SHOVEL), new ItemStack(Items.STONE_HOE), new ItemStack(Items.STONE_SWORD));

	private static final class Digger {
		BlockPos at;
		float done;
		boolean tunnel;
		Vec3 last = Vec3.ZERO;
		int still, seen;
	}

	private final Map<Mob, Digger> diggers = new HashMap<>();

	@Override
	protected void start() {
		each(p -> {
			reinforce(p, 8, 4);
			sound(p, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1, 0.6F);
		});
	}

	@Override
	protected void tick() {
		if (every(160) && left() > 200) each(p -> reinforce(p, 8, 2));
		if (every(10)) each(p -> {
			if (p.level().dimension() == Lockout.STAGE) return;
			for (Mob m : monsters(p.level(), p.position(), RADIUS)) diggers.computeIfAbsent(m, this::quick).seen = time;
		});
		diggers.entrySet().removeIf(e -> {
			Mob m = e.getKey();
			if (m.isAlive() && !m.isRemoved() && time - e.getValue().seen < 100) return false;
			rest(m, e.getValue());
			return true;
		});
		diggers.forEach(this::work);
	}

	private Digger quick(Mob m) {
		change(m, Attributes.MOVEMENT_SPEED, 2);
		change(m, Attributes.FLYING_SPEED, 2);
		particles((ServerLevel) m.level(), ParticleTypes.ANGRY_VILLAGER, m.getEyePosition().add(0, 0.5, 0), 3, 0.3, 0);
		return new Digger();
	}

	private void work(Mob m, Digger d) {
		ServerLevel level = (ServerLevel) m.level();
		if (m.onGround() && m.getDeltaMovement().horizontalDistanceSqr() > 0.004 && time % 3 == 0) particles(level, dust(level.getBlockState(under(m))), m.position(), 2, 0.15, 0.02);
		if (m instanceof EnderDragon || m instanceof Vex || m.isPassenger() || m.isNoAi()) return;
		if ((time + m.getId()) % 20 == 0 && (m.getTarget() == null || !m.getTarget().isAlive()) && !(m instanceof NeutralMob)) {
			// They do not need to see anybody, they just know.
			ServerPlayer near = prey(m);
			if (near != null) m.setTarget(near);
		}
		LivingEntity target = m.getTarget();
		if (target == null || !target.isAlive() || target.level() != level || m.distanceTo(target) > RADIUS) {
			rest(m, d);
			return;
		}
		if ((time + m.getId()) % 10 == 0) {
			boolean sees = m.hasLineOfSight(target);
			d.still = m.position().distanceToSqr(d.last) < 0.2 ? d.still + 1 : 0;
			d.last = m.position();
			if (sees && (m instanceof RangedAttackMob || loose(m) || m.distanceTo(target) < 2.2)) d.tunnel = false;
			else if (loose(m)) d.tunnel = true;
			else if (d.at == null) {
				Path path = m.getNavigation().createPath(target, 0);
				d.tunnel = path == null || !path.canReach() || d.still > 3;
			}
			if (!d.tunnel) rest(m, d);
		}
		if (!d.tunnel) return;
		if (d.at == null || breaking(level, d.at) <= 0 || m.getEyePosition().distanceTo(Vec3.atCenterOf(d.at)) > 5) {
			rest(m, d);
			d.at = loose(m) ? between(m, target) : next(m, target);
		}
		if (d.at != null) dig(m, d, level);
	}

	private ServerPlayer prey(Mob m) {
		ServerPlayer best = null;
		for (ServerPlayer p : players()) {
			if (!p.isAlive() || p.isSpectator() || p.isCreative() || p.level() != m.level() || p.distanceTo(m) > RADIUS) continue;
			if (best == null || p.distanceToSqr(m) < best.distanceToSqr(m)) best = p;
		}
		return best;
	}

	/** Hops or flies, and finds its own way once there is a hole. */
	private static boolean loose(Mob m) {
		return m instanceof AbstractCubeMob || m instanceof Ghast || m instanceof Phantom || m.isNoGravity();
	}

	private static BlockPos between(Mob m, LivingEntity target) {
		Vec3 eye = m.getEyePosition();
		BlockHitResult hit = m.level().clip(new ClipContext(eye, target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, m));
		return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(eye) > 2.5 + m.getBbWidth() ? null : hit.getBlockPos();
	}

	/** One step closer: what is in the way of it, or the step itself if nothing is. Upwards and downwards they dig stairs. */
	private BlockPos next(Mob m, LivingEntity target) {
		ServerLevel level = (ServerLevel) m.level();
		BlockPos feet = BlockPos.containing(m.getX(), m.getY() + 0.3, m.getZ()), goal = BlockPos.containing(target.getX(), target.getY() + 0.3, target.getZ());
		int dx = goal.getX() - feet.getX(), dy = goal.getY() - feet.getY(), dz = goal.getZ() - feet.getZ();
		Direction way = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz != 0 ? dz > 0 ? Direction.SOUTH : Direction.NORTH : m.getDirection();
		boolean close = Math.max(Math.abs(dx), Math.abs(dz)) <= 1;
		// Whoever stands on a pillar loses it.
		if (dy > 1 && close) {
			BlockPos under = target.getOnPos();
			if (breaking(level, under) > 0 && m.getEyePosition().distanceTo(Vec3.atCenterOf(under)) < 4.5) return under;
		}
		if (dx == 0 && dz == 0 && dy < 0) return blocked(level, body(m, feet.below()));
		int up = dy > 0 ? 1 : 0;
		if (up > 0) {
			// Without anything to step on there is no way up, so they stay level until there is.
			BlockPos step = feet.relative(way);
			for (int i = 0; close && i < 4 && level.getBlockState(step).getCollisionShape(level, step).isEmpty(); i++) {
				way = way.getClockWise();
				step = feet.relative(way);
			}
			if (level.getBlockState(step).getCollisionShape(level, step).isEmpty()) up = 0;
		}
		BlockPos to = feet.relative(way).above(up);
		if (up > 0) {
			BlockPos head = blocked(level, body(m, feet.above()));
			if (head != null) return head;
		}
		BlockPos wall = blocked(level, body(m, to));
		if (wall != null) return wall;
		if (dy < 0 && level.getBlockState(to.below()).isCollisionShapeFullBlock(level, to.below())) {
			BlockPos floor = blocked(level, body(m, to.below()));
			if (floor != null) return floor;
		}
		// The way is free. Their own idea of it would lead them around the whole house.
		m.goalSelector.disableControlFlag(Goal.Flag.MOVE);
		m.getNavigation().stop();
		m.getMoveControl().setWantedPosition(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1);
		return null;
	}

	/** The room it takes up in that block, above what it can simply step on. */
	private static AABB body(Mob m, BlockPos pos) {
		double half = Math.max(0.3, m.getBbWidth() / 2 - 0.05);
		return new AABB(pos.getX() + 0.5 - half, pos.getY() + 0.55, pos.getZ() + 0.5 - half, pos.getX() + 0.5 + half, pos.getY() + Math.max(0.9, m.getBbHeight()), pos.getZ() + 0.5 + half);
	}

	/** @return the highest block in there that can be dug, so that nothing is left hanging over their heads */
	private static BlockPos blocked(ServerLevel level, AABB room) {
		BlockPos best = null;
		for (BlockPos pos : BlockPos.betweenClosed(room)) {
			BlockState state = level.getBlockState(pos);
			if (breaking(level, pos) <= 0 || state.getCollisionShape(level, pos).toAabbs().stream().noneMatch(b -> b.move(pos).intersects(room))) continue;
			if (best == null || pos.getY() > best.getY()) best = pos.immutable();
		}
		return best;
	}

	/** @return how much of the block goes per tick with the best stone tool, 0 if never */
	private static float breaking(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		float hard = state.getDestroySpeed(level, pos);
		if (state.isAir() || hard < 0 || state.getCollisionShape(level, pos).isEmpty()) return 0;
		if (hard == 0) return 1;
		float best = 0;
		for (ItemStack tool : TOOLS) best = Math.max(best, tool.getDestroySpeed(state) / hard / (drops(state, tool) ? 30 : 100));
		return best;
	}

	private static boolean drops(BlockState state, ItemStack tool) {
		return !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
	}

	private void dig(Mob m, Digger d, ServerLevel level) {
		BlockState state = level.getBlockState(d.at);
		Vec3 mid = Vec3.atCenterOf(d.at);
		if (!loose(m)) {
			m.goalSelector.disableControlFlag(Goal.Flag.MOVE);
			m.goalSelector.disableControlFlag(Goal.Flag.LOOK);
			m.getNavigation().stop();
			m.getLookControl().setLookAt(mid.x, mid.y, mid.z, 60, 60);
		}
		if ((time + m.getId()) % 5 == 0) {
			m.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			state.getSounds(level).hitSound().ifPresent(s -> sound(level, mid, s, 0.6F, 0.7F));
			Vec3 face = mid.add(m.getEyePosition().subtract(mid).normalize().scale(0.6));
			particles(level, dust(state), face, 5, 0.15, 0.05);
		}
		d.done += breaking(level, d.at);
		level.destroyBlockProgress(m.getId(), d.at, Math.min(9, (int) (d.done * 10)));
		if (d.done < 1) return;
		level.destroyBlock(d.at, TOOLS.stream().anyMatch(t -> drops(state, t)), m);
		rest(m, d);
	}

	private static void rest(Mob m, Digger d) {
		if (d.at != null && m.level() instanceof ServerLevel level) level.destroyBlockProgress(m.getId(), d.at, -1);
		d.at = null;
		d.done = 0;
	}

	@Override
	protected void stop() {
		diggers.forEach(BareHands::rest);
		diggers.clear();
	}
}
