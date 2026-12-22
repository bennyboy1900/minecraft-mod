package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Two portals per player. What goes in fast comes out fast, only the direction changes. */
final class PortalGun extends Run {
	private static final double RANGE = 64;
	private static final int[] COLORS = {0x35A7FF, 0xFF8A1E};

	/**
	 * @param center middle of the opening, on the surface of the wall
	 * @param normal out of the wall
	 * @param up     long side of the oval
	 */
	private record Portal(ServerLevel level, Vec3 center, Vec3 normal, Vec3 up, List<BlockPos> wall) {
		boolean flat() {
			return Math.abs(normal.y) > 0.5;
		}

		Vec3 right() {
			return up.cross(normal);
		}

		boolean stands() {
			Direction face = Direction.getApproximateNearest(normal);
			return wall.stream().allMatch(b -> level.getBlockState(b).isFaceSturdy(level, b, face) && free(level, b.relative(face)));
		}
	}

	private final Map<UUID, Portal[]> pairs = new HashMap<>();
	private final Map<UUID, ArrayDeque<Vec3>> speeds = new HashMap<>();
	private final Map<UUID, Integer> resting = new HashMap<>();

	@Override
	protected void join(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Marks.PORTAL_GUN)) return;
		int slot = inv.getSelectedSlot();
		int free = inv.getItem(slot).isEmpty() ? slot : inv.getFreeSlot();
		if (free < 0) {
			say(p, "full");
			return;
		}
		ItemStack gun = new ItemStack(Marks.PORTAL_GUN);
		gun.set(Marks.BORROWED, true);
		if (free != slot) inv.setItem(free, inv.getItem(slot));
		inv.setItem(slot, gun);
		sound(p, SoundEvents.BEACON_ACTIVATE, 0.8F, 1.8F);
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.equals("portal") || value < 0 || value > 1 || !p.getMainHandItem().is(Marks.PORTAL_GUN)) return;
		sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.7F, value == 0 ? 1.8F : 1.4F);
		Vec3 eye = p.getEyePosition();
		var hit = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		Vec3 end = hit.getLocation();
		int dots = (int) Math.min(60, eye.distanceTo(end) * 2);
		for (int i = 2; i < dots; i++) particles(p.level(), new DustParticleOptions(COLORS[value], 0.8F), eye.lerp(end, i / (double) dots).add(0, -0.15 * (1 - i / (double) dots), 0), 1, 0, 0);
		Portal portal = hit.getType() == HitResult.Type.MISS ? null : fit(p, hit.getBlockPos(), hit.getDirection());
		if (portal == null || overlaps(p, portal, value)) {
			say(p, "no_place");
			sound(p, SoundEvents.FIRE_EXTINGUISH, 0.5F, 1.6F);
			return;
		}
		pairs.computeIfAbsent(p.getUUID(), k -> new Portal[2])[value] = portal;
		sound(portal.level, portal.center, SoundEvents.ENDER_EYE_DEATH, 1, value == 0 ? 1.2F : 0.9F);
		publish();
	}

	/** Looks for two blocks next to each other that can carry the opening. */
	private static Portal fit(ServerPlayer p, BlockPos hit, Direction face) {
		Vec3 normal = face.getUnitVec3();
		Direction up = face.getAxis().isVertical() ? p.getDirection() : Direction.UP;
		// Close to the floor the opening goes down to it, so that one can simply walk in.
		BlockPos low = hit.relative(face).below();
		if (up == Direction.UP && free(p.level(), low) && !free(p.level(), low.below())) up = Direction.DOWN;
		for (Direction second : new Direction[]{up, up.getOpposite()}) {
			BlockPos other = hit.relative(second);
			Vec3 center = Vec3.atCenterOf(hit).add(Vec3.atCenterOf(other)).scale(0.5).add(normal.scale(0.5));
			Portal portal = new Portal(p.level(), center, normal, (up == Direction.DOWN ? Direction.UP : up).getUnitVec3(), List.of(hit, other));
			if (portal.stands()) return portal;
		}
		return null;
	}

	private boolean overlaps(ServerPlayer owner, Portal portal, int slot) {
		for (var entry : pairs.entrySet()) for (int i = 0; i < 2; i++) {
			Portal other = entry.getValue()[i];
			if (other == null || other.level != portal.level || entry.getKey().equals(owner.getUUID()) && i == slot) continue;
			if (other.normal.distanceTo(portal.normal) < 0.1 && other.wall.stream().anyMatch(portal.wall::contains)) return true;
		}
		return false;
	}

	private void publish() {
		ListTag list = new ListTag();
		pairs.values().forEach(pair -> {
			for (int i = 0; i < 2; i++) {
				if (pair[i] == null) continue;
				CompoundTag tag = at(pair[i].center);
				tag.put("n", at(pair[i].normal));
				tag.put("u", at(pair[i].up));
				tag.putString("level", pair[i].level.dimension().identifier().toString());
				tag.putInt("color", i);
				tag.putBoolean("open", pair[1 - i] != null);
				list.add(tag);
			}
		});
		data.put("portals", list);
		match.markDirty();
	}

	@Override
	protected void tick(ServerPlayer p) {
		ArrayDeque<Vec3> list = speeds.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
		list.add(p.getKnownMovement());
		if (list.size() > 3) list.poll();
	}

	@Override
	protected void tick() {
		resting.values().removeIf(until -> until < time);
		if (every(10)) {
			boolean lost = false;
			for (Portal[] pair : pairs.values()) for (int i = 0; i < 2; i++) {
				if (pair[i] == null || pair[i].stands()) continue;
				sound(pair[i].level, pair[i].center, named("block.glass.break"), 0.8F, 1.4F);
				pair[i] = null;
				lost = true;
			}
			if (lost) publish();
		}
		for (Portal[] pair : List.copyOf(pairs.values())) {
			if (pair[0] == null || pair[1] == null) continue;
			for (int i = 0; i < 2; i++) {
				Portal in = pair[i];
				AABB near = AABB.ofSize(in.center, 2, 2, 2).expandTowards(in.normal.scale(5)).inflate(0.5);
				for (Entity e : in.level.getEntities((Entity) null, near, x -> x.isAlive() && !x.isSpectator() && !x.isPassenger() && !resting.containsKey(x.getUUID()))) {
					if (e instanceof ServerPlayer p && !match.isPlaying(p)) continue;
					Vec3 speed = entering(in, e);
					if (speed != null) pass(in, pair[1 - i], e, speed);
				}
			}
		}
	}

	/** Movement of something that goes into the opening right now, or null. */
	private Vec3 entering(Portal in, Entity e) {
		Vec3 fastest = e.getDeltaMovement();
		if (e instanceof ServerPlayer p) {
			fastest = p.getKnownMovement();
			for (Vec3 v : speeds.getOrDefault(p.getUUID(), new ArrayDeque<>())) if (v.dot(in.normal) < fastest.dot(in.normal)) fastest = v;
		}
		double towards = -fastest.dot(in.normal);
		double half = in.flat() ? e.getBbHeight() / 2 : e.getBbWidth() / 2;
		Vec3 off = e.getBoundingBox().getCenter().subtract(in.center);
		double distance = off.dot(in.normal) - half;
		if (distance < -0.6 || distance > 0.12 + Math.max(0, towards)) return null;
		boolean wants = towards > 0.02 || in.normal.y > 0.5 && distance < 0.12;
		if (!wants && e instanceof ServerPlayer p) wants = p.getLastClientInput().forward() && p.getLookAngle().dot(in.normal) < -0.35;
		if (!wants) return null;
		// Where the middle of the body crosses the surface.
		Vec3 cross = towards > 0.01 ? off.add(fastest.scale(Math.max(0, distance) / towards)) : off;
		if (Math.abs(cross.dot(in.right())) > 0.62) return null;
		return Math.abs(cross.dot(in.up)) > (in.flat() ? 1.05 : 0.8) ? null : fastest;
	}

	private void pass(Portal in, Portal out, Entity e, Vec3 v) {
		Vec3 speed = turn(in, out, v);
		double least = out.normal.y > 0.5 ? 0.55 : out.flat() ? 0.1 : 0.3;
		double now = speed.dot(out.normal);
		if (now < least) speed = speed.add(out.normal.scale(least - now));
		if (speed.length() > 3.8) speed = speed.normalize().scale(3.8);
		Vec3 to;
		if (out.normal.y > 0.5) to = out.center.add(0, 0.06, 0);
		else if (out.flat()) to = out.center.add(0, -e.getBbHeight() - 0.06, 0);
		else to = out.center.add(0, -0.98, 0).add(out.normal.scale(e.getBbWidth() / 2 + 0.08));
		Vec3 look = turn(in, out, e.getLookAngle());
		float yaw = look.horizontalDistanceSqr() < 0.001 ? e.getYRot() : (float) Math.toDegrees(Mth.atan2(-look.x, look.z));
		float pitch = (float) Math.clamp(-Math.toDegrees(Mth.atan2(look.y, look.horizontalDistance())), -89, 89);
		resting.put(e.getUUID(), time + 9);
		sound(in.level, in.center, SoundEvents.ENDERMAN_TELEPORT, 0.5F, 1.7F);
		if (e instanceof ServerPlayer p) {
			p.teleportTo(out.level, to.x, to.y, to.z, Set.of(), yaw, pitch, true);
			p.fallDistance = 0;
			launch(p, speed);
			speeds.remove(p.getUUID());
			softLanding(p, 60);
			if (count(p, 1) == 1) show(p, "blink", new CompoundTag());
		} else {
			if (out.level != in.level) return;
			e.teleportTo(to.x, to.y, to.z);
			e.setYRot(yaw);
			e.setDeltaMovement(speed);
			e.needsSync = true;
			e.fallDistance = 0;
		}
		sound(out.level, out.center, SoundEvents.ENDERMAN_TELEPORT, 0.6F, 1.3F);
		particles(out.level, new DustParticleOptions(0xFFFFFF, 1), out.center.add(out.normal.scale(0.3)), 14, 0.3, 0);
	}

	/** Into the frame of one portal and out of the frame of the other: straight in means straight out. */
	private static Vec3 turn(Portal in, Portal out, Vec3 v) {
		return out.normal.scale(-v.dot(in.normal)).add(out.up.scale(v.dot(in.up) * (in.flat() && !out.flat() ? -1 : 1))).subtract(out.right().scale(v.dot(in.right())));
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			Inventory inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Marks.PORTAL_GUN)) inv.setItem(i, ItemStack.EMPTY);
			if (p.containerMenu.getCarried().is(Marks.PORTAL_GUN)) p.containerMenu.setCarried(ItemStack.EMPTY);
			softLanding(p, 200);
		}
	}
}
