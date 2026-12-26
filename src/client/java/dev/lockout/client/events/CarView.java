package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Corsa;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The car on this screen: noise, smoke, tyre marks, camera, keys and the display. How it looks is up to CorsaRenderer. */
public final class CarView {
	/** The steering wheel in pixels: x to the left, y up from the ground, z forward, and half of its width. */
	private static final float WHEEL_X = 6.5F, WHEEL_Y = 15.4F, WHEEL_Z = 7.6F, WIDE = 3.4F;
	private static final RandomSource RANDOM = RandomSource.create();
	private static final RenderStateDataKey<Float> DRIVES = RenderStateDataKey.create(() -> "lockout:car");
	/** Where the back wheels were one tick ago, while they slid. */
	private static final Map<Integer, Vec3[]> SLID = new HashMap<>();
	private static float zoomed;
	private static double far = -1;

	private CarView() {
	}

	static void init() {
	}

	static void clear() {
		SLID.clear();
		zoomed = 0;
	}

	static Corsa own() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player.getVehicle() instanceof Corsa c ? c : null;
	}

	private static Corsa driven() {
		Corsa c = own();
		return c != null && c.getFirstPassenger() == Minecraft.getInstance().player ? c : null;
	}

	/** Whoever drives has no hand left. */
	static boolean hands() {
		return driven() != null;
	}

	/** Where a hand belongs on the wheel. Side 1 is left. */
	public static Vector3f grip(int side, float steer) {
		float turn = steer * 1.7F * Mth.DEG_TO_RAD;
		return new Vector3f(WHEEL_X + side * WIDE * Mth.cos(turn), WHEEL_Y - side * WIDE * Mth.sin(turn), WHEEL_Z);
	}

	// ------------------------------------------------------------------ the people in it

	static void extract(Player player, AvatarRenderState body) {
		if (!(player.getVehicle() instanceof Corsa c)) {
			body.setData(DRIVES, null);
			return;
		}
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), yaw = Mth.rotLerp(partial, c.yRotO, c.getYRot()), head = Mth.rotLerp(partial, player.yHeadRotO, player.getYHeadRot());
		body.bodyRot = yaw;
		body.yRot = Math.clamp(Mth.wrapDegrees(head - yaw), -95, 95);
		boolean drives = c.getFirstPassenger() == player;
		body.setData(DRIVES, drives ? Mth.lerp(partial, c.steerBefore, c.steer) : null);
		if (drives) HardwareView.empty(body);
	}

	static void model(PlayerModel player, AvatarRenderState body) {
		Float steer = body.getData(DRIVES);
		if (steer == null) return;
		for (int side = -1; side <= 1; side += 2) {
			Vector3f to = grip(side, steer);
			// From the car to the model of the one who sits in it.
			HardwareView.reach(player, side > 0, new Vector3f((to.x - WHEEL_X) / 0.9375F, 24 - (to.y + 5.4F) / 0.9375F, -(to.z + 0.8F) / 0.9375F));
		}
	}

	// ------------------------------------------------------------------ camera

	static float zoom() {
		return 1 + zoomed;
	}

	static void frame(float seconds) {
		Corsa c = own();
		float wide = c == null ? 0 : (float) Math.min(1.3, c.pace) * (EventView.calm() ? 0.03F : 0.12F);
		zoomed += (wide - zoomed) * (1 - (float) Math.exp(-seconds * 5));
	}

	static Vec3 offset(LocalPlayer player) {
		Corsa c = own();
		if (c == null || !Minecraft.getInstance().options.getCameraType().isFirstPerson() || EventView.calm()) return Vec3.ZERO;
		float time = c.tickCount + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		return new Vec3(0, (c.onGround() ? Mth.sin(time * 3.1F) * c.pace * 0.008 * (2 - c.health()) : 0) + (c.runs() ? Mth.sin(time * 2.6F) * 0.002 : 0), 0);
	}

	/** From behind there has to be room for a whole car. */
	private static void distance(LocalPlayer player) {
		var attribute = player.getAttribute(Attributes.CAMERA_DISTANCE);
		if (attribute == null) return;
		if (own() != null) {
			if (far < 0) far = attribute.getBaseValue();
			attribute.setBaseValue(7.5);
		} else if (far >= 0) {
			attribute.setBaseValue(far);
			far = -1;
		}
	}

	// ------------------------------------------------------------------ keys

	/** Before the game sees them. */
	public static void keys(Minecraft client) {
		if (driven() == null) return;
		while (Keys.SKILL.consumeClick()) ClientMatch.send("event", "car_horn", 0);
	}

	static void hints(List<EventKeys.Hint> list) {
		if (driven() == null) return;
		list.add(new EventKeys.Hint(Keys.SKILL, "car_horn"));
		list.add(new EventKeys.Hint(Minecraft.getInstance().options.keyJump, "car_drift"));
		list.add(new EventKeys.Hint(Minecraft.getInstance().options.keyShift, "get_off"));
	}

	/** Speed and what is left of the car. @param y lower edge @return how much room it takes */
	static float display(Draw d, float x, float y) {
		Corsa c = own();
		if (c == null) return 0;
		float w = 92, top = y - 34, health = c.health();
		int color = health > 0.6F ? 0xFF5CE58B : health > 0.3F ? 0xFFFFC23D : 0xFFFF4B3D;
		d.rect(x, top, w, 34, Style.PANEL);
		d.rect(x, top, w, 1.5F, c.drifts() ? 0xFFFF9330 : color);
		Component speed = Component.literal(Integer.toString((int) Math.round(c.pace * 72)));
		d.text(speed, x + 6, top + 6, 1.7F, Style.WARM);
		d.text(Component.literal("km/h"), x + 9 + d.font.width(speed) * 1.7F, top + 12, 0.75F, Style.MUTED);
		d.rect(x + 6, top + 23, w - 12, 6, 0xFF0F1013);
		d.rect(x + 7, top + 24, (w - 14) * health, 4, color);
		return 36;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		LocalPlayer own = Minecraft.getInstance().player;
		distance(own);
		SLID.keySet().removeIf(id -> level.getEntity(id) == null);
		for (Corsa c : level.getEntitiesOfClass(Corsa.class, own.getBoundingBox().inflate(100), c -> c.free())) one(level, c);
	}

	private static Vec3 at(Corsa c, double side, double up, double ahead) {
		return c.position().add(Vec3.directionFromRotation(0, c.getYRot()).scale(ahead)).add(Vec3.directionFromRotation(0, c.getYRot() + 90).scale(side)).add(0, up, 0);
	}

	private static void one(ClientLevel level, Corsa c) {
		float hurt = 1 - c.health();
		if (c.runs()) {
			var loop = HardwareView.loop(c, "car.motor", 0.35F + (float) Math.min(1, c.pace) * 0.5F, c::runs);
			// Four gears: the engine gets higher until the next one comes.
			double gear = c.pace / 0.33, in = gear - Math.min(3, Math.floor(gear));
			if (loop != null) loop.tone = (float) (0.72 + (gear < 1 ? 0.75 * in : 0.3 + 0.45 * Math.min(1.2, in)) + (c.drifts() ? 0.2 : 0) - (hurt > 0.5 ? 0.1 * Math.abs(Mth.sin(c.tickCount * 0.35F)) : 0));
			if (c.tickCount % (hurt > 0.5F ? 2 : 5) == 0) {
				Vec3 pipe = at(c, -0.7, 0.25, -2.35);
				level.addParticle(hurt > 0.5F ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, pipe.x, pipe.y, pipe.z, 0, 0.01, 0);
			}
		}
		boolean ground = c.onGround() || !level.getBlockState(BlockPos.containing(c.getX(), c.getY() - 0.2, c.getZ())).isAir();
		boolean slides = ground && c.pace > 0.15 && (c.drifts() || c.brakes() && c.pace > 0.35);
		if (slides) {
			var loop = HardwareView.loop(c, "skid", 0.75F, () -> c.pace > 0.15 && (c.drifts() || c.brakes() && c.pace > 0.35));
			if (loop != null) loop.tone = 0.72F + (float) c.pace * 0.18F;
			Vec3[] now = {at(c, -0.8, 0, -1.2), at(c, 0.8, 0, -1.2)}, before = SLID.get(c.getId());
			Vec3 side = Vec3.directionFromRotation(0, c.getYRot() + 90).scale(0.12);
			BlockState under = level.getBlockState(BlockPos.containing(c.getX(), c.getY() - 0.2, c.getZ()));
			for (int i = 0; i < 2; i++) {
				if (before != null && before[i].distanceToSqr(now[i]) < 6) ScooterView.skid(before[i], now[i], side);
				Trip.puff(now[i].add(0, 0.25, 0), new Vec3(RANDOM.nextGaussian() * 0.02, 0.02 + RANDOM.nextFloat() * 0.02, RANDOM.nextGaussian() * 0.02), 0xFFDCDCDC, 0.9F + RANDOM.nextFloat() * 0.8F, 26 + RANDOM.nextInt(18), 0.35F);
				if (!under.isAir()) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), now[i].x, now[i].y + 0.1, now[i].z, 0, 1, 0);
			}
			SLID.put(c.getId(), now);
		} else SLID.remove(c.getId());
		// First steam, then smoke, and in the end it burns.
		Vec3 hood = at(c, RANDOM.nextGaussian() * 0.4, 1, 1.2 + RANDOM.nextFloat() * 0.7);
		if (c.burnt()) {
			if (c.tickCount % 6 == 0) Trip.puff(at(c, RANDOM.nextGaussian() * 0.3, 1.5, 0.8), new Vec3(0.015, 0.07, 0), 0xFF3A3A3D, 0.9F, 46, 0.4F);
			if (c.tickCount % 4 == 0) level.addParticle(ParticleTypes.FLAME, hood.x, hood.y - 0.2, hood.z, 0, 0.03, 0);
		} else if (hurt > 0.35F && c.tickCount % (c.total() ? 2 : hurt > 0.65F ? 3 : 7) == 0) {
			int grey = c.total() ? 0xFF36363A : hurt > 0.65F ? 0xFF77777C : 0xFFE8E8EC;
			Trip.puff(hood, new Vec3(0, 0.05 + RANDOM.nextFloat() * 0.03, 0), grey, 0.7F + hurt * 0.8F, 34 + RANDOM.nextInt(20), 0.3F + hurt * 0.35F);
			if (c.total()) level.addParticle(ParticleTypes.FLAME, hood.x, hood.y - 0.1, hood.z, 0, 0.03, 0);
		}
		if ((c.burnt() || c.total()) && c.tickCount % 24 == 0) level.playLocalSound(c, net.minecraft.sounds.SoundEvents.CAMPFIRE_CRACKLE, net.minecraft.sounds.SoundSource.PLAYERS, 1.2F, 0.8F);
	}
}
