package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** An e-scooter for one, or for two who trust each other. Whoever drives has the physics on their own screen, so it answers at once. */
public final class Scooter extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("scooter"));
	public static final EntityType<Scooter> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Scooter>of(Scooter::new, MobCategory.MISC)
			.sized(0.8F, 0.7F).noLootTable().fireImmune().clientTrackingRange(10).updateInterval(1).build(KEY));
	private static final EntityDataAccessor<ItemStack> STACK = SynchedEntityData.defineId(Scooter.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<Integer> DRIFT = SynchedEntityData.defineId(Scooter.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> BLINK = SynchedEntityData.defineId(Scooter.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> BELL = SynchedEntityData.defineId(Scooter.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> TURBO = SynchedEntityData.defineId(Scooter.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FALLEN = SynchedEntityData.defineId(Scooter.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BRAKE = SynchedEntityData.defineId(Scooter.class, EntityDataSerializers.BOOLEAN);

	/** Height of the deck, and where the two feet are on it. */
	public static final double DECK = 5 / 16.0, FRONT = 0.16, BACK = -0.44, ALONE = 0.02;
	private static final double WHEEL = 3.3 / 16;
	/** So many blocks with one point of the battery. */
	private static final double PER_POINT = 5;
	public static final int LEFT = 1, RIGHT = 2, BOTH = 3;
	/** Ticks of drifting until the sparks change their colour. */
	private static final int[] SPARKS = {12, 30, 54};

	/** Only the client knows its keys. */
	public static Function<Player, Input> keys = p -> Input.EMPTY;
	public static BiConsumer<String, Integer> tell = (what, value) -> {
	};
	/** Somebody on it has the lever of an extinguisher down. That is a rocket. */
	public static Function<Player, Boolean> rocket = p -> false;

	// ---- of the one who drives
	private double speed;
	private float heading, slip;
	/** How far the head still has to turn along, see {@link #turnHead}. */
	private float along;
	private Vec3 way = Vec3.ZERO;
	private int drift, driftTicks, boost;
	private boolean jumped, started;
	private float wobbled;

	// ---- pictures
	public float lean, leanO, steer, steerO, spin, spinO, sink, sinkO, nose, noseO, wobble;
	public double pace;
	/** Counts down after a turbo. */
	public int fire;
	private Vec3 last;

	// ---- of the server
	private double driven;
	private int turbos, lastTurbo = -1000, wobbling, crashed;
	private boolean warned;

	public Scooter(EntityType<? extends Scooter> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	public static void init() {
	}

	/** @return null if there is no room for it */
	static Scooter put(ServerLevel level, Vec3 at, float yaw, ItemStack stack) {
		Scooter s = TYPE.create(level, EntitySpawnReason.EVENT);
		if (s == null) return null;
		s.snapTo(at.x, at.y, at.z, yaw, 0);
		if (!level.noBlockCollision(s, s.getBoundingBox())) return null;
		s.stack(stack);
		level.addFreshEntity(s);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1, 0.8F);
		return s;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(STACK, ItemStack.EMPTY).define(DRIFT, 0).define(BLINK, 0).define(BELL, 0).define(TURBO, 0).define(FALLEN, 0).define(BRAKE, false);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		stack(in.read("scooter", ItemStack.CODEC).orElseGet(() -> Hardware.make(Hardware.SCOOTER, Hardware.NORMAL)));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		if (!stack().isEmpty()) out.store("scooter", ItemStack.CODEC, stack());
	}

	public ItemStack stack() {
		return entityData.get(STACK);
	}

	private void stack(ItemStack stack) {
		entityData.set(STACK, stack.copy());
	}

	public int edition() {
		return Hardware.edition(stack());
	}

	/** 1 full, 0 empty. */
	public float battery() {
		ItemStack s = stack();
		return s.isEmpty() || s.getMaxDamage() == 0 ? 1 : 1 - (float) s.getDamageValue() / s.getMaxDamage();
	}

	/** Side times colour of the sparks: -4 to 4, 0 without a drift. */
	public int drifting() {
		return steers() ? drift == 0 ? 0 : drift * (1 + charge()) : entityData.get(DRIFT);
	}

	public int blinks() {
		return entityData.get(BLINK);
	}

	public int bell() {
		return entityData.get(BELL);
	}

	public int turbo() {
		return entityData.get(TURBO);
	}

	public boolean fallen() {
		return entityData.get(FALLEN) > 0;
	}

	public boolean brakes() {
		return entityData.get(BRAKE);
	}

	public double most() {
		return edition() == Hardware.RAINBOW ? 1.05 : edition() == Hardware.GOLD ? 0.95 : 0.82;
	}

	/** This screen has the controls. */
	public boolean steers() {
		return level().isClientSide() && isLocalInstanceAuthoritative() && getControllingPassenger() != null;
	}

	// ------------------------------------------------------------------ getting on and off

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return passenger instanceof Player && getPassengers().size() < 2 && !fallen() && !isEyeInFluid(net.minecraft.tags.FluidTags.WATER);
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		refreshDimensions();
		started = false;
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		refreshDimensions();
		started = false;
		if (level() instanceof ServerLevel && getPassengers().isEmpty()) {
			entityData.set(DRIFT, 0);
			entityData.set(BRAKE, false);
			entityData.set(BLINK, 0);
		}
	}

	/** Nobody rides through a gap that is only high enough for the scooter. */
	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return isVehicle() ? EntityDimensions.scalable(0.8F, 1.95F) : super.getDimensions(pose);
	}

	private double place(Entity passenger) {
		return getPassengers().size() < 2 ? ALONE : passenger == getFirstPassenger() ? FRONT : BACK;
	}

	/** Where the feet of somebody are. */
	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		if (!hasPassenger(passenger)) return;
		Vec3 at = position().add(Vec3.directionFromRotation(0, getYRot()).scale(place(passenger))).add(0, DECK + sink, 0);
		move.accept(passenger, at.x, at.y, at.z);
		if (passenger instanceof LivingEntity e) e.setYBodyRot(getYRot());
		if (steers() && passenger == getControllingPassenger()) {
			turnHead(passenger, along);
			along = 0;
		}
	}

	/**
	 * Only here, after the tick of the driver has begun. Turned any earlier, the old angle would already be the new one, there would be nothing
	 * to blend between, and the view would jump once a tick.
	 */
	static void turnHead(Entity driver, float by) {
		if (by == 0) return;
		driver.setYRot(driver.getYRot() + by);
		driver.setYHeadRot(driver.getYHeadRot() + by);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90);
		for (Vec3 at : List.of(position().add(side.scale(0.8)), position().subtract(side.scale(0.8)), position())) {
			for (double up = 0; up <= 1; up += 0.5) {
				if (level().noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(at.add(0, up, 0)))) return at.add(0, up, 0);
			}
		}
		return position();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		if (p.isShiftKeyDown()) {
			if (isVehicle()) return InteractionResult.PASS;
			pack(p);
			return InteractionResult.SUCCESS_SERVER;
		}
		if (!canAddPassenger(p)) return InteractionResult.PASS;
		setGlowingTag(false);
		return p.startRiding(this) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
	}

	/** One hit folds it up. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isRemoved() || isVehicle() || !(source.getEntity() instanceof ServerPlayer p)) return false;
		pack(p);
		return true;
	}

	/** Who has folded one up, and when their key was last seen down. */
	private static final java.util.Map<ServerPlayer, Integer> FOLDED = new java.util.WeakHashMap<>();

	/** A held key asks every four ticks. */
	static boolean holds(ServerPlayer player) {
		Integer before = FOLDED.get(player);
		if (before == null || player.tickCount - before > 7) return false;
		FOLDED.put(player, player.tickCount);
		return true;
	}

	private void pack(ServerPlayer player) {
		FOLDED.put(player, player.tickCount);
		Hardware.sound(player, "item.armor.equip_iron", 1, 0.9F);
		Hardware.sound(player, "block.iron_trapdoor.close", 0.6F, 1.4F);
		Gifts.hand(player, stack());
		discard();
	}

	@Override
	public ItemStack getPickResult() {
		return stack().copy();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canCollideWith(Entity other) {
		return other.canBeCollidedWith(this) && !isPassengerOfSameVehicle(other);
	}

	/** Hops and rockets are no reason to throw anybody off the server. */
	@Override
	public boolean isFlyingVehicle() {
		return true;
	}

	@Override
	public float maxUpStep() {
		return isVehicle() ? 1.1F : 0.6F;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.08;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	/** It has springs. */
	@Override
	public boolean causeFallDamage(double distance, float factor, DamageSource source) {
		return super.causeFallDamage(Math.max(0, distance - 3) * 0.6, factor, source);
	}

	// ------------------------------------------------------------------ every tick

	@Override
	public void tick() {
		super.tick();
		if (last == null) last = position();
		if (isLocalInstanceAuthoritative()) {
			if (steers() && getControllingPassenger() instanceof Player driver) drive(driver);
			else roll();
		} else setDeltaMovement(Vec3.ZERO);
		applyEffectsFromBlocks();
		if (level() instanceof ServerLevel level) serve(level);
		animate();
		last = position();
	}

	/** Nobody steers: it only comes to a stop. */
	private void roll() {
		speed = 0;
		Vec3 v = getDeltaMovement();
		if (isInWater()) v = new Vec3(v.x * 0.8, Math.max(v.y - 0.02, -0.12), v.z * 0.8);
		else v = new Vec3(v.x * 0.86, v.y * 0.98 - getGravity(), v.z * 0.86);
		setDeltaMovement(v);
		move(MoverType.SELF, v);
		if (onGround()) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
	}

	private int charge() {
		int n = 0;
		for (int t : SPARKS) if (driftTicks >= t) n++;
		return n;
	}

	private static float turned(float from, float to) {
		return Mth.wrapDegrees(to - from);
	}

	private void drive(Player driver) {
		Input in = keys.apply(driver);
		if (!started) {
			started = true;
			along = 0;
			heading = getYRot();
			slip = 0;
			drift = driftTicks = boost = 0;
			speed = 0;
			way = Vec3.directionFromRotation(0, heading);
			jumped = in.jump();
			driver.setYRot(heading + turned(heading, driver.getYRot()) * 0.3F);
		}
		boolean ground = onGround(), wet = isInWater(), rocket = Scooter.rocket.apply(driver);
		float key = (in.right() ? 1 : 0) - (in.left() ? 1 : 0);
		double most = most() * (getPassengers().size() > 1 ? 0.94 : 1) * (boost > 0 ? 1.45 : 1) * (rocket ? 1.7 : 1) * (wet ? 0.3 : 1);

		// Gas and brakes
		boolean brake = in.backward() && speed > 0.03;
		if (rocket || in.forward() && !in.backward()) speed += Math.max(0, most - speed) * (rocket ? 0.09 : boost > 0 ? 0.2 : 0.062);
		else if (brake) speed = Math.max(0, speed - 0.055);
		else if (in.backward()) speed = Math.max(-0.2, speed - 0.015);
		else speed *= 0.972;
		if (speed > most) speed += (most - speed) * (boost > 0 ? 0.2 : 0.07);
		if (Math.abs(speed) < 0.004) speed = 0;
		if (boost > 0) boost--;
		if (brake != entityData.get(BRAKE)) {
			entityData.set(BRAKE, brake);
			tell.accept("scooter_brake", brake ? 1 : 0);
		}

		// Keys turn the head as well, so that both ways to steer end up in the same place.
		double fast = Math.min(1, Math.abs(speed) / 0.8);
		float look = turned(heading, driver.getYRot());
		boolean pressed = in.jump() && !jumped;
		jumped = in.jump();
		if (pressed && ground && !wet) {
			int side = key != 0 ? (int) key : Math.abs(look) > 7 ? (int) Math.signum(look) : 0;
			if (speed > 0.34 && side != 0) {
				drift = side;
				driftTicks = 0;
				setDeltaMovement(getDeltaMovement().x, 0.17, getDeltaMovement().z);
				tell.accept("scooter_drift", side);
			} else setDeltaMovement(getDeltaMovement().x, 0.44, getDeltaMovement().z);
			ground = false;
		}
		if (drift != 0) {
			int before = charge();
			if (ground) driftTicks++;
			float rate = drift * (2.7F + 0.6F * (float) fast) + key * 1.6F;
			along += rate;
			heading += rate + Math.clamp(look * 0.14F, -1.6F, 1.6F);
			if (charge() != before) tell.accept("scooter_drift", drift * (1 + charge()));
			if (!in.jump() || speed < 0.22 || wet) {
				int reached = charge();
				boost = reached == 0 ? 0 : 8 + reached * 9;
				if (reached > 0) {
					speed = Math.max(speed, most() * (1 + 0.12 * reached));
					tell.accept("scooter_turbo", reached);
				} else tell.accept("scooter_drift", 0);
				drift = driftTicks = 0;
			}
		} else {
			float turn = key * (2.4F + 2.2F * (float) Math.sin(Math.min(1, fast * 1.4) * Math.PI / 2)) * (speed < -0.01 ? -1 : 1);
			if (Math.abs(speed) < 0.02) turn *= 0.6F;
			along += turn;
			// Whoever stands may look around. While driving it goes where the eyes go.
			boolean follows = Math.abs(speed) > 0.05 || in.forward();
			float most2 = 9 - 2.6F * (float) fast;
			heading += turn + (follows ? Math.clamp(look * 0.3F, -most2, most2) : 0);
		}
		if (wobble > 0) heading += wobble * 4.6F * Mth.sin(tickCount * 0.42F);
		slip += (drift * 27 - slip) * 0.2F;
		if (Math.abs(slip) < 0.05F) slip = 0;
		setYRot(heading + slip);

		// The tyres hold, but not on ice, and not with a rocket in the back.
		Vec3 wanted = Vec3.directionFromRotation(0, heading);
		double grip = !ground ? 0.25 : level().getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction() > 0.9F ? 0.09 : rocket ? 0.12 : drift != 0 ? 0.4 : 0.7;
		way = way.add(wanted.subtract(way).scale(grip));
		if (way.lengthSqr() < 0.01) way = wanted;
		double y = getDeltaMovement().y;
		y = wet ? Math.min(y + 0.05, 0.12) : ground && y <= 0 ? -0.08 : (y - getGravity()) * 0.98;
		Vec3 from = position(), v = way.scale(speed / Math.max(0.6, way.length())).add(0, y, 0);
		setDeltaMovement(v);
		move(MoverType.SELF, v);
		Vec3 gone = position().subtract(from);
		// Up a step it goes at once, but springs make a ramp out of it.
		if (ground && gone.y > 0.15) sink -= (float) gone.y;
		if (horizontalCollision) {
			double left = gone.horizontalDistance();
			if (Math.abs(speed) - left > 0.42) {
				tell.accept("scooter_bump", (int) (Math.abs(speed) * 100));
				speed = -0.16 * Math.signum(speed);
				drift = driftTicks = boost = 0;
				tell.accept("scooter_drift", 0);
			} else speed = Math.signum(speed) * Math.max(Math.min(Math.abs(speed), left + 0.05), 0);
		}
		if (onGround() && getDeltaMovement().y < 0) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
		resetFallDistance(from);
	}

	/** The client does not fall, it only looks like it. */
	private void resetFallDistance(Vec3 from) {
		if (onGround()) fallDistance = 0;
		else if (getY() < from.y) fallDistance += from.y - getY();
	}

	/** Two people who look in different directions pull the whole thing apart. */
	private void balance() {
		boolean pulls = false;
		if (getPassengers().size() > 1 && pace > 0.25) pulls = Math.abs(turned(getYRot(), getPassengers().get(1).getYHeadRot())) > 65;
		wobble = Math.clamp(wobble + (pulls ? 0.022F : -0.05F), 0, 1);
	}

	/** Lean, wheels and handlebar. The same for everybody, out of what can be seen from outside. */
	private void animate() {
		leanO = lean;
		steerO = steer;
		spinO = spin;
		sinkO = sink;
		noseO = nose;
		Vec3 gone = position().subtract(last);
		double ahead = gone.dot(Vec3.directionFromRotation(0, getYRot()));
		boolean mine = steers();
		pace = mine ? Math.abs(speed) : pace + (Math.min(2, gone.horizontalDistance()) - pace) * 0.4;
		balance();
		if (!level().isClientSide()) return;
		sink *= 0.62F;
		if (Math.abs(sink) < 0.004F) sink = 0;
		float rate = Mth.wrapDegrees(getYRot() - yRotO);
		int side = Integer.signum(drifting());
		float goal = fallen() ? 78 : !isVehicle() ? 7 : Math.clamp(rate * (float) pace * 5F, -26, 26) + side * 11 + wobble * 13 * Mth.sin(tickCount * 0.42F + 1.2F);
		lean += (goal - lean) * (fallen() ? 0.35F : 0.24F);
		float bar = !isVehicle() ? -14 : side != 0 ? -side * 20 : Math.clamp(rate * 7 / (0.35F + (float) pace * 1.6F), -34, 34);
		steer += (bar - steer) * 0.35F;
		spin += (float) Math.toDegrees(Math.clamp(ahead, -1.5, 1.5) / WHEEL);
		if (Math.abs(spin) > 36000) {
			spin -= Math.signum(spin) * 36000;
			spinO -= Math.signum(spinO) * 36000;
		}
		float up = onGround() || Math.abs(gone.y) < 0.02 ? (float) Math.clamp((fire > 14 ? -11 : 0) + (brakes() ? 4 : 0), -12, 6) : (float) Math.clamp(gone.y * -45, -22, 22);
		nose += (up - nose) * 0.3F;
		if (fire > 0) fire--;
	}

	// ------------------------------------------------------------------ what the server makes of it

	/** What the driver has done. Everything that counts is looked at again. */
	void told(ServerPlayer driver, String what, int value) {
		switch (what) {
			case "drift" -> entityData.set(DRIFT, Math.clamp(value, -4, 4));
			case "brake" -> entityData.set(BRAKE, value != 0);
			case "blink" -> entityData.set(BLINK, Math.clamp(value, 0, BOTH));
			case "bell" -> {
				entityData.set(BELL, entityData.get(BELL) + 1);
				// Everybody looks up. Whoever stands in the way makes room.
				for (var mob : Run.mobs((ServerLevel) level(), position(), 9)) {
					Vec3 to = mob.position().subtract(position()), ahead = Vec3.directionFromRotation(0, getYRot());
					if (to.dot(ahead) <= 0) continue;
					Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90);
					double left = to.dot(side) < 0 ? -1 : 1;
					mob.getLookControl().setLookAt(this);
					if (!(mob instanceof net.minecraft.world.entity.monster.Enemy)) mob.getNavigation().moveTo(mob.getX() + side.x * 4 * left, mob.getY(), mob.getZ() + side.z * 4 * left, 1.5);
				}
			}
			case "bump" -> {
				Hardware.sound(driver, "entity.iron_golem.damage", 0.5F, 1.5F);
				Hardware.sound(driver, "block.copper.hit", 1, 0.7F);
			}
			case "turbo" -> {
				if (value < 1 || entityData.get(DRIFT) == 0) return;
				entityData.set(DRIFT, 0);
				entityData.set(TURBO, entityData.get(TURBO) + 1);
				turbos = tickCount - lastTurbo < 110 ? turbos + 1 : 1;
				lastTurbo = tickCount;
				if (turbos >= 5) {
					turbos = 0;
					crash("turbo");
				}
			}
			default -> {
			}
		}
	}

	private void serve(ServerLevel level) {
		int down = entityData.get(FALLEN);
		if (down > 0) entityData.set(FALLEN, down - 1);
		if (getY() < level.getMinY() - 40) discard();
		if (Marks.borrowed(stack()) && !lasts(level.getServer())) {
			vanish(level);
			return;
		}
		if (!isVehicle()) return;
		double moved = position().subtract(last).horizontalDistance();
		if (moved > 6) return;
		if (wobble >= 1 && pace > 0.35) {
			if (++wobbling > 50) crash("wobble");
		} else wobbling = 0;
		if (pace > 0.4) ram(level);
		// While its event lasts, the ride is free.
		if (getFirstPassenger() instanceof ServerPlayer p && dev.lockout.game.Hooks.ask(p, m -> m instanceof EventsMode e && e.runs("e_scooter"), false)) return;
		driven += moved;
		if (driven >= PER_POINT) {
			driven -= PER_POINT;
			use(1);
		}
	}

	/** Whether the event is still there that has handed them out. */
	static boolean lasts(MinecraftServer server) {
		Match match = Match.of(server);
		return match != null && match.mode() instanceof EventsMode e && e.runs("e_scooter");
	}

	/** The time is up. It dissolves under whoever stands on it, and they land softly. */
	private void vanish(ServerLevel level) {
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.6F);
		level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 30, 0.5, 0.4, 0.5, 0.06);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.6, getZ(), 25, 0.5, 0.5, 0.5, 0.4);
		for (Entity e : getPassengers()) if (e instanceof ServerPlayer p && Match.of(p) != null && Match.of(p).mode() instanceof EventsMode mode) mode.softLanding(p, 100);
		ejectPassengers();
		discard();
	}

	private void use(int points) {
		ItemStack s = stack().copy();
		if (s.isEmpty() || Marks.borrowed(s)) return;
		s.setDamageValue(s.getDamageValue() + points);
		if (s.getDamageValue() >= s.getMaxDamage()) {
			empty();
			return;
		}
		entityData.set(STACK, s);
		if (battery() < 0.1F && !warned) {
			warned = true;
			if (getFirstPassenger() instanceof ServerPlayer p) {
				Hardware.work(p).say(p, "battery");
				Hardware.sound(p, "block.note_block.bit", 1, 0.6F);
			}
		}
	}

	private void empty() {
		ServerLevel level = (ServerLevel) level();
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1, 1.6F);
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1, 0.7F);
		level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStackTemplate(net.minecraft.world.item.Items.POLISHED_BLACKSTONE)), getX(), getY() + 0.5, getZ(), 40, 0.5, 0.4, 0.5, 0.12);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.5, getZ(), 14, 0.3, 0.3, 0.3, 0.02);
		ejectPassengers();
		discard();
	}

	/** Whoever stands in the way flies, whoever drives feels it a little. */
	private void ram(ServerLevel level) {
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.35, 0, 0.35).move(ahead.scale(0.5)), e -> e.isAlive() && !(e instanceof Player) && e.getVehicle() != this)) {
			if (e.hurtTime > 0 || Friends.is(e) || e instanceof net.minecraft.world.entity.decoration.ArmorStand) continue;
			LivingEntity driver = getControllingPassenger();
			e.hurtServer(level, driver instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().flyIntoWall(), (float) (2 + pace * 5));
			e.setDeltaMovement(ahead.x * pace * 1.5, 0.42, ahead.z * pace * 1.5);
			e.needsSync = true;
			level.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1, 0.8F);
			use(1);
		}
	}

	private void crash(String why) {
		if (tickCount - crashed < 40) return;
		crashed = tickCount;
		wobbling = 0;
		wobble = 0;
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		double fast = Math.max(0.4, pace);
		ServerLevel level = (ServerLevel) level();
		for (Entity e : List.copyOf(getPassengers())) if (e instanceof ServerPlayer p) {
			Hardware.Work work = Hardware.work(p);
			if (work == null) continue;
			work.throwOff(p, ahead.scale(fast * 1.15).add((random.nextDouble() - 0.5) * 0.3, 0.62, (random.nextDouble() - 0.5) * 0.3), 3);
			work.say(p, why);
		}
		entityData.set(FALLEN, 50);
		entityData.set(DRIFT, 0);
		setDeltaMovement(ahead.scale(fast * 0.7).add(0, 0.2, 0));
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5F, 1.5F);
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1, 0.6F);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())), getX(), getY() + 0.2, getZ(), 30, 0.5, 0.2, 0.5, 0.2);
		use(10);
	}

	@Override
	protected Component getTypeName() {
		return stack().isEmpty() ? super.getTypeName() : stack().getHoverName();
	}

	/** One for everybody, right in front of them, and the ride is free as long as the event lasts. */
	static final class Gift extends Run {
		private final Set<UUID> given = new HashSet<>();

		@Override
		protected void join(ServerPlayer player) {
			if (!given.add(player.getUUID())) return;
			ServerLevel level = player.level();
			ItemStack stack = Hardware.fresh(Hardware.SCOOTER, random);
			stack.set(Marks.BORROWED, true);
			Scooter scooter = null;
			for (double far = 2.6; far < 6 && scooter == null; far += 0.7) {
				for (int side = 0; side < 7 && scooter == null; side++) {
					Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + (side % 2 == 0 ? 1 : -1) * (side + 1) / 2 * 24).scale(far));
					BlockPos foot = ground(level, Mth.floor(at.x), Mth.floor(at.z), player.getBlockY(), 2, 3);
					// Across, so that it shows its best side.
					if (foot != null) scooter = put(level, new Vec3(at.x, foot.getY(), at.z), player.getYRot() + 62, stack);
				}
			}
			if (scooter == null) Hardware.take(player, stack);
			else {
				scooter.setGlowingTag(true);
				Vec3 at = scooter.position();
				particles(level, ParticleTypes.CLOUD, at.add(0, 0.5, 0), 25, 0.5, 0.05);
				particles(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.7, 0), 25, 0.6, 0.4);
				sound(scooter, SoundEvents.BEACON_ACTIVATE, 0.8F, 1.8F);
			}
			if (scooter == null) say(player, "pocket");
		}

		@Override
		protected void stop() {
			// Those that stand around or are ridden go by themselves.
			for (ServerPlayer p : match.online()) DreamEvents.takeBack(p, Hardware.SCOOTER);
		}
	}
}
