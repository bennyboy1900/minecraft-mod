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
import net.minecraft.world.entity.Entity;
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
	private static Vec3 tripod;
	private static float filming;
	private static float blocked;
	private static float lens;
	private static float pace;
	private static float height;
	private static int hidden = -1;
	/** Whose eyes these are in the friend cam, and where its camera is. */
	private static int lender = -1;
	private static Vec3 lent = Vec3.ZERO;
	private static float lentYaw, lentPitch;

	static {
		for (String pair : List.of("drunk drunk", "old_movie old_movie", "eight_bit eight_bit", "keyhole keyhole", "mirror_world mirror", "comic comic", "ghost ghost",
				"frozen_ground frost", "midas gold", "vampire blood", "black_hole void", "fast_forward speed", "fast_forward_5x speed", "slow_motion slow", "devils_pact blood",
				"bodycam bodycam", "delayed_vision delay", "tunnel_vision tunnel", "flat_world flat", "time_stop stopped", "time_rewind rewind",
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
		tripod = null;
		angle = null;
		pace = 0;
		height = 0;
		hidden = -1;
		CameraRig.tilt(0, 1);
	}

	/** Jolt of the camera, for impacts. However hard it was, one still has to see what happens: it never gets stronger than a third. */
	static void shake(float strength) {
		if (strength > 0) shake = Math.max(shake, 0.34F * strength / (0.6F + strength));
	}

	/** The heroes hit all the time. Their picture hardly trembles, no matter how hard it was. */
	static void tremble(float strength) {
		shake = Math.max(shake, Math.min(0.07F, strength * 0.07F));
	}

	/** Tips the horizon for a moment. */
	static void kick(float degrees) {
		kick = degrees * 0.4F;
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
		EventBends.pictures(list);
		MapsView.pictures(list);
		for (HeroView.Figure f : HeroView.figures()) if (EventView.now() < f.frozenUntil) {
			list.add(Lockout.id("stopped"));
			break;
		}
		Sonic.pictures(list);
		DuoView.pictures(list);
		SkyView.pictures(list);
		DroneView.pictures(list);
		SickView.pictures(list);
		return list;
	}

	public static void addPictures(List<Identifier> effects) {
		if (ClientMatch.present && ClientMatch.isEvents()) effects.addAll(pictures());
	}

	public static void frame(float seconds) {
		Minecraft client = Minecraft.getInstance();
		EventBends.frame();
		TempoView.frame(seconds);
		MixerView.frame(seconds);
		SickView.frame(seconds);
		GeneView.frame(seconds);
		if (!ClientMatch.present || !ClientMatch.isEvents() || client.player == null || EventView.live().isEmpty() && !SickView.any() && !GeneView.any() && !Trip.any() && !BangView.any() && !HeroView.any() && !HardwareView.any() && !SurfView.any() && !RideView.any() && !SkyView.any() && !DroneView.any() && !ExoView.any() && !RagdollView.any() && shake < 0.01F && Math.abs(kick) < 0.01F && flip < 0.001F) {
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
		Figures.frame(seconds);
		zoom *= Figures.zoom();
		roll += Figures.roll();
		Rush.frame(seconds);
		HeroCamera.frame(seconds);
		StrikeView.frame(seconds);
		Slides.frame(seconds);
		SurfView.frame(seconds);
		HopView.frame(seconds);
		RideView.frame(seconds);
		SkyView.frame(seconds);
		DroneView.frame(seconds);
		ExoMotion.frame(seconds);
		RagdollView.frame(seconds);
		HardwareView.frame(seconds);
		roll += HardwareView.roll(0);
		zoom *= HardwareView.zoom(0) * DuoView.zoom();
		roll += Rush.roll() + HeroCamera.roll() + Slides.roll() + Sonic.roll() + SurfView.roll() + RideView.roll() + SkyView.roll() + DroneView.roll() + ExoMotion.roll() + RagdollView.roll() + DuoView.roll() + StrikeView.roll() + SickView.roll() + GeneView.roll() + TsunamiView.roll() + CrawlView.roll(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		zoom *= Rush.zoom() * HeroCamera.zoom() * Coaster.zoom() * Slides.zoom() * Bending.zoom() * SurfView.zoom() * HopView.zoom() * RideView.zoom() * SkyView.zoom() * DroneView.zoom() * StrikeView.zoom() * SickView.zoom() * GeneView.zoom();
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
		if (wild) roll += BangView.roll();
		if (Trip.any() && (wild || Trip.lying())) {
			roll += Trip.roll();
			zoom *= Trip.zoom();
		}
		zoom *= 1 - 0.1F * EventView.strength("slow_motion", 6, 4);
		zoom *= 1 + 0.16F * EventView.strength("fast_forward", 12, 8) + 0.26F * EventView.strength("fast_forward_5x", 20, 20);
		zoom *= TempoView.zoom();
		zoom *= 1 + 0.08F * EventView.strength("cavalry", 20, 20);
		zoom *= 1 - 0.08F * EventView.strength("jupiter", 20, 20);

		float hole = EventView.strength("black_hole", 200, 20);
		float force = Math.max(Math.max(shake, Rush.shake() * 0.4F), hole * 0.25F) * (calm ? 0.2F : 1);
		if (force > 0.01F) {
			roll += force * 3 * Mth.sin(now * 2.1F) * Mth.cos(now * 1.3F);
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
		if (EventView.active("panorama") && ClientOptions.get().cameraEvents) {
			// From a little higher up less of the own surroundings falls into the gap behind the back.
			Vec3 head = player.getEyePosition(partial);
			var hit = player.level().clip(new ClipContext(head, head.add(0, 1.5, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
			return new Vec3(0, hit.getType() == HitResult.Type.MISS ? 1.2 : Math.max(0, hit.getLocation().y - head.y - 0.3), 0);
		}
		double y = flip > 0 ? (player.getBbHeight() - 2 * player.getEyeHeight()) * Style.easeInOut(flip) : Slides.low();
		y += HeroView.rise(player, partial) + SurfView.up(player, partial) + HopView.dip();
		float now = EventView.now();
		float force = shake * (EventView.calm() ? 0.15F : 1);
		Vec3 machine = HardwareView.offset(player, partial).add(DuoView.lean()).add(StrikeView.offset(player, partial)).add(SickView.offset()).add(GeneView.offset()).add(0, y, 0);
		if (force < 0.01F) return machine;
		return machine.add(Math.sin(now * 2.3) * 0.08 * force, Math.sin(now * 2.9) * 0.1 * force, Math.cos(now * 2.6) * 0.08 * force);
	}

	/** Everything that takes the camera out of the head of the player. */
	public static CameraRig.Shot shot(float seconds) {
		Minecraft client = Minecraft.getInstance();
		hidden = -1;
		if (!EventView.active("random_pov")) lender = -1;
		if (!ClientMatch.isEvents() || EventView.live().isEmpty() && !Trip.lying() && !RailgunView.filming() && !RideView.any() && !SkyView.any() && !RagdollView.any()) {
			height = 0;
			return null;
		}
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		CameraRig.Shot space = RailgunView.shot(client.player);
		if (space != null) return space;
		CameraRig.Shot floor = Trip.floor(client.player, partial);
		if (floor != null) return floor;
		CameraRig.Shot five = DuoView.shot(client.player);
		if (five != null) return five;
		CameraRig.Shot drone = DroneView.shot(client.player, partial);
		if (drone != null) {
			hidden = client.player.getId();
			return drone;
		}
		CameraRig.Shot sky = SkyView.shot(client.player, seconds, partial);
		if (sky != null) return sky;
		CameraRig.Shot arrow = RideView.shot(client.player, partial);
		if (arrow != null) {
			if (RideView.inside()) hidden = client.player.getId();
			return arrow;
		}
		CameraRig.Shot limp = RagdollView.shot(client.player, partial);
		if (limp != null) {
			if (RagdollView.inside()) hidden = client.player.getId();
			return limp;
		}
		CameraRig.Shot dash = Rush.shot(client.player, partial);
		if (dash != null) {
			hidden = client.player.getId();
			return dash;
		}
		if (HeroHud.aiming()) {
			// Nothing of the own body may be in the way of the place to land.
			hidden = client.player.getId();
			return new CameraRig.Shot(client.player.getEyePosition(partial), client.player.getViewYRot(partial), client.player.getViewXRot(partial), 78);
		}
		CameraRig.Shot hero = HeroCamera.shot(client.player, seconds, partial);
		if (hero != null) return hero;
		CameraRig.Shot thrown = TossView.shot(client.player, seconds, partial);
		if (thrown != null) return thrown;
		CameraRig.Shot crash = Sonic.shot(client.player, seconds, partial);
		if (crash != null) return crash;
		CameraRig.Shot tape = BackroomsView.shot(partial);
		if (tape != null) {
			hidden = client.player.getId();
			return tape;
		}
		CameraRig.Shot eyes = Hands.eyes(partial);
		if (eyes != null) {
			hidden = Hands.driving();
			return eyes;
		}
		if (!ClientOptions.get().cameraEvents) return null;
		CameraRig.Shot face = EventBends.face(client.player, partial);
		if (face != null) return face;
		CameraRig.Shot planet = EventBends.planet(client.player, seconds, partial);
		if (planet != null) return planet;
		if (EventView.active("random_pov")) {
			Entity friend = client.level.getEntity(EventView.get("random_pov").data().getIntOr("eyes", -1));
			if (friend != null) {
				hidden = friend.getId();
				return borrowed(friend, seconds, partial);
			}
		}
		boolean map = EventView.active("google_maps");
		if (map) return above(client, seconds, partial, MapsView.step(seconds), MapsView.FOV);
		if (EventView.active("top_down")) return above(client, seconds, partial, 13, 62);
		height = 0;
		return director(seconds, partial);
	}

	/**
	 * Through the eyes of a friend. What the net brings is jerky and rounded, and the friend looks around wildly because of a foreign view as well.
	 * So the camera glides after them: small twitches hardly count, and nobody is spun around faster than they can follow.
	 */
	private static CameraRig.Shot borrowed(Entity friend, float seconds, float partial) {
		Vec3 eye = friend.getEyePosition(partial);
		float yaw = friend.getViewYRot(partial), pitch = friend.getViewXRot(partial);
		if (lender != friend.getId() || lent.distanceToSqr(eye) > 64) {
			lender = friend.getId();
			lent = eye;
			lentYaw = yaw;
			lentPitch = pitch;
		}
		lent = lent.lerp(eye, 1 - Math.exp(-seconds * 9));
		lentYaw += follow(Mth.wrapDegrees(yaw - lentYaw), seconds);
		lentPitch += follow(pitch - lentPitch, seconds);
		return new CameraRig.Shot(lent, lentYaw, lentPitch, Minecraft.getInstance().options.fov().get());
	}

	private static float follow(float off, float seconds) {
		float far = Math.min(1, Math.abs(off) / 30), step = off * (1 - (float) Math.exp(-seconds * (1 + 4 * far)));
		return Math.clamp(step, -130 * seconds, 130 * seconds);
	}

	/** Straight from above, as high as the ceiling allows. North turns with the player, so forward is always up. */
	private static CameraRig.Shot above(Minecraft client, float seconds, float partial, double most, float fov) {
		LocalPlayer player = client.player;
		Vec3 head = player.getEyePosition(partial);
		var hit = client.level.clip(new ClipContext(head, head.add(0, most, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		float room = (float) (hit.getType() == HitResult.Type.MISS ? most : Math.max(1.2, hit.getLocation().y - head.y - 0.3));
		height = height == 0 || EventView.calm() || most > 46 && room == most ? room : Mth.lerp(1 - (float) Math.exp(-seconds * 4), height, room);
		// In a cave the picture gets wider instead of higher.
		return new CameraRig.Shot(head.add(0, height, 0), player.getViewYRot(partial), 90, height < 7 ? 95 : fov);
	}

	/** Answer to the question which perspective is set. */
	public static CameraType perspective(CameraType type) {
		return type == CameraType.FIRST_PERSON && ClientMatch.present && ClientMatch.isEvents() && ClientOptions.get().cameraEvents && EventView.active("third_person") ? CameraType.THIRD_PERSON_BACK : type;
	}

	/** Entity whose eyes are borrowed at the moment. */
	public static int hidden() {
		return hidden;
	}

	/** No haze in a flat world. */
	public static boolean clear() {
		return ClientMatch.present && ClientMatch.isEvents() && (RailgunView.filming() || MapsView.on() || ClientOptions.get().cameraEvents && EventView.active("flat_world"));
	}

	/** Before the game moves the player. */
	public static void before(LocalPlayer player) {
		SurfView.before(player);
	}

	public static void tick(LocalPlayer player) {
		if (!ClientMatch.present || !ClientMatch.isEvents() || !ClientMatch.state.isPlaying()) return;
		Rush.move(player);
		Slides.move(player);
		Wonders.move(player);
		Bending.move(player);
		Morphs.move(player);
		CrewView.move(player);
		PiggyView.move(player);
		TossView.move(player);
		ChainView.move(player);
		HeroMotion.move(player);
		HardwareView.move(player);
		DuoView.move(player);
		SurfView.move(player);
		RideView.move(player);
		SkyView.move(player);
		DroneView.move(player);
		SickView.move(player);
		ExoMotion.move(player);
		HopView.move(player);
		WebView.move(player);
		HeroMotion.loose(player);
		HeroHud.tick(player);
		Echo.tick(player);
		Hands.after();
	}

	/**
	 * The ways of the director to look at a scene. Never the same one twice in a row.
	 * near and far: how far away, low and high: how much above the middle of the body, both in blocks. frame: how much one sees above and
	 * below the player. drift: how many degrees per second the camera walks around the player. seconds: when it cuts to the next one.
	 */
	private enum Angle {
		CLASSIC(5, 9, 0.8, 4, 2.7F, 0, 6), WIDE(13, 21, 1.5, 6, 6.5F, 3, 6), DIAGONAL(7, 11, 7, 11, 4.2F, 5, 6), BIRD(2, 4.5, 11, 17, 4.6F, 8, 5),
		LOW(2.8, 4.5, -0.85, -0.6, 2.2F, 0, 5), CLOSE(2.2, 3, 0.1, 0.8, 1.15F, 9, 4), ORBIT(6, 8, 1, 2.5, 3, 24, 7), CRANE(9, 14, 4, 8, 3.4F, -10, 6);

		final double near, far, low, high;
		final float frame, drift, seconds;

		Angle(double near, double far, double low, double high, float frame, float drift, float seconds) {
			this.near = near;
			this.far = far;
			this.low = low;
			this.high = high;
			this.frame = frame;
			this.drift = drift;
			this.seconds = seconds;
		}
	}

	private static final List<Angle> PLAN = new ArrayList<>();
	private static Angle angle;
	private static double room;
	private static int round;

	/**
	 * A camera somewhere around the player. It never moves with the mouse: it keeps the player in the middle of the picture, some of
	 * them walk slowly around, and there is a cut to a completely different angle after a while or when the view is blocked.
	 */
	private static CameraRig.Shot director(float seconds, float partial) {
		Minecraft client = Minecraft.getInstance();
		if (!EventView.active("director")) {
			tripod = null;
			angle = null;
			return null;
		}
		LocalPlayer player = client.player;
		Vec3 body = player.getPosition(partial).add(0, player.getBbHeight() * 0.62, 0);
		if (tripod != null && angle != null && angle.drift != 0 && !EventView.calm()) {
			Vec3 turned = body.add(tripod.subtract(body).yRot((float) Math.toRadians(angle.drift * seconds) * (round % 2 == 0 ? 1 : -1)));
			// A wall in the way stops the walk, not the picture.
			if (sees(client, turned, body)) tripod = turned;
		}
		boolean seen = tripod != null && sees(client, tripod, body);
		blocked = seen ? 0 : blocked + seconds;
		double distance = tripod == null ? 0 : tripod.distanceTo(body);
		filming += seconds;
		if (tripod == null || angle == null || filming > angle.seconds || blocked > 0.35F || distance > room * 1.5 + 5 || distance < 1.3) {
			cut(client, body.add(player.getDeltaMovement().multiply(18, 0, 18)), body);
			filming = 0;
			blocked = 0;
			lens = 0;
		}
		Vec3 way = body.subtract(tripod);
		// The lens follows the distance, so the player always has the size in the picture that this angle wants.
		float wanted = (float) Math.clamp(2 * Math.toDegrees(Math.atan(angle.frame / Math.max(0.5, way.length()))), 24, 85);
		lens = lens == 0 ? wanted : Mth.lerp(1 - (float) Math.exp(-seconds * 3), lens, wanted);
		float now = EventView.calm() ? 0 : EventView.now();
		return new CameraRig.Shot(tripod, (float) Math.toDegrees(Math.atan2(-way.x, way.z)) + 0.35F * Mth.sin(now * 0.05F),
				(float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())) + 0.25F * Mth.sin(now * 0.037F), lens);
	}

	/** To the next angle on the plan that has enough room here. */
	private static void cut(Minecraft client, Vec3 ahead, Vec3 body) {
		round++;
		for (int tries = 0; tries < Angle.values().length; tries++) {
			if (PLAN.isEmpty()) {
				PLAN.addAll(List.of(Angle.values()));
				java.util.Collections.shuffle(PLAN);
				if (PLAN.getFirst() == angle) PLAN.add(PLAN.removeFirst());
			}
			Angle next = PLAN.removeFirst();
			Vec3 at = tripod(client, next, ahead, body);
			if (at == null) continue;
			tripod = at;
			angle = next;
			room = at.distanceTo(body);
			return;
		}
		// In a tight tunnel there is no better place than right behind the head.
		angle = Angle.CLOSE;
		tripod = body.add(0, 0.6, 0).subtract(Vec3.directionFromRotation(0, client.player.getYRot()).scale(1.5));
		if (!sees(client, tripod, body)) tripod = body.add(0, 0.6, 0.6);
		room = 3;
	}

	private static boolean sees(Minecraft client, Vec3 from, Vec3 to) {
		return client.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player)).getType() == HitResult.Type.MISS;
	}

	/** The place for this angle with the most room, or null if there is too little for it. */
	private static Vec3 tripod(Minecraft client, Angle a, Vec3 ahead, Vec3 body) {
		Vec3 best = null;
		double most = 0;
		for (int i = 0; i < 26; i++) {
			double turn = Math.random() * Math.PI * 2, far = Mth.lerp(Math.random(), a.near, a.far);
			Vec3 goal = body.add(Math.sin(turn) * far, Mth.lerp(Math.random(), a.low, a.high), Math.cos(turn) * far);
			double wanted = goal.distanceTo(body);
			var hit = client.level.clip(new ClipContext(body, goal, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
			if (hit.getType() != HitResult.Type.MISS) goal = hit.getLocation().lerp(body, 0.08);
			double got = goal.distanceTo(body);
			if (got < 1.8 || got < wanted * 0.6) continue;
			double score = got / wanted * (0.7 + Math.random() * 0.6);
			if (!sees(client, goal, ahead)) score *= 0.5;
			if (tripod != null && goal.distanceTo(tripod) < 4) score *= 0.6;
			if (score <= most) continue;
			most = score;
			best = goal;
		}
		return best;
	}

	/** Keys as the event wants them. */
	public static net.minecraft.world.entity.player.Input keys(net.minecraft.world.entity.player.Input raw) {
		if (!ClientMatch.present || !ClientMatch.isEvents()) return raw;
		var in = ExoMotion.walk(RagdollView.walk(DroneView.walk(SkyView.walk(RideView.walk(SurfView.walk(HeroMotion.walk(BangView.stagger(Trip.stagger(Hands.walk(raw))))))))));
		if (Figures.stare() >= 0 || RailgunView.locked() || Coaster.riding() || DuoView.locked() || BackroomsView.frozen() || Minecraft.getInstance().player != null && Bodies.tumbles(Minecraft.getInstance().player.getId())) return new net.minecraft.world.entity.player.Input(false, false, false, false, false, false, false);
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
		// The last act of a hero has a direction of its own.
		if (HeroMotion.staged()) return 0;
		return flip > 0.5F || EventView.strength("upside_down", 34, 26) > 0.5F && ClientOptions.get().cameraEvents ? -1 : 1;
	}

	/** How close the fog is, 1 for none. */
	public static float fog() {
		return ClientMatch.present && ClientMatch.isEvents() ? EventView.strength("dense_fog", 60, 50) : 0;
	}
}
