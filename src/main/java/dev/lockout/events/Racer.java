package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** One of the famous sports cars. The physics run on the screen of the driver, everybody else only watches. */
public final class Racer extends Entity {
	/**
	 * What makes them different from each other.
	 *
	 * @param most   blocks per tick without nitro
	 * @param shown  what the speedometer says then
	 * @param push   how fast it gets there
	 * @param turn   how willingly it goes around corners
	 * @param loose  how easily the tail comes around
	 * @param side   where the seats are, @param ahead the same to the front, @param roof how high it is inside
	 */
	public enum Car {
		GT3("gt3", 4, 1.95, 318, 0.046, 1.1F, 1, 7, 9000, 0.425, -0.207, 1.45),
		AVENTADOR("aventador", 4, 2.05, 350, 0.046, 1, 0.95F, 7, 8500, 0.426, -0.056, 1.35),
		F40("f40", 3, 2, 324, 0.041, 0.98F, 1.1F, 5, 7800, 0.407, -0.058, 1.355),
		SKYLINE("skyline", 3, 1.85, 290, 0.043, 1.05F, 1.25F, 6, 8000, 0.421, -0.249, 1.475),
		CHIRON("chiron", 3, 2.3, 420, 0.05, 0.9F, 0.85F, 7, 6800, 0.426, -0.116, 1.40);

		public final String id;
		public final int colours, shown, gears, red;
		public final double most, push, side, ahead, roof;
		public final float turn, loose;

		Car(String id, int colours, double most, int shown, double push, float turn, float loose, int gears, int red, double side, double ahead, double roof) {
			this.id = id;
			this.colours = colours;
			this.most = most;
			this.shown = shown;
			this.push = push;
			this.turn = turn;
			this.loose = loose;
			this.gears = gears;
			this.red = red;
			this.side = side;
			this.ahead = ahead;
			this.roof = roof;
		}
	}

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("racer"));
	public static final EntityType<Racer> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Racer>of(Racer::new, MobCategory.MISC)
			.sized(2, 1.4F).fireImmune().noSummon().noLootTable().clientTrackingRange(12).updateInterval(1).build(KEY));
	public static final double WIDE = 2.2, LONG = 5.2;
	/** Whoever sits in it is a bit smaller, otherwise no head would fit below such a flat roof. */
	public static final float PEOPLE = 0.86F;
	private static final double WHEEL = 0.4;
	/** Above this speed a tree is no reason to brake. */
	private static final double FELLS = 0.75;
	private static final EntityDataAccessor<Integer> CAR = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> COLOUR = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BURNT = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DRIFT = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> BRAKE = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> BOOST = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> SPIN = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(Racer.class, EntityDataSerializers.FLOAT);

	/** For the picture: wheels at the front and at the back, steering, and how the body moves on its springs. */
	public float wheels, wheelsBefore, driven, drivenBefore, steer, steerBefore, sink, sinkBefore, tilt, tiltBefore, roll, rollBefore, squat, squatBefore;
	public double pace, paceBefore;
	/** The engine: 0 is the first gear, revs are a share of the red line. Shifted counts down after every change. */
	public int gear, shifted;
	public float revs = 0.12F, gas;
	/** Of the one who drives: 0 to 1, and what the last drift was worth. */
	public double nitro = 0.4;
	public int points, worth, sinceDrift = 1000;
	/** Set by the screen of the driver as long as the key is down. */
	public boolean wants;

	private double speed, angle, launch, climbs;
	private float heading, turning, leans;
	private Vec3 way = Vec3.ZERO, last;
	private boolean started, boosted, spins;
	private int sliding, scraped, bumped, idle, out;

	// ---- of the server
	private int burning, rammed, horn, swapped, drowned;

	public Racer(EntityType<?> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	public static void init() {
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(CAR, 0).define(COLOUR, 0).define(BURNT, false).define(DRIFT, false).define(BRAKE, false).define(BOOST, false).define(SPIN, false).define(HEALTH, 1F);
	}

	public Car car() {
		return Car.values()[Math.clamp(entityData.get(CAR), 0, Car.values().length - 1)];
	}

	public int colour() {
		return entityData.get(COLOUR) % car().colours;
	}

	void look(Car car, int colour) {
		entityData.set(CAR, car.ordinal());
		entityData.set(COLOUR, colour);
	}

	public boolean burnt() {
		return entityData.get(BURNT);
	}

	public float health() {
		return entityData.get(HEALTH);
	}

	public boolean runs() {
		return !burnt() && getControllingPassenger() != null;
	}

	public boolean drifts() {
		return steers() ? sliding > 0 : entityData.get(DRIFT);
	}

	public boolean brakes() {
		return entityData.get(BRAKE);
	}

	public boolean boosts() {
		return steers() ? boosted : entityData.get(BOOST);
	}

	/** The back wheels turn, but the car stays where it is. */
	public boolean burnout() {
		return steers() ? spins : entityData.get(SPIN);
	}

	/** Degrees between where it looks and where it goes. */
	public double slip() {
		return angle;
	}

	public Vec3 way() {
		return way;
	}

	/** What the speedometer shows. */
	public int kmh() {
		return (int) Math.round(pace / car().most * car().shown);
	}

	public Vec3 point(double left, double up, double ahead) {
		Vec3 front = Vec3.directionFromRotation(0, getYRot());
		return position().add(front.scale(ahead)).add(new Vec3(front.z, 0, -front.x).scale(left)).add(0, up, 0);
	}

	// ------------------------------------------------------------------ getting in and out

	public boolean steers() {
		return level().isClientSide() && isLocalInstanceAuthoritative() && getControllingPassenger() != null;
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return !burnt() && passenger instanceof Player && getPassengers().size() < 2;
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		started = false;
		if (!(level() instanceof ServerLevel)) return;
		setGlowingTag(false);
		Boeller.sound(this, "lockout:boeller.door", 0.8F, 1.1F);
		if (getPassengers().size() == 1) Boeller.sound(this, "lockout:racer." + car().id + "_start", 1.4F, 1);
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		started = false;
		if (!(level() instanceof ServerLevel)) return;
		Boeller.sound(this, "lockout:boeller.door", 0.8F, 1);
		if (!getPassengers().isEmpty()) return;
		for (var flag : List.of(DRIFT, BRAKE, BOOST, SPIN)) entityData.set(flag, false);
		setDeltaMovement(Vec3.directionFromRotation(0, getYRot()).scale(Math.min(1, pace)));
	}

	@Override
	protected void positionRider(Entity rider, MoveFunction move) {
		Vec3 seat = point(rider == getFirstPassenger() ? car().side : -car().side, car().roof - 1.73 + sink, car().ahead);
		move.accept(rider, seat.x, seat.y, seat.z);
		if (rider instanceof LivingEntity e) e.setYBodyRot(getYRot());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		for (Vec3 at : List.of(point(1.8, 0, 0), point(-1.8, 0, 0), point(0, 0, -3.3), point(0, 0, 3.3), position().add(0, 1.6, 0))) {
			for (double up = 0; up <= 1; up += 0.5) if (level().noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(at.add(0, up, 0)))) return at.add(0, up, 0);
		}
		return position();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		if (hand != InteractionHand.MAIN_HAND || burnt()) return InteractionResult.PASS;
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		return p.startRiding(this) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
	}

	// ------------------------------------------------------------------ every tick

	@Override
	public void tick() {
		super.tick();
		if (last == null) last = position();
		if (steers() && getControllingPassenger() instanceof Player driver) drive(driver);
		else if (level().isClientSide()) {
			setDeltaMovement(Vec3.ZERO);
			getInterpolation().interpolate();
		} else if (getControllingPassenger() == null) coast();
		if (level() instanceof ServerLevel level) serve(level);
		animate();
		last = position();
		setBoundingBox(makeBoundingBox());
	}

	/** Nobody steers: it rolls until it stands. */
	private void coast() {
		Vec3 v = getDeltaMovement();
		double rolls = onGround() ? 0.86 : 0.985;
		v = new Vec3(v.x * rolls, isInWater() ? Math.max(v.y - 0.02, -0.12) : (v.y - 0.08) * 0.98, v.z * rolls);
		if (v.horizontalDistance() < 0.02) v = new Vec3(0, v.y, 0);
		boolean flew = !onGround();
		double fell = v.y;
		setDeltaMovement(v);
		move(MoverType.SELF, v);
		if (!onGround()) return;
		setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
		if (flew && fell < -0.4 && level() instanceof ServerLevel level) {
			Boeller.sound(this, "lockout:car.bump", 1.2F, 0.8F);
			level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 40, 1.6, 0.05, 1.6, 0.06);
		}
	}

	/** The driver has already looked where it can go. */
	@Override
	public void move(MoverType type, Vec3 by) {
		if (type == MoverType.PLAYER && level() instanceof ServerLevel && getControllingPassenger() instanceof Player) setPos(position().add(by));
		else super.move(type, by);
	}

	private void drive(Player driver) {
		Input in = Scooter.keys.apply(driver);
		Car car = car();
		if (!started) {
			started = true;
			heading = getYRot();
			driver.setYRot(heading);
			driver.setXRot(10);
			turning = leans = 0;
			speed = angle = launch = climbs = 0;
			sliding = points = 0;
			way = Vec3.directionFromRotation(0, heading);
		}
		boolean ground = onGround(), swims = isInWater();
		double fast = Math.abs(speed);
		// Fast enough it skims over the water like a stone.
		boolean skims = swims && speed > 0.85 || !ground && speed > 0.85 && over(0.35);
		if (skims) {
			ground = true;
			swims = false;
		}
		float key = (in.right() ? 1 : 0) - (in.left() ? 1 : 0);
		boolean gasDown = in.forward() && !in.backward();
		double hurt = 1 - health(), most = car.most * (1 - 0.2 * hurt) * (swims ? 0.16 : skims ? 0.8 : 1);

		// ---- nitro
		boolean boost = wants && nitro > 0 && gasDown && !swims;
		if (boost) {
			nitro = Math.max(0, nitro - 0.013);
			most *= 1.32;
		}
		if (boost != boosted) {
			boosted = boost;
			Scooter.tell.accept("racer_boost", boost ? 1 : 0);
		}

		// ---- gas, brakes, and the start with smoking wheels
		boolean pulls = in.jump() && ground && !swims, brake = in.backward() && speed > 0.03;
		boolean smokes = pulls && gasDown && fast < 0.22;
		if (smokes) {
			launch = Math.min(1, launch + 0.028);
			speed *= 0.8;
			// Held at the front, the tail goes around: that is a doughnut.
			if (key != 0) speed = Math.min(0.16, speed + 0.05);
		} else if (launch > 0) {
			if (gasDown && !in.jump() && launch > 0.25) {
				speed = Math.max(speed, 0.2 + launch * 0.65);
				Scooter.tell.accept("racer_launch", (int) (launch * 100));
				squat -= 7 * (float) launch;
			}
			launch = 0;
		}
		if (smokes != spins) {
			spins = smokes;
			Scooter.tell.accept("racer_spin", smokes ? 1 : 0);
		}
		if (!smokes) {
			if (brake) speed = Math.max(0, speed - (ground ? 0.075 : 0));
			else if (gasDown) {
				// Strong from below, and a short breath with every gear.
				double push = car.push * (boost ? 2.1 : 1) * (shifted > 1 && !boost ? 0.35 : 1) * (ground ? 1 : 0.1) * (1 - 0.35 * hurt);
				speed += Math.max(0, 1 - Math.pow(Math.max(0, speed) / most, 1.7)) * push * (speed < 0 ? 2 : 1);
			} else if (in.backward()) speed = Math.max(-0.42, speed - 0.022);
			else speed *= ground ? 0.987 : 0.999;
		}
		if (speed > most) speed += (most - speed) * (swims ? 0.12 : 0.035);
		if (Math.abs(speed) < 0.004) speed = 0;
		if (brake != entityData.get(BRAKE)) {
			entityData.set(BRAKE, brake);
			Scooter.tell.accept("racer_brake", brake ? 1 : 0);
		}
		fast = Math.abs(speed);

		// ---- around the corner
		boolean ice = ground && !skims && level().getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction() > 0.9F;
		double part = Math.min(1, fast / car.most);
		if (sliding == 0 && pulls && key != 0 && speed > 0.42) {
			sliding = 1;
			points = worth = 0;
			// The tail steps out at once.
			angle += key * 9;
			Scooter.tell.accept("racer_drift", 1);
		}
		if (sliding > 0) slide(in, key, gasDown, pulls, ground, part, car);
		else {
			float turn = smokes ? key * 9.5F : (float) (key * Math.signum(speed) * 5.2 * Math.min(1, fast / 0.32) * (1 - 0.58 * part) * car.turn);
			turning += (turn - turning) * (ground ? 0.3F : 0.03F);
			heading += turning;
			float goes = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
			double off = Mth.wrapDegrees(heading - goes);
			double grip = !ground ? 0.02 : skims ? 0.07 : ice ? 0.05 : pulls && !smokes ? 0.09 : 0.42;
			angle = off * (1 - grip);
			way = Vec3.directionFromRotation(0, heading - (float) angle);
			if (ground && !smokes) speed *= 1 - 0.02 * (1 - Math.cos(Math.toRadians(angle))) - (pulls ? 0.018 : 0);
		}
		if (sinceDrift < 1000) sinceDrift++;

		look(driver, in);
		if (scraped > 0) scraped--;
		if (bumped > 0) bumped--;
		// Out of the water and up the bank, if it is not too high.
		Vec3 ahead = Vec3.directionFromRotation(0, heading);
		if (swims && gasDown && out == 0 && speed >= 0 && blocked(heading, ahead.scale(0.7)) && !blocked(heading, ahead.scale(0.7).add(0, 1.6, 0))) out = 12;
		if (!gasDown) out = 0;
		if (out > 0) speed = Math.max(speed, 0.22);
		travel(ground, swims, skims);
		setYRot(heading);
	}

	/** Steering into the corner opens the angle, against it closes it, and all the way over is the next drift. */
	private void slide(Input in, float key, boolean gasDown, boolean pulls, boolean ground, double part, Car car) {
		int side = angle == 0 ? (int) key : (int) Math.signum(angle);
		double goal = key == 0 ? side * 24 : key == side ? side * (gasDown ? 47 : 36) * Math.min(1.1, car.loose) : key * 30;
		if (pulls) goal *= 1.2;
		if (!gasDown) goal *= 0.55;
		double rate = (key == side ? 0.1 : key == 0 ? 0.07 : 0.115) * car.loose;
		if (ground) angle += (goal - angle) * rate;
		double open = Math.abs(angle);
		// The path bends towards where the nose looks, more with a wider angle.
		double bend = ground ? angle * (0.052 + 0.045 * (1 - part)) * car.turn * (key == side ? 1.12 : 0.9) : 0;
		float goes = (float) (Math.toDegrees(Math.atan2(-way.x, way.z)) + Math.clamp(bend, -5.5, 5.5));
		way = Vec3.directionFromRotation(0, goes);
		float before = heading;
		heading = goes + (float) angle;
		turning = Mth.wrapDegrees(heading - before);
		if (ground) speed *= 1 - 0.011 * Math.sin(Math.toRadians(open)) * (gasDown ? 1 : 2.4);
		if (ground && open > 12) {
			sliding++;
			points += (int) (open * speed * 0.55);
			nitro = Math.min(1, nitro + 0.0042 * Math.min(1, open / 35) * Math.min(1, speed));
		} else sliding = Math.max(1, sliding);
		idle = open < 9 && !pulls ? idle + 1 : 0;
		if (idle < 7 && speed > 0.3) return;
		sliding = 0;
		idle = 0;
		worth = points;
		sinceDrift = 0;
		Scooter.tell.accept("racer_drift", 0);
		if (points > 60) Scooter.tell.accept("racer_points", points);
	}

	/** The eyes follow the way, not the nose, so that the car can be seen going sideways. They may look around, and come back while driving. */
	private void look(Player driver, Input in) {
		float goes = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), nose = heading;
		if (speed < 0.05) goes = nose;
		float view = nose + Mth.wrapDegrees(goes - nose) * 0.72F, before = leans;
		if (tickCount - looked > 1) before = view;
		leans = view;
		looked = tickCount;
		float free = Mth.wrapDegrees(driver.getYRot() - before);
		boolean moved = Math.abs(Mth.wrapDegrees(driver.getYRot() - eyes)) > 0.5F;
		resting = moved ? 0 : resting + 1;
		if (resting > 12 && speed > 0.25) free *= 0.9F;
		eyes = driver.getYRot() + Mth.wrapDegrees(view + free - driver.getYRot());
		driver.setYRot(eyes);
	}
	private int looked = -10, resting;
	private float eyes;

	/** In small steps, because at this speed it would otherwise jump over things or get stuck on a hill. */
	private void travel(boolean ground, boolean swims, boolean skims) {
		double y = getDeltaMovement().y;
		if (out > 0) out--;
		y = out > 0 ? 0.2 : swims ? Math.min(y + 0.03, 0.08) : skims ? 0 : ground && y <= 0 ? -0.08 : (y - 0.075) * 0.985;
		// Nothing is there yet, so nothing can be driven on.
		if (!level().hasChunkAt(BlockPos.containing(position().add(way.scale(20 * Math.signum(speed)))))) speed *= 0.86;
		crush();
		int steps = Math.max(1, Mth.ceil(Math.abs(speed) / 0.55));
		Vec3 from = position();
		boolean stopped = false;
		for (int i = 0; i < steps && !stopped; i++) {
			if (speed != 0 && blocked(heading, way.scale(speed / steps))) {
				if (out > 0) {
					move(MoverType.SELF, new Vec3(0, y, 0));
					stopped = true;
					break;
				}
				if (!along()) {
					hit();
					stopped = true;
					break;
				}
			}
			Vec3 at = position(), v = way.scale(speed / steps).add(0, y / steps, 0);
			setDeltaMovement(v);
			move(MoverType.SELF, v);
			double wanted = Math.abs(speed) / steps, left = position().subtract(at).horizontalDistance();
			if (horizontalCollision && left < wanted * 0.7) {
				if (Math.abs(speed) > 0.32) hit();
				else speed = Math.signum(speed) * Math.min(Math.abs(speed), left * steps + 0.03);
				stopped = true;
			}
			if (onGround() && y < 0) y = -0.08;
		}
		Vec3 gone = position().subtract(from);
		if (skims) {
			double top = surface();
			if (top > getY()) setPos(getX(), Math.min(top, getY() + 0.3), getZ());
			y = Math.max(0, y);
		}
		// Down a gentle slope it stays on its wheels. Over the top of a hill with speed it flies.
		if (ground && !onGround() && !skims && !swims) {
			if (climbs > 0.24 && speed > 0.6) y = Math.min(0.62, climbs * 0.85);
			else if (speed < 1.7 || climbs < -0.1) {
				Vec3 at = position();
				move(MoverType.SELF, new Vec3(0, -1.05, 0));
				if (!onGround()) setPos(at);
				else y = -0.08;
				gone = position().subtract(from);
			}
		}
		climbs += (gone.y - climbs) * 0.4;
		boolean lands = onGround() && !ground;
		if (lands && fallDistance > 1.5) {
			sink = Math.max(sink - Math.min(0.32F, (float) fallDistance * 0.05F), -0.4F);
			Scooter.tell.accept("racer_land", (int) (fallDistance * 10));
		}
		setDeltaMovement(way.x * speed, onGround() ? Math.max(0, y) : y, way.z * speed);
		if ((ground || onGround()) && Math.abs(gone.y) > 0.15 && Math.abs(gone.y) < 2.4) sink = Math.clamp(sink - (float) gone.y, -1.3F, 1.3F);
		if (onGround() || skims) fallDistance = 0;
		else if (gone.y < 0) fallDistance -= gone.y;
	}

	private boolean along() {
		double fast = Math.abs(speed);
		for (int i = 0; i < 8; i++) {
			float side = (i % 2 == 0 ? 1 : -1) * (i / 2 + 1) * 8;
			float goes = (float) Math.toDegrees(Math.atan2(-way.x, way.z)) + side;
			Vec3 next = Vec3.directionFromRotation(0, goes);
			if (blocked(heading + side, next.scale(speed * 0.4))) continue;
			heading += side;
			way = next;
			if (fast > 0.35 && scraped == 0) {
				scraped = 9;
				Scooter.tell.accept("racer_scrape", (int) (fast * 100));
			}
			speed *= 0.93;
			return true;
		}
		return false;
	}

	private void hit() {
		double fast = Math.abs(speed);
		if (fast > 0.25 && bumped == 0) {
			bumped = 8;
			Scooter.tell.accept("racer_bump", (int) (fast * 100));
		}
		speed = fast < 0.1 ? 0 : -0.24 * speed;
		if (sliding > 0) Scooter.tell.accept("racer_drift", 0);
		sliding = 0;
		points = 0;
		turning = 0;
		angle = 0;
		way = Vec3.directionFromRotation(0, heading);
	}

	private boolean solid(Vec3 at, double wide, double low, double high) {
		return !level().noBlockCollision(this, new AABB(at.x - wide, at.y + low, at.z - wide, at.x + wide, at.y + high, at.z + wide));
	}

	/** The body is longer than the box the game knows: is there a wall in front of the end that goes first? A hill is none. */
	private boolean blocked(float yaw, Vec3 move) {
		Vec3 ahead = Vec3.directionFromRotation(0, yaw).scale(Math.signum(speed)), at = position().add(move);
		if (solid(at.add(ahead), 0.65, 1.15, 1.45)) return true;
		Vec3 end = at.add(ahead.scale(1.95));
		return solid(end, 0.45, 2.15, 2.4) || solid(end, 0.45, 1.15, 1.45) && !solid(at.add(ahead.scale(1.1)), 0.5, 0.1, 0.95);
	}

	/** Water or lava this far below the wheels. */
	private boolean over(double deep) {
		return level().getFluidState(BlockPos.containing(getX(), getY() - deep, getZ())).is(FluidTags.WATER) && level().getFluidState(BlockPos.containing(getX(), getY() + 0.6, getZ())).isEmpty();
	}

	private double surface() {
		BlockPos pos = blockPosition();
		for (int up = 2; up >= -1; up--) {
			var fluid = level().getFluidState(pos.above(up));
			if (fluid.is(FluidTags.WATER)) return pos.getY() + up + fluid.getHeight(level(), pos.above(up));
		}
		return getY();
	}

	// ------------------------------------------------------------------ what is in the way and does not stay there

	/** Leaves always, trees with enough speed. The driver sees them go at once, the server does the same right after. */
	private void crush() {
		if (Math.abs(speed) < 0.12) return;
		Set<BlockPos> gone = crushed(speed);
		if (gone.isEmpty()) return;
		boolean trunk = false;
		for (BlockPos pos : gone) {
			trunk |= level().getBlockState(pos).is(BlockTags.LOGS);
			level().setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
		}
		Scooter.tell.accept("racer_crush", (int) (speed * 100));
		if (trunk) speed *= boosted ? 0.95 : 0.84;
	}

	private Set<BlockPos> crushed(double speed) {
		Set<BlockPos> gone = new LinkedHashSet<>();
		Vec3 ahead = Vec3.directionFromRotation(0, level().isClientSide() ? heading : getYRot()).scale(Math.signum(speed)), side = new Vec3(ahead.z, 0, -ahead.x);
		Vec3 going = level().isClientSide() ? way.scale(Math.signum(speed)) : ahead;
		double far = 2.7 + Math.abs(speed) * (level().isClientSide() ? 1 : 1.6);
		for (double d = -0.5; d <= far; d += 0.6) {
			Vec3 middle = position().add(ahead.scale(Math.min(d, 2.7))).add(going.scale(Math.max(0, d - 2.7)));
			for (int s = -1; s <= 1; s++) for (int up = 0; up < 4; up++) {
				BlockPos pos = BlockPos.containing(middle.x + side.x * s * 0.95, middle.y + 0.1 + up, middle.z + side.z * s * 0.95);
				BlockState state = level().getBlockState(pos);
				if (state.isAir()) continue;
				if (state.is(BlockTags.LEAVES) || state.is(Blocks.BAMBOO) || state.is(Blocks.CACTUS) || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON) || state.is(Blocks.COBWEB)) gone.add(pos);
				else if (up < 3 && Math.abs(speed) > FELLS && state.is(BlockTags.LOGS) && !gone.contains(pos)) gone.addAll(tree(pos));
			}
		}
		return gone;
	}

	/** The trunk, if leaves grow on it that no player has put there. Houses stay where they are. */
	private Set<BlockPos> tree(BlockPos hit) {
		Set<BlockPos> trunk = new LinkedHashSet<>();
		List<BlockPos> open = new java.util.ArrayList<>(List.of(hit));
		boolean grown = false;
		for (int i = 0; i < open.size() && trunk.size() < 48; i++) {
			BlockPos pos = open.get(i);
			if (!trunk.add(pos)) continue;
			for (int x = -1; x <= 1; x++) for (int y = 0; y <= 1; y++) for (int z = -1; z <= 1; z++) {
				BlockPos next = pos.offset(x, y, z);
				if (Math.abs(next.getX() - hit.getX()) > 4 || Math.abs(next.getZ() - hit.getZ()) > 4) continue;
				BlockState state = level().getBlockState(next);
				if (state.is(BlockTags.LOGS)) {
					if (!trunk.contains(next)) open.add(next);
				} else if (state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT)) grown = true;
			}
		}
		return grown ? trunk : Set.of();
	}

	// ------------------------------------------------------------------ pictures

	/** Wheels, springs and engine. The same for everybody, out of what can be seen from outside. */
	private void animate() {
		Vec3 gone = position().subtract(last);
		double ahead = gone.dot(Vec3.directionFromRotation(0, getYRot()));
		paceBefore = pace;
		pace = steers() ? Math.abs(speed) : pace + (Math.min(4, gone.horizontalDistance()) - pace) * 0.4;
		sinkBefore = sink;
		if (Math.abs(sink *= 0.66F) < 0.004F) sink = 0;
		if (!level().isClientSide()) return;
		wheelsBefore = wheels;
		drivenBefore = driven;
		steerBefore = steer;
		tiltBefore = tilt;
		rollBefore = roll;
		squatBefore = squat;
		float turned = (float) (Math.clamp(ahead, -4, 4) / WHEEL * 57.3);
		wheels += turned;
		driven += burnout() ? 95 : turned * (drifts() ? 1.35F : 1);
		if (Math.abs(wheels) > 36000) {
			wheelsBefore -= Math.signum(wheels) * 36000;
			wheels -= Math.signum(wheels) * 36000;
		}
		if (Math.abs(driven) > 36000) {
			drivenBefore -= Math.signum(driven) * 36000;
			driven -= Math.signum(driven) * 36000;
		}
		float rate = Mth.wrapDegrees(getYRot() - yRotO);
		// In a slide the front wheels point to where it goes, not to where it looks.
		float slip = pace > 0.2 && gone.horizontalDistance() > 0.05 ? Math.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-gone.x, gone.z)) - getYRot()), -36, 36) : 0;
		steer += ((drifts() ? slip : Math.clamp(rate * 6.5F * (ahead < 0 ? -1 : 1), -32, 32)) - steer) * 0.35F;
		roll += (Math.clamp((drifts() ? -slip * 0.09F : rate * (float) pace * 0.8F), -5, 5) - roll) * 0.25F;
		// Nose up with the gas, nose down on the brakes
		squat += ((float) Math.clamp((pace - paceBefore) * -55 - (boosts() ? 1.6 : 0), -3.2, 3.6) - squat) * 0.22F;
		tilt += (slope(gone) - tilt) * 0.3F;
		engine();
	}

	/** Six or seven gears, each of them from the lower third up to the red line. */
	private void engine() {
		if (shifted > 0) shifted--;
		if (!runs()) {
			revs += (0 - revs) * 0.2F;
			gear = 0;
			gas = 0;
			return;
		}
		double part = pace / car().most, before = paceBefore / car().most;
		int gears = car().gears;
		double top = limit(gear, gears), low = gear == 0 ? 0 : limit(gear - 1, gears);
		if (part > top && gear < gears - 1) {
			gear++;
			shifted = 5;
		} else if (gear > 0 && part < low * 0.82) {
			gear--;
			shifted = -part < 0 && part > 0.1 ? 3 : 0;
		}
		float goal = burnout() ? 0.93F + 0.06F * Mth.sin(tickCount * 2.4F) : (float) Math.clamp(0.11 + 0.87 * part / limit(gear, gears), 0.11, 1.03);
		if (drifts()) goal = Math.max(goal, 0.8F + 0.12F * Mth.sin(tickCount * 0.5F));
		revs += (goal - revs) * (shifted > 0 ? 0.55F : 0.4F);
		gas += ((part > before - 0.0006 && part > 0.02 || burnout() || drifts() ? 1 : 0) - gas) * 0.3F;
	}

	private static double limit(int gear, int gears) {
		return Math.pow((gear + 1.0) / gears, 1.25) * (gear == gears - 1 ? 1.35 : 1);
	}

	private float slope(Vec3 gone) {
		if (!onGround() && Math.abs(gone.y) > 0.12) return (float) Math.clamp(gone.y * -26, -20, 24);
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(1.6);
		double front = floor(position().add(ahead)), back = floor(position().subtract(ahead));
		return (float) Math.toDegrees(Math.atan2(back - front, 3.2));
	}

	private double floor(Vec3 at) {
		for (double up = 1; up >= -1.1; up -= 0.5) {
			BlockPos pos = BlockPos.containing(at.x, getY() + up - 0.01, at.z);
			var shape = level().getBlockState(pos).getCollisionShape(level(), pos);
			if (!shape.isEmpty() && pos.getY() + shape.max(Direction.Axis.Y) <= getY() + 1.1) return pos.getY() + shape.max(Direction.Axis.Y);
		}
		return getY();
	}

	// ------------------------------------------------------------------ what the server makes of it

	/** What the driver has done. Everything that counts is looked at again. */
	void told(ServerPlayer driver, String what, int value) {
		if (burnt() || !(level() instanceof ServerLevel level)) return;
		switch (what) {
			case "drift" -> entityData.set(DRIFT, value != 0);
			case "brake" -> entityData.set(BRAKE, value != 0);
			case "spin" -> entityData.set(SPIN, value != 0);
			case "boost" -> {
				entityData.set(BOOST, value != 0);
				if (value != 0) Boeller.sound(this, "lockout:racer.nitro", 1.2F, 1);
			}
			case "launch" -> {
				Boeller.sound(this, "lockout:racer.launch", 1, 1);
				Vec3 back = point(0, 0.2, -1.6);
				level.sendParticles(ParticleTypes.CLOUD, back.x, back.y, back.z, 30, 0.8, 0.1, 0.8, 0.05);
			}
			case "crush" -> {
				double fast = Math.clamp(value / 100.0, -0.42, 3.1);
				if (fast > pace + 0.9) fast = pace + 0.9;
				boolean trunk = false;
				int loud = 0;
				for (BlockPos pos : crushed(fast)) {
					BlockState state = level.getBlockState(pos);
					boolean log = state.is(BlockTags.LOGS);
					trunk |= log;
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 7, 0.35, 0.35, 0.35, 0.12);
					if (log || random.nextInt(12) == 0) net.minecraft.world.level.block.Block.dropResources(state, level, pos);
					if (loud++ < 2) level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, pos, net.minecraft.world.level.block.Block.getId(state));
				}
				if (trunk) {
					Boeller.sound(this, "lockout:car.bump", 1, 0.8F);
					harm(0.02);
				}
			}
			case "land" -> {
				Boeller.sound(this, "lockout:car.bump", 0.9F, 0.7F);
				level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 24, 1.3, 0.05, 1.3, 0.05);
				if (value > 160) harm(0.08);
			}
			case "horn" -> {
				if (tickCount - horn < 9) return;
				horn = tickCount;
				Boeller.sound(this, "lockout:car.horn", 1.6F, 1.15F);
				Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90), ahead = Vec3.directionFromRotation(0, getYRot());
				for (var mob : Run.mobs(level, position(), 16)) {
					Vec3 to = mob.position().subtract(position());
					if (to.dot(ahead) <= 0 || mob instanceof net.minecraft.world.entity.monster.Enemy) continue;
					double left = to.dot(side) < 0 ? -1 : 1;
					mob.getNavigation().moveTo(mob.getX() + side.x * 5 * left, mob.getY(), mob.getZ() + side.z * 5 * left, 1.6);
				}
			}
			case "next" -> {
				if (tickCount - swapped < 12) return;
				swapped = tickCount;
				look(Car.values()[(car().ordinal() + 1) % Car.values().length], random.nextInt(12));
				entityData.set(HEALTH, Math.max(health(), 0.6F));
				Boeller.sound(this, "lockout:racer." + car().id + "_start", 1.4F, 1);
				level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.7, getZ(), 40, 1.2, 0.5, 1.2, 0.06);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.8, getZ(), 40, 1.3, 0.5, 1.3, 0.5);
			}
			case "scrape" -> {
				if (tickCount - scraped < 6) return;
				scraped = tickCount;
				Boeller.sound(this, "lockout:car.scrape", 0.9F, 0.9F + random.nextFloat() * 0.2F);
				harm(0.01);
			}
			case "bump" -> {
				double fast = Math.clamp(value / 100.0, 0, 2.6);
				if (tickCount - bumped < 6 || fast < 0.2) return;
				bumped = tickCount;
				Boeller.sound(this, fast > 0.7 ? "lockout:car.crash" : "lockout:car.bump", 1.2F, 0.9F + random.nextFloat() * 0.2F);
				Vec3 nose = point(0, 0.7, 2.5);
				level.sendParticles(ParticleTypes.CRIT, nose.x, nose.y, nose.z, (int) (25 * fast), 0.7, 0.4, 0.7, 0.3);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState()), nose.x, nose.y + 0.4, nose.z, (int) (30 * fast), 0.7, 0.3, 0.7, 0.1);
				harm(Math.max(0.03, (fast - 0.25) * 0.24));
				double hurts = (fast - 1) * 4;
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
		if (burnt() || !(level() instanceof ServerLevel level)) return;
		float now = Math.max(0, health() - (float) part);
		entityData.set(HEALTH, now < 0.03F ? 0 : now);
		if (health() <= 0) explode(level);
	}

	/** Looks terrible and hurts nobody. The event brings a new one. */
	private void explode(ServerLevel level) {
		List<Entity> inside = List.copyOf(getPassengers());
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		ejectPassengers();
		entityData.set(BURNT, true);
		Boeller.sound(this, "lockout:car.explode", 2, 1);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, getX(), getY() + 0.8, getZ(), 2, 0.6, 0.2, 0.6, 0);
		level.sendParticles(ParticleTypes.FLAME, true, true, getX(), getY() + 0.8, getZ(), 90, 1, 0.5, 1, 0.16);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, getX(), getY() + 1, getZ(), 60, 1, 0.6, 1, 0.05);
		for (Entity e : inside) if (e instanceof ServerPlayer p) {
			p.teleportTo(getX(), getY() + 1.3, getZ());
			Hardware.Work work = Hardware.work(p);
			if (work != null) work.throwOff(p, ahead.scale(0.5).add(0, 0.85, 0), 2);
		}
		setDeltaMovement(0, 0.5, 0);
	}

	private void serve(ServerLevel level) {
		if (getY() < level.getMinY() - 40) {
			discard();
			return;
		}
		if (burnt()) {
			if (++burning < 100) return;
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.7, getZ(), 50, 1.2, 0.5, 1.2, 0.05);
			discard();
			return;
		}
		drowned = isEyeInFluid(FluidTags.WATER) ? drowned + 1 : 0;
		if (drowned > 80 || isInLava()) harm(1);
		if (getControllingPassenger() != null && pace > 0.3 && position().distanceTo(last) < 8) ram(level);
	}

	/** Whoever stands in the way flies. */
	private void ram(ServerLevel level) {
		Vec3 ahead = position().subtract(last).multiply(1, 0, 1);
		if (ahead.lengthSqr() < 0.01) return;
		AABB box = AABB.ofSize(position().add(Vec3.directionFromRotation(0, getYRot()).scale(1.2)).add(0, 0.8, 0), 2.6, 1.6, 2.6).expandTowards(ahead);
		ahead = ahead.normalize();
		LivingEntity driver = getControllingPassenger();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof Player) && e.getVehicle() != this)) {
			if (e.hurtTime > 0 || Friends.is(e) || e instanceof net.minecraft.world.entity.decoration.ArmorStand) continue;
			e.hurtServer(level, driver instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().flyIntoWall(), (float) (4 + pace * 10));
			e.setDeltaMovement(ahead.x * pace * 1.5, 0.45 + pace * 0.18, ahead.z * pace * 1.5);
			e.needsSync = true;
			if (tickCount - rammed > 3) {
				rammed = tickCount;
				Boeller.sound(this, "lockout:car.bump", 0.8F, 1.2F);
				harm(0.008);
			}
		}
	}

	// ------------------------------------------------------------------ body

	/** Boxes cannot turn, so while it drives there is only the middle of it. */
	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		if (entityData == null) return super.makeBoundingBox(at);
		double sin = Math.abs(Mth.sin(getYRot() * Mth.DEG_TO_RAD)), cos = Math.abs(Mth.cos(getYRot() * Mth.DEG_TO_RAD)), slim = 0.5 - 0.2 * sin * cos;
		boolean moves = moves();
		double x = moves ? 0.85 : (sin * LONG + cos * WIDE) * slim, z = moves ? 0.85 : (cos * LONG + sin * WIDE) * slim;
		return new AABB(at.x - x, at.y, at.z - z, at.x + x, at.y + 1.35, at.z + z);
	}

	private boolean moves() {
		return getControllingPassenger() != null || pace > 0.1 || !onGround();
	}

	@Override
	public float getPickRadius() {
		return moves() ? 0.9F : 0;
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return !isRemoved() && !isPassengerOfSameVehicle(other) && !moves() && !(other instanceof Racer);
	}

	/** Two of them drive through each other rather than getting stuck. */
	@Override
	public boolean canCollideWith(Entity other) {
		return !(other instanceof Racer) && other.canBeCollidedWith(this) && !isPassengerOfSameVehicle(other);
	}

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
		return 0.075;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	@Override
	public boolean causeFallDamage(double distance, float factor, DamageSource source) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean passengers) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved() && !burnt();
	}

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
	protected void readAdditionalSaveData(ValueInput in) {
		look(Car.values()[Math.clamp(in.getIntOr("car", 0), 0, Car.values().length - 1)], in.getIntOr("colour", 0));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putInt("car", car().ordinal());
		out.putInt("colour", entityData.get(COLOUR));
	}
}
