package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/** A small red car. First it belongs to the man with the firecrackers, and when he is dead to whoever wants it. The one who drives has the physics on their own screen. */
public final class Corsa extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("corsa"));
	public static final EntityType<Corsa> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Corsa>of(Corsa::new, MobCategory.MISC)
			.sized(2, 1.7F).fireImmune().noSummon().noLootTable().clientTrackingRange(12).updateInterval(1).build(KEY));
	/** Blocks per unit of the model, and where its ends are, in blocks from the middle of the entity. */
	public static final float SIZE = 1.75F;
	public static final double WIDE = 1.95, LONG = 4.35;
	private static final double WHEEL = 0.19 * SIZE, SEAT = 0.42;
	/** Nobody is told: so long after the death of its owner it blows up, and then it lies there for a while. */
	private static final int LASTS = 240 * 20, WRECK = 20 * 20;
	/** One of each in the boot: which one, where, how big and turned how far. The big ones stand on the step at the back. */
	public static final float[][] GOODS = {{4, 3.9F, 6.2F, 18.6F, 0.4F, 176}, {2, 8.1F, 6.2F, 19.8F, 0.33F, 180}, {3, 12.8F, 6.2F, 18.8F, 0.42F, 184}, {0, 6, 3.3F, 24, 0.42F, 174}, {1, 9.5F, 3.3F, 24, 0.36F, 182}};
	private static final EntityDataAccessor<Boolean> BOOT = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DOOR = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> RUNS = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> FREE = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> BURNT = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DRIFT = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> BRAKE = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> LEFT = SynchedEntityData.defineId(Corsa.class, EntityDataSerializers.INT);

	/** For the picture: how far boot and door are open, how far the wheels have turned and steer, and how the body moves on its springs. */
	public float boot = 1, bootBefore = 1, door, doorBefore, wheels, wheelsBefore, steer, steerBefore, sink, sinkBefore, tilt, tiltBefore, roll, rollBefore;
	public double pace;
	/** Somebody has touched it while it was not theirs. True if that was the boot. */
	BiConsumer<ServerPlayer, Boolean> asked = (p, behind) -> {
	};
	private double fleeing;

	// ---- of the one who drives
	private double speed;
	private float heading, turning, leans, along;
	private Vec3 way = Vec3.ZERO, last;
	private boolean started, hand;
	private int sliding, scraped, bumped;

	// ---- of the server
	private int age, wreck, drowned, shut, shaken;
	private UUID owner;

	public Corsa(EntityType<?> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	public static void init() {
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(BOOT, true).define(DOOR, false).define(RUNS, false).define(FREE, false).define(BURNT, false).define(DRIFT, false).define(BRAKE, false).define(HEALTH, 1F).define(LEFT, (1 << GOODS.length) - 1);
	}

	public boolean runs() {
		return entityData.get(RUNS);
	}

	/** Nobody is left who would mind. */
	public boolean free() {
		return entityData.get(FREE);
	}

	public boolean burnt() {
		return entityData.get(BURNT);
	}

	/** 1 as good as an old car can be, 0 written off. */
	public float health() {
		return entityData.get(HEALTH);
	}

	public boolean total() {
		return health() <= 0;
	}

	public boolean drifts() {
		return steers() ? sliding > 0 : entityData.get(DRIFT);
	}

	public boolean brakes() {
		return entityData.get(BRAKE);
	}

	public boolean has(int good) {
		return (entityData.get(LEFT) & 1 << good) != 0;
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

	/** Its owner is dead. */
	void free(ServerPlayer by) {
		owner = by == null ? null : by.getUUID();
		entityData.set(FREE, true);
		entityData.set(RUNS, false);
		boot(true);
		door(false);
		setBoundingBox(makeBoundingBox());
	}

	Vec3 point(double side, double up, double ahead) {
		Vec3 front = Vec3.directionFromRotation(0, getYRot());
		return position().add(front.scale(ahead)).add(new Vec3(-front.z, 0, front.x).scale(side)).add(0, up, 0);
	}

	/** A place in the model, in the world. */
	private Vec3 spot(double x, double y, double z) {
		return point((x - 8) / 16 * SIZE, y / 16 * SIZE, (8 - z) / 16 * SIZE);
	}

	private boolean behind(Vec3 at) {
		return at.subtract(position()).dot(Vec3.directionFromRotation(0, getYRot())) < -1.9;
	}

	// ------------------------------------------------------------------ getting in and out

	/** This screen has the controls. */
	public boolean steers() {
		return level().isClientSide() && isLocalInstanceAuthoritative() && getControllingPassenger() != null;
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return !burnt() && (passenger instanceof Trader ? getPassengers().isEmpty() : free() && passenger instanceof Player && getPassengers().size() < 2);
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		started = false;
		if (!(level() instanceof ServerLevel) || !(passenger instanceof Player)) return;
		if (getPassengers().size() == 1 && !total()) {
			start();
			Boeller.sound(this, "lockout:car.start", 1.2F, 1);
		}
		boot(false);
		door(true);
		shut = 9;
		Boeller.sound(this, "lockout:boeller.door_open", 1, 1);
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		started = false;
		if (!(level() instanceof ServerLevel) || !(passenger instanceof Player)) return;
		door(true);
		shut = 9;
		if (!getPassengers().isEmpty()) return;
		entityData.set(RUNS, false);
		entityData.set(DRIFT, false);
		entityData.set(BRAKE, false);
		// It does not stop only because nobody holds the wheel any more.
		setDeltaMovement(Vec3.directionFromRotation(0, getYRot()).scale(Math.min(1, pace)));
	}

	/** Behind the wheel, which is on the left, or next to it. */
	@Override
	protected void positionRider(Entity rider, MoveFunction move) {
		Vec3 seat = point(rider == getFirstPassenger() ? -SEAT : SEAT, (rider instanceof Player ? -0.26 : -0.34) + sink, -0.05);
		move.accept(rider, seat.x, seat.y, seat.z);
		if (rider instanceof Player p) {
			p.setYBodyRot(getYRot());
			if (steers() && p == getControllingPassenger()) {
				Scooter.turnHead(p, along);
				along = 0;
			}
			return;
		}
		rider.setYRot(getYRot());
		rider.setYHeadRot(getYRot());
		if (rider instanceof Trader t) t.setYBodyRot(getYRot());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		for (Vec3 at : List.of(point(-1.7, 0, 0), point(1.7, 0, 0), point(0, 0, -2.8), point(0, 0, 2.8), position().add(0, 1.7, 0))) {
			for (double up = 0; up <= 1; up += 0.5) if (level().noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(at.add(0, up, 0)))) return at.add(0, up, 0);
		}
		return position();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		if (burnt()) return InteractionResult.PASS;
		boolean behind = behind(p.position());
		if (!free()) {
			if (!runs()) asked.accept(p, behind);
			return InteractionResult.SUCCESS_SERVER;
		}
		if (behind) {
			if (!entityData.get(BOOT) || entityData.get(LEFT) == 0) {
				boot(!entityData.get(BOOT));
				Boeller.sound(this, "lockout:boeller.boot", 0.8F, 1);
			} else take(p);
			return InteractionResult.SUCCESS_SERVER;
		}
		return p.startRiding(this) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
	}

	/** The one the player looks at. */
	private void take(ServerPlayer player) {
		int best = -1;
		double most = -2;
		for (int i = 0; i < GOODS.length; i++) {
			if (!has(i)) continue;
			float[] g = GOODS[i];
			double fits = spot(g[1], g[2] + 6 * g[4], g[3]).subtract(player.getEyePosition()).normalize().dot(player.getLookAngle());
			if (fits > most) {
				most = fits;
				best = i;
			}
		}
		if (best < 0) return;
		entityData.set(LEFT, entityData.get(LEFT) & ~(1 << best));
		Gifts.hand(player, Boeller.make(Boeller.Kind.values()[(int) GOODS[best][0]], 1, ""));
		player.level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1, 0.8F);
	}

	// ------------------------------------------------------------------ every tick

	@Override
	public void tick() {
		super.tick();
		if (last == null) last = position();
		boolean mine = steers();
		if (mine && getControllingPassenger() instanceof Player driver) drive(driver);
		else if (level().isClientSide()) {
			setDeltaMovement(Vec3.ZERO);
			getInterpolation().interpolate();
		} else if (free() && getControllingPassenger() == null) coast();
		if (free()) applyEffectsFromBlocks();
		if (level() instanceof ServerLevel level && free()) serve(level);
		animate();
		last = position();
		setBoundingBox(makeBoundingBox());
	}

	/** Nobody steers: it rolls until it stands. */
	private void coast() {
		Vec3 v = getDeltaMovement();
		double rolls = onGround() ? 0.8 : 0.97;
		v = new Vec3(v.x * rolls, isInWater() ? Math.max(v.y - 0.02, -0.12) : (v.y - 0.08) * 0.98, v.z * rolls);
		if (v.horizontalDistance() < 0.02) v = new Vec3(0, v.y, 0);
		setDeltaMovement(v);
		move(MoverType.SELF, v);
		if (onGround()) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
	}

	private void drive(Player driver) {
		Input in = Scooter.keys.apply(driver);
		if (!started) {
			started = true;
			heading = getYRot();
			driver.setYRot(heading);
			driver.setXRot(6);
			turning = 0;
			leans = along = 0;
			speed = 0;
			sliding = 0;
			way = Vec3.directionFromRotation(0, heading);
		}
		boolean ground = onGround(), wet = isInWater(), dead = total();
		float key = (in.right() ? 1 : 0) - (in.left() ? 1 : 0);
		double hurt = 1 - health(), most = (1.22 - 0.45 * hurt) * (wet ? 0.25 : 1), fast = Math.abs(speed);

		// Gas, brakes and the hand brake
		boolean brake = in.backward() && speed > 0.03, pulls = in.jump() && speed > 0.26 && ground && !wet;
		if (brake) speed = Math.max(0, speed - (ground ? 0.045 : 0));
		else if (dead) speed *= 0.965;
		else if (in.forward() && !in.backward()) speed += Math.max(0, most - speed) * (ground ? 0.034 : 0.004);
		else if (in.backward()) speed = Math.max(-0.38, speed - 0.016);
		else speed *= 0.986;
		if (speed > most) speed += (most - speed) * 0.06;
		if (Math.abs(speed) < 0.004) speed = 0;
		if (brake != entityData.get(BRAKE)) {
			entityData.set(BRAKE, brake);
			Scooter.tell.accept("car_brake", brake ? 1 : 0);
		}

		// Only a car that moves can turn. The eyes stay free.
		float turn = (float) (key * Math.signum(speed) * 5.4 * Math.min(1, fast / 0.3) * (1 - 0.48 * Math.min(1, fast / 1.22)) * (pulls ? 1.6 : 1));
		// A bent axle always wants to go to the same side.
		if (hurt > 0.45 && !dead) turn += (float) (0.9 * hurt * Math.min(1, fast));
		turning += (turn - turning) * (ground ? 0.28F : 0.02F);
		heading += turning;

		// With the hand brake on, the back overtakes the front.
		Vec3 wanted = Vec3.directionFromRotation(0, heading);
		double off = Math.toDegrees(Math.acos(Math.clamp(way.dot(wanted), -1, 1)));
		double grip = !ground ? 0.01 : level().getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction() > 0.9F ? 0.035 : pulls ? 0.05 : off > 14 ? 0.13 : 0.36;
		way = way.add(wanted.subtract(way).scale(grip));
		way = way.lengthSqr() < 0.01 ? wanted : way.normalize();
		if (ground) speed *= 1 - 0.03 * (1 - Math.cos(Math.toRadians(off))) - (pulls ? 0.006 : 0);
		boolean slides = ground && fast > 0.24 && off > 9;
		// The eyes stay half with where it goes, so the tail can be seen coming around.
		float slip = slides ? 0.5F * Mth.wrapDegrees(heading - (float) Math.toDegrees(Math.atan2(-way.x, way.z))) : 0, view = leans + (slip - leans) * 0.3F;
		along += turning - view + leans;
		leans = view;
		if (slides != sliding > 0) {
			if (!slides && sliding > 16 && in.forward()) Scooter.tell.accept("car_pop", 0);
			Scooter.tell.accept("car_drift", slides ? 1 : 0);
			sliding = 0;
		}
		if (slides) sliding++;
		if (scraped > 0) scraped--;
		if (bumped > 0) bumped--;

		if (speed != 0 && blocked(heading, way.scale(speed))) {
			boolean along = false;
			for (int i = 0; i < 6 && !along; i++) {
				float side = (i % 2 == 0 ? 1 : -1) * (i / 2 + 1) * 7;
				Vec3 next = Vec3.directionFromRotation(0, heading + side);
				if (blocked(heading + side, next.scale(speed))) continue;
				along = true;
				heading += side;
				way = next;
				if (fast > 0.3 && scraped == 0) {
					scraped = 9;
					Scooter.tell.accept("car_scrape", (int) (fast * 100));
				}
				speed *= 0.95;
			}
			if (!along) hit();
		}
		setYRot(heading);

		double y = getDeltaMovement().y;
		y = wet ? Math.min(y + 0.03, 0.06) : ground && y <= 0 ? -0.08 : (y - 0.08) * 0.98;
		Vec3 from = position(), v = way.scale(speed).add(0, y, 0);
		setDeltaMovement(v);
		move(MoverType.SELF, v);
		Vec3 gone = position().subtract(from);
		// Up a step it goes at once, but springs make a ramp out of it.
		if (ground && gone.y > 0.15) sink -= (float) gone.y;
		double left = gone.horizontalDistance();
		if (horizontalCollision) {
			if (Math.abs(speed) - left > 0.2) hit();
			else speed = Math.signum(speed) * Math.min(Math.abs(speed), left + 0.04);
		}
		if (onGround()) {
			if (getDeltaMovement().y < 0) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
			fallDistance = 0;
		} else if (gone.y < 0) fallDistance -= gone.y;
	}

	private void hit() {
		double fast = Math.abs(speed);
		if (fast > 0.2 && bumped == 0) {
			bumped = 8;
			Scooter.tell.accept("car_bump", (int) (fast * 100));
		}
		speed = fast < 0.1 ? 0 : -0.22 * speed;
		sliding = 0;
		turning = 0;
		way = Vec3.directionFromRotation(0, heading);
	}

	private boolean solid(Vec3 at, double wide, double low, double high) {
		return !level().noBlockCollision(this, new AABB(at.x - wide, at.y + low, at.z - wide, at.x + wide, at.y + high, at.z + wide));
	}

	/** The body is longer than the box the game knows: is there a wall in front of the end that goes first? A hill is none. */
	private boolean blocked(float yaw, Vec3 move) {
		Vec3 ahead = Vec3.directionFromRotation(0, yaw).scale(Math.signum(speed)), at = position().add(move);
		if (solid(at.add(ahead), 0.6, 1.15, 1.6)) return true;
		Vec3 end = at.add(ahead.scale(1.65));
		return solid(end, 0.45, 2.15, 2.5) || solid(end, 0.45, 1.15, 1.6) && !solid(at.add(ahead.scale(0.95)), 0.5, 0.1, 0.95);
	}

	/** Wheels, springs and doors. The same for everybody, out of what can be seen from outside. */
	private void animate() {
		Vec3 gone = position().subtract(last);
		double ahead = gone.dot(Vec3.directionFromRotation(0, getYRot()));
		pace = steers() ? Math.abs(speed) : pace + (Math.min(2, gone.horizontalDistance()) - pace) * 0.4;
		sinkBefore = sink;
		if (Math.abs(sink *= 0.62F) < 0.004F) sink = 0;
		if (!level().isClientSide()) return;
		bootBefore = boot;
		doorBefore = door;
		wheelsBefore = wheels;
		steerBefore = steer;
		tiltBefore = tilt;
		rollBefore = roll;
		boot = Mth.approach(boot, entityData.get(BOOT) ? 1 : 0, 0.11F);
		door = Mth.approach(door, entityData.get(DOOR) ? 1 : 0, 0.12F);
		wheels += (float) (Math.clamp(ahead, -2, 2) / WHEEL * 57.3);
		if (Math.abs(wheels) > 36000) {
			wheelsBefore -= Math.signum(wheels) * 36000;
			wheels -= Math.signum(wheels) * 36000;
		}
		float rate = Mth.wrapDegrees(getYRot() - yRotO);
		// In a slide the front wheels point to where it goes, not to where it looks.
		float slip = pace > 0.2 && gone.horizontalDistance() > 0.05 ? Math.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-gone.x, gone.z)) - getYRot()), -34, 34) : 0;
		steer += ((Math.abs(slip) > 9 && drifts() ? slip : Math.clamp(rate * 6 * (ahead < 0 ? -1 : 1), -32, 32)) - steer) * 0.3F;
		roll += (Math.clamp(rate * (float) pace * 1.1F, -7, 7) - roll) * 0.25F;
		tilt += (slope(gone) - tilt) * 0.3F;
	}

	/** Nose down is positive. */
	private float slope(Vec3 gone) {
		if (!free()) return getXRot();
		if (!onGround() && Math.abs(gone.y) > 0.12) return (float) Math.clamp(gone.y * -32, -22, 28);
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(1.35);
		double front = floor(level(), position().add(ahead), getY()), back = floor(level(), position().subtract(ahead), getY());
		if (front == Double.MIN_VALUE || Math.abs(front - getY()) > 1.5) front = getY();
		if (back == Double.MIN_VALUE || Math.abs(back - getY()) > 1.5) back = getY();
		return (float) Math.toDegrees(Math.atan2(back - front, 2.7));
	}

	// ------------------------------------------------------------------ what the server makes of it

	/** What the driver has done. Everything that counts is looked at again. */
	void told(ServerPlayer driver, String what, int value) {
		if (burnt()) return;
		switch (what) {
			case "drift" -> entityData.set(DRIFT, value != 0);
			case "brake" -> entityData.set(BRAKE, value != 0);
			case "horn" -> {
				if (tickCount - bumped < 8) return;
				bumped = tickCount;
				Boeller.sound(this, "lockout:car.horn", 1.6F, total() ? 0.6F : 1);
				Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90), ahead = Vec3.directionFromRotation(0, getYRot());
				for (var mob : Run.mobs((ServerLevel) level(), position(), 14)) {
					Vec3 to = mob.position().subtract(position());
					if (to.dot(ahead) <= 0 || mob instanceof net.minecraft.world.entity.monster.Enemy) continue;
					double left = to.dot(side) < 0 ? -1 : 1;
					mob.getNavigation().moveTo(mob.getX() + side.x * 5 * left, mob.getY(), mob.getZ() + side.z * 5 * left, 1.6);
				}
			}
			case "pop" -> {
				Boeller.sound(this, "lockout:car.pop", 1, 0.9F + random.nextFloat() * 0.2F);
				Vec3 pipe = point(-0.7, 0.25, -2.35);
				((ServerLevel) level()).sendParticles(ParticleTypes.FLAME, pipe.x, pipe.y, pipe.z, 14, 0.08, 0.05, 0.08, 0.05);
			}
			case "scrape" -> {
				if (tickCount - scraped < 6) return;
				scraped = tickCount;
				Boeller.sound(this, "lockout:car.scrape", 0.9F, 0.9F + random.nextFloat() * 0.2F);
				harm(0.015);
			}
			case "bump" -> {
				double fast = Math.clamp(value / 100.0, 0, 1.3);
				if (tickCount - shaken < 6 || fast < 0.2) return;
				shaken = tickCount;
				Boeller.sound(this, fast > 0.55 ? "lockout:car.crash" : "lockout:car.bump", 1.2F, 0.9F + random.nextFloat() * 0.2F);
				Vec3 nose = point(0, 0.8, 2.1);
				((ServerLevel) level()).sendParticles(ParticleTypes.CRIT, nose.x, nose.y, nose.z, (int) (30 * fast), 0.7, 0.4, 0.7, 0.3);
				((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState()), nose.x, nose.y + 0.5, nose.z, (int) (40 * fast), 0.7, 0.3, 0.7, 0.1);
				harm(Math.max(0.03, (fast - 0.2) * 0.62));
				double hurts = (fast - 0.6) * 9;
				if (hurts > 0.5) for (Entity e : getPassengers()) if (e instanceof ServerPlayer p) Hooks.run(p, m -> {
					if (m instanceof EventsMode events) events.gentle(p, p.damageSources().flyIntoWall(), hurts);
				});
			}
			default -> {
			}
		}
	}

	/** @param part of a whole car */
	void harm(double part) {
		if (!free() || burnt() || total() || !(level() instanceof ServerLevel level)) return;
		float now = Math.max(0, health() - (float) part);
		entityData.set(HEALTH, now < 0.03F ? 0 : now);
		if (!total()) return;
		entityData.set(RUNS, false);
		Boeller.sound(this, "lockout:car.total", 1.6F, 1);
		Vec3 nose = point(0, 1, 1.7);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, nose.x, nose.y, nose.z, 40, 0.6, 0.3, 0.6, 0.04);
		for (Entity e : getPassengers()) if (e instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("lockout.car.total").withColor(0xFF6A4D));
	}

	private void serve(ServerLevel level) {
		if (getY() < level.getMinY() - 40) {
			discard();
			return;
		}
		if (burnt()) {
			if (++wreck < WRECK) return;
			level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.7, getZ(), 50, 1, 0.5, 1, 0.02);
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.7, getZ(), 40, 1, 0.5, 1, 0.04);
			discard();
			return;
		}
		if (shut > 0 && --shut == 0) {
			door(false);
			Boeller.sound(this, "lockout:boeller.door", 0.9F, 1);
		}
		drowned = isEyeInFluid(net.minecraft.tags.FluidTags.WATER) ? drowned + 1 : 0;
		if (drowned > 50 || isInLava()) harm(1);
		if (++age >= LASTS) {
			explode(level);
			return;
		}
		if (getControllingPassenger() != null && pace > 0.3 && position().distanceTo(last) < 6) ram(level);
	}

	/** Whoever stands in the way flies. */
	private void ram(ServerLevel level) {
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		LivingEntity driver = getControllingPassenger();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(position().add(ahead.scale(1.5)).add(0, 0.9, 0), 2.3, 1.7, 2.3), e -> e.isAlive() && !(e instanceof Player) && e.getVehicle() != this)) {
			if (e.hurtTime > 0 || Friends.is(e) || e instanceof net.minecraft.world.entity.decoration.ArmorStand) continue;
			e.hurtServer(level, driver instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().flyIntoWall(), (float) (3 + pace * 11));
			e.setDeltaMovement(ahead.x * pace * 1.7, 0.5, ahead.z * pace * 1.7);
			e.needsSync = true;
			Boeller.sound(this, "lockout:car.bump", 0.8F, 1.2F);
			harm(0.012);
		}
	}

	/** Just like that. */
	private void explode(ServerLevel level) {
		Match match = Match.of(level.getServer());
		if (match == null || !match.state().isPlaying() || !(match.mode() instanceof EventsMode events)) {
			discard();
			return;
		}
		List<Entity> inside = List.copyOf(getPassengers());
		ejectPassengers();
		for (Entity e : inside) if (e instanceof ServerPlayer p) p.teleportTo(getX(), getY() + 1.2, getZ());
		entityData.set(BURNT, true);
		entityData.set(HEALTH, 0F);
		entityData.set(RUNS, false);
		door(true);
		boot(true);
		events.bangs().car(level, position().add(0, 0.7, 0));
		ServerPlayer lord = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
		for (int i = 0; i < GOODS.length; i++) if (has(i) && lord != null) {
			Vec3 up = new Vec3(random.nextGaussian() * 0.22, 0.5 + random.nextFloat() * 0.4, random.nextGaussian() * 0.22);
			Cracker.launch(level, lord, Boeller.make(Boeller.Kind.values()[(int) GOODS[i][0]], 1, ""), position().add(0, 1.8, 0), up, 0, 26 + random.nextInt(30), 0);
		}
		entityData.set(LEFT, 0);
		setDeltaMovement(0, 0.55, 0);
	}

	/** One step ahead: over whatever is not too high, around what is, and in the worst case with a leap. */
	void flee(ServerLevel level) {
		fleeing = Math.min(1.15, fleeing + 0.022);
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
		Vec3 ahead = position().add(Vec3.directionFromRotation(0, getYRot()).scale(fleeing));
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
	private static double floor(Level level, Vec3 at, double near) {
		for (int step = 0; step < 9; step++) {
			int up = step % 2 == 0 ? step / 2 : -(step + 1) / 2;
			BlockPos pos = BlockPos.containing(at.x, near + 0.01 + up, at.z);
			boolean under = !level.getFluidState(pos.below()).isEmpty() || !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() && !level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES);
			if (under && open(level, pos) && open(level, pos.above())) return pos.getY();
		}
		return Double.MIN_VALUE;
	}

	private static boolean open(Level level, BlockPos pos) {
		return level.getBlockState(pos).is(net.minecraft.tags.BlockTags.LEAVES) || level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
	}

	// ------------------------------------------------------------------ body

	/** All of it, as long as it stands. Boxes cannot turn, so while it drives there is only the middle of it. */
	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		if (entityData == null) return super.makeBoundingBox(at);
		double sin = Math.abs(Mth.sin(getYRot() * Mth.DEG_TO_RAD)), cos = Math.abs(Mth.cos(getYRot() * Mth.DEG_TO_RAD)), slim = 0.5 - 0.2 * sin * cos;
		double x = rolls() ? 0.85 : (sin * LONG + cos * WIDE) * slim, z = rolls() ? 0.85 : (cos * LONG + sin * WIDE) * slim;
		return new AABB(at.x - x, at.y, at.z - z, at.x + x, at.y + 1.65, at.z + z);
	}

	private boolean rolls() {
		return free() && (getControllingPassenger() != null || pace > 0.1);
	}

	@Override
	public float getPickRadius() {
		return rolls() ? 0.75F : 0;
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return !isRemoved() && (free() ? !isPassengerOfSameVehicle(other) && !rolls() : !runs() && !(other instanceof Trader));
	}

	@Override
	public boolean canCollideWith(Entity other) {
		return other.canBeCollidedWith(this) && !isPassengerOfSameVehicle(other);
	}

	/** Long jumps are no reason to throw anybody off the server. */
	@Override
	public boolean isFlyingVehicle() {
		return true;
	}

	@Override
	public float maxUpStep() {
		return 1.1F;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.08;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	/** It has springs, but not very good ones. */
	@Override
	public boolean causeFallDamage(double distance, float factor, DamageSource source) {
		if (distance > 4) {
			Boeller.sound(this, "lockout:car.crash", 1, 0.8F);
			harm((distance - 4) * 0.04);
		}
		return super.causeFallDamage(Math.max(0, distance - 4) * 0.5, factor, source);
	}

	/** Through at once, but not back again right away. */
	@Override
	public int getDimensionChangingDelay() {
		return 60;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved() && !burnt();
	}

	/** Only a car that belongs to somebody is worth it. */
	@Override
	public boolean shouldBeSaved() {
		return free() && super.shouldBeSaved();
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

	/** Also what goes with it through a portal. */
	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(FREE, in.getBooleanOr("free", false));
		entityData.set(RUNS, in.getBooleanOr("runs", false));
		entityData.set(BURNT, in.getBooleanOr("burnt", false));
		entityData.set(BOOT, in.getBooleanOr("boot", true));
		entityData.set(HEALTH, in.getFloatOr("health", 1));
		entityData.set(LEFT, in.getIntOr("left", 0));
		age = in.getIntOr("age", 0);
		wreck = in.getIntOr("wreck", 0);
		owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putBoolean("free", free());
		out.putBoolean("runs", runs());
		out.putBoolean("burnt", burnt());
		out.putBoolean("boot", entityData.get(BOOT));
		out.putFloat("health", health());
		out.putInt("left", entityData.get(LEFT));
		out.putInt("age", age);
		out.putInt("wreck", wreck);
		if (owner != null) out.store("owner", UUIDUtil.CODEC, owner);
	}
}
