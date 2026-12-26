package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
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
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** A small red car. Looks to where it drives, and what is in the boot is for sale. */
public final class Corsa extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("corsa"));
	public static final EntityType<Corsa> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Corsa>of(Corsa::new, MobCategory.MISC)
			.sized(2, 1.7F).fireImmune().noSummon().noLootTable().clientTrackingRange(12).updateInterval(1).build(KEY));
	/** Blocks per unit of the model, and where its ends are, in blocks from the middle of the entity. */
	public static final float SIZE = 1.75F;
	public static final double WIDE = 1.95, LONG = 4.35;
	private static final EntityDataAccessor<Boolean> BOOT = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DOOR = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> RUNS = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);

	/** For the picture: how far boot and door are open, and how far the wheels have turned. */
	public float boot = 1, bootBefore = 1, door, doorBefore, wheels, wheelsBefore;
	Consumer<ServerPlayer> asked = p -> {
	};
	double speed;

	public Corsa(EntityType<?> type, Level level) {
		super(type, level);
	}

	public static void init() {
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(BOOT, true);
		data.define(DOOR, false);
		data.define(RUNS, false);
	}

	public boolean runs() {
		return entityData.get(RUNS);
	}

	void boot(boolean open) {
		entityData.set(BOOT, open);
	}

	void door(boolean open) {
		entityData.set(DOOR, open);
	}

	void start() {
		entityData.set(RUNS, true);
	}

	Vec3 point(double side, double up, double ahead) {
		Vec3 front = Vec3.directionFromRotation(0, getYRot());
		return position().add(front.scale(ahead)).add(new Vec3(-front.z, 0, front.x).scale(side)).add(0, up, 0);
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			Vec3 before = position();
			getInterpolation().interpolate();
			bootBefore = boot;
			doorBefore = door;
			wheelsBefore = wheels;
			boot = Mth.approach(boot, entityData.get(BOOT) ? 1 : 0, 0.11F);
			door = Mth.approach(door, entityData.get(DOOR) ? 1 : 0, 0.12F);
			wheels += (float) (position().subtract(before).dot(Vec3.directionFromRotation(0, getYRot())) / (0.19 * SIZE) * 57.3);
		}
		setBoundingBox(makeBoundingBox());
	}

	/** One step ahead: over whatever is not too high, around what is, and in the worst case with a leap. */
	void drive(ServerLevel level) {
		speed = Math.min(1.15, speed + 0.022);
		float best = 0;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < 11; i++) {
			float turn = (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 9F;
			double cost = Math.abs(turn) * 0.03;
			double y = getY();
			for (int far = 2; far <= 7; far++) {
				Vec3 at = position().add(Vec3.directionFromRotation(0, getYRot() + turn).scale(far));
				double next = floor(level, at, y);
				cost += next == Double.MIN_VALUE ? 6 : Math.max(0, Math.abs(next - y) - 1) * 3;
				if (next != Double.MIN_VALUE) y = next;
				if (!level.getFluidState(BlockPos.containing(at.x, y - 0.2, at.z)).isEmpty()) cost += 1.5;
			}
			if (cost < least) {
				least = cost;
				best = turn;
			}
		}
		setYRot(getYRot() + Math.clamp(best, -4, 4));
		Vec3 ahead = position().add(Vec3.directionFromRotation(0, getYRot()).scale(speed));
		double floor = floor(level, ahead, getY()), nose = floor(level, ahead.add(Vec3.directionFromRotation(0, getYRot()).scale(1.6)), getY());
		if (floor == Double.MIN_VALUE) floor = getY() + 0.5;
		if (nose == Double.MIN_VALUE) nose = floor;
		double y = floor > getY() ? Math.min(floor, getY() + 0.65) : Math.max(floor, getY() - 0.55);
		setPos(ahead.x, y, ahead.z);
		float tilt = (float) -Math.toDegrees(Math.atan2(Math.clamp(nose - floor, -1.5, 1.5), 1.6));
		setXRot(Mth.lerp(0.35F, getXRot(), floor < y - 0.3 ? 8 : tilt));
		Vec3 pipe = point(-0.7, 0.25, -2.25);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pipe.x, pipe.y, pipe.z, 1, 0.05, 0.02, 0.05, 0.004);
		level.sendParticles(ParticleTypes.SMOKE, pipe.x, pipe.y, pipe.z, 3, 0.08, 0.05, 0.08, 0.01);
	}

	/** Leaves and grass are nothing a car stops for. */
	private static double floor(ServerLevel level, Vec3 at, double near) {
		for (int step = 0; step < 9; step++) {
			int up = step % 2 == 0 ? step / 2 : -(step + 1) / 2;
			BlockPos pos = BlockPos.containing(at.x, near + 0.01 + up, at.z);
			boolean under = !level.getFluidState(pos.below()).isEmpty() || !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() && !level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES);
			if (under && open(level, pos) && open(level, pos.above())) return pos.getY();
		}
		return Double.MIN_VALUE;
	}

	private static boolean open(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).is(net.minecraft.tags.BlockTags.LEAVES) || level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
	}

	// ------------------------------------------------------------------ body

	/** Long in one direction, as long as it stands. Boxes cannot turn. */
	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		if (entityData == null) return super.makeBoundingBox(at);
		boolean across = Math.abs(Math.round(getYRot() / 90)) % 2 == 1;
		double x = (across ? LONG : WIDE) / 2, z = (across ? WIDE : LONG) / 2;
		return new AABB(at.x - x, at.y, at.z - z, at.x + x, at.y + 1.65, at.z + z);
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return !runs() && !isRemoved() && !(other instanceof Trader);
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/** Never saved. The type must not say so itself, or nobody could get in. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public PushReaction getPistonPushReaction() {
		return PushReaction.IGNORE_ENTITY;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p && !runs()) asked.accept(p);
		return InteractionResult.SUCCESS;
	}

	/** Behind the wheel, which is on the left. */
	@Override
	protected void positionRider(Entity rider, MoveFunction move) {
		Vec3 seat = point(-0.42, -0.34, -0.05);
		move.accept(rider, seat.x, seat.y, seat.z);
		rider.setYRot(getYRot());
		rider.setYHeadRot(getYRot());
		if (rider instanceof Trader t) t.setYBodyRot(getYRot());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}
}
