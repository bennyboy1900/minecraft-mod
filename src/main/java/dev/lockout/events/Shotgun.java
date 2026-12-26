package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Two shots, and each one throws its owner the other way. Whoever hits something out of the air has two new ones at once. */
public final class Shotgun extends Run {
	public static final int SHELLS = 2;
	/** Ticks between two shots, for loading, and until a single missing shell is replaced. */
	public static final int PAUSE = 4, RELOAD = 18, IDLE = 30;
	/** Speed that one shot gives its owner, in blocks per tick. */
	public static final double KICK = 1.0;
	private static final int PELLETS = 12;
	private static final double RANGE = 36, SPREAD = 0.06, DAMAGE = 2.5;
	/** So much later than the client a shot may arrive here, or earlier. */
	private static final int GRACE = 8;
	/** A jump is not a trick yet. */
	private static final int AIRTIME = 8;

	/** What is in the barrels. Both sides count for themselves, that is how it feels immediate. */
	public static final class Magazine {
		public int shells = SHELLS;
		public int since = 1000;
		/** Ticks into loading, or -1. */
		public int loading = -1;

		public void tick() {
			since++;
			if (loading >= 0) {
				if (++loading >= RELOAD) fill();
			} else if (shells == 0 && since >= 3 || shells < SHELLS && since > IDLE) loading = 0;
		}

		public void fill() {
			shells = SHELLS;
			loading = -1;
		}

		/** @param grace how many ticks too early is still all right */
		public boolean shoot(int grace) {
			if (shells == 0 && loading >= RELOAD - grace) fill();
			if (shells == 0 || since < PAUSE - grace) return false;
			loading = -1;
			shells--;
			since = 0;
			return true;
		}
	}

	private static final class Shooter {
		final Magazine magazine = new Magazine();
		/** Ticks since the feet have left the ground, and what was hit since then. */
		int air, tricks;
		float yaw, spin;
	}

	private final Loan loan = new Loan(Marks.SHOTGUN);
	private final Map<UUID, Shooter> shooters = new HashMap<>();

	@Override
	protected void join(ServerPlayer p) {
		shooters.put(p.getUUID(), new Shooter());
		if (loan.hotbar(this, p)) sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 0.8F);
	}

	@Override
	protected void leave(ServerPlayer p) {
		loan.back(p);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Shooter s = shooters.computeIfAbsent(p.getUUID(), k -> new Shooter());
		s.magazine.tick();
		float turned = Mth.wrapDegrees(p.getYRot() - s.yaw);
		s.yaw = p.getYRot();
		s.spin = s.spin * 0.95F + turned;
		if (p.onGround() || p.isInWater() || p.isPassenger() || p.onClimbable()) s.air = s.tricks = 0;
		else s.air++;
		// Whoever had no room for it, or lost it, gets it as soon as there is.
		if (every(20) && loan.find(p) < 0) loan.hotbar(this, p);
	}

	/** The client says where it was aiming, otherwise a fast turn of the head would miss. */
	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.startsWith("shotgun ") || !p.isAlive() || p.isSpectator() || !p.getMainHandItem().is(Marks.SHOTGUN)) return;
		String[] parts = what.split(" ");
		float yaw, pitch;
		try {
			yaw = Float.parseFloat(parts[1]);
			pitch = Float.parseFloat(parts[2]);
		} catch (RuntimeException e) {
			return;
		}
		if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
		Shooter s = shooters.computeIfAbsent(p.getUUID(), k -> new Shooter());
		if (s.magazine.shoot(GRACE)) shoot(p, s, Vec3.directionFromRotation(Math.clamp(pitch, -90, 90), yaw));
	}

	public static String aim(float yaw, float pitch) {
		return String.format(Locale.ROOT, "shotgun %.2f %.2f", Mth.wrapDegrees(yaw), pitch);
	}

	private void shoot(ServerPlayer p, Shooter s, Vec3 look) {
		ServerLevel level = p.level();
		Vec3 eye = p.getEyePosition(), side = look.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(look);
		List<Entity> near = level.getEntities(p, new AABB(eye, eye.add(look.scale(RANGE))).inflate(4), e -> e.isAlive() && !e.isSpectator() && (e.isPickable() || e instanceof LivingEntity) && e != p.getVehicle());
		Map<Entity, Double> hits = new LinkedHashMap<>();
		ListTag ends = new ListTag();
		for (int i = 0; i < PELLETS; i++) {
			// One goes straight, the others around it in two rings.
			double a = i * Math.PI * 2 / 5.5 + random.nextDouble() * 0.4, wide = i == 0 ? 0 : SPREAD * (i < 5 ? 0.45 : 1) * (0.8 + random.nextDouble() * 0.4);
			Vec3 way = look.add(side.scale(Math.cos(a) * wide)).add(up.scale(Math.sin(a) * wide)).normalize();
			BlockHitResult wall = level.clip(new ClipContext(eye, eye.add(way.scale(RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			Vec3 end = wall.getLocation();
			double far = eye.distanceTo(end);
			Entity victim = null;
			for (Entity e : near) {
				AABB body = e.getBoundingBox().inflate(0.2);
				Optional<Vec3> at = body.contains(eye) ? Optional.of(eye) : body.clip(eye, eye.add(way.scale(RANGE)));
				if (at.isEmpty() || eye.distanceTo(at.get()) >= far) continue;
				far = eye.distanceTo(at.get());
				end = at.get();
				victim = e;
			}
			if (victim != null) {
				hits.merge(victim, Math.clamp(1.25 - far / 32, 0.25, 1), Double::sum);
				particles(level, ParticleTypes.CRIT, end, 2, 0.1, 0.2);
			} else if (wall.getType() != HitResult.Type.MISS) {
				BlockPos pos = wall.getBlockPos();
				particles(level, dust(level.getBlockState(pos)), end, 5, 0.05, 0.1);
			}
			for (double v : new double[]{end.x, end.y, end.z}) ends.add(DoubleTag.valueOf(v));
		}
		int killed = 0;
		for (var hit : hits.entrySet()) if (strike(p, hit.getKey(), hit.getValue(), look)) killed++;
		p.resetFallDistance();
		p.gameEvent(net.minecraft.world.level.gameevent.GameEvent.EXPLODE);
		CompoundTag tag = at(eye.add(look.scale(1.3)).add(side.scale(0.3)).add(0, -0.25, 0));
		tag.putInt("entity", p.getId());
		tag.put("ends", ends);
		for (ServerPlayer other : match.online()) if (other.level() == level && other.distanceToSqr(eye) < 128 * 128) show(other, "shotgun_shot", tag.copy());
		if (killed > 0 && s.air >= AIRTIME) trick(p, s, killed);
	}

	/** @return true if that was the end of it */
	private boolean strike(ServerPlayer p, Entity e, double pellets, Vec3 look) {
		Vec3 push = look.scale(0.13 * pellets).add(0, 0.03 * pellets, 0);
		// Friends only fly.
		if (e instanceof ServerPlayer friend) {
			if (match.isPlaying(friend)) push(friend, push);
			return false;
		}
		if (e instanceof Mob mob) mob.setInvulnerableTime(0);
		boolean hurt = e.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) (DAMAGE * pellets));
		if (hurt && e.isPushable()) push(e, push);
		return hurt && e instanceof LivingEntity living && living.isDeadOrDying();
	}

	private void trick(ServerPlayer p, Shooter s, int killed) {
		s.tricks += killed;
		s.magazine.fill();
		CompoundTag tag = new CompoundTag();
		tag.putInt("n", s.tricks);
		tag.putBoolean("spin", Math.abs(s.spin) > 250);
		show(p, "shotgun_trick", tag);
		if (s.tricks > number(p)) number(p, s.tricks);
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			if (loan.find(p) >= 0) sound(p, SoundEvents.ITEM_BREAK, 0.7F, 0.8F);
			loan.back(p);
			// Whoever is still up there comes down in one piece.
			featherLanding(p, 400);
			if (number(p) > 1) say(p, "best", number(p));
		}
	}
}
