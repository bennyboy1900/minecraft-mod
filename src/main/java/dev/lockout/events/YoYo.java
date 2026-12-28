package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A yo-yo with twelve blocks of string. It sleeps at the end for as long as the key is held, follows the eyes, saws through ore and brings home what it finds. */
public final class YoYo extends Run {
	public static final int HOME = 0, OUT = 1, SLEEP = 2, BACK = 3;
	public static final double STRING = 12;
	/** Ticks between the key and the moment it leaves the hand. The arm swings back in that time, the client counts along. */
	public static final int WINDUP = 3;
	private static final double SPEED = 1.5;

	private static final class Toy {
		int phase = HOME, age, rest;
		Vec3 at = Vec3.ZERO, way = Vec3.ZERO;
		/** 1 for a fresh throw. It comes back when nothing is left. */
		double spin;
		final List<ItemEntity> cargo = new ArrayList<>();
		final Map<Integer, Integer> hits = new HashMap<>();
		BlockPos saws;
		double done;
	}

	private final Map<UUID, Toy> toys = new HashMap<>();

	/** The left hand, a bit in front of the body. Same on the client. */
	public static Vec3 hand(Vec3 eye, float yaw, float pitch, double size) {
		return eye.add(Vec3.directionFromRotation(0, yaw - 90).scale(0.34 * size)).add(Vec3.directionFromRotation(pitch * 0.5F, yaw).scale(0.5 * size)).add(0, -0.42 * size, 0);
	}

	private static Vec3 hand(ServerPlayer p) {
		return hand(p.getEyePosition(), p.getYRot(), p.getXRot(), p.getScale());
	}

	@Override
	protected void join(ServerPlayer p) {
		// Sneaking is the trigger, so it must not slow anybody down.
		add(p, Attributes.SNEAKING_SPEED, 0.5);
		Toy t = toys.put(p.getUUID(), new Toy());
		if (t != null) drop(p, t);
	}

	@Override
	protected void leave(ServerPlayer p) {
		Toy t = toys.remove(p.getUUID());
		if (t != null) drop(p, t);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Toy t = toys.get(p.getUUID());
		if (t == null) return;
		boolean sneaked = sneaked(p), held = p.isShiftKeyDown();
		t.age++;
		if (t.phase == HOME) {
			if (!sneaked || time < t.rest) return;
			t.phase = OUT;
			t.age = 0;
			t.spin = 1;
			t.hits.clear();
			t.at = hand(p);
			tell(p, t);
			return;
		}
		if (t.phase == OUT && t.age <= WINDUP) {
			t.at = hand(p);
			t.way = p.getLookAngle().scale(SPEED);
			if (t.age == WINDUP) sound(p, SoundEvents.FISHING_BOBBER_THROW, 0.9F, 0.8F);
			return;
		}
		Vec3 before = t.at;
		if (before.distanceTo(p.position()) > STRING * 3) {
			home(p, t);
			return;
		}
		switch (t.phase) {
			case OUT -> out(p, t, held);
			case SLEEP -> sleep(p, t, held);
			default -> {
				if (back(p, t)) return;
			}
		}
		strike(p, t, before);
		collect(p, t);
		tell(p, t);
	}

	private void out(ServerPlayer p, Toy t, boolean held) {
		Vec3 eye = p.getEyePosition(), next = t.at.add(t.way);
		BlockHitResult wall = clip(p, t.at, next);
		boolean stop = wall.getType() != HitResult.Type.MISS;
		// From the hand into the line of sight, so that it goes where the cross is.
		Vec3 look = t.way.normalize(), off = next.subtract(eye);
		next = next.subtract(off.subtract(look.scale(off.dot(look))).scale(0.3));
		if (stop) next = wall.getLocation().add(wall.getDirection().getUnitVec3().scale(0.28));
		if (next.distanceTo(eye) >= STRING) {
			next = eye.add(next.subtract(eye).normalize().scale(STRING));
			stop = true;
		}
		t.at = next;
		if (!stop) return;
		t.phase = SLEEP;
		t.age = 0;
		t.way = Vec3.ZERO;
		sound(p.level(), t.at, SoundEvents.TRIPWIRE_CLICK_ON, 0.7F, 1.5F);
		if (!held) t.spin = Math.min(t.spin, 0.06);
	}

	private void sleep(ServerPlayer p, Toy t, boolean held) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		BlockHitResult aim = clip(p, eye, eye.add(look.scale(STRING)));
		boolean wall = aim.getType() != HitResult.Type.MISS;
		Vec3 goal = wall ? aim.getLocation().add(aim.getDirection().getUnitVec3().scale(0.28)) : eye.add(look.scale(STRING));
		// Whoever stands in the way of the look gets it, instead of having it hang behind them.
		LivingEntity prey = prey(p, eye, goal);
		if (prey != null) {
			goal = prey.getBoundingBox().getCenter().add(0, prey.getBbHeight() * 0.15, 0);
			wall = false;
		}
		// On a spring: it swings past the goal a little, and a flick of the mouse throws it around.
		t.way = t.way.scale(0.62).add(goal.subtract(t.at).scale(0.26));
		if (t.way.length() > 1.9) t.way = t.way.normalize().scale(1.9);
		Vec3 next = t.at.add(t.way);
		BlockHitResult hit = clip(p, t.at, next);
		if (hit.getType() != HitResult.Type.MISS) {
			next = hit.getLocation().add(hit.getDirection().getUnitVec3().scale(0.28));
			t.way = t.way.scale(0.4);
		}
		t.at = next;
		t.spin -= 1 / 110.0;
		if (wall && t.at.distanceTo(goal) < 0.9) saw(p, t, aim);
		else stopSawing(p, t);
		if (held && t.spin > 0 || t.age < 3) return;
		stopSawing(p, t);
		t.phase = BACK;
		t.age = 0;
		sound(p, SoundEvents.FISHING_BOBBER_RETRIEVE, 0.8F, 1.2F);
	}

	private static LivingEntity prey(ServerPlayer p, Vec3 from, Vec3 to) {
		LivingEntity best = null;
		double near = Double.MAX_VALUE;
		for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1), e -> e != p && e.isAlive() && !e.isSpectator() && !e.isInvisibleTo(p))) {
			double far = e.getBoundingBox().inflate(0.3).clip(from, to).map(from::distanceTo).orElse(Double.MAX_VALUE);
			if (far < near) {
				near = far;
				best = e;
			}
		}
		return best;
	}

	/** @return true once it is in the hand again */
	private boolean back(ServerPlayer p, Toy t) {
		Vec3 way = hand(p).subtract(t.at);
		double pace = Math.min(2.1, 0.35 + 0.22 * t.age), far = way.length();
		if (far <= pace + 0.2) {
			home(p, t);
			return true;
		}
		t.way = way.normalize().scale(pace);
		t.at = t.at.add(t.way);
		return false;
	}

	private void home(ServerPlayer p, Toy t) {
		stopSawing(p, t);
		t.phase = HOME;
		t.rest = time + 4;
		t.at = hand(p);
		tell(p, t);
		sound(p, SoundEvents.ITEM_FRAME_ADD_ITEM, 0.9F, 1.4F);
		drop(p, t);
	}

	/** What it has brought goes into the pockets. */
	private static void drop(ServerPlayer p, Toy t) {
		for (ItemEntity item : t.cargo) {
			if (item.isRemoved() || item.level() != p.level()) continue;
			item.setPos(p.getX(), p.getY() + 0.3, p.getZ());
			item.setNoPickUpDelay();
			item.playerTouch(p);
		}
		t.cargo.clear();
	}

	private static BlockHitResult clip(ServerPlayer p, Vec3 from, Vec3 to) {
		return p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
	}

	private void strike(ServerPlayer p, Toy t, Vec3 before) {
		double fast = t.at.distanceTo(before);
		for (Entity e : p.level().getEntities(p, new AABB(before, t.at).inflate(1))) {
			if (!(e instanceof LivingEntity victim) || !victim.isAlive() || t.hits.getOrDefault(e.getId(), -100) > time - 7) continue;
			AABB box = e.getBoundingBox().inflate(0.32);
			if (!box.contains(t.at) && box.clip(before, t.at).isEmpty()) continue;
			t.hits.put(e.getId(), time);
			Vec3 way = t.at.subtract(before);
			// One that spins in place still grinds away at whoever it touches.
			push(victim, (fast > 0.3 ? way.normalize() : p.getLookAngle().multiply(1, 0, 1)).scale(0.2 + 0.25 * Math.min(1.6, fast)).add(0, 0.16, 0));
			if (!(victim instanceof Player || victim instanceof AbstractVillager || victim instanceof TamableAnimal a && a.isTame())) {
				victim.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) ((4 + 4 * Math.min(1.5, fast)) * power));
				t.spin -= 0.03;
			}
			CompoundTag tag = at(t.at);
			tag.putInt("entity", p.getId());
			showAll("yoyo_hit", tag);
		}
	}

	private void collect(ServerPlayer p, Toy t) {
		AABB near = AABB.ofSize(t.at, 2.8, 2.8, 2.8);
		if (t.cargo.size() < 32) for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, near)) if (!t.cargo.contains(item) && !owns(item) && item.getAge() > 2) t.cargo.add(item);
		t.cargo.removeIf(Entity::isRemoved);
		for (int i = 0; i < t.cargo.size(); i++) {
			// They trail behind like the tail of a kite.
			Vec3 to = t.at.subtract(t.way.scale(0.12 * (i + 1) / Math.max(1, t.cargo.size()))).add(0, -0.15, 0);
			ItemEntity item = t.cargo.get(i);
			item.setDeltaMovement(to.subtract(item.position()).scale(0.6));
			item.needsSync = true;
		}
		if (t.phase == BACK) for (ExperienceOrb orb : p.level().getEntitiesOfClass(ExperienceOrb.class, near)) orb.setPos(t.at);
	}

	private void saw(ServerPlayer p, Toy t, BlockHitResult aim) {
		ServerLevel level = p.level();
		BlockPos pos = aim.getBlockPos();
		BlockState state = level.getBlockState(pos);
		if (!pos.equals(t.saws)) {
			stopSawing(p, t);
			t.saws = pos;
		}
		t.spin -= 1 / 260.0;
		Vec3 at = aim.getLocation();
		if (!Toys.soft(level, pos, state) || Toys.tool(p, state).isEmpty()) {
			if (every(3)) particles(level, ParticleTypes.ELECTRIC_SPARK, at, 4, 0.05, 0.4);
			if (every(5)) sound(level, at, SoundEvents.GRINDSTONE_USE, 0.25F, 1.9F);
			return;
		}
		particles(level, dust(state), at, 3, 0.08, 0.1);
		if (every(4)) sound(level, at, state.getSounds(level).hitSound().map(net.minecraft.core.Holder::value).orElse(null), 0.6F, 1.5F);
		t.done += 1 / (3 + state.getDestroySpeed(level, pos) * 4.5);
		if (t.done < 1) level.destroyBlockProgress(-7000 - p.getId(), pos, (int) (t.done * 9.9));
		else {
			stopSawing(p, t);
			Toys.mine(p, pos);
		}
	}

	private static void stopSawing(ServerPlayer p, Toy t) {
		if (t.saws != null) p.level().destroyBlockProgress(-7000 - p.getId(), t.saws, -1);
		t.saws = null;
		t.done = 0;
	}

	private void tell(ServerPlayer p, Toy t) {
		CompoundTag tag = at(t.at);
		tag.putInt("entity", p.getId());
		tag.putInt("phase", t.phase);
		tag.putDouble("spin", t.spin);
		tag.putBoolean("saws", t.saws != null);
		showAll("yoyo", tag);
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			Toy t = toys.get(p.getUUID());
			if (t == null) continue;
			stopSawing(p, t);
			drop(p, t);
		}
	}
}
