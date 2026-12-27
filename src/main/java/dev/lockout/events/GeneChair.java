package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Consumer;

/** The chair of the gene doctor. Whoever sits down lies back at once. It looks where the feet of the patient point. */
public final class GeneChair extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("gene_chair"));
	public static final EntityType<GeneChair> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<GeneChair>of(GeneChair::new, MobCategory.MISC)
			.sized(1.1F, 1.15F).fireImmune().noSummon().noLootTable().clientTrackingRange(10).updateInterval(1).build(KEY));

	/** Somebody has touched it. */
	Consumer<ServerPlayer> asked = p -> {
	};
	/** Nobody gets up in the middle of an operation. */
	boolean locked;

	public GeneChair(EntityType<?> type, Level level) {
		super(type, level);
		setNoGravity(true);
	}

	public static void init() {
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
	}

	/** @param side to the right of the patient */
	Vec3 point(double side, double up, double ahead) {
		Vec3 front = Vec3.directionFromRotation(0, getYRot());
		return position().add(front.scale(ahead)).add(new Vec3(-front.z, 0, front.x).scale(side)).add(0, up, 0);
	}

	@Override
	public void tick() {
		super.tick();
		// Right after this the game looks whether the passenger wants to get off.
		if (locked && !level().isClientSide()) getPassengers().forEach(p -> p.setShiftKeyDown(false));
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return passenger instanceof Player && getPassengers().isEmpty();
	}

	@Override
	protected void positionRider(Entity rider, MoveFunction move) {
		Vec3 seat = point(0, 0.06, -0.08);
		move.accept(rider, seat.x, seat.y, seat.z);
		rider.setYBodyRot(getYRot());
	}

	/** Up from the chair, over the end where the feet are. */
	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		for (Vec3 at : List.of(point(0, 0, 1.75), point(-1.25, 0, 0), point(1.25, 0, 0), point(0, 0, -1.6), position().add(0, 1.2, 0))) {
			for (double up = 0; up <= 1; up += 0.5) if (level().noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(at.add(0, up, 0)))) return at.add(0, up, 0);
		}
		return position();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) asked.accept(p);
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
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
