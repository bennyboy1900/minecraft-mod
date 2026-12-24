package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Holds sneak: everything loose flies in and circles around. Lets go: everything flies out again, and whoever is in the way is hit by it. */
final class Vacuum extends Run {
	private static final int BLOCKS = 46, BODIES = 14, ITEMS = 40;
	private static final double REACH = 13;

	/** Place in the whirl: radius, height, tilt and speed are different for each. */
	private static final class Orbit {
		double angle, radius, height, speed;
		int since;
	}

	private static final class Whirl {
		final Map<Lump, Orbit> blocks = new HashMap<>();
		final Map<Entity, Orbit> bodies = new HashMap<>();
		int held;
	}

	private record Shot(Lump lump, UUID by, List<UUID> hit, int since) {
	}

	private final Map<UUID, Whirl> whirls = new HashMap<>();
	private final List<Shot> shots = new ArrayList<>();

	private Orbit orbit(Vec3 middle, Vec3 from, boolean big) {
		Orbit o = new Orbit();
		o.angle = Math.atan2(from.z - middle.z, from.x - middle.x);
		o.radius = big ? 3.4 + random.nextDouble() * 1.6 : 1.9 + random.nextDouble() * 2.6;
		o.height = random.nextDouble() * 3.4 - 0.7;
		o.speed = 0.14 + random.nextDouble() * 0.08;
		o.since = time;
		return o;
	}

	/** Faster the longer it lasts, on a ring that sways. */
	private static Vec3 place(Vec3 middle, Orbit o, int held, int time) {
		double sway = Math.sin(time * 0.05 + o.height * 2) * 0.35;
		return middle.add(Math.cos(o.angle) * o.radius, o.height + sway + Math.sin(o.angle + time * 0.02) * o.radius * 0.22, Math.sin(o.angle) * o.radius);
	}

	private static boolean loose(ServerLevel level, BlockPos pos, BlockState state) {
		return Fling.loose(level, pos, state, 1.6) && !state.hasBlockEntity() && (natural(state) || state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS) || state.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)) && !state.is(BlockTags.BASE_STONE_NETHER) || state.is(net.minecraft.world.level.block.Blocks.NETHERRACK);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Whirl w = whirls.computeIfAbsent(p.getUUID(), id -> new Whirl());
		boolean holds = p.isShiftKeyDown() && !p.isSpectator();
		ServerLevel level = p.level();
		Vec3 middle = p.position().add(0, 1.1, 0);
		if (!holds) {
			if (w.held > 0) release(p, w);
			return;
		}
		w.held++;
		if (w.held == 1) sound(p, SoundEvents.BREEZE_INHALE, 1.6F, 0.7F);
		if (w.held % 9 == 1) sound(p, SoundEvents.ELYTRA_FLYING, 0.5F, (float) Math.min(1.7, 0.8 + w.held * 0.006));
		if (every(2)) {
			CompoundTag tag = at(middle);
			tag.putInt("entity", p.getId());
			tag.putInt("held", w.held);
			showAll("suck", tag);
		}
		pull(p, level, w, middle);
		double spin = Math.min(2.4, 0.7 + w.held * 0.012);
		w.blocks.keySet().removeIf(Lump::gone);
		w.blocks.forEach((lump, o) -> {
			o.angle += o.speed * spin;
			Vec3 to = place(middle, o, w.held, time);
			double near = Math.min(1, 0.09 + (time - o.since) * 0.035);
			lump.to(lump.at.lerp(to, near), 0.12F, 0.17F, 0.05F, 2);
		});
		w.bodies.keySet().removeIf(e -> e.isRemoved() || !e.isAlive() || e.level() != level);
		w.bodies.forEach((e, o) -> {
			o.angle += o.speed * 0.8 * spin;
			Vec3 to = place(middle, o, w.held, time), v = to.subtract(e.position().add(0, e.getBbHeight() / 2, 0));
			v = v.scale(0.34);
			if (v.length() > 1.6) v = v.normalize().scale(1.6);
			e.setDeltaMovement(v);
			e.needsSync = true;
			e.resetFallDistance();
			if (e instanceof ServerPlayer other && every(2)) launch(other, v);
			if (e instanceof LivingEntity living && !(e instanceof ServerPlayer) && every(20)) living.hurtServer(level, p.damageSources().playerAttack(p), 1.5F);
		});
		gauge(p, Math.min(BLOCKS + BODIES, w.blocks.size() + w.bodies.size()), BLOCKS + BODIES);
	}

	private void pull(ServerPlayer p, ServerLevel level, Whirl w, Vec3 middle) {
		double reach = Math.min(REACH, 4 + w.held * 0.12);
		int items = (int) w.bodies.keySet().stream().filter(e -> e instanceof ItemEntity).count();
		for (Entity e : level.getEntities(p, AABB.ofSize(middle, reach * 2, reach * 1.6, reach * 2), e -> !e.isPassenger() && !w.bodies.containsKey(e))) {
			if (e.position().distanceTo(middle) > reach || e instanceof EnderDragon || e instanceof WitherBoss) continue;
			boolean item = e instanceof ItemEntity || e instanceof FallingBlockEntity || e instanceof Projectile || e instanceof net.minecraft.world.entity.item.PrimedTnt;
			if (!item && (!(e instanceof LivingEntity living) || living.isDeadOrDying() || e instanceof net.minecraft.world.entity.decoration.ArmorStand)) continue;
			if (item ? items++ >= ITEMS : w.bodies.size() - items >= BODIES) continue;
			if (whirls.values().stream().anyMatch(o -> o.bodies.containsKey(e))) continue;
			if (e instanceof ItemEntity i) i.setPickUpDelay(12);
			w.bodies.put(e, orbit(middle, e.position(), !item));
			sound(e, SoundEvents.BREEZE_SLIDE, 0.6F, 1.3F);
		}
		w.bodies.keySet().forEach(e -> {
			if (e instanceof ItemEntity i) i.setPickUpDelay(12);
		});
		if (w.blocks.size() >= BLOCKS || !every(2)) return;
		// The closest ones first, and only what lies on top.
		for (int tries = 0; tries < 26; tries++) {
			double a = random.nextDouble() * Math.PI * 2, far = 2 + random.nextDouble() * Math.min(7, 2 + w.held * 0.07);
			BlockPos pos = BlockPos.containing(middle.x + Math.cos(a) * far, p.getY() + 5, middle.z + Math.sin(a) * far);
			for (int down = 0; down < 10; down++, pos = pos.below()) {
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || state.canBeReplaced()) continue;
				if (match.temp.contains(level, pos) || !loose(level, pos, state)) break;
				if (state.is(BlockTags.BASE_STONE_OVERWORLD) && random.nextInt(4) != 0) break;
				if (!level.getBlockState(pos.above()).isAir() && !level.getBlockState(pos.above()).canBeReplaced()) break;
				if (level.getBlockState(pos.above()).canBeReplaced() && level.getFluidState(pos.above()).isEmpty()) level.removeBlock(pos.above(), false);
				Fling.take(level, pos);
				level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
				Lump lump = new Lump(this, level, Vec3.atCenterOf(pos), state, 0.62F);
				w.blocks.put(lump, orbit(middle, Vec3.atCenterOf(pos), false));
				return;
			}
		}
	}

	/** Out it goes: straight ahead, a little spread, harder the longer it has turned. */
	private void release(ServerPlayer p, Whirl w) {
		double force = Math.min(2.3, 1.1 + w.held * 0.012);
		Vec3 look = p.getLookAngle();
		sound(p, SoundEvents.BREEZE_SHOOT, 1.8F, 0.6F);
		sound(p, SoundEvents.GENERIC_EXPLODE, 0.5F, 1.6F);
		CompoundTag tag = at(p.position().add(0, 1.1, 0));
		tag.putInt("entity", p.getId());
		tag.putDouble("dx", look.x);
		tag.putDouble("dy", look.y);
		tag.putDouble("dz", look.z);
		showAll("spit", tag);
		for (Lump l : w.blocks.keySet()) {
			l.motion = look.scale(force * (0.8 + random.nextDouble() * 0.4)).add(random.nextGaussian() * 0.13, 0.12 + random.nextGaussian() * 0.1, random.nextGaussian() * 0.13);
			shots.add(new Shot(l, p.getUUID(), new ArrayList<>(), time));
		}
		for (Entity e : w.bodies.keySet()) {
			Vec3 v = look.scale(force * 0.9).add(random.nextGaussian() * 0.15, 0.35, random.nextGaussian() * 0.15);
			if (e instanceof ServerPlayer other) {
				launch(other, v);
				softLanding(other, 100);
			} else {
				e.setDeltaMovement(v);
				e.needsSync = true;
			}
			if (e instanceof LivingEntity living && !(e instanceof ServerPlayer)) living.hurtServer(p.level(), p.damageSources().playerAttack(p), 3);
			if (e instanceof ItemEntity i) i.setPickUpDelay(20);
		}
		w.blocks.clear();
		w.bodies.clear();
		w.held = 0;
		gauge(p, 0, BLOCKS + BODIES);
	}

	@Override
	protected void tick() {
		shots.removeIf(this::flies);
	}

	private boolean flies(Shot s) {
		Lump l = s.lump;
		if (l.gone()) return true;
		ServerLevel level = (ServerLevel) l.display.level();
		Vec3 from = l.at;
		l.fly(0.045, 0.985, 0.3F);
		ServerPlayer by = level.getServer().getPlayerList().getPlayer(s.by);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, l.at).inflate(0.55), LivingEntity::isAlive)) {
			if (e.getUUID().equals(s.by) || s.hit.contains(e.getUUID())) continue;
			s.hit.add(e.getUUID());
			float hard = Math.min(9, 3 + 3 * l.state.getDestroySpeed(level, BlockPos.containing(l.at)));
			e.setInvulnerableTime(0);
			e.hurtServer(level, by == null ? level.damageSources().generic() : level.damageSources().playerAttack(by), e instanceof ServerPlayer ? hard / 3 : hard);
			push(e, l.motion.scale(0.3).add(0, 0.15, 0));
		}
		var hit = level.clip(new net.minecraft.world.level.ClipContext(from, l.at, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
		boolean wall = hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
		if (!wall && time - s.since < 100) return false;
		land(l, wall ? hit.getBlockPos().relative(hit.getDirection()) : BlockPos.containing(l.at));
		return true;
	}

	/** It is a real block again, wherever it has come down. */
	private void land(Lump l, BlockPos near) {
		ServerLevel level = (ServerLevel) l.display.level();
		l.remove();
		particles(level, dust(l.state), l.at, 12, 0.3, 0.1);
		l.state.getSounds(level).breakSound().ifPresent(s -> sound(level, l.at, s, 0.8F, 0.8F));
		if (level.getBlockState(near).canBeReplaced()) {
			Fling.fly(level, Vec3.atBottomCenterOf(near), l.state, Vec3.ZERO, null);
		}
	}

	@Override
	protected void stop() {
		// The displays are gone already, but what they stood for is not lost.
		for (ServerPlayer p : match.online()) {
			Whirl w = whirls.get(p.getUUID());
			if (w == null) continue;
			w.blocks.keySet().forEach(l -> Fling.fly(p.level(), l.at, l.state, new Vec3(random.nextGaussian() * 0.3, 0.2, random.nextGaussian() * 0.3), null));
			w.bodies.keySet().forEach(e -> e.setDeltaMovement(e.getDeltaMovement().scale(0.4)));
		}
		shots.forEach(s -> {
			if (s.lump.display.level() instanceof ServerLevel level) Fling.fly(level, s.lump.at, s.lump.state, s.lump.motion.scale(0.5), null);
		});
	}
}
