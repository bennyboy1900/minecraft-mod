package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.core.Toss;
import dev.lockout.events.Phase;
import dev.lockout.events.ThrowHomies;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** "Throw Your Homies" on this screen: a friend on two hands, the needle, the swing and the flight. */
public final class TossView {
	private record Pair(int below, int above, float since, int stage, boolean wind) {
	}

	/** A swing with the arms, from the first tick of leaning back. */
	private record Swing(float at, int stage) {
		float age(float now) {
			return now - at;
		}
	}

	private static final class Flight {
		final int who;
		final Vec3 from, dir;
		final int stage;
		final double stop;
		final boolean wall;
		final float at, lasts;
		boolean landed;

		Flight(CompoundTag tag, Vec3 from, float now) {
			who = tag.getIntOr("entity", -1);
			this.from = from;
			dir = new Vec3(tag.getDoubleOr("dx", 0), tag.getDoubleOr("dy", 0), tag.getDoubleOr("dz", 1));
			stage = tag.getIntOr("stage", 1);
			stop = tag.getDoubleOr("stop", 1);
			wall = tag.getBooleanOr("wall", false);
			at = now;
			lasts = (float) Math.max(1, Toss.when(stage, stop));
		}

		Vec3 place(float now) {
			return ThrowHomies.way(from, dir, stage, Math.min(stop, Toss.along(stage, now - at)));
		}

		float yaw() {
			return (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		}
	}

	/** Lean of the whole body, arms from straight up to the front, both in degrees, and turns around the own axis. */
	private record Moment(float lean, float arms, float spin, float step) {
	}

	/** What one body does in this picture. */
	private record Look(int role, Moment moment, float up, float fly, int stage, float time) {
	}

	private static final int BELOW = 0, ABOVE = 1, AIR = 2;
	private static final float BACK = 14;
	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:toss");
	private static final Map<Integer, Swing> SWINGS = new HashMap<>();
	private static final Map<Integer, Flight> FLIGHTS = new HashMap<>();
	private static final Set<Integer> GHOSTS = new HashSet<>();
	/** The needle: which click is next, since when it runs, and what the last click was. */
	private static int next;
	private static float runs, clicked = -100;
	private static double stood;
	private static boolean good;
	private static Flight film;
	private static Vec3 eye;

	private TossView() {
	}

	static void clear() {
		SWINGS.clear();
		FLIGHTS.clear();
		ClientLevel level = Minecraft.getInstance().level;
		for (int id : GHOSTS) if (level != null && level.getEntity(id) != null) Phase.ghost(level.getEntity(id), 0);
		GHOSTS.clear();
		next = 0;
		clicked = -100;
		film = null;
		eye = null;
	}

	private static List<Pair> pairs() {
		// Whoever only watches sees it as well.
		EventView.Live l = ClientMatch.present && ClientMatch.isEvents() ? EventView.get("throw_homies") : null;
		if (l == null || !l.started() || l.left() <= 0) return List.of();
		List<Pair> list = new ArrayList<>();
		for (var t : l.data().getListOrEmpty("pairs")) {
			CompoundTag c = (CompoundTag) t;
			list.add(new Pair(c.getIntOr("below", -1), c.getIntOr("above", -1), l.begin() + c.getIntOr("since", 0), c.getIntOr("stage", 0), c.getBooleanOr("wind", false)));
		}
		return list;
	}

	private static Pair pair(int id) {
		for (Pair p : pairs()) if (p.below == id || p.above == id) return p;
		return null;
	}

	private static int own() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null ? -1 : player.getId();
	}

	private static boolean flies(int id) {
		Flight f = FLIGHTS.get(id);
		return f != null && !f.landed;
	}

	/** On somebody's hands or in the air: there is nothing to do but look around. */
	static boolean helpless() {
		int me = own();
		Pair p = pair(me);
		return p != null && p.above == me || flies(me);
	}

	/** Both hands are full. */
	static boolean lifts() {
		int me = own();
		Pair p = pair(me);
		return p != null && p.below == me || me >= 0 && SWINGS.containsKey(me);
	}

	/** Nobody walks away in the middle of a throw. */
	static boolean rooted() {
		Swing s = SWINGS.get(own());
		return s != null && s.age(EventView.now()) < Toss.windup(s.stage) + 5;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		int id = tag.getIntOr("entity", -1);
		switch (what) {
			case "toss_wind" -> SWINGS.put(id, new Swing(now, tag.getIntOr("stage", 0)));
			case "toss" -> {
				Flight f = new Flight(tag, at, now);
				FLIGHTS.put(id, f);
				LocalPlayer me = Minecraft.getInstance().player;
				double far = me.position().distanceTo(at);
				if (f.stage > 1 && far < 24) EventCamera.shake((float) (f.stage * 0.32 * (1 - far / 24)));
				if (id == me.getId()) {
					film = f;
					eye = null;
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ clicks

	/** @return true if this click was meant for a friend */
	static boolean click(boolean attack) {
		if (!EventView.active("throw_homies")) return false;
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) return false;
		if (helpless()) return true;
		Pair p = pair(player.getId());
		if (p == null) {
			if (SWINGS.containsKey(player.getId())) return true;
			if (attack || !(target() instanceof Player)) return false;
			ClientMatch.send("event", "lift", 0);
			return true;
		}
		float now = EventView.now();
		// The first moment belongs to the lifting, so that nobody clicks by accident.
		if (p.wind || rooted() || now - p.since < 8 || now - clicked < 5) return true;
		if (!attack) {
			ClientMatch.send("event", "toss_go", 0);
			return true;
		}
		if (next < 1 || next > Toss.MOST) return true;
		stood = Toss.needle(next, now - runs);
		good = Toss.hit(next, stood);
		clicked = now;
		if (good) ClientMatch.send("event", "toss_hit", next);
		else {
			ClientMatch.send("event", "toss_go", 0);
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS, 0.6F, 1));
		}
		return true;
	}

	/** The friend in front of the hands. */
	private static Entity target() {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		Vec3 from = player.getEyePosition(), to = from.add(player.getLookAngle().scale(3.8));
		Entity best = null;
		double near = client.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation().distanceToSqr(from);
		for (Player o : client.level.players()) {
			if (o == player || !o.isAlive() || o.isSpectator() || pair(o.getId()) != null || flies(o.getId())) continue;
			var box = o.getBoundingBox().inflate(0.25);
			double far = box.contains(from) ? 0 : box.clip(from, to).map(v -> v.distanceToSqr(from)).orElse(Double.MAX_VALUE);
			if (far > near) continue;
			near = far;
			best = o;
		}
		return best;
	}

	// ------------------------------------------------------------------ the own body

	static void move(LocalPlayer player) {
		int me = player.getId();
		float now = EventView.now();
		Flight f = FLIGHTS.get(me);
		if (f != null) {
			if (f.landed) return;
			float age = now - f.at;
			Vec3 at = f.place(now);
			player.setPos(at);
			player.fallDistance = 0;
			if (age < f.lasts) {
				player.setDeltaMovement(Vec3.ZERO);
				return;
			}
			f.landed = true;
			Phase.ghost(player, 0);
			GHOSTS.remove(me);
			// What is left of the speed carries on, or bounces off the wall.
			double left = Toss.speed(f.stage, f.lasts);
			player.setDeltaMovement(f.wall ? f.dir.scale(-0.25 - f.stage * 0.05).add(0, 0.3, 0) : f.dir.scale(left));
			player.setOnGround(false);
			if (f.stage > 1) {
				Bodies.tumble(me, now, f.stage);
				if (f.wall) EventCamera.shake(0.8F + f.stage * 0.25F);
			}
			return;
		}
		Pair p = pair(me);
		if (p == null || p.above != me) return;
		Entity below = player.level().getEntity(p.below);
		if (below == null) return;
		player.setPos(below.getX(), below.getY() + ThrowHomies.seat(below, 1) * up(p, now), below.getZ());
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0;
	}

	private static float up(Pair p, float now) {
		return Style.easeOut((now - p.since) / 9);
	}

	static void tick(ClientLevel level, float now) {
		SWINGS.values().removeIf(s -> s.age(now) > Toss.windup(s.stage) + BACK || s.age(now) < -5);
		FLIGHTS.values().removeIf(f -> now < f.at - 5 || now - f.at > f.lasts + 2 && (f.who != own() || f.landed));
		Set<Integer> now_ = new HashSet<>();
		for (Pair p : pairs()) now_.add(p.above);
		for (Flight f : FLIGHTS.values()) {
			if (!f.landed && now - f.at <= f.lasts) now_.add(f.who);
			else if (f.who != own() && !f.landed) {
				f.landed = true;
				if (f.stage > 1) Bodies.tumble(f.who, now, f.stage);
			}
		}
		for (int id : now_) if (level.getEntity(id) != null) Phase.ghost(level.getEntity(id), 2);
		for (int id : GHOSTS) if (!now_.contains(id) && level.getEntity(id) != null) Phase.ghost(level.getEntity(id), 0);
		GHOSTS.clear();
		GHOSTS.addAll(now_);

		Pair p = pair(own());
		if (p == null || p.below != own() || p.wind) {
			if (p == null) next = 0;
			return;
		}
		int wanted = Math.min(p.stage + 1, Toss.MOST + 1);
		// After a hit the needle rests for a moment, then it starts again from the left.
		if (next == wanted || now - clicked < 7 && next != 0) return;
		next = wanted;
		runs = now;
	}

	// ------------------------------------------------------------------ the swing

	private static Moment moment(Swing s, float now) {
		if (s == null) return new Moment(0, 0, 0, 0);
		float age = s.age(now), long_ = Toss.windup(s.stage), blow = 4, strong = s.stage;
		float back = Style.easeInOut(age / Math.max(1, long_ - blow));
		float lean = -(5 + 3.2F * strong) * back, arms = -(10 + 4 * strong) * back, step = 0.25F * back;
		// The two strongest ones turn around first, like somebody with a hammer.
		float turns = s.stage >= 6 ? 2 : s.stage == 5 ? 1 : 0, part = Math.clamp((age - 3) / Math.max(1, long_ - blow - 3), 0, 1);
		float spin = EventView.calm() ? 0 : 360 * turns * part * part;
		float hit = Math.clamp((age - long_ + blow) / blow, 0, 1);
		hit *= hit;
		lean = Mth.lerp(hit, lean, 14 + 4 * strong);
		arms = Mth.lerp(hit, arms, 78);
		step = Mth.lerp(hit, step, 0.35F + 0.07F * strong);
		// Follows through, and back again.
		float over = age - long_;
		if (over > 0) {
			float more = Mth.sin(Math.min(1, over / 5) * Mth.HALF_PI), home = Style.easeInOut((over - 5) / (BACK - 5));
			lean = (lean + 5 * more) * (1 - home);
			arms = arms + 32 * more;
			step *= 1 - home;
		}
		return new Moment(lean, arms, spin, step);
	}

	/** Where the hands are: x to the front, y up from the ground. */
	private static double[] hands(Moment m, double seat) {
		double arm = 0.586, a = m.arms * Mth.DEG_TO_RAD, l = m.lean * Mth.DEG_TO_RAD, f = arm * Math.sin(a), h = 1.29 + arm * Math.cos(a);
		return new double[]{f * Math.cos(l) + h * Math.sin(l), -f * Math.sin(l) + h * Math.cos(l) - 1.876 + seat};
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(entity instanceof Player)) return;
		state.setData(LOOK, null);
		if (!(state instanceof AvatarRenderState s)) return;
		float now = EventView.now();
		int id = entity.getId();
		if (flies(id)) {
			Flight f = FLIGHTS.get(id);
			Vec3 at = f.place(now);
			state.x = at.x;
			state.y = at.y;
			state.z = at.z;
			state.shadowPieces.clear();
			s.bodyRot = f.yaw();
			s.yRot = 0;
			s.xRot = 0;
			still(s);
			s.setData(LOOK, new Look(AIR, moment(null, now), 1, Math.max(0, now - f.at), f.stage, now));
			return;
		}
		Pair p = pair(id);
		Swing swing = SWINGS.get(p == null ? id : p.below);
		if (p == null && swing == null) return;
		Moment m = moment(swing, now);
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		if (p == null || p.below == id) {
			float up = p == null ? 1 - Style.easeInOut((swing.age(now) - Toss.windup(swing.stage) - 5) / (BACK - 5)) : up(p, now);
			if (swing != null) turn(s, s.bodyRot + s.yRot, m.spin);
			// It would be written across the friend on top.
			if (p != null) state.nameTag = null;
			s.setData(LOOK, new Look(BELOW, m, up, 0, p == null ? 0 : p.stage, now));
			return;
		}
		if (!(entity.level().getEntity(p.below) instanceof LivingEntity below)) return;
		float body = Mth.rotLerp(partial, below.yBodyRotO, below.yBodyRot), up = up(p, now), head = s.bodyRot + s.yRot;
		if (swing != null) body = Mth.rotLerp(partial, below.yHeadRotO, below.yHeadRot);
		body += m.spin;
		double[] hands = hands(m, ThrowHomies.seat(below, partial));
		Vec3 at = below.getPosition(partial), ahead = Vec3.directionFromRotation(0, body);
		double bob = Math.abs(Mth.cos(below.walkAnimation.position(partial) * 0.6662F)) * 0.05 * Math.min(1, below.walkAnimation.speed(partial));
		state.x = at.x + ahead.x * hands[0] * up;
		state.y = at.y + hands[1] * up + bob;
		state.z = at.z + ahead.z * hands[0] * up;
		state.shadowPieces.clear();
		s.bodyRot = body;
		s.yRot = Math.clamp(Mth.wrapDegrees(head - body), -80F, 80F);
		still(s);
		s.setData(LOOK, new Look(ABOVE, m, up, 0, p.stage, now));
	}

	private static void turn(AvatarRenderState s, float yaw, float spin) {
		s.bodyRot = yaw + spin;
		s.yRot = 0;
	}

	private static void still(AvatarRenderState s) {
		s.isCrouching = false;
		s.walkAnimationSpeed = 0;
	}

	/** After the game has turned the body: degrees around the feet, or around the middle in the air. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look look = state.getData(LOOK);
		if (look == null) return;
		if (look.role != AIR) {
			if (look.role == ABOVE) pose.translate(0, 0.6F, 0);
			pose.rotate(Axis.XP.rotationDegrees(-look.moment.lean * (look.role == ABOVE ? 0.7F : 1)));
			if (look.role == ABOVE) pose.translate(0, -0.6F, 0);
			return;
		}
		float calm = EventView.calm() ? 0.25F : 1, in = Math.min(1, look.fly / 4);
		pose.translate(0, 0.9F, 0);
		pose.rotate(Axis.XP.rotationDegrees(24 * in + 8 * Mth.sin(look.fly * 0.5F) * calm));
		// The strong ones turn like a badly thrown football.
		pose.rotate(Axis.ZP.rotationDegrees(look.stage >= 4 ? look.fly * (4 + look.stage * 2.4F) * calm : 14 * Mth.sin(look.fly * 0.45F) * calm));
		pose.translate(0, -0.9F, 0);
	}

	public static void model(Model<?> model, Object state) {
		if (!(state instanceof AvatarRenderState s) || !(model instanceof PlayerModel m)) return;
		Look look = s.getData(LOOK);
		if (look == null) return;
		float up = look.up, breath = Mth.sin(look.time * 0.09F) * 0.03F;
		if (look.role == BELOW) {
			float arms = -Mth.PI + look.moment.arms * Mth.DEG_TO_RAD;
			// Harder and harder to hold.
			float shake = EventView.calm() ? 0 : Mth.sin(look.time * 2.3F) * 0.006F * look.stage;
			m.rightArm.xRot = Mth.lerp(up, m.rightArm.xRot, arms + shake);
			m.leftArm.xRot = Mth.lerp(up, m.leftArm.xRot, arms - shake);
			m.rightArm.yRot = m.leftArm.yRot = 0;
			m.rightArm.zRot = Mth.lerp(up, m.rightArm.zRot, 0.05F);
			m.leftArm.zRot = Mth.lerp(up, m.leftArm.zRot, -0.05F);
			float step = look.moment.step, lean = look.moment.lean * Mth.DEG_TO_RAD;
			if (step > 0) {
				m.rightLeg.xRot = m.rightLeg.xRot * (1 - step) + step * 1.1F - lean * 0.3F;
				m.leftLeg.xRot = m.leftLeg.xRot * (1 - step) - step * 1.1F - lean * 0.3F;
			}
			return;
		}
		// Sits, legs to the front.
		float kick = look.role == AIR ? 0.22F * Mth.sin(look.time * 0.9F) : 0.05F * Mth.sin(look.time * 0.12F);
		m.rightLeg.xRot = Mth.lerp(up, m.rightLeg.xRot, -1.42F + kick);
		m.leftLeg.xRot = Mth.lerp(up, m.leftLeg.xRot, -1.42F - kick);
		m.rightLeg.yRot = 0.2F * up;
		m.leftLeg.yRot = -0.2F * up;
		m.rightLeg.zRot = 0.04F * up;
		m.leftLeg.zRot = -0.04F * up;
		if (look.role == AIR) {
			float wave = Mth.sin(look.time * 0.8F) * 0.35F;
			m.rightArm.xRot = -2.3F + wave;
			m.leftArm.xRot = -2.3F - wave;
			m.rightArm.yRot = m.leftArm.yRot = 0;
			m.rightArm.zRot = 0.55F;
			m.leftArm.zRot = -0.55F;
			return;
		}
		m.rightArm.xRot = Mth.lerp(up, m.rightArm.xRot, -0.42F + breath);
		m.leftArm.xRot = Mth.lerp(up, m.leftArm.xRot, -0.42F - breath);
		m.rightArm.yRot = m.leftArm.yRot = 0;
		m.rightArm.zRot = 0.2F * up;
		m.leftArm.zRot = -0.2F * up;
	}

	/** The own two arms under the friend. @return true if they take the place of everything in the hands */
	public static boolean arms(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body) {
		if (!lifts()) return false;
		float now = EventView.now();
		int me = own();
		Pair p = pair(me);
		Swing s = SWINGS.get(me);
		float up = p == null ? 1 : up(p, now), age = s == null ? 0 : s.age(now) - Toss.windup(s.stage);
		// Out of the picture to the back, then through it to the front and down.
		float hit = s == null ? 0 : Style.easeOut((age + 3) / 5), back = s == null ? 0 : Style.easeInOut(s.age(now) / Math.max(1, Toss.windup(s.stage) - 4F)), home = Style.easeInOut((age - 5) / 8);
		float shake = EventView.calm() || p == null ? 0 : Mth.sin(now * 2.3F) * 0.05F * p.stage;
		for (int side = -1; side <= 1; side += 2) {
			Vector3f palm = new Vector3f(side * 8.6F, 8.2F + shake * side + 6 * back, -14 + 6 * back).lerp(new Vector3f(side * 4.5F, 0, -19), hit).add(0, -20 * (1 - up) - 22 * home, 0);
			Vector3f shoulder = new Vector3f(side * 17, -4, -8).lerp(new Vector3f(side * 9, -10, -3), hit).add(0, -20 * (1 - up) - 22 * home, 0);
			HardwareView.limb(pose, out, body.lightCoords, body, side < 0, shoulder, palm, new Vector3f(side, 0, 0), 0.95F);
		}
		return true;
	}

	// ------------------------------------------------------------------ camera

	/** Behind the one who flies, always in the hole that was just made. */
	static CameraRig.Shot shot(LocalPlayer player, float seconds, float partial) {
		if (film == null) return null;
		float now = EventView.now(), age = now - film.at;
		boolean air = flies(player.getId());
		float back = air ? 0 : film.stage > 1 && Bodies.tumbles(player.getId()) ? Bodies.rising(player.getId(), now) : 1;
		if (EventView.calm() || !ClientOptions.get().cameraEvents || !player.isAlive() || film.stage == 0 || back > 0.95F || now < film.at - 5) {
			film = null;
			eye = null;
			return null;
		}
		Vec3 body = (air ? film.place(now) : player.getPosition(partial)).add(0, 0.9, 0);
		double gap = 1.5 + Math.min(1, age / 8) * (2.2 + film.stage * 0.6);
		Vec3 goal;
		if (air) {
			double along = Math.min(film.stop, Toss.along(film.stage, age)) - gap;
			goal = along > 0 ? ThrowHomies.way(film.from, film.dir, film.stage, along) : film.from.add(film.dir.scale(along));
			goal = goal.add(0, 0.9 + Math.min(1.1, 0.25 + Toss.hole(film.stage) * 0.3), 0);
			eye = goal;
		} else {
			if (eye == null) eye = body.subtract(film.dir.scale(gap));
			// Comes to rest a little above, and looks down on what is left.
			Vec3 flat = body.subtract(eye).multiply(1, 0, 1);
			goal = body.subtract((flat.lengthSqr() < 0.1 ? film.dir.multiply(1, 0, 1).normalize() : flat.normalize()).scale(4)).add(0, 1.7, 0);
			eye = eye.lerp(goal, 1 - Math.exp(-seconds * 4));
		}
		var hit = Minecraft.getInstance().level.clip(new ClipContext(body, eye, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		Vec3 from = hit.getType() == HitResult.Type.MISS ? eye : hit.getLocation().lerp(body, 0.12);
		// The hole opens a moment after the head went through: rather in the wall for a frame than in the body.
		double least = air ? Math.min(2.4 + film.stage * 0.2, eye.distanceTo(body)) : 0;
		if (from.distanceTo(body) < least) from = body.add(eye.subtract(body).normalize().scale(least));
		Vec3 way = body.add(air ? film.dir.scale(1.5) : Vec3.ZERO).subtract(from);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		float fov = 70 + (air ? 5 * film.stage * Math.min(1, age / 5) : 0);
		if (back > 0) {
			float k = Style.easeInOut(back / 0.95F);
			from = from.lerp(player.getEyePosition(partial), k);
			yaw = Mth.rotLerp(k, yaw, player.getViewYRot(partial));
			pitch = Mth.lerp(k, pitch, player.getViewXRot(partial));
			fov = Mth.lerp(k, fov, Minecraft.getInstance().options.fov().get());
		}
		return new CameraRig.Shot(from.add(EventCamera.offset(partial)), yaw, pitch, fov);
	}

	// ------------------------------------------------------------------ the needle

	/** One row of the scale: from, to, colour. */
	private record Strip(int y, int from, int to, int color) {
	}

	private static List<Strip> scale = List.of();
	private static int drawnNext;
	private static float drawnSize;

	/** Half a ring in real pixels, with a white line around it. It only changes with the stage, so it is kept. */
	private static List<Strip> scale(int stage, float size) {
		if (drawnNext == stage && drawnSize == size) return scale;
		drawnNext = stage;
		drawnSize = size;
		List<Strip> list = new ArrayList<>();
		float outer = 46 * size, inner = 25 * size, line = 1.6F * size, low = 0.055F * outer;
		double green = Toss.green(stage);
		for (int y = -(int) Math.ceil(outer + line); y <= 0; y++) {
			int start = 0, before = 0, wide = (int) Math.ceil(outer + line);
			for (int x = -wide; x <= wide + 1; x++) {
				double r = Math.hypot(x, y), a = Math.atan2(x, -y) / Mth.HALF_PI;
				int c = 0;
				if (r <= outer + line && r >= inner - line) {
					boolean edge = r > outer || r < inner || -y < line;
					// Lighter at the top, darker inside, like everything here that should look thick.
					float light = (float) ((r - inner) / (outer - inner));
					c = edge ? 0xFFF4F4F4 : Style.mix(Math.abs(a) <= green ? 0xFF14A82C : 0xFFA81C20, Math.abs(a) <= green ? 0xFF35F050 : 0xFFEE3A3E, light);
				}
				if (c == before) continue;
				if (before != 0) list.add(new Strip(y, start, x, before));
				start = x;
				before = c;
			}
		}
		return scale = list;
	}

	static boolean draw(Draw d, EventView.Live l) {
		if (!l.id().equals("throw_homies")) return false;
		if (!l.started() || CameraRig.onStage() || CameraRig.shot() != null) return true;
		LocalPlayer player = Minecraft.getInstance().player;
		float now = EventView.now(), cx = d.width() / 2F;
		var options = Minecraft.getInstance().options;
		Pair p = pair(player.getId());
		if (p == null) {
			if (!SWINGS.containsKey(player.getId()) && Minecraft.getInstance().gui.screen() == null && target() != null) d.centeredShadowed(Component.translatable("event.lockout.throw_homies.lift", options.keyUse.getTranslatedKeyMessage()), cx, d.height() / 2F + 14, 0.9F, Style.GOLD);
			return true;
		}
		float base = d.height() - 74;
		if (p.above == player.getId()) {
			dots(d, cx, base + 8, p.stage, now, 1);
			return true;
		}
		if (p.wind || next < 1) return true;
		float in = Style.easeOut((now - p.since - 3) / 8), since = now - clicked;
		boolean rests = since < 7;
		int stage = Math.min(next, Toss.MOST);
		float size = Minecraft.getInstance().getWindow().getGuiScale(), pop = rests && good && !EventView.calm() ? 1 + 0.12F * (1 - since / 7) : 1, y = base + (1 - in) * 60;
		// Real pixels, the units of the interface are too coarse for a round thing.
		d.at(cx, y, pop / size, () -> {
			for (Strip s : scale(stage, size)) d.g.fill(s.from, s.y, s.to, s.y + 1, s.color);
			needle(d, rests ? stood : Toss.needle(stage, now - runs), size);
		});
		if (rests && good) d.centeredShadowed(Component.translatable("event.lockout.throw_homies.stage", stage), cx, y - 62 - since, 1.3F, Style.alpha(0xFF6CFF7A, Math.min(1, (8 - since) / 3)));
		dots(d, cx, y + 8, Math.max(p.stage, rests && good ? stage : 0), now, in);
		if (now - p.since < 100 && p.stage < 2) d.centeredShadowed(Component.translatable("event.lockout.throw_homies.keys", options.keyAttack.getTranslatedKeyMessage(), options.keyUse.getTranslatedKeyMessage()), cx, y - 60, 0.75F, Style.WARM);
		return true;
	}

	private static void needle(Draw d, double at, float size) {
		double a = at * Mth.HALF_PI, sx = Math.sin(a), sy = -Math.cos(a);
		// Dark first, a little larger, then white.
		for (int pass = 0; pass < 2; pass++) {
			float grow = pass == 0 ? 1.1F * size : 0;
			int color = pass == 0 ? 0xFF15171C : 0xFFFFFFFF;
			double shaft = 1.3 * size + grow, neck = 27 * size, tip = 38 * size + grow * 1.6, head = 4.6 * size + grow * 1.3;
			shape(d, color, new double[][]{{-shaft, 2 * size + grow}, {shaft, 2 * size + grow}, {shaft, -neck}, {-shaft, -neck}}, sx, sy);
			shape(d, color, new double[][]{{-head, -neck + grow}, {head, -neck + grow}, {0, -tip}}, sx, sy);
		}
	}

	/** A convex shape that points up, turned. */
	private static void shape(Draw d, int color, double[][] points, double sx, double sy) {
		int n = points.length;
		double[] x = new double[n], y = new double[n];
		double top = Double.MAX_VALUE, end = -Double.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			double side = points[i][0], along = -points[i][1];
			x[i] = sx * along - sy * side;
			y[i] = sy * along + sx * side;
			top = Math.min(top, y[i]);
			end = Math.max(end, y[i]);
		}
		for (int row = (int) Math.floor(top); row <= end; row++) {
			double from = Double.MAX_VALUE, to = -Double.MAX_VALUE, at = row + 0.5;
			for (int i = 0; i < n; i++) {
				int k = (i + 1) % n;
				if (y[i] > at == y[k] > at) continue;
				double cut = x[i] + (at - y[i]) / (y[k] - y[i]) * (x[k] - x[i]);
				from = Math.min(from, cut);
				to = Math.max(to, cut);
			}
			if (to > from) d.g.fill((int) Math.round(from), row, (int) Math.round(to), row + 1, color);
		}
	}

	private static void dots(Draw d, float cx, float y, int stage, float now, float in) {
		if (in <= 0) return;
		for (int i = 1; i <= Toss.MOST; i++) {
			float x = cx + (i - 3.5F) * 13;
			boolean on = i <= stage;
			d.round(x - 4, y - 4, 8, 8, 2, 0xFFF4F4F4);
			d.round(x - 3, y - 3, 6, 6, 1, on ? 0xFF2BE048 : 0xFF55585F);
			d.centeredShadowed(Component.literal(Integer.toString(i)), x + 0.5F, y + 6, 0.75F, on ? 0xFF8CFF9A : 0xFFF4F4F4);
		}
	}
}
