package dev.lockout.client.events;

import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.render.Warp;
import dev.lockout.client.render.GlassFloor;
import dev.lockout.client.render.WorldLoad;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Perspectives that change the shape of the world itself: folded, rolled up, breathing, still loading. */
public final class EventBends {
	/** Outline of everything that wants to kill, in the event where only danger has a colour. */
	public static final int DANGER = 0xFFFF1E12;

	private record Held(EntityRenderState state, float since) {
	}

	private static final Map<Integer, Held> TOYS = new HashMap<>();
	private static float heading;
	private static boolean folded;

	private EventBends() {
	}

	static void clear() {
		if (Warp.wide()) culling(true);
		Warp.set(null, false, 0, Vec3.ZERO);
		WorldLoad.clear();
		GlassFloor.clear();
		TOYS.clear();
		folded = false;
	}

	private static boolean allowed() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && ClientOptions.get().cameraEvents && !CameraRig.onStage();
	}

	/** Once per picture, before the camera is set up. */
	static void frame() {
		Warp.Bend bend = allowed() ? bend(Minecraft.getInstance().player) : null;
		boolean all = bend != null || allowed() && BENT.stream().anyMatch(id -> EventView.get(id) != null);
		if (all != Warp.wide()) culling(!all);
		level(Minecraft.getInstance().player, bend != null);
		Warp.set(bend, all, level, bend != null && bend.mode() == Warp.PLANET ? away : Vec3.ZERO);
	}

	/** During the warning already, so that what lay hidden behind hills is built when the world begins to bend. */
	private static final List<String> BENT = List.of("inception", "little_planet", "tube_world", "panorama", "cube_planet");
	private static double level;
	private static long last;
	private static Vec3 away = Vec3.ZERO;
	private static float room = 1;

	/** The height the world bends around. It follows the ground, but not a jump. */
	private static void level(LocalPlayer player, boolean on) {
		long now = System.nanoTime();
		float seconds = Math.min(0.1F, (now - last) / 1e9F);
		last = now;
		if (player == null) return;
		double eyes = player.getY() + 1.62 * player.getScale();
		boolean stands = player.onGround() || player.isInWater() || player.onClimbable() || player.getAbilities().flying || player.isPassenger();
		if (!on) level = eyes;
		else if (stands || eyes < level - 1.5 || eyes > level + 3) level = Mth.lerp(1 - Math.exp(-seconds * 3.5), level, eyes);
	}

	/** The planet from outside: behind and above the player, far enough to see all of it. */
	static CameraRig.Shot planet(LocalPlayer player, float seconds, float partial) {
		if (!EventView.active("little_planet")) {
			room = 1;
			return null;
		}
		Vec3 eye = player.getEyePosition(partial);
		int top = player.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(eye.x), Mth.floor(eye.z));
		// In a cave nothing would be left of the player from out there.
		boolean open = top < eye.y + 1 && !player.level().dimensionType().hasCeiling();
		room = Mth.lerp(1 - (float) Math.exp(-seconds * 1.5F), room, open ? 1 : 0);
		float t = EventView.strength("little_planet", 110, 60);
		if (room < 0.02F || t < 0.01F) {
			away = Vec3.ZERO;
			return null;
		}
		double far = 2 + 30 * room * t;
		float yaw = player.getViewYRot(partial), steep = 20 + 30 * t, look = Math.clamp(player.getViewXRot(partial) * 0.4F, -14F, 30F);
		Vec3 ahead = Vec3.directionFromRotation(steep + look * 0.5F, yaw);
		away = ahead.scale(-far);
		Warp.away(away);
		// Looks at a point between the player and the middle of the planet.
		Vec3 aim = away.scale(-1).add(0, -7 * t * room, 0);
		return new CameraRig.Shot(eye, yaw, (float) -Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())), 70);
	}

	private static Warp.Bend bend(LocalPlayer player) {
		float calm = EventView.calm() ? 0.5F : 1;
		float t = EventView.strength("inception", 130, 70);
		boolean fold = t > 0 && EventView.active("inception");
		float tube = EventView.active("tube_world") ? EventView.strength("tube_world", 130, 70) : 0;
		if (!fold && tube <= 0) folded = false;
		else if (!folded) {
			// Stays where it was when it began, so that looking around works like in a real place.
			folded = true;
			heading = Mth.positiveModulo(-player.getYRot() / 360, 1);
			if (tube > 0) heading = Math.round(heading * 4) % 4 / 4F;
		}
		int side = Math.round(heading * 2048) & 2047;
		if (fold) return new Warp.Bend(Warp.FOLD, Math.round(t * 1023), Math.round(radius() * 127), side, 0);
		if (tube > 0) return new Warp.Bend(Warp.TUBE, Math.round(tube * 1023), 40, side, 0);
		if (EventView.active("little_planet")) return new Warp.Bend(Warp.PLANET, Math.round(EventView.strength("little_planet", 110, 60) * 1023), 0, 0, 0);
		if (EventView.active("cube_planet")) return new Warp.Bend(Warp.CUBE, Math.round(EventView.strength("cube_planet", 70, 50) * 1023), 32, 0, 0);
		if (EventView.active("panorama")) return new Warp.Bend(Warp.PANORAMA, 1023, 0, 0, 0);
		float breath = Math.max(EventView.active("breathing_world") ? EventView.strength("breathing_world", 80, 60) : 0, Trip.waves()) * calm;
		if (breath > 0.01F) return new Warp.Bend(Warp.WAVES, (int) (EventView.now() / 300 % 1 * 1024) & 1023, Math.round(breath * 127), 0, 0);
		return null;
	}

	/** The street closes above the head, so it is only as long as the ground that is there. 0 to 1 for 10 to 50 blocks. */
	private static float radius() {
		return Math.clamp(((Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 - 10) / 4.35F - 10) / 40, 0, 0.72F);
	}

	/**
	 * Sodium leaves out all faces that point away from the camera. In a bent world that is a guess, and it guesses wrong.
	 * Nothing of this is written to its settings file.
	 */
	private static void culling(boolean normal) {
		// Entity Culling hides creatures behind walls, and in here they may stand overhead.
		try {
			Field on = Class.forName("dev.tr7zw.entityculling.versionless.EntityCullingVersionlessBase").getField("enabled");
			if (!normal) hiding = on.getBoolean(null);
			on.setBoolean(null, normal && hiding);
		} catch (ReflectiveOperationException | LinkageError e) {
			// Not installed.
		}
		try {
			Object options = Class.forName("net.caffeinemc.mods.sodium.client.SodiumClientMod").getMethod("options").invoke(null);
			Object performance = options.getClass().getField("performance").get(options);
			Field culling = performance.getClass().getField("useBlockFaceCulling");
			if (normal) culling.setBoolean(performance, faces);
			else {
				faces = culling.getBoolean(performance);
				culling.setBoolean(performance, false);
			}
		} catch (ReflectiveOperationException | LinkageError e) {
			// Sodium is not installed, or it does not cull like that any more.
		}
	}

	private static boolean faces = true, hiding = true;

	static void tick() {
		WideView.tick();
		CrawlView.tick();
		FatView.tick();
		float now = EventView.now();
		EventView.Live live = allowed() && EventView.active("loading_world") ? EventView.get("loading_world") : null;
		if (live == null || live.left() < 6) WorldLoad.clear();
		else {
			float age = now - live.begin();
			// Grows a little all the time, and at the end the rest comes rushing in.
			float end = Math.max(0, 1 - live.left() / 90F);
			WorldLoad.land(now);
			WorldLoad.tick(now, Math.min(6 + age / 90F, 14) + end * end * 26);
		}
		EventView.Live glass = ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && EventView.active("xray_floor") ? EventView.get("xray_floor") : null;
		if (glass == null) GlassFloor.clear();
		else GlassFloor.tick(now - glass.begin());
		// A click into the air is a bolt as well, so the next one does not have to wait.
		Minecraft mc = Minecraft.getInstance();
		if (allowed() && EventView.active("thunder_hands") && mc.missTime <= 10) mc.missTime = 0;
		if (!EventView.active("toy_world")) TOYS.clear();
		else if (TOYS.size() > 400) TOYS.clear();
	}

	/** Creatures in the toy world only move four times a second, like figures that somebody sets down again and again. */
	public static EntityRenderState toy(Entity entity, EntityRenderState fresh) {
		if (!allowed() || !EventView.active("toy_world") || !(entity instanceof LivingEntity)) return fresh;
		float now = EventView.now();
		Held held = TOYS.get(entity.getId());
		if (held != null && held.state.getClass() == fresh.getClass() && now - held.since < 4 && now >= held.since) {
			held.state.shadowPieces.clear();
			held.state.shadowPieces.addAll(fresh.shadowPieces);
			if (entity == Minecraft.getInstance().player) {
				// The camera hangs on the own body. The figure stays where it is, only its limbs wait for the next picture.
				held.state.x = fresh.x;
				held.state.y = fresh.y;
				held.state.z = fresh.z;
			}
			return held.state;
		}
		TOYS.put(entity.getId(), new Held(fresh, now));
		return fresh;
	}

	/** One hand of the own figure, as it was when the last picture was taken. */
	private static final class Grip {
		float since = -100, attack, height, pitch;
		final org.joml.Matrix4f at = new org.joml.Matrix4f();
	}

	private static final Grip[] GRIPS = {new Grip(), new Grip()};

	/** The own hands stutter as well. @return attack, how far the hand is lowered and the pitch of the view, or null if nothing changes */
	public static float[] toyHand(boolean main, com.mojang.blaze3d.vertex.PoseStack pose, float attack, float height, float pitch) {
		if (!allowed() || !EventView.active("toy_world")) return null;
		Grip g = GRIPS[main ? 0 : 1];
		float now = EventView.now();
		if (now - g.since >= 4 || now < g.since) {
			g.since = now;
			g.attack = attack;
			g.height = height;
			g.pitch = pitch;
			g.at.set(pose.last().pose());
		}
		pose.last().pose().set(g.at);
		return new float[]{g.attack, g.height, g.pitch};
	}

	public static boolean danger(Entity entity) {
		return allowed() && EventView.active("only_red") && entity instanceof Enemy && !(entity instanceof Player) && entity.distanceToSqr(Minecraft.getInstance().player) < 64 * 64;
	}

	/** In the void there is only a dark haze around the island. */
	public static float haze() {
		return allowed() && WorldLoad.active() ? EventView.strength("loading_world", 6, 20) : 0;
	}

	/** Right in front of the own face, fixed to the body. The world sways around the head, not the other way round. */
	static CameraRig.Shot face(LocalPlayer player, float partial) {
		if (!EventView.active("face_cam")) return null;
		float yaw = player.getViewYRot(partial), pitch = player.getViewXRot(partial) * 0.55F;
		float now = EventView.calm() ? 0 : EventView.now();
		Vec3 ahead = Vec3.directionFromRotation(pitch, yaw + 1.6F * Mth.sin(now * 0.045F));
		double step = player.walkAnimation.position(partial) * 0.66, swing = Math.min(1, player.walkAnimation.speed(partial)) * (EventView.calm() ? 0.2 : 1);
		Vec3 eye = player.getEyePosition(partial).add(0, -0.03 + Math.abs(Math.cos(step)) * 0.012 * swing, 0);
		Vec3 at = eye.add(ahead.scale((0.86 + 0.03 * Math.sin(now * 0.07)) * player.getScale()));
		Vec3 back = eye.subtract(at);
		return new CameraRig.Shot(at, (float) Math.toDegrees(Math.atan2(-back.x, back.z)) + (float) (Math.sin(step) * 1.2 * swing), (float) -Math.toDegrees(Math.atan2(back.y, back.horizontalDistance())), 92);
	}

	/** Pictures in four strengths. */
	static void pictures(List<Identifier> list) {
		level(list, "fisheye", EventView.active("face_cam") ? EventView.strength("face_cam", 16, 12) : 0);
		level(list, "only_red", EventView.active("only_red") ? EventView.strength("only_red", 24, 20) : 0);
		level(list, "toy_world", EventView.active("toy_world") ? EventView.strength("toy_world", 24, 20) : 0);
		level(list, "acid", AcidView.wet());
		level(list, "panorama", EventView.active("panorama") ? 1 : 0);
		level(list, "deep", DeepView.strength());
		level(list, "plastic", EventView.strength("lego_world", 16, 12));
		BackroomsView.pictures(list);
		if (CrewView.picture() != null) list.add(Lockout.id(CrewView.picture()));
		Trip.pictures(list);
		BangView.pictures(list);
	}

	static void level(List<Identifier> list, String name, float strength) {
		int level = Math.min(4, Math.round(strength * 4));
		if (level > 0) list.add(Lockout.id(name + "_" + level));
	}

	static float ease(float t) {
		return Style.easeInOut(t);
	}
}
