package dev.kilabor.play;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

/**
 * A mannequin with the legs and the health of a player. The clients only ever see a mannequin, so nothing has to be
 * registered for it.
 */
public final class Puppet extends Mannequin {
	/** Only players can kill him. What the world does to him leaves him one heart. */
	public boolean tough;
	/** One of many. Things that cost a lot and that nobody sees happen less often for him. */
	public boolean troop;
	/** How hard monsters hit him. The game only asks that for real players, so everybody else gets the normal blow. Null leaves it at that. */
	public net.minecraft.world.Difficulty grade;
	/** A fall that was caught with a bucket. */
	public boolean caught;

	/** What happens to somebody who runs into his spear, or gets run into. */
	interface Stab {
		boolean hit(net.minecraft.world.entity.LivingEntity victim, float amount);
	}

	Stab stabs;

	public Puppet(ServerLevel level) {
		super(EntityTypes.MANNEQUIN, level);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1);
		setHealth(20);
	}

	/** A mannequin through a portal comes out as a plain mannequin. Whoever is in charge of him takes him through. */
	@Override
	public boolean canUsePortal(boolean passenger) {
		return false;
	}

	/** Puts one more person into the world. */
	public static Puppet spawn(ServerLevel level, Vec3 pos, float yaw, ResolvableProfile face, Component name) {
		Puppet body = new Puppet(level);
		body.snapTo(pos.x, pos.y, pos.z, yaw, 0);
		body.setYHeadRot(yaw);
		body.setYBodyRot(yaw);
		body.setComponent(DataComponents.PROFILE, face);
		body.setCustomName(name);
		body.setCustomNameVisible(true);
		body.setHideDescription(true);
		body.addTag(dev.kilabor.mc.Live.TAG);
		level.addFreshEntity(body);
		return body;
	}

	@Override
	protected Vec3 maybeBackOffFromEdge(Vec3 delta, MoverType type) {
		return Legs.hold(this, delta, type);
	}

	@Override
	protected void pushEntities() {
		if (!troop || (tickCount + getId()) % 5 == 0) super.pushEntities();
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

	/** Hears about every blow at him, also those that only hit his shield. */
	java.util.function.Consumer<net.minecraft.world.entity.Mob> struck = m -> {};

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getDirectEntity() instanceof net.minecraft.world.entity.Mob m) struck.accept(m);
		// Whoever was just hit by somebody and then falls into lava has been killed by them, as in the game itself.
		if (tough && !(source.getEntity() instanceof Player) && getLastHurtByPlayer() == null && !source.is(DamageTypes.GENERIC_KILL)) {
			float most = getHealth() + getAbsorptionAmount() - 2;
			if (most <= 0) return false;
			amount = Math.min(amount, most);
		}
		if (grade != null && source.scalesWithDifficulty() && !(source.getEntity() instanceof Puppet)) {
			if (grade == net.minecraft.world.Difficulty.EASY) amount = Math.min(amount / 2 + 1, amount);
			else if (grade == net.minecraft.world.Difficulty.HARD) amount *= 1.5F;
		}
		return super.hurtServer(level, source, amount);
	}

	/** The game asks this of everybody with a spear, and mannequins have no answer. */
	@Override
	public double getAttributeBaseValue(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
		return attribute.is(Attributes.ATTACK_DAMAGE) ? 1 : super.getAttributeBaseValue(attribute);
	}

	@Override
	public boolean stabAttack(net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.world.entity.Entity target, float amount, boolean hurts, boolean pushes, boolean dismounts) {
		return stabs != null && target instanceof net.minecraft.world.entity.LivingEntity victim && !(target instanceof Puppet) && stabs.hit(victim, amount);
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
