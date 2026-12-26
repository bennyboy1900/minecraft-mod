package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.RacerModel;
import dev.lockout.client.render.RacerRenderer;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Racer;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The sports cars on this screen: engine, tyres, smoke, camera, keys and the display. How they look is up to RacerRenderer. */
public final class RacerView {
	/** How far the steering wheel leans back, and half of its width in the model. */
	public static final float RAKE = 20, WIDE = 0.19F;

	/** What is remembered about a car from one tick to the next. */
	private static final class Memory {
		Vec3[] wheels;
		float fire, fireBefore, gas;
		int shifted;
		boolean boosts;
		Racer.Car car;
	}

	/** One who sits in it. Steer is null for the passenger. */
	private record Seat(Racer.Car car, Float steer) {
	}

	private static final RandomSource RANDOM = RandomSource.create();
	private static final RenderStateDataKey<Seat> SEAT = RenderStateDataKey.create(() -> "lockout:racer");
	private static final Map<Integer, Memory> MEMORY = new HashMap<>();
	/** The view from before getting in. */
	private static CameraType view;
	private static boolean rode;
	private static double high = Double.NaN, distance = 6;
	private static float zoomed, lean, opened;
	private static Racer.Car named;
	private static int namedFor;

	private RacerView() {
	}

	static void init() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Racer.TYPE, RacerRenderer::new);
	}

	static void clear() {
		MEMORY.clear();
		zoomed = lean = 0;
		high = Double.NaN;
	}

	static Racer own() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player.getVehicle() instanceof Racer r ? r : null;
	}

	private static Racer driven() {
		Racer r = own();
		return r != null && r.getFirstPassenger() == Minecraft.getInstance().player ? r : null;
	}

	static boolean hands() {
		return driven() != null;
	}

	public static boolean inside() {
		return Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	/** How much fire comes out of the exhaust at the moment. */
	public static float fire(Racer car, float partial) {
		Memory m = MEMORY.get(car.getId());
		return m == null ? 0 : Mth.lerp(partial, m.fireBefore, m.fire);
	}

	/** Where a hand belongs on the wheel, in pixels of the car. Side 1 is left. */
	public static Vector3f grip(Racer.Car car, int side, float steer) {
		float[] w = RacerModel.of(car).plan.wheel();
		return new Vector3f(side * WIDE, 0.03F, 0).rotateZ(Math.clamp(steer * 2.6F, -45, 45) * Mth.DEG_TO_RAD).rotateX(RAKE * Mth.DEG_TO_RAD).add(w[0], w[1], w[2] - 0.03F).mul(16);
	}

	// ------------------------------------------------------------------ the people in it

	static void extract(Player player, AvatarRenderState body) {
		if (!(player.getVehicle() instanceof Racer r)) {
			body.setData(SEAT, null);
			return;
		}
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), yaw = Mth.rotLerp(partial, r.yRotO, r.getYRot()), head = Mth.rotLerp(partial, player.yHeadRotO, player.getYHeadRot());
		body.bodyRot = yaw;
		body.yRot = Math.clamp(Mth.wrapDegrees(head - yaw), -85, 85);
		boolean drives = r.getFirstPassenger() == player;
		body.setData(SEAT, new Seat(r.car(), drives ? Mth.lerp(partial, r.steerBefore, r.steer) : null));
		if (drives) HardwareView.empty(body);
	}

	static void pose(LivingEntityRenderState state, PoseStack pose) {
		if (state.getData(SEAT) != null) pose.scale(Racer.PEOPLE, Racer.PEOPLE, Racer.PEOPLE);
	}

	static void model(PlayerModel player, AvatarRenderState body) {
		Seat seat = body.getData(SEAT);
		if (seat == null || seat.steer == null) return;
		float unit = 0.9375F * Racer.PEOPLE;
		for (int side = -1; side <= 1; side += 2) {
			Vector3f to = grip(seat.car, side, seat.steer);
			HardwareView.reach(player, side > 0, new Vector3f((to.x - (float) seat.car.side * 16) / unit, 24 - (to.y - (float) (seat.car.roof - 1.73) * 16) / unit, -(to.z - (float) seat.car.ahead * 16) / unit));
		}
	}

	// ------------------------------------------------------------------ camera

	static float zoom() {
		return 1 + zoomed;
	}

	static float roll() {
		return lean;
	}

	static void frame(float seconds) {
		Racer r = own();
		boolean calm = EventView.calm();
		float wide = r == null || !inside() ? 0 : (float) Math.min(1.5, r.pace / r.car().most) * (calm ? 0.03F : 0.17F) + (r.boosts() && !calm ? 0.08F : 0);
		zoomed += (wide - zoomed) * (1 - (float) Math.exp(-seconds * 5));
		float side = r == null || calm ? 0 : r.roll * (inside() ? 0.5F : -0.7F);
		lean += (side - lean) * (1 - (float) Math.exp(-seconds * 6));
	}

	/** In the seat the eyes are lower than the game thinks, because everybody in it is smaller. */
	static Vec3 offset() {
		Racer r = own();
		if (r == null || !inside()) return Vec3.ZERO;
		float time = r.tickCount + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		return new Vec3(0, -0.11 + (EventView.calm() ? 0 : (r.onGround() ? Mth.sin(time * 3.1F) * r.pace * 0.005 : 0) + (r.burnout() ? Mth.sin(time * 5) * 0.012 : 0)), 0);
	}

	/** Behind the car, a bit further away with every km/h. Steps in the ground do not shake it. */
	static CameraRig.Shot shot(LocalPlayer player, float seconds, float partial) {
		Racer r = own();
		if (r == null || Minecraft.getInstance().options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
			high = Double.NaN;
			return null;
		}
		Vec3 car = r.getPosition(partial);
		double y = car.y + Mth.lerp(partial, r.sinkBefore, r.sink);
		high = Double.isNaN(high) || Math.abs(high - y) > 6 ? y : high + (y - high) * (1 - Math.exp(-seconds * 9));
		boolean calm = EventView.calm();
		double part = Math.min(1.35, r.pace / r.car().most);
		distance += (6.1 + part * (calm ? 0.4 : 1.1) + (r.boosts() && !calm ? 0.9 : 0) - distance) * (1 - Math.exp(-seconds * 3.5));
		opened += ((float) part * (calm ? 4 : 17) + (r.boosts() && !calm ? 9 : 0) - opened) * (1 - (float) Math.exp(-seconds * 4));
		float yaw = player.getViewYRot(partial), pitch = player.getViewXRot(partial);
		Vec3 look = Vec3.directionFromRotation(pitch, yaw), from = new Vec3(car.x, high + 1.45, car.z);
		double free = distance;
		for (double d = 0.8; d < distance + 0.3; d += 0.2) {
			BlockPos pos = BlockPos.containing(from.subtract(look.scale(d)));
			BlockState state = player.level().getBlockState(pos);
			if (state.is(BlockTags.LEAVES) || state.getCollisionShape(player.level(), pos).isEmpty()) continue;
			free = Math.max(0.6, d - 0.35);
			break;
		}
		return new CameraRig.Shot(from.subtract(look.scale(free)), yaw, pitch, Math.min(112, Minecraft.getInstance().options.fov().get() + opened));
	}

	/** Such a car wants to be seen. Whoever changes the view while driving keeps it. */
	private static void view() {
		var options = Minecraft.getInstance().options;
		boolean rides = own() != null;
		if (rides && !rode) {
			view = options.getCameraType();
			if (view.isFirstPerson()) options.setCameraType(CameraType.THIRD_PERSON_BACK);
		} else if (!rides && rode && view != null) {
			if (view.isFirstPerson()) options.setCameraType(view);
			view = null;
		}
		rode = rides;
	}

	// ------------------------------------------------------------------ keys

	/** Before the game sees them. */
	public static void keys(Minecraft client) {
		Racer r = driven();
		if (r == null) return;
		r.wants = Keys.SKILL.isDown() && client.gui.screen() == null;
		while (Keys.SKILL.consumeClick()) {
		}
		while (Keys.ABILITY_2.consumeClick()) ClientMatch.send("event", "racer_horn", 0);
		while (client.options.keySwapOffhand.consumeClick()) ClientMatch.send("event", "racer_next", 0);
	}

	static void hints(List<EventKeys.Hint> list) {
		if (driven() == null) return;
		var options = Minecraft.getInstance().options;
		list.add(new EventKeys.Hint(options.keyJump, "racer_drift"));
		list.add(new EventKeys.Hint(EventKeys.both(options.keyUp, EventKeys.name(options.keyJump)), "racer_launch"));
		list.add(new EventKeys.Hint(Keys.SKILL, "racer_nitro"));
		list.add(new EventKeys.Hint(options.keySwapOffhand, "racer_next"));
		list.add(new EventKeys.Hint(Keys.ABILITY_2, "car_horn"));
	}

	// ------------------------------------------------------------------ display

	/** Revs, gear, speed and nitro at the bottom right, the drift in the middle. */
	static void draw(Draw d) {
		Racer r = own();
		if (r == null) return;
		float w = 122, h = 54, x = d.width() - w - 6, y = d.height() - h - (x < d.width() / 2F + 95 ? 28 : 6);
		d.rect(x, y, w, h, Style.PANEL);
		int parts = 22, lit = Math.round(r.revs * parts);
		boolean blinks = r.revs > 0.94F && r.tickCount % 4 < 2;
		for (int i = 0; i < parts; i++) {
			int colour = i < parts * 0.6 ? 0xFF46E08A : i < parts * 0.84 ? 0xFFFFC23D : 0xFFFF3D35;
			float tall = 5 + i * 0.32F;
			d.rect(x + 6 + i * 5, y + 17 - tall, 4, tall, i < lit ? blinks ? 0xFFFFFFFF : colour : 0xFF24262C);
		}
		Component gear = Component.literal(r.burnt() ? "-" : Integer.toString(r.gear + 1)), speed = Component.literal(Integer.toString(r.kmh())), unit = Component.literal("km/h");
		d.text(gear, x + 7, y + 21, 2.4F, r.shifted > 0 ? 0xFFFFC23D : Style.MUTED);
		d.right(speed, x + w - 27, y + 21, 2.4F, Style.WARM);
		d.text(unit, x + w - 24, y + 31, 0.8F, Style.MUTED);
		if (driven() != null) {
			float full = (float) r.nitro;
			d.rect(x + 6, y + 42, w - 12, 4, 0xFF14161B);
			d.rect(x + 6, y + 42, (w - 12) * full, 4, r.boosts() ? 0xFFBFE4FF : full > 0.25F ? 0xFF3FA0FF : 0xFF2A5B8C);
		}
		float health = r.health();
		d.rect(x + 6, y + 48, w - 12, 2, 0xFF14161B);
		d.rect(x + 6, y + 48, (w - 12) * health, 2, health > 0.6F ? 0xFF5CE58B : health > 0.3F ? 0xFFFFC23D : 0xFFFF4B3D);

		float middle = d.width() / 2F, line = d.height() * 0.37F;
		if (r.drifts() && r.points > 40) {
			float big = 1.5F + Math.min(0.9F, r.points / 2200F);
			int colour = r.points > 1500 ? 0xFFFF5AD0 : r.points > 700 ? 0xFFFF8A2A : 0xFFFFE08A;
			d.centeredShadowed(Component.translatable("lockout.racer.drift", r.points), middle, line, big, colour);
			d.centeredShadowed(Component.literal(Math.round(Math.abs(r.slip())) + "°"), middle, line + 9 * big, 0.9F, Style.WARM);
		} else if (r.worth > 60 && r.sinceDrift < 34) {
			float rises = r.sinceDrift * 0.4F;
			d.centeredShadowed(Component.literal("+" + r.worth), middle, line - rises, 1.9F, Style.alpha(0xFF9BFF8A, Math.clamp((34 - r.sinceDrift) / 12F, 0.05F, 1)));
		}
		if (namedFor > 0) d.centeredShadowed(Component.translatable("lockout.racer." + r.car().id), middle, d.height() * 0.13F, 1.25F, Style.alpha(0xFFFFFFFF, Math.clamp(namedFor / 12F, 0.05F, 1)));
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		view();
		LocalPlayer own = Minecraft.getInstance().player;
		MEMORY.keySet().removeIf(id -> level.getEntity(id) == null);
		for (Racer r : level.getEntitiesOfClass(Racer.class, own.getBoundingBox().inflate(140), r -> true)) one(level, r, MEMORY.computeIfAbsent(r.getId(), id -> new Memory()));
		Racer mine = own();
		if (mine == null) {
			named = null;
			namedFor = 0;
			return;
		}
		if (namedFor > 0) namedFor--;
		if (named != mine.car()) {
			named = mine.car();
			namedFor = 60;
		}
		if (mine.boosts()) EventCamera.shake(0.16F);
		else if (mine.burnout()) EventCamera.shake(0.12F);
	}

	private static boolean turbo(Racer.Car car) {
		return car == Racer.Car.F40 || car == Racer.Car.SKYLINE || car == Racer.Car.CHIRON;
	}

	private static float hill(float x, float from, float to, float soft) {
		return Math.clamp(Math.min((x - from) / soft, (to - x) / soft), 0, 1);
	}

	private static void one(ClientLevel level, Racer r, Memory m) {
		m.fireBefore = m.fire;
		m.fire *= 0.6F;
		if (m.fire < 0.05F) m.fire = 0;
		if (r.runs()) engine(r, m);
		m.car = r.car();
		boolean ground = r.onGround() || !level.getBlockState(BlockPos.containing(r.getX(), r.getY() - 0.2, r.getZ())).isAir();
		boolean wet = r.isInWater() || !level.getFluidState(BlockPos.containing(r.getX(), r.getY() - 0.3, r.getZ())).isEmpty();
		if (wet && r.pace > 0.6) spray(level, r);
		tyres(level, r, m, ground && !wet);
		float hurt = 1 - r.health();
		Vec3 hood = r.point(RANDOM.nextGaussian() * 0.4, 0.9, (r.car() == Racer.Car.SKYLINE ? 1.6 : -1.7) + RANDOM.nextFloat() * 0.5);
		if (r.burnt()) {
			if (r.tickCount % 2 == 0) Trip.puff(hood.add(0, 0.4, 0), new Vec3(0.015, 0.09, 0), 0xFF2A2A2D, 1.4F, 50, 0.5F);
			for (int i = 0; i < 2; i++) level.addParticle(ParticleTypes.FLAME, hood.x + RANDOM.nextGaussian() * 0.5, hood.y - 0.3, hood.z + RANDOM.nextGaussian() * 0.5, 0, 0.05, 0);
		} else if (hurt > 0.45F && r.tickCount % (hurt > 0.75F ? 2 : 5) == 0) Trip.puff(hood, new Vec3(0, 0.05 + RANDOM.nextFloat() * 0.03, 0), hurt > 0.75F ? 0xFF4A4A4E : 0xFFD0D0D4, 0.7F + hurt * 0.7F, 32, 0.3F + hurt * 0.3F);
	}

	/** Three recordings of every engine, one for low, middle and high revs. They fade into each other while their pitch follows the revs. */
	private static void engine(Racer r, Memory m) {
		Racer.Car car = r.car();
		String id = "racer." + car.id;
		java.util.function.BooleanSupplier on = () -> r.runs() && r.car() == car;
		float x = Math.max(0.1F, r.revs), loud = 0.5F + 0.5F * r.gas;
		float[] share = {hill(x, -1, 0.42F, 0.16F), hill(x, 0.26F, 0.78F, 0.16F), hill(x, 0.62F, 9, 0.16F)}, middle = {0.24F, 0.52F, 0.86F};
		for (int i = 0; i < 3; i++) {
			var loop = HardwareView.loop(r, id + "_" + i, Math.max(0.001F, share[i] * loud * (0.75F + 0.25F * x)), on);
			if (loop != null) loop.tone = Math.clamp(x / middle[i], 0.5F, 2);
		}
		if (turbo(car)) {
			var whistle = HardwareView.loop(r, "racer.turbo", 0.001F + 0.3F * r.gas * Math.max(0, x - 0.35F), on);
			if (whistle != null) whistle.tone = 0.6F + 0.8F * x;
		}
		if (r == own()) {
			float part = (float) Math.min(1.4, r.pace / car.most);
			var wind = HardwareView.loop(r, "racer.wind", 0.001F + part * part * 0.4F, on);
			if (wind != null) wind.tone = 0.7F + 0.5F * part;
		}
		if (r.boosts()) HardwareView.loop(r, "racer.jet", 0.8F, r::boosts);
		// A new gear: a crack out of the exhaust, and air out of the turbo.
		boolean shifts = r.shifted > m.shifted && r.gear > 0, lifts = m.gas > 0.7F && r.gas < m.gas - 0.15F && x > 0.45F;
		if (shifts && r.gas > 0.4F) {
			HardwareView.play(r, "racer.shift", 0.55F, 0.92F + RANDOM.nextFloat() * 0.16F);
			m.fire = 0.75F;
			if (r == own()) EventCamera.shake(0.14F);
		}
		if (lifts) {
			HardwareView.play(r, "racer.crackle", 0.8F, 0.9F + RANDOM.nextFloat() * 0.2F);
			m.fire = 1.2F;
		}
		if (turbo(car) && (lifts || shifts && r.gas > 0.6F)) HardwareView.play(r, "racer.blowoff", 0.6F, 0.95F + RANDOM.nextFloat() * 0.1F);
		m.shifted = r.shifted;
		m.gas = r.gas;
		if (r.boosts() && !m.boosts && r == own()) EventCamera.shake(0.5F);
		m.boosts = r.boosts();
	}

	/** Marks on the road and a lot of smoke. */
	private static void tyres(ClientLevel level, Racer r, Memory m, boolean ground) {
		boolean spins = r.burnout(), slides = ground && (spins || r.pace > 0.25 && r.drifts() || r.brakes() && r.pace > 0.6);
		if (!slides) {
			m.wheels = null;
			return;
		}
		var loop = HardwareView.loop(r, "racer.skid", r.drifts() || spins ? 0.8F : 0.55F, () -> !r.burnt() && (r.burnout() || r.pace > 0.25 && r.drifts() || r.brakes() && r.pace > 0.6));
		if (loop != null) loop.tone = spins ? 1.12F : 0.82F + (float) Math.min(1.5, r.pace / r.car().most) * 0.28F;
		RacerModel.Plan plan = RacerModel.of(r.car()).plan;
		Vec3[] now = {r.point(plan.track()[1], 0, plan.axles()[1]), r.point(-plan.track()[1], 0, plan.axles()[1])};
		Vec3 side = Vec3.directionFromRotation(0, r.getYRot() + 90).scale(0.15);
		BlockState under = level.getBlockState(BlockPos.containing(r.getX(), r.getY() - 0.2, r.getZ()));
		Vec3 back = Vec3.directionFromRotation(0, r.getYRot()).scale(spins ? -0.09 : -0.02);
		for (int i = 0; i < 2; i++) {
			if (m.wheels != null && m.wheels[i].distanceToSqr(now[i]) < 14) ScooterView.skid(m.wheels[i], now[i], side);
			// At this speed one cloud per tick would leave holes.
			int clouds = r.brakes() && !r.drifts() ? 1 : spins ? 3 : 4;
			for (int k = 0; k < clouds; k++) {
				Vec3 at = m.wheels == null || spins ? now[i] : m.wheels[i].lerp(now[i], (k + RANDOM.nextFloat()) / clouds);
				Trip.puff(at.add(RANDOM.nextGaussian() * 0.12, 0.25, RANDOM.nextGaussian() * 0.12), back.add(RANDOM.nextGaussian() * 0.025, 0.02 + RANDOM.nextFloat() * 0.03, RANDOM.nextGaussian() * 0.025), 0xFFE6E6E8, spins ? 1.1F + RANDOM.nextFloat() * 1.1F : 1.9F + RANDOM.nextFloat() * 1.7F, 30 + RANDOM.nextInt(24), spins ? 0.5F : 0.42F);
			}
			if (!under.isAir()) for (int k = 0; k < 2; k++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), now[i].x, now[i].y + 0.1, now[i].z, back.x * 20, 1.4, back.z * 20);
		}
		m.wheels = now;
	}

	private static void spray(ClientLevel level, Racer r) {
		for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 4; k++) {
			Vec3 at = r.point(s * 1.1, 0.15, 1.6 - k * 1.1), out = Vec3.directionFromRotation(0, r.getYRot() - 90 * s).scale(0.25);
			level.addParticle(ParticleTypes.SPLASH, at.x, at.y, at.z, out.x, 0.3, out.z);
			level.addParticle(ParticleTypes.CLOUD, at.x, at.y, at.z, out.x * 0.6, 0.12, out.z * 0.6);
		}
	}
}
