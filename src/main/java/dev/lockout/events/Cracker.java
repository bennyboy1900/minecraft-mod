package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A firecracker that has left the hand: flies, bounces, rolls a little, and then. */
public final class Cracker extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("cracker"));
	public static final EntityType<Cracker> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Cracker>of(Cracker::new, MobCategory.MISC)
			.sized(0.3F, 0.35F).noSummon().noLootTable().noSave().clientTrackingRange(8).updateInterval(1).build(KEY));
	private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(Cracker.class, EntityDataSerializers.ITEM_STACK);
	/** Ticks of the whole fuse, and how many of them were over when it was thrown. */
	private static final EntityDataAccessor<Integer> FUSE = SynchedEntityData.defineId(Cracker.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> BURNT = SynchedEntityData.defineId(Cracker.class, EntityDataSerializers.INT);

	private UUID owner;
	private int sauce;
	/** Only for the picture: how far it has rolled, in degrees. */
	public float rolled, rolledBefore;

	public Cracker(EntityType<?> type, Level level) {
		super(type, level);
	}

	public static void init() {
	}

	static void launch(ServerLevel level, ServerPlayer owner, ItemStack stack, Vec3 at, Vec3 speed, int burnt, int fuse, int sauce) {
		Cracker c = TYPE.create(level, EntitySpawnReason.TRIGGERED);
		if (c == null) return;
		c.owner = owner.getUUID();
		c.sauce = sauce;
		c.entityData.set(ITEM, stack);
		c.entityData.set(FUSE, fuse);
		c.entityData.set(BURNT, burnt);
		c.snapTo(at.x, at.y - 0.17, at.z, owner.getYRot(), 0);
		c.setDeltaMovement(speed);
		level.addFreshEntity(c);
	}

	public ItemStack item() {
		return entityData.get(ITEM);
	}

	/** 0 fresh, 1 now. */
	public float burnt(float partial) {
		return (entityData.get(BURNT) + tickCount + partial) / Math.max(1, entityData.get(FUSE));
	}

	/** Another one went off next to it. */
	void hurry() {
		int left = entityData.get(FUSE) - entityData.get(BURNT) - tickCount;
		if (left > 5) entityData.set(BURNT, entityData.get(BURNT) + left - 2 - random.nextInt(4));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(ITEM, ItemStack.EMPTY);
		data.define(FUSE, 60);
		data.define(BURNT, 0);
	}

	@Override
	protected double getDefaultGravity() {
		return 0.05;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 2);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			Vec3 before = position();
			getInterpolation().interpolate();
			rolledBefore = rolled;
			rolled += (float) Math.min(48, position().subtract(before).horizontalDistance() * 160);
			return;
		}
		if (!(item().getItem() instanceof Boeller boeller)) {
			discard();
			return;
		}
		applyGravity();
		Vec3 speed = getDeltaMovement(), before = position();
		move(MoverType.SELF, speed);
		Vec3 done = position().subtract(before);
		double x = speed.x, y = speed.y, z = speed.z;
		if (horizontalCollision) {
			if (Math.abs(done.x) < Math.abs(x) * 0.9) x *= -0.45;
			if (Math.abs(done.z) < Math.abs(z) * 0.9) z *= -0.45;
			tap(speed);
		}
		if (verticalCollision) {
			if (Math.abs(y) > 0.14) {
				tap(speed);
				y *= -0.36;
			} else y = 0;
			x *= 0.74;
			z *= 0.74;
		}
		setDeltaMovement(x * 0.985, y * 0.99, z * 0.985);
		int t = entityData.get(BURNT) + tickCount, fuse = entityData.get(FUSE);
		if (isInWater()) {
			// Wet powder can be dried again.
			Boeller.sound(this, "minecraft:block.fire.extinguish", 0.6F, 1.6F);
			level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 12, 0.1, 0.1, 0.1, 0.02);
			ItemEntity wet = new ItemEntity(level, getX(), getY(), getZ(), item());
			wet.setDefaultPickUpDelay();
			level.addFreshEntity(wet);
			discard();
			return;
		}
		Boeller.burn(this, boeller.kind, t, fuse);
		if (t < fuse && !isInLava()) return;
		ServerPlayer player = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
		Vec3 at = position().add(0, 0.2, 0);
		discard();
		if (player != null) Hooks.run(player, m -> {
			if (m instanceof EventsMode events) events.bangs().blow(level, at, item(), player, false, sauce);
		});
	}

	private void tap(Vec3 speed) {
		if (speed.lengthSqr() > 0.03) Boeller.sound(this, "lockout:boeller.bounce", 0.5F, 0.9F + random.nextFloat() * 0.4F);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}
}
