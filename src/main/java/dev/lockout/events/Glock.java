package dev.lockout.events;

import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** The pistol that some skeletons in London leave behind. Seven shots, no more, whether the event is still running or not. */
public final class Glock {
	public static final int ROUNDS = 7;
	/** Ticks between two shots. */
	public static final int PAUSE = 4;
	static final double RANGE = 64;
	private static final double DAMAGE = 10;
	private static final Map<UUID, Integer> LAST = new HashMap<>();

	/** Where a bullet ends, and in whom. */
	record Hit(Vec3 end, Entity victim) {
	}

	private Glock() {
	}

	public static int rounds(ItemStack stack) {
		return Math.clamp(stack.getOrDefault(Marks.ROUNDS, 0), 0, ROUNDS);
	}

	public static String aim(float yaw, float pitch) {
		return String.format(Locale.ROOT, "glock %.2f %.2f", Mth.wrapDegrees(yaw), pitch);
	}

	/** @return true if that was a shot with one of these */
	static boolean action(Match match, ServerPlayer p, String what) {
		if (!what.startsWith("glock ")) return false;
		ItemStack gun = p.getMainHandItem();
		if (!p.isAlive() || p.isSpectator() || !gun.is(Marks.GLOCK) || rounds(gun) == 0) return true;
		String[] parts = what.split(" ");
		float yaw, pitch;
		try {
			yaw = Float.parseFloat(parts[1]);
			pitch = Float.parseFloat(parts[2]);
		} catch (RuntimeException e) {
			return true;
		}
		int now = match.server.getTickCount();
		// A little grace, the net does not keep time.
		if (!Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(now - LAST.getOrDefault(p.getUUID(), -1000)) < PAUSE - 2) return true;
		LAST.put(p.getUUID(), now);
		gun.set(Marks.ROUNDS, rounds(gun) - 1);
		Vec3 look = Vec3.directionFromRotation(Math.clamp(pitch, -90, 90), yaw), eye = p.getEyePosition();
		Hit hit = fly(p, eye, look, e -> e != p.getVehicle());
		if (hit.victim instanceof ServerPlayer friend) {
			// Friends only fly.
			if (match.isPlaying(friend)) dev.lockout.game.Abilities.push(friend, new Vec3(look.x * 0.5, 0.2, look.z * 0.5));
		} else if (hit.victim != null) {
			boolean head = hit.victim instanceof LivingEntity living && hit.end.y > living.getEyeY() - 0.16 * living.getBbHeight();
			if (hit.victim instanceof Mob mob) mob.setInvulnerableTime(0);
			if (hit.victim.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) (head ? DAMAGE * 1.8 : DAMAGE)))
				Run.particles(p.level(), head ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT, hit.end, 10, 0.1, 0.3);
		}
		tell(match, p, eye.add(look.scale(0.9)).add(look.cross(new Vec3(0, 1, 0)).normalize().scale(0.25)).add(0, -0.18, 0), hit.end);
		return true;
	}

	/** Everybody around sees and hears the shot. */
	static void tell(Match match, LivingEntity shooter, Vec3 muzzle, Vec3 end) {
		shooter.gameEvent(GameEvent.EXPLODE);
		for (ServerPlayer o : match.online()) {
			if (o.level() != shooter.level() || o.distanceToSqr(shooter) > 96 * 96) continue;
			CompoundTag tag = Run.at(end);
			tag.put("from", Run.at(muzzle));
			tag.putInt("entity", shooter.getId());
			tag.putString("id", "london");
			tag.putString("what", "london_shot");
			match.effect(o, "event", tag);
		}
	}

	/** One bullet: up to the first wall or the first body. */
	static Hit fly(LivingEntity shooter, Vec3 from, Vec3 way, Predicate<Entity> allowed) {
		ServerLevel level = (ServerLevel) shooter.level();
		BlockHitResult wall = level.clip(new ClipContext(from, from.add(way.scale(RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
		Vec3 end = wall.getLocation();
		Entity victim = null;
		List<Entity> near = level.getEntities(shooter, new AABB(from, end).inflate(1), e -> e.isAlive() && !e.isSpectator() && (e.isPickable() || e instanceof LivingEntity) && allowed.test(e));
		for (Entity e : near) {
			AABB body = e.getBoundingBox().inflate(0.1);
			Optional<Vec3> at = body.contains(from) ? Optional.of(from) : body.clip(from, end);
			if (at.isEmpty()) continue;
			end = at.get();
			victim = e;
		}
		if (victim == null && wall.getType() != HitResult.Type.MISS) Run.particles(level, Run.dust(level.getBlockState(wall.getBlockPos())), end, 8, 0.05, 0.1);
		return new Hit(end, victim);
	}
}
