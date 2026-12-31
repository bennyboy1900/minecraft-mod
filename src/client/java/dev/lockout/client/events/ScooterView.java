package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Hardware;
import dev.lockout.events.Scooter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The e-scooter on this screen: the thing itself, the people on it, sparks, lights, noise, keys and the display. */
public final class ScooterView {
	/** Joints in pixels: x to the left, y up from the ground, z forward. */
	private static final Vector3f BAR = new Vector3f(0, 8, 12.4F), WHEEL = new Vector3f(0, 3.3F, 13.4F), REAR = new Vector3f(0, 3.3F, -12.6F), GRIP = new Vector3f(6.1F, 20.3F, 7.7F);
	/** The bar turns around the tube, and that leans back. */
	private static final Vector3f TUBE = new Vector3f(0, Mth.cos(12 * Mth.DEG_TO_RAD), -Mth.sin(12 * Mth.DEG_TO_RAD));
	/** White, blue, orange, pink: the longer the drift, the stronger the turbo. */
	private static final int[] SPARKS = {0xFFFFE9A0, 0xFFFFE9A0, 0xFF58C4FF, 0xFFFF9330, 0xFFFF5CEB};
	private static final float SMALL = 0.9375F;
	private static final RandomSource RANDOM = RandomSource.create();

	private record Ride(boolean drives, float lean, float nose, float steer, double place, double gap, boolean busy, float wobble) {
	}

	private static final class Spark {
		Vec3 at, before, motion;
		final int color, lives;
		int age;

		Spark(Vec3 at, Vec3 motion, int color) {
			this.at = before = at;
			this.motion = motion;
			this.color = color;
			lives = 5 + RANDOM.nextInt(9);
		}
	}

	private record Skid(Vec3 a, Vec3 b, Vec3 side, float born) {
	}

	/** What was seen of a scooter one tick ago. */
	private static final class Seen {
		int bell, turbo, drift, blink;
		float rung = -100;
		Vec3 wheel;
		/** How far it has turned since the blinker is on. */
		float turned;
	}

	private static final RenderStateDataKey<Ride> RIDE = RenderStateDataKey.create(() -> "lockout:scooter");
	private static final List<Spark> FLYING = new ArrayList<>();
	private static final List<Skid> SKIDS = new ArrayList<>();
	private static final Map<Integer, Seen> SEEN = new HashMap<>();
	private static float zoomed, rolled;

	private ScooterView() {
	}

	static void init() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Scooter.TYPE, Renderer::new);
		Scooter.keys = p -> p instanceof LocalPlayer own && Minecraft.getInstance().gui.screen() == null ? own.input.keyPresses : Input.EMPTY;
		Scooter.tell = (what, value) -> ClientMatch.send("event", what, value);
		Scooter.rocket = p -> HardwareView.uses(p, Hardware.EXTINGUISHER) && p.getTicksUsingItem() > 3;
	}

	static void clear() {
		FLYING.clear();
		SKIDS.clear();
		SEEN.clear();
		zoomed = rolled = 0;
	}

	static void skid(Vec3 from, Vec3 to, Vec3 side) {
		if (SKIDS.size() < 520) SKIDS.add(new Skid(from, to, side, EventView.now()));
	}

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	private static Scooter own() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player.getVehicle() instanceof Scooter s ? s : null;
	}

	/** The scooter with the controls in these hands. */
	private static Scooter driven() {
		Scooter s = own();
		return s != null && s.getFirstPassenger() == Minecraft.getInstance().player ? s : null;
	}

	private static double place(Scooter s, net.minecraft.world.entity.Entity p) {
		return s.getPassengers().size() < 2 ? Scooter.ALONE : p == s.getFirstPassenger() ? Scooter.FRONT : Scooter.BACK;
	}

	// ------------------------------------------------------------------ the thing itself

	public static final class State extends EntityRenderState {
		float yaw, lean, steer, spin, sink, nose, battery, time, ring;
		int edition, blinks, drift;
		boolean brakes, ridden, dark;
		/** Only for the own eyes: arms on the bar, or on the friend in front. */
		AvatarRenderState arms;
		boolean drives;
		double place;
	}

	private static final class Renderer extends EntityRenderer<Scooter, State> {
		Renderer(EntityRendererProvider.Context context) {
			super(context);
			shadowRadius = 0.55F;
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		public void extractRenderState(Scooter s, State state, float partial) {
			super.extractRenderState(s, state, partial);
			state.yaw = Mth.rotLerp(partial, s.yRotO, s.getYRot());
			state.lean = Mth.lerp(partial, s.leanO, s.lean);
			state.steer = Mth.lerp(partial, s.steerO, s.steer);
			state.spin = Mth.lerp(partial, s.spinO, s.spin);
			state.sink = Mth.lerp(partial, s.sinkO, s.sink);
			state.nose = Mth.lerp(partial, s.noseO, s.nose);
			state.battery = battery(s);
			state.time = s.tickCount + partial;
			state.edition = s.edition();
			state.blinks = s.blinks();
			state.brakes = s.brakes();
			state.drift = s.drifting();
			state.ridden = s.isVehicle();
			state.dark = LightCoordsUtil.sky(state.lightCoords) < 8 || s.level().isDarkOutside();
			Seen seen = SEEN.get(s.getId());
			state.ring = seen == null ? 100 : s.tickCount + partial - seen.rung;
			state.arms = null;
			LocalPlayer own = Minecraft.getInstance().player;
			if (own != null && own.getVehicle() == s && Minecraft.getInstance().options.getCameraType().isFirstPerson() && !HardwareView.busy(own) && !own.isInvisible()) {
				state.arms = (AvatarRenderState) Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(own, partial);
				state.drives = s.getFirstPassenger() == own;
				state.place = place(s, own);
			}
		}

		@Override
		public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
			int light = s.lightCoords;
			pose.pushPose();
			pose.translate(0, s.sink, 0);
			pose.rotate(Axis.YP.rotationDegrees(-s.yaw));
			pose.rotate(Axis.ZP.rotationDegrees(s.lean));
			nose(pose, s.nose, REAR.y / 16, REAR.z / 16);
			HardwareView.part(pose, out, light, "scooter_frame", s.edition);
			wheel(pose, out, light, REAR, s);
			boolean tick = s.time % 14 < 7;
			boolean left = tick && (s.blinks & Scooter.LEFT) != 0, right = tick && (s.blinks & Scooter.RIGHT) != 0;
			if (left) Glows.dot(pose, out, new Vec3(3.1 / 16, 3.4 / 16, 7 / 16.0), 0.16F, 0xE0FF9A1E);
			if (right) Glows.dot(pose, out, new Vec3(-3.1 / 16, 3.4 / 16, 7 / 16.0), 0.16F, 0xE0FF9A1E);
			if (s.ridden) Glows.dot(pose, out, new Vec3(0, 6.9 / 16, -16.7 / 16), s.brakes ? 0.24F : 0.08F, s.brakes ? 0xFFFF2A1C : 0xA0FF3020);

			pose.pushPose();
			pose.translate(BAR.x / 16, BAR.y / 16, BAR.z / 16);
			pose.mulPose(new Matrix4f().rotate(-s.steer * Mth.DEG_TO_RAD, TUBE));
			HardwareView.part(pose, out, light, "scooter_front", s.edition);
			wheel(pose, out, light, new Vector3f(WHEEL).sub(BAR), s);
			if (left) Glows.dot(pose, out, at(8.7F, 20, 7.7F), 0.17F, 0xE0FF9A1E);
			if (right) Glows.dot(pose, out, at(-8.7F, 20, 7.7F), 0.17F, 0xE0FF9A1E);
			display(pose, out, s);
			if (s.ridden) lamp(pose, out, s.dark);
			// The bell trembles while it rings.
			if (s.ring < 14) Glows.dot(pose, out, at(3.15F, 21.3F, 7.75F), 0.1F + 0.1F * Mth.abs(Mth.sin(s.ring * 1.9F)) * (1 - s.ring / 14), 0xC0FFF3C0);
			pose.popPose();

			if (s.arms != null) arms(pose, out, s);
			pose.popPose();
			super.submit(s, pose, out, camera);
		}

		private static void nose(PoseStack pose, float degrees, double y, double z) {
			if (Math.abs(degrees) < 0.05F) return;
			pose.translate(0, y, z);
			pose.rotate(Axis.XP.rotationDegrees(degrees));
			pose.translate(0, -y, -z);
		}

		private static Vec3 at(float x, float y, float z) {
			return new Vec3((x - BAR.x) / 16, (y - BAR.y) / 16, (z - BAR.z) / 16);
		}

		private static void wheel(PoseStack pose, SubmitNodeCollector out, int light, Vector3f at, State s) {
			pose.pushPose();
			pose.translate(at.x / 16, at.y / 16, at.z / 16);
			pose.rotate(Axis.XP.rotationDegrees(s.spin));
			HardwareView.part(pose, out, light, "scooter_wheel", s.edition);
			pose.popPose();
		}

		/** Five bars between the grips, for the one who drives. */
		private static void display(PoseStack pose, SubmitNodeCollector out, State s) {
			int full = Mth.ceil(s.battery * 5), color = color(s.battery);
			Matrix4f at = new Matrix4f().translate(0, 20.75F - BAR.y, 6.3F - BAR.z).rotateX(28 * Mth.DEG_TO_RAD);
			out.submitCustomGeometry(pose, World3D.solid(), (p, b) -> {
				for (int i = 0; i < 5; i++) {
					float x = 1 - i * 0.44F;
					HeroBody.plate(p, b, at, x - 0.36F, -0.28F, -0.38F, x, 0.28F, -0.3F, i < full ? color : 0xFF2A2C31, LightCoordsUtil.FULL_BRIGHT);
				}
			});
		}

		private static void lamp(PoseStack pose, SubmitNodeCollector out, boolean dark) {
			Glows.dot(pose, out, at(0, 20.05F, 9.7F), dark ? 0.26F : 0.09F, 0xD0FFFFFF);
			if (!dark) return;
			Vec3 from = at(0, 20.05F, 9.7F);
			// A cone that ends on the road.
			World3D.lights(pose, out, Vec3.ZERO, to -> {
				for (int i = 0; i < 10; i++) {
					double a = i * Math.PI / 5, c = (i + 1) * Math.PI / 5;
					Vec3 end = new Vec3(0, -1.1, 4.4), u = new Vec3(Math.cos(a), Math.sin(a), 0), v = new Vec3(Math.cos(c), Math.sin(c), 0);
					to.quad(from.add(u.scale(0.05)), from.add(v.scale(0.05)), from.add(end).add(v.scale(1.1)), from.add(end).add(u.scale(1.1)), 0x30FFF6DC, 0x00FFF6DC);
				}
			});
		}

		/** The game draws no body for the own eyes. What belongs on the bar is put there. */
		private static void arms(PoseStack pose, SubmitNodeCollector out, State s) {
			for (int side = -1; side <= 1; side += 2) {
				float z = (float) s.place * 16;
				Vector3f palm = s.drives ? grip(side, s.steer).add(side * 0.2F, 0.9F, -0.3F) : new Vector3f(side * 4.2F, 5 + 12.5F, (float) Scooter.FRONT * 16 + 0.5F);
				Vector3f shoulder = new Vector3f(side * 8, 5 + 11, z - 1);
				HardwareView.limb(pose, out, s.lightCoords, s.arms, side > 0, shoulder, palm, new Vector3f(side, 0.4F, 0), 0.9F);
			}
		}
	}

	/** While the event lasts, its time is the battery. */
	private static float battery(Scooter s) {
		EventView.Live l = dev.lockout.game.Marks.borrowed(s.stack()) ? EventView.get("e_scooter") : null;
		return l == null ? s.battery() : Math.clamp((float) l.left() / Math.max(1, l.end() - l.begin()), 0, 1);
	}

	static int color(float battery) {
		return battery > 0.4F ? 0xFF5CE58B : battery > 0.15F ? 0xFFFFC23D : 0xFFFF4B3D;
	}

	/** Where a hand belongs, with the bar turned. Side 1 is left. */
	private static Vector3f grip(int side, float steer) {
		return new Vector3f(GRIP.x * side, GRIP.y, GRIP.z).sub(BAR).rotateAxis(-steer * Mth.DEG_TO_RAD, TUBE.x, TUBE.y, TUBE.z).add(BAR);
	}

	// ------------------------------------------------------------------ the people on it

	static void extract(Player player, AvatarRenderState body) {
		if (!(player.getVehicle() instanceof Scooter s)) {
			body.setData(RIDE, null);
			return;
		}
		float partial = partial(), yaw = Mth.rotLerp(partial, s.yRotO, s.getYRot()), head = Mth.rotLerp(partial, player.yHeadRotO, player.getYHeadRot());
		boolean busy = HardwareView.busy(player);
		body.setData(RIDE, new Ride(s.getFirstPassenger() == player, Mth.lerp(partial, s.leanO, s.lean), Mth.lerp(partial, s.noseO, s.nose), Mth.lerp(partial, s.steerO, s.steer), place(s, player), Scooter.FRONT - Scooter.BACK, busy, s.wobble));
		body.isPassenger = false;
		body.isCrouching = false;
		body.bodyRot = yaw;
		body.yRot = Math.clamp(Mth.wrapDegrees(head - yaw), -100, 100);
		body.walkAnimationSpeed = 0;
		if (!busy) HardwareView.empty(body);
	}

	/** Leans around the line on which the wheels stand, together with the scooter. */
	static void pose(LivingEntityRenderState state, PoseStack pose) {
		Ride r = state.getData(RIDE);
		if (r == null) return;
		pose.translate(0, -Scooter.DECK, 0);
		pose.rotate(Axis.ZP.rotationDegrees(-r.lean));
		pose.translate(0, Scooter.DECK, 0);
		if (Math.abs(r.nose) < 0.05F) return;
		double y = REAR.y / 16 - Scooter.DECK, z = r.place - REAR.z / 16;
		pose.translate(0, y, z);
		pose.rotate(Axis.XP.rotationDegrees(-r.nose));
		pose.translate(0, -y, -z);
	}

	static void model(PlayerModel player, AvatarRenderState body) {
		Ride r = body.getData(RIDE);
		if (r == null) return;
		// One foot behind the other, both on the deck.
		player.rightLeg.xRot = -0.2F;
		player.leftLeg.xRot = 0.24F;
		player.rightLeg.zRot = -0.09F;
		player.leftLeg.zRot = 0.09F;
		player.rightLeg.yRot = player.leftLeg.yRot = 0;
		if (r.busy) return;
		for (int side = -1; side <= 1; side += 2) {
			Vector3f to;
			if (r.drives) {
				Vector3f p = grip(side, r.steer);
				to = new Vector3f(p.x / SMALL, 24 - (p.y + 0.6F - (float) Scooter.DECK * 16) / SMALL, -(p.z - (float) r.place * 16) / SMALL);
			} else to = new Vector3f(side * 4.4F, 10.6F, -(float) r.gap * 16 / SMALL - 0.6F);
			HardwareView.reach(player, side > 0, to);
		}
	}

	// ------------------------------------------------------------------ camera

	static float roll(float partial) {
		return rolled;
	}

	static float zoom(float partial) {
		return 1 + zoomed;
	}

	static void frame(float seconds) {
		Scooter s = own();
		float partial = partial(), k = 1 - (float) Math.exp(-seconds * 7);
		boolean calm = EventView.calm();
		float lean = s == null || calm ? 0 : Mth.lerp(partial, s.leanO, s.lean) * 0.34F;
		float wide = s == null ? 0 : ((float) Math.min(1.3, s.pace) * 0.09F + (s.fire > 0 ? 0.13F : 0)) * (calm ? 0.3F : 1);
		rolled += (lean - rolled) * (1 - (float) Math.exp(-seconds * 14));
		zoomed += (wide - zoomed) * k;
	}

	/** A little behind the head, otherwise the bar would be out of sight below. Whoever stands behind looks over the other one. The road shakes it. */
	static Vec3 offset(LocalPlayer player, float partial) {
		if (!(player.getVehicle() instanceof Scooter s) || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return Vec3.ZERO;
		float yaw = Mth.rotLerp(partial, s.yRotO, s.getYRot()), time = s.tickCount + partial;
		double back = s.getFirstPassenger() != player ? -0.3 : s.getPassengers().size() > 1 ? -0.2 : -0.5, lean = Mth.lerp(partial, s.leanO, s.lean) * Mth.DEG_TO_RAD;
		double shake = EventView.calm() || !s.onGround() ? 0 : s.pace * 0.006 * (s.drifting() != 0 ? 2 : 1);
		return Vec3.directionFromRotation(0, yaw).scale(back).add(Vec3.directionFromRotation(0, yaw + 90).scale(Math.sin(lean) * 1.1)).add(0, (s.getFirstPassenger() == player ? -0.14 : 0.42) - (1 - Math.cos(lean)) * 1.4 + Mth.sin(time * 3.7F) * shake, 0);
	}

	// ------------------------------------------------------------------ keys

	/** Before the game sees them. @return true if the skill key was meant for the bell */
	public static boolean keys(Minecraft client) {
		Scooter s = driven();
		if (s == null) return false;
		while (Keys.SKILL.consumeClick()) ClientMatch.send("event", "scooter_bell", 0);
		while (client.options.keySwapOffhand.consumeClick()) {
			boolean left = client.options.keyLeft.isDown(), right = client.options.keyRight.isDown();
			int now = s.blinks(), next = left == right ? (now + 1) % 4 : left ? Scooter.LEFT : Scooter.RIGHT;
			blink(s, left != right && next == now ? 0 : next);
		}
		return true;
	}

	private static void blink(Scooter s, int what) {
		ClientMatch.send("event", "scooter_blink", what);
		SEEN.computeIfAbsent(s.getId(), id -> new Seen()).turned = 0;
	}

	static void move(LocalPlayer player) {
		Scooter s = driven();
		if (s == null) return;
		// Nobody has ever thought that this is a good idea.
		if (HardwareView.uses(player, Hardware.JACKHAMMER) && player.tickCount % 6 == 0) {
			if (s.onGround()) s.setDeltaMovement(s.getDeltaMovement().add(0, 0.34, 0));
			player.setYRot(player.getYRot() + (RANDOM.nextFloat() - 0.5F) * 44);
		}
	}

	static void hints(List<EventKeys.Hint> list) {
		var options = Minecraft.getInstance().options;
		LocalPlayer p = Minecraft.getInstance().player;
		if (driven() == null) {
			if (!EventView.active("e_scooter") || p.isPassenger()) return;
			list.add(new EventKeys.Hint(options.keyUse, "ride"));
			if (!p.getMainHandItem().is(Hardware.SCOOTER)) list.add(new EventKeys.Hint(options.keyAttack, "pocket"));
			return;
		}
		list.add(new EventKeys.Hint(Keys.SKILL, "scooter_bell"));
		list.add(new EventKeys.Hint(options.keySwapOffhand, "scooter_blink"));
		list.add(new EventKeys.Hint(options.keyJump, "scooter_drift"));
	}

	/** Speed and battery, above the keys. @param y lower edge @return how much room it takes */
	static float display(Draw d, float x, float y) {
		Scooter s = own();
		if (s == null) return 0;
		float w = 92, h = 34, top = y - h;
		d.plate(x, top, w, h, 1);
		float full = battery(s);
		int color = color(full), drift = Math.abs(s.drifting());
		d.rect(x, top, w, 1.5F, drift > 1 ? SPARKS[drift] : color);
		Component speed = Component.literal(Integer.toString((int) Math.round(s.pace * 72)));
		d.text(speed, x + 6, top + 6, 1.7F, Style.WARM);
		d.text(Component.literal("km/h"), x + 9 + d.font.width(speed) * 1.7F, top + 12, 0.75F, Style.MUTED);
		// Both arrows, as on every dashboard.
		boolean tick = s.tickCount % 14 < 7;
		arrow(d, x + w - 25, top + 10, -1, tick && (s.blinks() & Scooter.LEFT) != 0);
		arrow(d, x + w - 9, top + 10, 1, tick && (s.blinks() & Scooter.RIGHT) != 0);
		float by = top + 23, bw = w - 38;
		d.rect(x + 6, by, bw, 6, 0xFF0F1013);
		d.rect(x + 6 + bw, by + 1.5F, 1.5F, 3, 0xFF0F1013);
		boolean low = full < 0.15F && s.tickCount % 16 < 8;
		d.rect(x + 7, by + 1, (bw - 2) * full, 4, low ? 0xFF7A241D : color);
		d.text(Component.literal(Mth.ceil(full * 100) + "%"), x + 12 + bw, by - 0.5F, 0.8F, low ? Style.BAD : Style.MUTED);
		return h + 2;
	}

	private static void arrow(Draw d, float x, float y, int side, boolean on) {
		int color = on ? 0xFFFFA62B : 0xFF3C404A;
		for (int i = 0; i < 4; i++) d.rect(x + side * (4 - i) - 0.5F, y - i, 1, i * 2 + 1, color);
		d.rect(side > 0 ? x - 4 : x, y - 1, 5, 3, color);
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		FLYING.removeIf(f -> {
			f.before = f.at;
			f.at = f.at.add(f.motion);
			f.motion = f.motion.multiply(0.9, 0.9, 0.9).add(0, -0.045, 0);
			return ++f.age > f.lives;
		});
		float now = EventView.now();
		SKIDS.removeIf(s -> now - s.born > 120);
		SEEN.keySet().removeIf(id -> level.getEntity(id) == null);
		LocalPlayer own = Minecraft.getInstance().player;
		for (var e : level.getEntitiesOfClass(Scooter.class, own.getBoundingBox().inflate(80), s -> true)) one(level, e, now);
	}

	private static void one(ClientLevel level, Scooter s, float now) {
		Seen seen = SEEN.get(s.getId());
		if (seen == null) {
			SEEN.put(s.getId(), seen = new Seen());
			seen.bell = s.bell();
			seen.turbo = s.turbo();
		}
		if (seen.bell != s.bell()) {
			seen.bell = s.bell();
			seen.rung = s.tickCount;
			HardwareView.play(s, "bell", 1.2F, 1);
		}
		if (seen.turbo != s.turbo()) {
			seen.turbo = s.turbo();
			s.fire = 26;
			HardwareView.play(s, "turbo", 1, 1 + Math.max(0, Math.abs(seen.drift) - 2) * 0.12F);
			if (own() == s) EventCamera.shake(0.28F);
		}
		int drift = s.drifting(), level2 = Math.abs(drift);
		if (level2 > Math.abs(seen.drift) && level2 > 1) level.playLocalSound(s, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 0.9F + level2 * 0.22F);
		seen.drift = drift;
		int blinks = s.blinks();
		if (blinks != 0 && s.tickCount % 7 == 0) HardwareView.play(s, "tick", 0.3F, s.tickCount % 14 == 0 ? 1 : 0.8F);
		if (driven() == s && blinks != 0 && blinks != Scooter.BOTH) {
			// Goes back by itself after the turn, as it does everywhere.
			float rate = Mth.wrapDegrees(s.getYRot() - s.yRotO);
			seen.turned += rate * (blinks == Scooter.RIGHT ? 1 : -1);
			if (seen.turned > 50 && Math.abs(rate) < 1) blink(s, 0);
		}
		Vec3 ahead = Vec3.directionFromRotation(0, s.getYRot()), side = Vec3.directionFromRotation(0, s.getYRot() + 90), wheel = s.position().add(ahead.scale(REAR.z / 16));
		boolean ground = s.onGround() || !s.steers() && !level.getBlockState(BlockPos.containing(s.getX(), s.getY() - 0.2, s.getZ())).isAir();
		if (s.isVehicle()) {
			var loop = HardwareView.loop(s, "motor", 0.1F + (float) Math.min(1, s.pace) * 0.42F, s::isVehicle);
			if (loop != null) loop.tone = 0.55F + (float) s.pace * 0.95F + (s.fire > 0 ? 0.25F : 0);
		}
		boolean slides = ground && s.pace > 0.15 && (drift != 0 || s.brakes() && s.pace > 0.3);
		if (slides) {
			HardwareView.loop(s, "skid", 0.5F, () -> s.drifting() != 0 && s.pace > 0.15 || s.brakes() && s.pace > 0.3);
			if (seen.wheel != null && seen.wheel.distanceToSqr(wheel) < 4 && SKIDS.size() < 260) SKIDS.add(new Skid(seen.wheel, wheel, side.scale(0.065), now));
			BlockState under = level.getBlockState(BlockPos.containing(s.getX(), s.getY() - 0.2, s.getZ()));
			if (!under.isAir()) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), wheel.x, wheel.y + 0.1, wheel.z, -ahead.x, 1, -ahead.z);
			level.addParticle(ParticleTypes.POOF, wheel.x, wheel.y + 0.1, wheel.z, RANDOM.nextGaussian() * 0.03, 0.02, RANDOM.nextGaussian() * 0.03);
		}
		seen.wheel = slides ? wheel : null;
		if (slides && drift != 0) {
			int out = -Integer.signum(drift);
			for (int i = 0; i < 4 + level2 * 2 && FLYING.size() < 400; i++) {
				Vec3 way = ahead.scale(-0.16 - RANDOM.nextDouble() * 0.2).add(side.scale(out * (0.06 + RANDOM.nextDouble() * 0.2))).add(RANDOM.nextGaussian() * 0.05, 0.07 + RANDOM.nextDouble() * 0.17, RANDOM.nextGaussian() * 0.05);
				FLYING.add(new Spark(wheel.add(side.scale((RANDOM.nextBoolean() ? 1 : -1) * 0.08)).add(0, 0.06, 0), way, s.edition() == Hardware.RAINBOW ? HardwareView.rainbow(RANDOM.nextFloat(), 0.65F) : SPARKS[Math.min(4, level2)]));
			}
		}
		if (s.fire > 0) for (int i = 0; i < 5 && FLYING.size() < 400; i++) {
			int color = s.edition() == Hardware.RAINBOW ? HardwareView.rainbow(RANDOM.nextFloat(), 0.7F) : Style.mix(0xFFFFD34A, 0xFFFF5A1E, RANDOM.nextFloat());
			FLYING.add(new Spark(wheel.add(0, 0.3, 0).add(RANDOM.nextGaussian() * 0.06, RANDOM.nextGaussian() * 0.06, RANDOM.nextGaussian() * 0.06), ahead.scale(-0.3 - RANDOM.nextDouble() * 0.25).add(RANDOM.nextGaussian() * 0.05, 0.05 + RANDOM.nextGaussian() * 0.04, RANDOM.nextGaussian() * 0.05), color));
		}
		if (s.edition() != Hardware.NORMAL && s.tickCount % (s.pace > 0.2 ? 2 : 9) == 0) HardwareView.sparkle(level, s.position().add(0, 0.5, 0).subtract(ahead.scale(0.4)), s.edition(), 0.45);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (!SKIDS.isEmpty()) {
			pose.pushPose();
			pose.translate(-camera.x, -camera.y, -camera.z);
			out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, b) -> {
				for (Skid s : SKIDS) {
					int color = Style.alpha(0xFF17171A, 0.5F * Math.min(1, (120 - now + s.born) / 50));
					for (Vec3 v : new Vec3[]{s.a.add(s.side), s.a.subtract(s.side), s.b.subtract(s.side), s.b.add(s.side)}) b.addVertex(p, (float) v.x, (float) v.y + 0.015F, (float) v.z).setColor(color);
				}
			});
			pose.popPose();
		}
		if (FLYING.isEmpty()) return;
		World3D.lights(pose, out, camera, to -> {
			for (Spark s : FLYING) {
				Vec3 at = s.before.lerp(s.at, partial);
				float left = 1 - (s.age + partial) / (s.lives + 1);
				if (left > 0) World3D.ray(to, camera, at.subtract(s.motion.scale(0.75)), at, 0.03 + 0.02 * left, Style.alpha(s.color, 0), Style.alpha(Style.mix(s.color, 0xFFFFFFFF, 0.35F), left));
			}
		});
	}
}
