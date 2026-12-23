package dev.lockout.client.events;

import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.events.Upside;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Picture, camera and controls during events. Everything is calculated anew each frame, so nothing can get stuck. */
public final class EventCamera {
	/** Full screen effect of an event. */
	private static final Map<String, String> PICTURES = new LinkedHashMap<>();
	private static float shake;
	private static float kick;
	private static float flip;
	private static Vec3 crane;
	private static float pace;
	private static float height;
	private static int hidden = -1;

	static {
		for (String pair : List.of("drunk drunk", "old_movie old_movie", "eight_bit eight_bit", "keyhole keyhole", "mirror_world mirror", "comic comic", "eclipse eclipse", "ghost ghost",
				"frozen_ground frost", "midas gold", "acid_rain acid", "vampire blood", "aurora aurora", "black_hole void", "fast_forward speed", "slow_motion slow", "devils_pact blood",
				"bodycam bodycam", "google_maps maps", "delayed_vision delay", "tunnel_vision tunnel", "flat_world flat", "time_stop stopped", "time_rewind rewind",
				"oil_painting oil", "matrix matrix", "synthwave synthwave", "thermal thermal")) {
			PICTURES.put(pair.split(" ")[0], pair.split(" ")[1]);
		}
	}

	private EventCamera() {
	}

	public static void reset() {
		shake = 0;
		kick = 0;
		flip = 0;
		crane = null;
		pace = 0;
		height = 0;
		hidden = -1;
		CameraRig.tilt(0, 1);
	}

	/** Jolt of the camera, for impacts. */
	static void shake(float strength) {
		shake = Math.max(shake, strength);
	}

	static void kick(float degrees) {
		kick = degrees;
	}

	/** 0 upright, 1 head down. */
	public static float flip() {
		return flip;
	}

	static List<Identifier> pictures() {
		List<Identifier> list = new ArrayList<>();
		if (!ClientOptions.get().cameraEvents || CameraRig.onStage()) return list;
		PICTURES.forEach((event, picture) -> {
			if (EventView.active(event) && EventView.strength(event, 10, 6) > 0.4F) list.add(Lockout.id(picture));
		});
		return list;
	}

	public static void addPictures(List<Identifier> effects) {
		if (ClientMatch.present && ClientMatch.isEvents()) effects.addAll(pictures());
	}

	public static void frame(float seconds) {
		Minecraft client = Minecraft.getInstance();
		if (!ClientMatch.present || !ClientMatch.isEvents() || client.player == null || EventView.live().isEmpty() && shake < 0.01F && Math.abs(kick) < 0.01F && flip < 0.001F) {
			reset();
			return;
		}
		boolean wild = ClientOptions.get().cameraEvents;
		boolean calm = EventView.calm();
		float now = EventView.now();
		float t = now / 20;
		shake = Math.max(0, shake - seconds * 2.2F);
		kick *= (float) Math.exp(-seconds * 6);

		// Gravity: the picture follows what the body really does.
		float wanted = EventView.active("gravity_flip") && Upside.down(client.player) ? 1 : 0;
		flip = calm ? wanted : Mth.approach(flip, wanted, seconds / 1.6F);
		float roll = 180 * Style.easeInOut(flip);
		float zoom = 1 - 0.16F * Mth.sin((float) Math.PI * flip);

		Hands.frame(seconds);
		// Slow walking looks through a telescope, running opens the view.
		Vec3 v = client.player.getDeltaMovement();
		pace = Mth.lerp(1 - (float) Math.exp(-seconds * 3.5F), pace, (float) Math.min(1.2, (v.horizontalDistance() + Math.max(0, Math.abs(v.y) - 0.1) * 0.6) / 0.28));
		if (wild) {
			zoom *= 1 + (0.36F + pace * (calm ? 0.5F : 1.1F) - 1) * EventView.strength("dynamic_zoom", 30, 20);
			zoom *= 1 + 0.42F * EventView.strength("bodycam", 6, 4);
			roll += 180 * EventView.strength("upside_down", calm ? 1 : 34, calm ? 1 : 26);
			float drunk = EventView.strength("drunk", 40, 30);
			roll += drunk * 9 * Mth.sin(t * 0.9F) * (calm ? 0.3F : 1);
			zoom *= 1 + drunk * 0.1F * Mth.sin(t * 0.7F);
			float vertigo = EventView.strength("vertigo", 40, 30);
			zoom *= 1 + vertigo * (calm ? 0.12F : 0.42F) * Mth.sin(t * 1.15F);
			roll += tilted(client.player) * EventView.strength("tilted_world", 30, 20);
		}
		zoom *= 1 - 0.1F * EventView.strength("slow_motion", 6, 4);
		zoom *= 1 + 0.16F * EventView.strength("fast_forward", 12, 8);
		zoom *= 1 + 0.08F * EventView.strength("cavalry", 20, 20);
		zoom *= 1 - 0.08F * EventView.strength("jupiter", 20, 20);

		float quake = EventView.strength("earthquake", 100, 60);
		float hole = EventView.strength("black_hole", 200, 20);
		float force = Math.max(shake, Math.max(quake * 0.75F, hole * 0.25F)) * (calm ? 0.2F : 1);
		if (force > 0.01F) {
			roll += force * 4 * Mth.sin(now * 2.9F) * Mth.cos(now * 1.7F);
			zoom *= 1 + force * 0.03F * Mth.sin(now * 4.1F);
		}
		roll += calm ? 0 : kick;
		CameraRig.tilt(roll, zoom);
	}

	/** Rolls the horizon towards the side the world is tipped to. */
	private static float tilted(LocalPlayer player) {
		EventView.Live live = EventView.get("tilted_world");
		if (live == null) return 0;
		Vec3 pull = new Vec3(live.data().getDoubleOr("wx", 0), 0, live.data().getDoubleOr("wz", 0));
		Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(1) + 90);
		return (float) (pull.dot(right) * 13);
	}

	/** Small offsets of the eye: shaking, and the head of a player who walks on the ceiling. */
	public static Vec3 offset(float partial) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !ClientMatch.present || !ClientMatch.isEvents()) return Vec3.ZERO;
		float cam = ClientOptions.get().cameraEvents ? EventView.strength("bodycam", 6, 4) : 0;
		if (cam > 0) {
			// It hangs on the chest and swings with every step.
			double walk = player.walkAnimation.position(partial) * 0.66, swing = Math.min(1, player.walkAnimation.speed(partial)) * (EventView.calm() ? 0.3 : 1);
			Vec3 side = Vec3.directionFromRotation(0, player.getViewYRot(partial) + 90);
			return side.scale(Math.sin(walk) * 0.07 * swing).add(0, -0.42 + Math.abs(Math.cos(walk)) * 0.08 * swing + Math.sin(EventView.now() * 0.08) * 0.01, 0).scale(cam);
		}
		double y = flip > 0 ? (player.getBbHeight() - 2 * player.getEyeHeight()) * Style.easeInOut(flip) : 0;
		float now = EventView.now();
		float force = Math.max(shake, EventView.strength("earthquake", 100, 60) * 0.7F) * (EventView.calm() ? 0.15F : 1);
		if (force < 0.01F) return new Vec3(0, y, 0);
		return new Vec3(Math.sin(now * 3.3) * 0.09 * force, y + Math.sin(now * 4.7) * 0.1 * force, Math.cos(now * 3.9) * 0.09 * force);
	}

	/** Everything that takes the camera out of the head of the player. */
	public static CameraRig.Shot shot(float seconds) {
		Minecraft client = Minecraft.getInstance();
		hidden = -1;
		if (!ClientMatch.isEvents() || EventView.live().isEmpty()) {
			height = 0;
			return null;
		}
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		CameraRig.Shot eyes = Hands.eyes(partial);
		if (eyes != null) {
			hidden = Hands.driving();
			return eyes;
		}
		if (!ClientOptions.get().cameraEvents) return null;
		if (EventView.active("random_pov")) {
			var friend = client.level.getEntity(EventView.get("random_pov").data().getIntOr("eyes", -1));
			if (friend != null) {
				hidden = friend.getId();
				return new CameraRig.Shot(friend.getEyePosition(partial), friend.getViewYRot(partial), friend.getViewXRot(partial), client.options.fov().get());
			}
		}
		boolean map = EventView.active("google_maps");
		if (map || EventView.active("top_down")) return above(client, seconds, partial, map ? 46 : 13, map ? 52 : 62);
		height = 0;
		return director(seconds, 70);
	}

	/** Straight from above, as high as the ceiling allows. North turns with the player, so forward is always up. */
	private static CameraRig.Shot above(Minecraft client, float seconds, float partial, double most, float fov) {
		LocalPlayer player = client.player;
		Vec3 head = player.getEyePosition(partial);
		var hit = client.level.clip(new ClipContext(head, head.add(0, most, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		float room = (float) (hit.getType() == HitResult.Type.MISS ? most : Math.max(1.2, hit.getLocation().y - head.y - 0.3));
		height = height == 0 || EventView.calm() ? room : Mth.lerp(1 - (float) Math.exp(-seconds * 4), height, room);
		// In a cave the picture gets wider instead of higher.
		return new CameraRig.Shot(head.add(0, height, 0), player.getViewYRot(partial), 90, height < 7 ? 95 : fov);
	}

	/** Answer to the question which perspective is set. */
	public static CameraType perspective(CameraType type) {
		return type == CameraType.FIRST_PERSON && ClientMatch.present && ClientMatch.isEvents() && ClientOptions.get().cameraEvents && (EventView.active("third_person") || EventView.active("disguise")) ? CameraType.THIRD_PERSON_BACK : type;
	}

	/** Entity whose eyes are borrowed at the moment. */
	public static int hidden() {
		return hidden;
	}

	/** No haze in a flat world. */
	public static boolean clear() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientOptions.get().cameraEvents && EventView.active("flat_world");
	}

	public static void tick(LocalPlayer player) {
		if (!ClientMatch.present || !ClientMatch.isEvents() || !ClientMatch.state.isPlaying()) return;
		Echo.tick(player);
		Hands.after();
	}

	/** Camera crane of the director event: changing angles from outside, always with a free view of the player. */
	private static CameraRig.Shot director(float seconds, float fov) {
		Minecraft client = Minecraft.getInstance();
		if (!EventView.active("director") || client.options.getCameraType() != CameraType.FIRST_PERSON || !ClientOptions.get().cameraEvents) {
			crane = null;
			return null;
		}
		EventView.Live live = EventView.get("director");
		LocalPlayer player = client.player;
		Vec3 head = player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		float age = EventView.now() - live.begin();
		int scene = (int) (age / 110) % 5;
		double yaw = Math.toRadians(player.getViewYRot(1));
		Vec3 back = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
		Vec3 side = new Vec3(back.z, 0, -back.x);
		Vec3 goal = switch (scene) {
			case 0 -> head.add(back.scale(5.5)).add(0, 1.6, 0);
			case 1 -> head.add(back.scale(4)).add(side.scale(3.5)).add(0, 0.4, 0);
			case 2 -> head.add(back.scale(1.2)).add(0, 9, 0);
			case 3 -> head.add(back.scale(3.2)).add(side.scale(-2.2)).add(0, -1.1, 0);
			default -> head.add(back.scale(7)).add(side.scale(Math.sin(age / 40) * 3)).add(0, 3, 0);
		};
		var hit = client.level.clip(new ClipContext(head, goal, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.MISS) goal = hit.getLocation().lerp(head, 0.12);
		boolean cut = age % 110 < 1.5F || crane == null;
		crane = cut || EventView.calm() ? goal : crane.lerp(goal, 1 - Math.exp(-seconds * 7));
		Vec3 aim = head.add(player.getViewVector(1).scale(scene == 2 ? 1 : 5));
		Vec3 way = aim.subtract(crane);
		return new CameraRig.Shot(crane, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), scene == 3 ? 85 : scene == 4 ? 50 : 70);
	}

	/** Keys as the event wants them. */
	public static net.minecraft.world.entity.player.Input keys(net.minecraft.world.entity.player.Input raw) {
		if (!ClientMatch.present || !ClientMatch.isEvents()) return raw;
		var in = Hands.walk(raw);
		boolean f = in.forward(), b = in.backward(), l = in.left(), r = in.right();
		if (EventView.active("mirror_controls")) return new net.minecraft.world.entity.player.Input(b, f, r, l, in.jump(), in.shift(), in.sprint());
		if (EventView.active("only_forward")) return new net.minecraft.world.entity.player.Input(f, false, false, false, in.jump(), in.shift(), in.sprint());
		// Head down left and right swap places. This keeps them where the eye expects them.
		if (flip > 0.5F) return new net.minecraft.world.entity.player.Input(f, b, r, l, in.jump(), in.shift(), in.sprint());
		return in;
	}

	public static Vec2 move(net.minecraft.world.entity.player.Input keys) {
		float forward = keys.forward() == keys.backward() ? 0 : keys.forward() ? 1 : -1;
		float left = keys.left() == keys.right() ? 0 : keys.left() ? 1 : -1;
		return new Vec2(left, forward).normalized();
	}

	/** Mouse: with a turned picture the hand would otherwise go the wrong way. */
	public static float turn() {
		return flip > 0.5F || EventView.strength("upside_down", 34, 26) > 0.5F && ClientOptions.get().cameraEvents ? -1 : 1;
	}

	/** How close the fog is, 1 for none. */
	public static float fog() {
		return ClientMatch.present && ClientMatch.isEvents() ? EventView.strength("dense_fog", 60, 50) : 0;
	}
}
