package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.events.Hero;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** How the own hero gets around. Only this client knows how fast its player really is, so it steers, and tells the others what it does. */
public final class HeroMotion {
	private static String mode = "";
	private static boolean jumpHeld, sneakHeld, attackTap, skillTap;
	private static int jumpGap = 100, keys, skillHeld;
	/** Speed of a movement that does not care for the friction of the air. */
	private static Vec3 speed = Vec3.ZERO;
	private static Vec3 anchor, hang, hangFrom, zip;
	private static double rope;
	private static boolean leftHand, boomed, wheel;
	private static int swings, hangTicks, hangAge, floating, dashing, facing, face = -1, zipOther = -1, zipTicks, boostWait, airborne, unstick;
	private static float wall;

	private HeroMotion() {
	}

	static void clear() {
		// Whoever was in the air falls like everybody else from now on.
		LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
		if (player != null && (hangs() || !mode.isEmpty())) player.setNoGravity(false);
		mode = "";
		speed = Vec3.ZERO;
		anchor = hang = zip = null;
		hangTicks = floating = dashing = facing = zipTicks = boostWait = 0;
		wheel = false;
		keys = 0;
		skillHeld = 0;
		dev.lockout.client.events.HeroHud.wheel(false);
	}

	/** Which hand holds the web. The others only see that the hands take turns. */
	static boolean left(HeroView.Figure f) {
		return f == HeroView.own() ? leftHand : f.anchor != null && (Mth.floor(f.anchor.x * 7) + Mth.floor(f.anchor.z * 5) & 1) == 0;
	}

	static boolean hangs() {
		return hangTicks > 0 && hang != null;
	}

	static String mode() {
		return mode;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		int ticks = tag.getIntOr("ticks", 0);
		LocalPlayer player = Minecraft.getInstance().player;
		switch (what) {
			case "hero_hang" -> {
				if (ticks > 0 && !hangs()) hangFrom = player.position();
				if (ticks <= 0 && hangs()) player.setDeltaMovement(Vec3.ZERO);
				// Somebody who already hangs is led along without any delay.
				if (!hangs() || !tag.getBooleanOr("on", false)) hangAge = 0;
				hang = at;
				hangTicks = ticks;
				if (ticks > 0) set("", null);
			}
			case "hero_shove" -> {
				speed = at;
				if (mode.equals("swing")) release(player);
				speed = at;
			}
			case "hero_float" -> floating = ticks;
			case "hero_dash" -> dashing = ticks;
			case "hero_face" -> {
				face = tag.getIntOr("other", -1);
				facing = ticks;
			}
			case "hero_zip" -> {
				zip = at;
				zipOther = tag.getIntOr("other", -1);
				zipTicks = 45;
				set("", null);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ keys

	private static void say(String what, int value) {
		ClientMatch.send("event", what, value);
	}

	private static void set(String next, Vec3 at) {
		HeroView.Figure f = HeroView.own();
		if (next.equals(mode) && at == null) return;
		mode = next;
		if (f != null) HeroView.mode(f, next, at, EventView.now());
		say("hero_mode:" + next + (at == null ? "" : String.format(Locale.ROOT, ":%.1f,%.1f,%.1f", at.x, at.y, at.z)), 0);
	}

	/** A tap can be over before anybody looks at the key. It counts all the same. */
	public static void tapped(boolean attack) {
		if (attack) attackTap = true;
		else skillTap = true;
	}

	/** Tells the server which keys are down. Not the clicks: a held key means something else than a short one for nearly everybody. */
	static void keys(Input raw) {
		Minecraft client = Minecraft.getInstance();
		if (HeroView.hero() == null) {
			keys = 0;
			return;
		}
		var o = client.options;
		boolean free = client.gui.screen() == null;
		boolean skill = free && (Keys.SKILL.isDown() || skillTap), attack = o.keyAttack.isDown() || attackTap;
		skillTap = attackTap = false;
		skillHeld = skill ? skillHeld + 1 : 0;
		boolean before = wheel;
		wheel = HeroView.hero() == Hero.BATMAN && skillHeld > 6 && !raw.shift();
		if (wheel != before) HeroHud.wheel(wheel);
		int now = !free ? 0 : (attack && !wheel ? Hero.HOLD_PUNCH : 0) | (skill ? Hero.HOLD_SKILL : 0) | (o.keyShift.isDown() ? Hero.HOLD_MOVE : 0) | (raw.jump() ? Hero.HOLD_JUMP : 0)
				| (raw.forward() ? Hero.HOLD_AHEAD : 0) | (raw.left() ? Hero.HOLD_LEFT : 0) | (raw.right() ? Hero.HOLD_RIGHT : 0) | (raw.backward() ? Hero.HOLD_BACK : 0);
		if (now != keys) say("hero_keys", now);
		keys = now;
	}

	/** Walking keys while somebody else moves the body. */
	static Input walk(Input in) {
		keys(in);
		if (HeroView.hero() == null) return in;
		if (hangs() || HeroHud.aiming()) return Input.EMPTY;
		// Sneaking is a power here: no edge holds the feet back, and nobody walks at half speed because of it.
		boolean slime = HeroView.own().slimy(EventView.now());
		return in.shift() && !slime ? new Input(in.forward(), in.backward(), in.left(), in.right(), in.jump(), false, in.sprint()) : in;
	}

	// ------------------------------------------------------------------ every tick

	/** At the end of the player's own tick, when it is clear where the way has led. */
	static void move(LocalPlayer player) {
		Hero hero = HeroView.hero();
		if (hero == null || player.isSpectator() || player.getAbilities().flying) {
			if (!mode.isEmpty()) set("", null);
			speed = Vec3.ZERO;
			return;
		}
		HeroView.Figure f = HeroView.own();
		boolean jump = player.input.keyPresses.jump(), pressed = jump && !jumpHeld;
		jumpHeld = jump;
		jumpGap = pressed ? 0 : jumpGap + 1;
		airborne = player.onGround() ? 0 : airborne + 1;
		if (boostWait > 0) boostWait--;
		if (unstick > 0) unstick--;
		player.fallDistance = 0;
		if (facing > 0) turn(player);
		if (hangs()) {
			hold(player);
			return;
		}
		if (player.isPassenger()) {
			set("", null);
			return;
		}
		if (floating > 0) {
			floating--;
			Vec3 v = player.getDeltaMovement();
			player.setDeltaMovement(v.x * 0.8, Math.max(v.y, -0.02), v.z * 0.8);
		}
		if (dashing > 0) {
			// A thrust does not end in the first breath of air.
			dashing--;
			Vec3 v = player.getDeltaMovement();
			player.setDeltaMovement(v.x / 0.93, v.y + 0.05, v.z / 0.93);
		}
		if (zipTicks > 0) {
			zip(player);
			return;
		}
		switch (hero) {
			case SPIDER -> spider(player, f, jump, pressed);
			case IRON -> fly(player, jump, pressed, 0.52, 1.55, 0.16);
			case SUPERMAN -> fly(player, jump, pressed, 0.7, 2.3, 0.14);
			case FLASH -> flash(player, jump);
			case BATMAN -> batman(player, pressed);
			case VENOM -> {
				if (f.slimy(EventView.now())) creep(player, jump);
				else if (!cling(player, jump, pressed)) set("", null);
			}
			case ANT -> {
				if (f.swarms(EventView.now())) creep(player, jump);
				else set("", null);
			}
			default -> set("", null);
		}
	}

	private static void turn(LocalPlayer player) {
		facing--;
		Entity e = player.level().getEntity(face);
		if (e == null) return;
		Vec3 way = e.getBoundingBox().getCenter().subtract(player.getEyePosition());
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * 0.38F);
		player.setXRot(player.getXRot() + (pitch - player.getXRot()) * 0.3F);
	}

	/** The choreography has the body. It goes to its place softly and stays there. */
	private static void hold(LocalPlayer player) {
		hangTicks--;
		hangAge++;
		Vec3 way = hang.subtract(player.position());
		double most = 4.5;
		Vec3 step = way.scale(hangAge < 6 ? 0.25 + hangAge * 0.08 : 0.72);
		if (step.length() > most) step = step.normalize().scale(most);
		// The next step of the game takes its pull off again.
		player.setDeltaMovement(step);
		player.setNoGravity(true);
		if (hangTicks == 0) player.setNoGravity(false);
	}

	/** Always: whoever is not held any more has to fall again. */
	static void loose(LocalPlayer player) {
		if (!hangs() && player.isNoGravity() && HeroView.own() != null && mode.isEmpty()) player.setNoGravity(false);
	}

	// ------------------------------------------------------------------ in the air

	private static Vec3 wish(LocalPlayer player, boolean jump) {
		Vec3 look = player.getLookAngle(), side = Vec3.directionFromRotation(0, player.getYRot() + 90), goal = Vec3.ZERO;
		var in = player.input.keyPresses;
		if (in.forward()) goal = goal.add(look);
		if (in.backward()) goal = goal.subtract(Vec3.directionFromRotation(0, player.getYRot()));
		if (in.right()) goal = goal.add(side);
		if (in.left()) goal = goal.subtract(side);
		if (jump) goal = goal.add(0, 0.9, 0);
		return goal.lengthSqr() > 0.01 ? goal.normalize() : Vec3.ZERO;
	}

	/** Takes what the last tick really brought, so that a wall takes the speed away and nothing else does. */
	private static void carry(LocalPlayer player) {
		Vec3 real = player.position().subtract(player.xo, player.yo, player.zo);
		if (player.horizontalCollision) speed = new Vec3(Math.abs(real.x) < Math.abs(speed.x) * 0.5 ? real.x : speed.x, speed.y, Math.abs(real.z) < Math.abs(speed.z) * 0.5 ? real.z : speed.z);
		if (player.verticalCollision) speed = new Vec3(speed.x, real.y, speed.z);
	}

	/** Jumping in the air starts it, landing or jumping twice ends it. Sprinting goes flat and very fast. */
	private static void fly(LocalPlayer player, boolean jump, boolean pressed, double slow, double fast, double pull) {
		boolean flies = mode.startsWith("fly");
		if (!flies) {
			if (pressed && airborne > 2 && !player.isInWater() || pressed && player.isInWater()) {
				speed = player.getDeltaMovement().add(0, 0.25, 0);
				boomed = false;
				set("fly", null);
				say("hero_jets", 0);
				HeroCamera.lift(0.7F);
			} else set("", null);
			return;
		}
		if (player.onGround() && EventView.now() - HeroView.own().modeSince > 6 || pressed && jumpGap == 0 && tapped()) {
			set("", null);
			player.setNoGravity(false);
			return;
		}
		carry(player);
		Vec3 wish = wish(player, jump);
		boolean sprint = Minecraft.getInstance().options.keySprint.isDown() || player.isSprinting();
		boolean flat = sprint && player.input.keyPresses.forward();
		double far = flat ? fast : slow;
		// The faster, the wider the curves.
		double turn = flat && speed.length() > slow * 1.3 ? pull * 0.75 : pull;
		speed = speed.lerp(wish.scale(far), wish == Vec3.ZERO ? 0.13 : turn);
		if (wish == Vec3.ZERO) speed = speed.add(0, Math.sin(player.tickCount * 0.12) * 0.004, 0);
		double now = speed.length();
		if (now > 1.15 && !boomed) {
			boomed = true;
			say("hero_boom", 0);
			HeroCamera.lift(1);
			EventCamera.tremble(0.5F);
		} else if (now < 0.7) boomed = false;
		player.setNoGravity(true);
		player.setDeltaMovement(speed);
		set(now > 0.75 ? "fly_fast" : "fly", null);
	}

	private static int lastTap = -100;

	private static boolean tapped() {
		int now = Minecraft.getInstance().player.tickCount;
		boolean twice = now - lastTap < 7;
		lastTap = twice ? -100 : now;
		return twice;
	}

	// ------------------------------------------------------------------ webs

	/** The pull of the ground while swinging, and how far past the middle the hand lets go. */
	private static final double SWING_PULL = 0.082, LET_GO = 0.64;
	private static int soaring, swingAge, wallRush;
	/** How high it swings: every bow leads back up to here, unless one looks up or down. */
	private static double level;

	private static void spider(LocalPlayer player, HeroView.Figure f, boolean jump, boolean pressed) {
		boolean sneak = Minecraft.getInstance().gui.screen() == null && Minecraft.getInstance().options.keyShift.isDown(), thrown = sneak && !sneakHeld;
		sneakHeld = sneak;
		boolean holds = jump || sneak;
		if (mode.equals("swing")) {
			swing(player, holds);
			return;
		}
		if (mode.equals("soar")) {
			soar(player, jump, holds, pressed || thrown);
			return;
		}
		if (cling(player, jump, pressed)) return;
		set("", null);
		if (thrown && player.onGround() && !above(player)) {
			// The first web pulls up from the ground.
			Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot()), v = player.getDeltaMovement();
			player.setDeltaMovement(v.x + ahead.x * 0.5, 0.95, v.z + ahead.z * 0.5);
			HeroCamera.lift(0.5F);
			say("hero_thwip", leftHand ? 1 : 0);
			return;
		}
		if (holds && airborne > 4 && !player.isInWater() && (pressed || thrown || player.getDeltaMovement().y < 0.05)) {
			speed = player.position().subtract(player.xo, player.yo, player.zo);
			swings = 0;
			level = player.getY();
			hook(player);
		}
	}

	/** Where the next bow should lead: where one looks, with a rest of where one already flies. */
	private static Vec3 course(LocalPlayer player) {
		Vec3 look = Vec3.directionFromRotation(0, player.getYRot()), wish = wish(player, false).multiply(1, 0, 1), now = speed.multiply(1, 0, 1);
		Vec3 to = wish.lengthSqr() > 0.01 ? wish.normalize() : look;
		return now.lengthSqr() > 0.05 ? to.scale(0.8).add(now.normalize().scale(0.2)).normalize() : to;
	}

	/**
	 * Looks for something to hold on to: ahead, above, a little to the side of the hand whose turn it is, and high enough that the bow
	 * passes over the ground. Where there is nothing the web goes to the sky, somewhere everybody would swear a house stands.
	 */
	private static void hook(LocalPlayer player) {
		Vec3 eye = player.getEyePosition(), ahead = course(player), side = new Vec3(-ahead.z, 0, ahead.x).scale(leftHand ? -1 : 1);
		// Looking up makes the bow higher, looking down flatter and faster.
		double pitch = Math.clamp(-player.getXRot() / 60.0, -1, 1), rise = 43 + pitch * 14, ground = player.getY() - floor(player, 60);
		Vec3 best = null;
		double most = -99;
		for (double up = 28; up <= 84; up += 7) for (double turn : new double[]{12, 0, 26, -14, 42}) {
			double a = Math.toRadians(up), t = Math.toRadians(turn);
			Vec3 way = ahead.scale(Math.cos(t)).add(side.scale(Math.sin(t))).scale(Math.cos(a)).add(0, Math.sin(a), 0);
			var hit = player.level().clip(new ClipContext(eye, eye.add(way.scale(46)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (hit.getType() == HitResult.Type.MISS) continue;
			Vec3 at = hit.getLocation();
			double far = at.distanceTo(eye), high = at.y - eye.y;
			if (far < 4.5 || high < 3) continue;
			double good = -Math.abs(up - rise) * 0.03 - Math.abs(far - 17) * 0.05 - Math.abs(turn - 12) * 0.015 - Math.max(0, 7 - (at.y - ground)) * 0.4;
			if (good > most) {
				most = good;
				best = at;
			}
		}
		if (best == null) {
			double long_ = 15 + Math.min(1.5, speed.horizontalDistance()) * 4, a = Math.toRadians(rise);
			best = eye.add(ahead.scale(Math.cos(a) * long_)).add(side.scale(2.5)).add(0, Math.sin(a) * long_, 0);
		}
		anchor = best;
		rope = best.distanceTo(eye);
		swingAge = 0;
		say("hero_thwip", leftHand ? 1 : 0);
		mode = "";
		set("swing", anchor);
		HeroCamera.lift(0.25F);
		swings++;
	}

	private static double floor(LocalPlayer player, double most) {
		var hit = player.level().clip(new ClipContext(player.position().add(0, 0.2, 0), player.position().subtract(0, most, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		return hit.getType() == HitResult.Type.MISS ? most : player.getY() - hit.getLocation().y;
	}

	/** Turns the way without making it slower. @param most degrees in this tick */
	private static Vec3 steer(LocalPlayer player, Vec3 v, double most) {
		Vec3 wish = wish(player, false).multiply(1, 0, 1);
		double flat = v.horizontalDistance();
		if (wish.lengthSqr() < 0.01 || flat < 0.05) return v;
		double now = Math.atan2(v.z, v.x), want = Math.atan2(wish.z, wish.x), d = Math.IEEEremainder(want - now, Math.PI * 2);
		// Whoever pulls back brakes instead of turning on the spot.
		if (Math.abs(d) > 2.4) return new Vec3(v.x * 0.96, v.y, v.z * 0.96);
		double a = now + Math.clamp(d * 0.16, -Math.toRadians(most), Math.toRadians(most));
		return new Vec3(Math.cos(a) * flat, v.y, Math.sin(a) * flat);
	}

	/** A pendulum on a rope that is always tight: the body runs along a clean bow and never gets pulled back and forth. */
	private static void swing(LocalPlayer player, boolean holds) {
		carry(player);
		swingAge++;
		Vec3 eye = player.getEyePosition(), out = eye.subtract(anchor);
		if (player.onGround() && swingAge > 3) {
			player.setNoGravity(false);
			set("", null);
			run(player);
			return;
		}
		if (player.horizontalCollision && swingAge > 2 && against(player)) {
			// The wall takes over, and the swing goes on upwards.
			wallRush = (int) Math.clamp(speed.length() * 12, 4, 16);
			set("", null);
			leftHand = !leftHand;
			if (!cling(player, true, false)) release(player);
			return;
		}
		if (!holds) {
			release(player);
			return;
		}
		speed = steer(player, speed.add(0, -SWING_PULL, 0), 4);
		// The legs swing along until it is as fast as a good bow has to be.
		double fast = speed.length();
		Vec3 flat = speed.multiply(1, 0, 1);
		if (flat.lengthSqr() < 0.04) flat = course(player);
		if (fast < 1.2 && player.input.keyPresses.forward()) speed = speed.add(flat.normalize().scale(0.045));
		// Close above the ground the rope gets shorter in time, not at the last moment.
		double low = anchor.y - (player.getY() - floor(player, 24)) - player.getEyeHeight() - 1.1;
		if (rope > low) rope = Math.max(Math.max(3, low), rope - Math.clamp((rope - low) * 0.2, 0.05, 0.5));
		Vec3 line = eye.add(speed).subtract(anchor);
		double far = line.length();
		if (far > rope) {
			Vec3 dir = line.scale(1 / far);
			double before = speed.length(), away = speed.dot(dir);
			if (away > 0) {
				// The fall turns into the bow, only a little of it is lost.
				Vec3 along = speed.subtract(dir.scale(away));
				if (along.length() > 0.05) speed = along.normalize().scale(Mth.lerp(0.75, along.length(), before));
			}
			Vec3 on = eye.add(speed).subtract(anchor);
			double over = on.length() - rope;
			if (over > 0) speed = speed.subtract(on.normalize().scale(Math.min(0.6, over)));
		}
		if (speed.length() > 1.9) speed = speed.normalize().scale(1.9);
		player.setNoGravity(true);
		player.setDeltaMovement(speed);
		Vec3 way = speed.multiply(1, 0, 1);
		double past = way.lengthSqr() < 0.01 ? 0 : out.multiply(1, 0, 1).dot(way.normalize()) / Math.max(1, rope);
		if (past > LET_GO && speed.y > 0 || eye.y > anchor.y - 1 || swingAge > 14 && speed.y > 0 && speed.length() < 0.35 || swingAge > 70) release(player);
	}

	/** Lets go: a last push out of the arm, and then a moment of flying. */
	private static void release(LocalPlayer player) {
		double pitch = Math.clamp(-player.getXRot() / 60.0, -0.6, 1), flat = Math.min(1.5, speed.horizontalDistance() * 1.06);
		Vec3 way = speed.multiply(1, 0, 1);
		way = way.lengthSqr() < 1e-4 ? Vec3.ZERO : way.normalize().scale(flat);
		level += pitch > 0.15 ? pitch * 9 : pitch < -0.15 ? pitch * 14 : 0;
		level = Math.clamp(level, player.getY() - 12, player.getY() + 12);
		double up = speed.y > 0 ? Math.clamp(Math.sqrt(2 * 0.075 * Math.max(0, level - player.getY())), 0.34, 0.98) : speed.y * 0.9;
		speed = new Vec3(way.x, up, way.z);
		soaring = 0;
		set("soar", null);
		leftHand = !leftHand;
		player.setNoGravity(true);
		player.setDeltaMovement(speed);
		if (up > 0.45) {
			HeroCamera.lift(0.35F);
			// Not every time, or it is nothing special any more.
			if (swings % 2 == 0 || up > 0.8) say("hero_flip", swings / 2 % 3);
		}
	}

	/** Between two webs: light, fast, and with time to look around. */
	private static void soar(LocalPlayer player, boolean jump, boolean holds, boolean pressed) {
		carry(player);
		soaring++;
		if (player.onGround() || player.isInWater()) {
			player.setNoGravity(false);
			set("", null);
			if (player.onGround()) run(player);
			return;
		}
		if (player.horizontalCollision && against(player)) {
			wallRush = (int) Math.clamp(speed.length() * 12, 4, 16);
			set("", null);
			if (cling(player, true, false)) return;
			set("soar", null);
		}
		speed = steer(player, new Vec3(speed.x * 0.995, speed.y - (Math.abs(speed.y) < 0.18 ? 0.05 : 0.075), speed.z * 0.995), 5);
		if (player.input.keyPresses.forward() && speed.horizontalDistance() < 0.6) speed = speed.add(Vec3.directionFromRotation(0, player.getYRot()).scale(0.03));
		speed = new Vec3(speed.x, Math.max(speed.y, -2.2), speed.z);
		player.setNoGravity(true);
		player.setDeltaMovement(speed);
		if (pressed && soaring > 2 || holds && soaring > 6 && speed.y < -0.3 && floor(player, 4) > 1.5) hook(player);
	}

	/** Down on the feet and on without stopping. */
	private static void run(LocalPlayer player) {
		double flat = speed.horizontalDistance();
		if (flat < 0.35) return;
		Vec3 way = speed.multiply(1, 0, 1).normalize().scale(Math.min(1.1, flat));
		player.setDeltaMovement(way.x, player.getDeltaMovement().y, way.z);
		if (flat > 0.6) {
			dashing = 5;
			say("hero_roll", 0);
		}
	}

	// ------------------------------------------------------------------ walls and ceilings

	private static boolean against(LocalPlayer player) {
		return side(player, 0.12) != null;
	}

	/** The side on which there is a wall right next to the body, as a direction. */
	private static Vec3 side(LocalPlayer player, double reach) {
		AABB box = player.getBoundingBox().deflate(0.05, 0.25 * player.getScale(), 0.05);
		Vec3 look = Vec3.directionFromRotation(0, player.getYRot()), best = null;
		double most = -9;
		for (Vec3 way : new Vec3[]{new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1)}) {
			if (player.level().noBlockCollision(player, box.move(way.scale(0.05 + reach)))) continue;
			double good = way.dot(look);
			if (good > most) {
				most = good;
				best = way;
			}
		}
		return best;
	}

	private static boolean above(LocalPlayer player) {
		return !player.level().noBlockCollision(player, player.getBoundingBox().deflate(0.1, 0, 0.1).move(0, 0.18, 0));
	}

	/** Hands and feet that stick. @return true while they do */
	private static boolean cling(LocalPlayer player, boolean jump, boolean pressed) {
		if (player.isInWater() || unstick > 0) return false;
		var in = player.input.keyPresses;
		Vec3 v = player.getDeltaMovement();
		boolean ceiling = mode.equals("ceil"), climbs = mode.equals("climb");
		if (ceiling || (climbs || jump) && above(player) && airborne > 2) {
			if (above(player)) {
				if (ceiling && pressed) {
					unstick = 12;
					set("", null);
					player.setNoGravity(false);
					player.setDeltaMovement(v.x, -0.25, v.z);
					return true;
				}
				Vec3 wish = wish(player, false).multiply(1, 0, 1);
				if (in.forward()) wish = Vec3.directionFromRotation(0, player.getYRot()).add(wish);
				if (wish.lengthSqr() > 0.01) wish = wish.normalize().scale(player.isSprinting() ? 0.3 : 0.2);
				player.setDeltaMovement(v.x * 0.5 + wish.x * 0.5, 0.06, v.z * 0.5 + wish.z * 0.5);
				player.setNoGravity(true);
				set("ceil", null);
				return true;
			}
		}
		Vec3 side = side(player, 0.1);
		if (side == null || player.onGround() && !(in.forward() && player.horizontalCollision)) {
			if (climbs && !player.onGround() && in.forward()) {
				// Over the edge at the top.
				player.setNoGravity(false);
				Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
				player.setDeltaMovement(look.x * 0.22, 0.42, look.z * 0.22);
				unstick = 5;
			}
			if (climbs || ceiling) player.setNoGravity(false);
			return false;
		}
		boolean towards = Vec3.directionFromRotation(0, player.getYRot()).dot(side) > 0.3 || wallRush > 0;
		if (!climbs && wallRush <= 0 && !(towards && in.forward() || v.y < -0.1 && towards)) return false;
		if (pressed && climbs) {
			// Off the wall, in whatever direction one looks.
			Vec3 look = player.getLookAngle();
			unstick = 7;
			set("", null);
			player.setNoGravity(false);
			player.setDeltaMovement(look.x * 0.75 - side.x * 0.35, 0.62, look.z * 0.75 - side.z * 0.35);
			return true;
		}
		wall = (float) Math.toDegrees(Math.atan2(-side.x, side.z));
		HeroView.Figure f = HeroView.own();
		f.wall = wall;
		Vec3 along = new Vec3(-side.z, 0, side.x);
		double up = in.forward() ? towards ? player.getXRot() > 50 ? -0.26 : 0.27 : 0 : in.backward() ? -0.24 : 0;
		if (player.isSprinting()) up *= 1.5;
		if (wallRush > 0) {
			// Whoever comes flying runs up the wall first.
			up = Math.max(up, 0.24 + wallRush * 0.045);
			wallRush--;
		}
		Vec3 look = Vec3.directionFromRotation(0, player.getYRot()), right = Vec3.directionFromRotation(0, player.getYRot() + 90);
		double aside = 0;
		if (in.right()) aside += Math.signum(right.dot(along)) * 0.2;
		if (in.left()) aside -= Math.signum(right.dot(along)) * 0.2;
		if (!towards && in.forward()) aside += look.dot(along) * 0.28;
		player.setNoGravity(true);
		player.setDeltaMovement(side.x * 0.08 + along.x * aside, up, side.z * 0.08 + along.z * aside);
		set("climb", null);
		return true;
	}

	/** Slime and ants: over everything, up everything, along the ceiling. */
	private static void creep(LocalPlayer player, boolean jump) {
		Vec3 side = side(player, 0.15);
		var in = player.input.keyPresses;
		Vec3 v = player.getDeltaMovement(), wish = wish(player, false).multiply(1, 0, 1);
		if (wish.lengthSqr() > 0.01) wish = wish.normalize().scale(0.34);
		boolean over = above(player) && (jump || mode.equals("ceil"));
		if (over && !in.backward()) {
			player.setNoGravity(true);
			player.setDeltaMovement(wish.x, 0.05, wish.z);
			mode("ceil");
			return;
		}
		if (side != null && (wish.dot(side) > 0.05 || jump)) {
			player.setNoGravity(true);
			player.setDeltaMovement(wish.x + side.x * 0.05, player.getXRot() > 55 && !jump ? -0.3 : 0.32, wish.z + side.z * 0.05);
			mode("wall");
			return;
		}
		player.setNoGravity(false);
		player.setDeltaMovement(v.x * 0.4 + wish.x * 0.6, v.y, v.z * 0.4 + wish.z * 0.6);
		mode("");
	}

	private static void mode(String next) {
		mode = next;
	}

	// ------------------------------------------------------------------ the fastest one

	private static double run;

	private static void flash(LocalPlayer player, boolean jump) {
		Vec3 real = player.position().subtract(player.xo, player.yo, player.zo), v = player.getDeltaMovement();
		double fast = real.horizontalDistance();
		var in = player.input.keyPresses;
		boolean keys = in.forward() || in.left() || in.right() || in.backward();
		boolean before = mode.equals("slide");
		if (dev.lockout.events.Phase.ghosts(player)) {
			set("", null);
			return;
		}
		// Up a wall as if it was the ground.
		if (player.horizontalCollision && in.forward() && (run > 0.35 || mode.equals("up"))) {
			player.setDeltaMovement(v.x, 0.72, v.z);
			run = Math.max(run, 0.5);
			set("up", null);
			dust(player, real);
			return;
		}
		if (mode.equals("up")) {
			Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
			player.setDeltaMovement(look.x * 0.5, 0.45, look.z * 0.5);
			set("", null);
			return;
		}
		if (fast > 0.32 && keys && !in.jump() && v.y < 0.1) water(player);
		if (player.onGround() && run > 0.42 && !keys && fast > 0.08) {
			// It takes a while until such a speed is gone.
			run *= 0.9;
			Vec3 way = real.multiply(1, 0, 1).normalize().scale(run);
			player.setDeltaMovement(way.x, v.y, way.z);
			set("slide", null);
			dust(player, real);
			return;
		}
		run = Math.max(fast, run * 0.85);
		if (before) set("", null);
		else if (mode.equals("slide")) set("", null);
	}

	private static void dust(LocalPlayer player, Vec3 real) {
		for (int i = 0; i < 4; i++) player.level().addParticle(i == 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.POOF, player.getX() + Math.random() - 0.5, player.getY() + 0.1, player.getZ() + Math.random() - 0.5, -real.x * 0.2, 0.08, -real.z * 0.2);
	}

	/** Water has no time to give way. */
	private static void water(LocalPlayer player) {
		for (int down = 0; down <= 1; down++) {
			BlockPos pos = BlockPos.containing(player.getX(), player.getY() + 0.4 - down, player.getZ());
			var fluid = player.level().getFluidState(pos);
			if (fluid.isEmpty()) continue;
			if (!player.level().getFluidState(pos.above()).isEmpty()) return;
			double top = pos.getY() + fluid.getHeight(player.level(), pos) + 0.01;
			if (player.getY() > top + 0.15 || player.getY() < top - 1.1) return;
			player.setPos(player.getX(), top, player.getZ());
			player.setOnGround(true);
			Vec3 v = player.getDeltaMovement(), look = wish(player, false).multiply(1, 0, 1);
			if (look.lengthSqr() > 0.01) look = look.normalize().scale(Math.max(0.62, run));
			player.setDeltaMovement(look.x, 0, look.z);
			for (int i = 0; i < 6; i++) player.level().addParticle(ParticleTypes.SPLASH, player.getX() + Math.random() - 0.5, top, player.getZ() + Math.random() - 0.5, v.x * 0.5, 0.25, v.z * 0.5);
			return;
		}
	}

	// ------------------------------------------------------------------ cape and hook

	private static void batman(LocalPlayer player, boolean pressed) {
		if (!mode.equals("glide")) {
			if (pressed && airborne > 3 && !player.isInWater()) {
				speed = player.getDeltaMovement();
				set("glide", null);
				HeroCamera.lift(0.4F);
			}
			return;
		}
		if (player.onGround() || player.isInWater()) {
			set("", null);
			player.setNoGravity(false);
			return;
		}
		carry(player);
		Vec3 look = player.getLookAngle(), flat = Vec3.directionFromRotation(0, player.getYRot());
		if (pressed && boostWait == 0) {
			// One beat of the cape.
			speed = new Vec3(flat.x * Math.max(0.75, speed.horizontalDistance() * 1.05), 0.82, flat.z * Math.max(0.75, speed.horizontalDistance() * 1.05));
			boostWait = 18;
			say("hero_boost", 0);
			HeroCamera.lift(0.7F);
		}
		// Height becomes speed and speed becomes height, like with an elytra.
		double fast = speed.horizontalDistance();
		double dive = Math.max(0, -look.y);
		double sink = -0.075 - dive * 0.55 + Math.max(0, look.y) * Math.min(0.5, fast * 0.35);
		double goal = 0.52 + dive * 1.15;
		fast += (goal - fast) * (goal > fast ? 0.06 : 0.018);
		Vec3 dir = speed.multiply(1, 0, 1).normalize().lerp(flat, 0.16).normalize();
		speed = new Vec3(dir.x * fast, speed.y + (sink - speed.y) * (speed.y > 0 ? 0.075 : 0.11), dir.z * fast);
		player.setNoGravity(true);
		player.setDeltaMovement(speed);
	}

	/** On the cable to a wall or to somebody. */
	private static void zip(LocalPlayer player) {
		zipTicks--;
		Entity e = zipOther < 0 ? null : player.level().getEntity(zipOther);
		if (e != null) zip = e.getBoundingBox().getCenter();
		Vec3 way = zip.subtract(player.position().add(0, player.getBbHeight() * 0.6, 0));
		int age = 45 - zipTicks;
		if (age < 4) return;
		boolean stuck = age > 8 && player.position().distanceTo(new Vec3(player.xo, player.yo, player.zo)) < 0.08;
		if (way.length() < (e == null ? 1.5 : 1.1 + e.getBbWidth() / 2) || zipTicks <= 0 || stuck || zipOther >= 0 && e == null) {
			zipTicks = 0;
			player.setNoGravity(false);
			Vec3 flat = way.multiply(1, 0, 1);
			flat = flat.lengthSqr() > 0.01 ? flat.normalize().scale(e == null ? 0.22 : -0.1) : Vec3.ZERO;
			player.setDeltaMovement(flat.x, e == null ? 0.72 : 0.35, flat.z);
			return;
		}
		double fast = Math.min(1.9, 0.5 + (age - 4) * 0.2);
		player.setNoGravity(true);
		player.setDeltaMovement(way.normalize().scale(Math.min(fast, way.length())).add(0, 0.04, 0));
	}
}
