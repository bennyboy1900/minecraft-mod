package dev.lockout.events;

import dev.lockout.Lockout;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** A man with something to sell. What he does when somebody talks to him is up to the event that has brought him. */
public final class Trader extends PathfinderMob {
	public static final EntityType<Trader> DOENERMANN = register("doenermann"), BOELLER_DEALER = register("boeller_dealer"), DOCTOR = register("gene_doctor");
	/** What his arms do. */
	public static final int NOTHING = 0, CUTS = 1, SERVES = 2, FREEZES = 3, EXAMINES = 4, OPERATES = 5, CHEERS = 6;
	private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(Trader.class, EntityDataSerializers.INT);

	Consumer<ServerPlayer> asked = p -> {
	};
	/** Somebody has hurt him, or killed him. */
	Consumer<ServerPlayer> struck = p -> {
	}, killed = p -> {
	};
	/** Stands with his back to the people while he works. */
	boolean busy;
	/** For the picture: how far he is bent over somebody, 0 to 1. */
	public float bend, bendBefore;
	/** Can be hurt, but only by a player. */
	boolean mortal;

	public Trader(EntityType<? extends Trader> type, Level level) {
		super(type, level);
	}

	private static EntityType<Trader> register(String name) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Trader>of(Trader::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).noSummon().noLootTable().clientTrackingRange(10).updateInterval(1).build(key));
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(DOENERMANN, Mob.createMobAttributes());
		FabricDefaultAttributeRegistry.register(DOCTOR, Mob.createMobAttributes());
		FabricDefaultAttributeRegistry.register(BOELLER_DEALER, Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.MOVEMENT_SPEED, 0.31).add(Attributes.FOLLOW_RANGE, 40));
	}

	@Override
	protected void registerGoals() {
		// Only somebody with a target does that, and only one of them ever has one.
		if (getType() == BOELLER_DEALER) goalSelector.addGoal(0, new MeleeAttackGoal(this, 1, true));
		goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 12, 1) {
			@Override
			public boolean canUse() {
				return !busy && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return !busy && super.canContinueToUse();
			}
		});
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(ACT, NOTHING);
	}

	public int act() {
		return entityData.get(ACT);
	}

	void act(int act) {
		entityData.set(ACT, act);
	}

	@Override
	public void tick() {
		super.tick();
		bendBefore = bend;
		bend += ((act() == EXAMINES || act() == OPERATES ? 1 : 0) - bend) * 0.2F;
	}

	/** All of him at once. */
	void face(float yaw) {
		setYRot(yaw);
		setYHeadRot(yaw);
		setYBodyRot(yaw);
	}

	boolean angry() {
		return getTarget() != null && getTarget().isAlive();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (mortal ? !(source.getEntity() instanceof ServerPlayer) : !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
		if (!super.hurtServer(level, source, damage)) return false;
		if (isAlive() && source.getEntity() instanceof ServerPlayer p) struck.accept(p);
		return true;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		killed.accept(source.getEntity() instanceof ServerPlayer p ? p : null);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PLAYER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PLAYER_DEATH;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p) asked.accept(p);
		return InteractionResult.SUCCESS;
	}
}
