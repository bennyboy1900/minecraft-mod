package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Everybody has a target on the back. From behind a blow counts three times, from the front only half. */
public final class Bullseye extends BaseStats {
	private static final double BEHIND = 3, FRONT = 0.5;
	/** Nobody turns faster than this, or nobody would ever get behind a monster. Degrees per tick. */
	private static final float TURN = 4.2F;

	private final Map<UUID, Float> facing = new HashMap<>();

	@Override
	protected void join(ServerPlayer p) {
		multiply(p, Attributes.MOVEMENT_SPEED, 1.25);
	}

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(20), m -> m.isAlive() && !(m instanceof EnderDragon))) {
			float now = m.getYRot(), before = facing.getOrDefault(m.getUUID(), now), turned = Mth.approachDegrees(before, now, TURN);
			facing.put(m.getUUID(), turned);
			if (turned == now) continue;
			m.setYRot(turned);
			m.yBodyRot = turned;
			m.yHeadRot = turned + Math.clamp(Mth.wrapDegrees(m.yHeadRot - turned), -50F, 50F);
		}
	}

	/** Whether the blow comes from where the target hangs. */
	private boolean behind(LivingEntity victim, DamageSource source) {
		Vec3 from = source.getSourcePosition();
		if (from == null) return false;
		Vec3 to = from.subtract(victim.position()).multiply(1, 0, 1);
		float looks = victim instanceof ServerPlayer ? victim.getYRot() : facing.getOrDefault(victim.getUUID(), victim.yBodyRot);
		return to.lengthSqr() > 0.01 && to.normalize().dot(Vec3.directionFromRotation(0, looks)) < -0.35;
	}

	@Override
	double strength(ServerPlayer p, LivingEntity victim, DamageSource source) {
		return victim instanceof EnderDragon ? 1 : behind(victim, source) ? BEHIND : FRONT;
	}

	@Override
	void landed(ServerPlayer p, LivingEntity victim, double strength) {
		if (strength > 1) struck(victim);
	}

	private void struck(LivingEntity victim) {
		CompoundTag tag = at(victim.position());
		tag.putInt("entity", victim.getId());
		showAll("bullseye", tag);
		sound(victim, SoundEvents.ARROW_HIT_PLAYER, 0.8F, 1.1F);
		sound(victim, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.8F);
		particles((net.minecraft.server.level.ServerLevel) victim.level(), ParticleTypes.CRIT, victim.position().add(0, victim.getBbHeight() * 0.6, 0), 14, 0.2, 0.5);
	}

	/** What monsters and arrows do to a player. What players do to each other has already been counted. */
	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		if (source.getEntity() == null || source.getEntity() == p || source.getDirectEntity() instanceof ServerPlayer || amount <= 0) return amount;
		boolean behind = behind(p, source);
		if (behind && p.getInvulnerableTime() <= 10) struck(p);
		return (float) (amount * (behind ? BEHIND * 0.75 : FRONT));
	}
}
