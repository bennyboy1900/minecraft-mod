package dev.lockout.events;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A mannequin with the legs and the health of a player. The clients only ever see a mannequin, so nothing has to be
 * registered for it.
 */
final class Puppet extends Mannequin {
	/** Only players can kill him. What the world does to him leaves him one heart. */
	boolean tough;
	/** A fall that was caught with a bucket. */
	boolean caught;

	Puppet(ServerLevel level) {
		super(EntityTypes.MANNEQUIN, level);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1);
		setHealth(20);
	}

	@Override
	protected Vec3 maybeBackOffFromEdge(Vec3 delta, MoverType type) {
		return Legs.hold(this, delta, type);
	}

	@Override
	protected float getFlyingSpeed() {
		return Legs.air(this);
	}

	@Override
	public void travel(Vec3 input) {
		Legs.swim(this);
		super.travel(input);
	}

	@Override
	public boolean causeFallDamage(double distance, float factor, DamageSource source) {
		if (caught) {
			caught = false;
			return false;
		}
		return super.causeFallDamage(distance, factor, source);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// Whoever was just hit by somebody and then falls into lava has been killed by them, as in the game itself.
		if (tough && !(source.getEntity() instanceof Player) && getLastHurtByPlayer() == null && !source.is(DamageTypes.GENERIC_KILL)) {
			float most = getHealth() + getAbsorptionAmount() - 2;
			if (most <= 0) return false;
			amount = Math.min(amount, most);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) ? SoundEvents.PLAYER_HURT_ON_FIRE : source.is(net.minecraft.tags.DamageTypeTags.IS_DROWNING) ? SoundEvents.PLAYER_HURT_DROWN : SoundEvents.PLAYER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PLAYER_DEATH;
	}

	/** Whoever is in charge of him brings him back after a restart. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
