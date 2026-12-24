package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A bobsled run out of ice that grows wherever its rider looks: up, down, around corners. The server decides where it goes and how far
 * the ride has come, the client of the rider follows it exactly, and everybody draws it.
 */
final class IceSlide extends Run {
	/** Length of one piece. The client counts with the same number. */
	static final double PIECE = 0.8;
	/** Degrees one piece can turn away from the one before. */
	private static final double TURN = 7;

	private static final class Track {
		Vec3 head;
		double yaw, pitch;
		int pieces;
		double s, v = 0.5;
		boolean on;
		int since;
		final List<UUID> hit = new ArrayList<>();
	}

	private final Map<UUID, Track> tracks = new HashMap<>();

	private static Vec3 dir(double yaw, double pitch) {
		return Vec3.directionFromRotation((float) pitch, (float) yaw);
	}

	private static boolean boat(ServerPlayer p) {
		return p.getVehicle() instanceof AbstractBoat b && b.getControllingPassenger() == p;
	}

	private CompoundTag tag(ServerPlayer p) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		return tag;
	}

	private void begin(ServerPlayer p) {
		Track t = tracks.computeIfAbsent(p.getUUID(), id -> new Track());
		t.yaw = p.getYRot();
		t.pitch = Math.clamp(p.getXRot(), -25, 25);
		if (p.onGround()) t.pitch = Math.min(0, t.pitch);
		Vec3 feet = boat(p) ? p.getVehicle().position() : p.position();
		t.head = feet.subtract(dir(t.yaw, t.pitch).scale(PIECE * 3)).add(0, 0.05, 0);
		t.pieces = 0;
		t.s = PIECE * 3;
		t.v = Math.max(0.5, p.getKnownMovement().length());
		t.on = true;
		t.since = time;
		t.hit.clear();
		showAll("slide_new", tag(p));
		sound(p, SoundEvents.PLAYER_HURT_FREEZE, 1, 1.4F);
		sound(p, named("block.glass.place"), 1, 0.7F);
	}

	private void end(ServerPlayer p, Track t) {
		if (!t.on) return;
		t.on = false;
		t.since = time;
		showAll("slide_end", tag(p));
		featherLanding(p, 200);
		sound(p, named("block.glass.break"), 1.3F, 0.7F);
	}

	@Override
	protected void join(ServerPlayer p) {
		begin(p);
	}

	/** A sled with somebody on it fits through here. */
	private boolean clear(ServerLevel level, ServerPlayer p, Vec3 at) {
		return level.noBlockCollision(p, new AABB(at.x - 1, at.y + 0.2, at.z - 1, at.x + 1, at.y + 2.1, at.z + 1));
	}

	private boolean clear(ServerLevel level, ServerPlayer p, Vec3 from, Vec3 dir) {
		return clear(level, p, from.add(dir.scale(1.4))) && clear(level, p, from.add(dir.scale(2.8))) && clear(level, p, from.add(dir.scale(4.4)));
	}

	private static double toward(double from, double to, double most) {
		return from + Math.clamp(Mth.wrapDegrees(to - from), -most, most);
	}

	/** One more piece, bent towards where the rider looks, and around whatever stands in the way. */
	private CompoundTag lay(ServerPlayer p, Track t) {
		ServerLevel level = p.level();
		double before = t.yaw, wantYaw = p.getYRot(), wantPitch = Math.clamp(p.getXRot() * 0.9, -55, 60);
		if (t.head.y > level.getMaxY() - 12) wantPitch = Math.max(20, wantPitch);
		double yaw = toward(t.yaw, wantYaw, TURN), pitch = toward(t.pitch, wantPitch, TURN);
		if (!clear(level, p, t.head, dir(yaw, pitch))) {
			boolean found = false;
			search:
			for (int i = 1; i <= 8; i++) for (int side : new int[]{0, 1, -1, 2, -2}) {
				double y = wantYaw + side * i * 9, x = Math.max(-75, pitch - (Math.abs(side) == 2 ? 0 : i * 9));
				if (!clear(level, p, t.head, dir(y, x))) continue;
				yaw = toward(t.yaw, y, 20);
				pitch = toward(t.pitch, x, 20);
				found = true;
				break search;
			}
			if (!found) pitch = toward(t.pitch, Math.min(wantPitch, 0), TURN);
		}
		t.yaw = Mth.wrapDegrees(yaw);
		t.pitch = pitch;
		t.head = t.head.add(dir(t.yaw, t.pitch).scale(PIECE));
		t.pieces++;
		bore(level, p, t.head);
		CompoundTag node = at(t.head);
		node.putFloat("yaw", (float) t.yaw);
		node.putFloat("pitch", (float) t.pitch);
		node.putFloat("roll", (float) Math.clamp(Mth.wrapDegrees(t.yaw - before) * 3.2, -26, 26));
		return node;
	}

	/** Where there is no way around, it melts its way through. The hole closes again. */
	private void bore(ServerLevel level, ServerPlayer p, Vec3 at) {
		boolean blocked = !clear(level, p, at), any = false;
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(at.x - 1.2, at.y + 0.1, at.z - 1.2), BlockPos.containing(at.x + 1.2, at.y + 2.4, at.z + 1.2))) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !state.getFluidState().isEmpty()) continue;
			// Grass would poke through the ice.
			if (!blocked && !state.getCollisionShape(level, pos).isEmpty()) continue;
			if (level.getRandom().nextInt(6) == 0) particles(level, dust(state), Vec3.atCenterOf(pos), 6, 0.4, 0.05);
			place(level, pos, Blocks.AIR.defaultBlockState(), 100);
			any = blocked;
		}
		if (any) sound(level, at, named("block.stone.break"), 1.2F, 0.7F);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Track t = tracks.get(p.getUUID());
		if (t == null) {
			begin(p);
			return;
		}
		boolean pressed = sneaked(p);
		if (!t.on) {
			p.resetFallDistance();
			if (pressed && time - t.since > 8) begin(p);
			return;
		}
		if (pressed && time - t.since > 8) {
			end(p, t);
			return;
		}
		// On somebody else's horse, or somewhere else altogether.
		Vec3 real = p.isPassenger() ? p.getVehicle().position() : p.position();
		if (p.isPassenger() && !boat(p)) {
			end(p, t);
			return;
		}
		boolean boat = boat(p);
		double base = boat ? 1.75 : 0.95;
		t.v += Math.sin(Math.toRadians(t.pitch)) * 0.045 + (base - t.v) * 0.035;
		t.v = Math.clamp(t.v, base * 0.55, base * 2.1);
		t.s += t.v;
		double lead = 8 + t.v * 9;
		ListTag nodes = new ListTag();
		while (t.pieces * PIECE < t.s + lead) nodes.add(lay(p, t));
		CompoundTag tag = tag(p);
		tag.put("nodes", nodes);
		tag.putDouble("s", t.s);
		tag.putDouble("v", t.v);
		showAll("slide", tag);
		p.resetFallDistance();
		if (time - t.since > 30 && real.distanceTo(t.head) > lead + 14) {
			end(p, t);
			begin(p);
			return;
		}
		if (every(4)) sound(p, named("block.glass.step"), 0.7F, 0.6F + (float) t.v * 0.3F);
		if (every(3)) sound(p.level(), t.head, named("block.glass.place"), 0.6F, 1.2F + random.nextFloat() * 0.5F);
		particles(p.level(), ParticleTypes.SNOWFLAKE, real.add(0, 0.2, 0), 3, 0.5, 0.05);
		for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(1.1, 0.4, 1.1), e -> e != p && e.isAlive() && e.getRootVehicle() != p.getRootVehicle())) {
			if (t.hit.contains(e.getUUID())) continue;
			t.hit.add(e.getUUID());
			e.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) (e instanceof ServerPlayer ? 2 : 5 * t.v + 2));
			push(e, dir(t.yaw, 0).scale(t.v * 0.9).add(0, 0.6, 0));
			sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.8F);
		}
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			Track t = tracks.get(p.getUUID());
			if (t != null) end(p, t);
		}
	}
}
