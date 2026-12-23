package dev.lockout.pillars;

import dev.lockout.Lockout;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Everything of Lucky Pillars that is neither a block nor alive: thrown things, drones, orbs, doors, switches. The entity
 * only knows how to fly, to be drawn and to be hit. What it is good for is its brain, which only exists on the server.
 */
public final class Prop extends Entity {
	/** How the client moves the model. */
	public static final int STILL = 0, SPIN = 1, TUMBLE = 2, HOVER = 3, FORWARD = 4, WOBBLE = 5;

	public interface Brain {
		default void tick(Prop prop) {
		}

		/** Flew into a block or, when it looks for them, into somebody. */
		default void land(Prop prop, BlockHitResult block, LivingEntity victim) {
		}

		/** Somebody hit it. */
		default void struck(Prop prop, ServerPlayer by) {
		}

		default void used(Prop prop, ServerPlayer by) {
		}

		/** Its time is over. Not called when somebody else removes it. */
		default void over(Prop prop) {
		}
	}

	public static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("pillar_prop"));
	public static final EntityType<Prop> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Prop>of(Prop::new, MobCategory.MISC)
			.sized(0.6F, 0.6F).noSave().noSummon().noLootTable().fireImmune().clientTrackingRange(10).updateInterval(1).build(KEY));

	private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(Prop.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<Integer> MOTION = SynchedEntityData.defineId(Prop.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(Prop.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(Prop.class, EntityDataSerializers.FLOAT);
	/** Color of the outline and of the marker above it, 0 for none. */
	private static final EntityDataAccessor<Integer> TINT = SynchedEntityData.defineId(Prop.class, EntityDataSerializers.INT);
	/** From 0 to 1, drawn as a bar above it. Below 0 nothing. */
	private static final EntityDataAccessor<Float> BAR = SynchedEntityData.defineId(Prop.class, EntityDataSerializers.FLOAT);

	Brain brain = new Brain() {
	};
	public ServerPlayer owner;
	public Vec3 velocity = Vec3.ZERO;
	public double gravity;
	/** Flies through blocks. */
	public boolean ghost;
	/** Whether it lands on people as well. */
	public boolean seeks;
	public int age;
	public int life = 20 * 60;

	public Prop(EntityType<Prop> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public static void init() {
		Lockout.LOGGER.debug("Registered {}", KEY);
	}

	public ItemStack item() {
		return entityData.get(ITEM);
	}

	public Prop item(ItemStack stack) {
		entityData.set(ITEM, stack);
		return this;
	}

	public int motion() {
		return entityData.get(MOTION);
	}

	public Prop motion(int motion) {
		entityData.set(MOTION, motion);
		return this;
	}

	public float size() {
		return entityData.get(SIZE);
	}

	public Prop size(float size) {
		entityData.set(SIZE, size);
		return this;
	}

	/** Edge of the box that can be hit. */
	public Prop width(float width) {
		entityData.set(WIDTH, width);
		refreshDimensions();
		return this;
	}

	public int tint() {
		return entityData.get(TINT);
	}

	public Prop tint(int color) {
		entityData.set(TINT, color);
		return this;
	}

	public float bar() {
		return entityData.get(BAR);
	}

	public Prop bar(float value) {
		if (Math.abs(value - bar()) > 0.004F) entityData.set(BAR, value);
		return this;
	}

	public Prop life(int ticks) {
		life = ticks;
		return this;
	}

	public Vec3 middle() {
		return position().add(0, getBbHeight() / 2, 0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(ITEM, ItemStack.EMPTY);
		data.define(MOTION, STILL);
		data.define(SIZE, 1F);
		data.define(WIDTH, 0.6F);
		data.define(TINT, 0);
		data.define(BAR, -1F);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (WIDTH.equals(accessor)) refreshDimensions();
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		float width = entityData.get(WIDTH);
		return EntityDimensions.scalable(width, width);
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 2);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			getInterpolation().interpolate();
			return;
		}
		age++;
		if (age > life) {
			brain.over(this);
			discard();
			return;
		}
		brain.tick(this);
		if (isRemoved() || velocity == Vec3.ZERO && gravity == 0) return;
		velocity = velocity.add(0, -gravity, 0);
		Vec3 from = middle();
		Vec3 to = from.add(velocity);
		BlockHitResult wall = ghost ? null : level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (wall != null && wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
		else wall = null;
		LivingEntity victim = seeks ? Kit.along(level, from, to, 0.35, e -> e != owner || age > 12) : null;
		if (victim != null) {
			setPos(victim.position().add(0, victim.getBbHeight() / 2 - getBbHeight() / 2, 0));
			brain.land(this, null, victim);
			return;
		}
		setPos(to.subtract(0, getBbHeight() / 2, 0));
		if (getY() < Arena.TOP - 110) discard();
		else if (wall != null) brain.land(this, wall, null);
	}

	/** Comes to rest where it is. */
	void stop() {
		velocity = Vec3.ZERO;
		gravity = 0;
	}

	void face(Vec3 way) {
		setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
		setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
	}

	@Override
	public boolean isPickable() {
		return !isRemoved() && entityData.get(WIDTH) > 0.61F;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isRemoved() || !(source.getEntity() instanceof ServerPlayer player)) return false;
		brain.struck(this, player);
		return true;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND && !p.isSpectator()) brain.used(this, p);
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 160 * 160;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
