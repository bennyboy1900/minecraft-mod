package dev.lockout.client.events;

import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.events.Hero;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Leaves the head of a hero for the big moments, and opens the view when it gets fast. Only on the screen of the hero. */
final class HeroCamera {
	private static String film = "";
	private static float since, until;
	private static Vec3 place = Vec3.ZERO;
	private static int other = -1;
	private static Vec3 from, target;
	private static float lens;
	/** 0 where a hole is so tight that the camera would sit inside of somebody: then one sees with the own eyes. */
	private static float room = 1;
	private static float wide, lift, punch, roll, jerk, jerkRoll;
	/** Where the hero looked when the picture began: the mouse does not turn the camera while it stands outside. */
	private static float front;
	/** From one picture to the next there is a cut, and not a way back through the own head. */
	private static boolean cut;
	/** The side to which the camera had to step because of a wall. It stays there as long as that works. */
	private static double aside;
	/** Where the other one was last, for the moment after the end. */
	private static Vec3 last;
	/** Where the camera stands right now, or null while one sees with the own eyes. */
	private static Vec3 lensAt;

	private HeroCamera() {
	}

	static void clear() {
		film = "";
		from = last = lensAt = null;
		wide = lift = punch = roll = jerk = 0;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.equals("hero_film")) return false;
		film = tag.getStringOr("shot", "");
		if (film.isEmpty()) return true;
		cut = now < until;
		front = tag.contains("yaw") ? tag.getFloatOr("yaw", 0) : Minecraft.getInstance().player.getYRot();
		aside = 0;
		since = now;
		until = now + tag.getIntOr("ticks", 40);
		place = at;
		other = tag.getIntOr("other", -1);
		from = last = lensAt = null;
		return true;
	}

	/** Somebody who has nothing to do with it stands between the camera and the scene. */
	static boolean blocks(Entity e) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (film.isEmpty() || film.equals("swarm") || lensAt == null || target == null || e == player || e.getId() == other || !(e instanceof net.minecraft.world.entity.LivingEntity)) return false;
		var box = e.getBoundingBox().inflate(0.3);
		if (box.inflate(0.6).contains(lensAt)) return true;
		if (box.clip(lensAt, target).isPresent() || box.clip(lensAt, player.getBoundingBox().getCenter()).isPresent()) return true;
		return last != null && box.clip(lensAt, last).isPresent();
	}

	/** A push for the view when something throws the body up or forward. */
	static void lift(float strong) {
		lift = Math.max(lift, strong);
	}

	static void punch(int ticks) {
		if (ticks > 0) punch = Math.max(punch, 0.1F + ticks * 0.05F);
	}

	/** The senses pull the head to where danger comes from. */
	static void jerk(Vec3 at) {
		LocalPlayer player = Minecraft.getInstance().player;
		Vec3 way = at.subtract(player.getEyePosition());
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		jerkRoll = Mth.wrapDegrees(yaw - player.getYRot()) > 0 ? 1 : -1;
		jerk = 1;
	}

	static boolean filming() {
		return !film.isEmpty();
	}

	// ------------------------------------------------------------------ the own eyes

	static void frame(float seconds) {
		HeroView.Figure f = HeroView.own();
		float fast = 0, tilt = 0;
		if (f != null) {
			float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			Vec3 v = f.before.lerp(f.way, partial);
			fast = (float) Math.clamp((v.length() - 0.28) / 1.3, 0, 1);
			if (f.is(Hero.HULK) && f.air > 3) fast = Math.max(fast, 0.35F);
			double turn = f.before.x * f.way.z - f.before.z * f.way.x;
			if (f.flies() || f.mode.equals("glide") || f.mode.equals("soar")) tilt = (float) Math.clamp(turn * 100 / Math.max(0.2, f.way.horizontalDistance()), -9, 9);
			if (f.mode.equals("swing") && f.anchor != null) {
				Vec3 side = Vec3.directionFromRotation(0, Minecraft.getInstance().player.getYRot() + 90), up = f.anchor.subtract(Minecraft.getInstance().player.getEyePosition()).normalize();
				tilt += (float) up.dot(side) * 5;
			}
		}
		wide = Mth.lerp(1 - (float) Math.exp(-seconds * 4.5F), wide, fast);
		roll = Mth.lerp(1 - (float) Math.exp(-seconds * 5), roll, tilt);
		lift *= (float) Math.exp(-seconds * 3.4F);
		punch *= (float) Math.exp(-seconds * 11);
		jerk *= (float) Math.exp(-seconds * 7);
	}

	static float zoom() {
		boolean calm = EventView.calm();
		return 1 + wide * (calm ? 0.05F : 0.24F) + (calm ? 0 : lift * 0.08F - punch * 0.04F - jerk * 0.02F);
	}

	static float roll() {
		return EventView.calm() || filming() ? 0 : roll + jerk * jerkRoll * 0.8F;
	}

	// ------------------------------------------------------------------ seen from outside

	/** How the two of them stand in the picture. */
	static CameraRig.Shot shot(LocalPlayer player, float seconds, float partial) {
		float now = EventView.now();
		lensAt = null;
		if (film.isEmpty() || player == null) return null;
		if (now >= until || HeroView.hero() == null || !player.isAlive()) {
			film = "";
			until = -100;
			return null;
		}
		// Whoever wants a quiet picture stays in the own head.
		if (EventView.calm()) return null;
		float age = now - since, long_ = until - since, t = Math.min(1, age / long_);
		Vec3 body = player.getPosition(partial).add(0, player.getBbHeight() * 0.6, 0), feet = player.getPosition(partial);
		double size = Math.max(0.8, player.getBbHeight() / 1.8);
		Entity e = other < 0 ? null : player.level().getEntity(other);
		if (e != null) last = e.getPosition(partial).add(0, e.getBbHeight() * 0.5, 0);
		Vec3 them = last;
		// Nothing can hurt now, so nobody has to turn red for it.
		player.hurtTime = 0;
		float yaw = front;
		Vec3 ahead = Vec3.directionFromRotation(0, yaw), side = Vec3.directionFromRotation(0, yaw + 90);
		Vec3 at, to = body;
		float view = 62;
		double pace = 14;
		switch (film) {
			case "orbit" -> {
				double a = Math.toRadians(yaw) + 0.9 + t * 3.6, r = 7.5 - 2.6 * Style.easeInOut(t * 1.2F);
				at = body.add(Math.sin(a) * r, 1.6 - 2.6 * t, Math.cos(a) * r);
				view = 70 - 16 * Style.easeInOut((t - 0.6F) * 2.5F);
			}
			case "orbit_fast" -> {
				double a = Math.toRadians(yaw) + Math.PI + 5.6 * Style.easeInOut(t);
				at = body.add(Math.sin(-a) * 3.4, 0.3 + t, Math.cos(-a) * 3.4);
				view = 74;
			}
			case "side" -> {
				Vec3 middle = them == null ? body : body.lerp(them, 0.5);
				// Whoever is pulled into the ground does not take the camera along.
				middle = new Vec3(middle.x, Math.max(middle.y, feet.y + 0.5), middle.z);
				double far = Math.max(3.6, 2.2 + (them == null ? 0 : body.distanceTo(them)) * 0.85 + (e == null ? 0 : e.getBbHeight() * 0.7)) * (1.12 - 0.25 * t);
				Vec3 line = them == null ? ahead : them.subtract(body).multiply(1, 0, 1).lengthSqr() < 0.04 ? ahead : them.subtract(body).multiply(1, 0, 1).normalize();
				Vec3 across = new Vec3(-line.z, 0, line.x);
				at = middle.add(across.scale(far)).add(line.scale((t - 0.5) * 1.6)).add(0, size < 1 ? 2.6 : 0.35, 0);
				to = middle;
				view = 52;
			}
			case "follow" -> {
				Vec3 thing = them == null ? place : them;
				at = from == null ? body.add(side.scale(2.6)).add(ahead.scale(-1.5)).add(0, 0.8, 0) : from;
				to = thing;
				view = 58;
			}
			case "chest" -> {
				float in = Style.easeInOut(t);
				at = body.add(ahead.scale(3.9 - 2.3 * in)).add(side.scale(0.9 * (1 - in) + 0.25)).add(0, -0.7 + 0.75 * in, 0);
				to = feet.add(0, 1.25 * size, 0);
				view = 60 - 14 * in;
			}
			case "sky" -> {
				at = place.add(ahead.scale(-3.4)).add(side.scale(2.6)).add(0, 0.35, 0);
				to = body.lerp(them == null ? place.add(0, 8, 0) : them, 0.45 + 0.3 * t);
				view = 78;
			}
			case "launch" -> {
				at = place.add(ahead.scale(3.6)).add(side.scale(1.3)).add(0, 0.25, 0);
				to = body;
				view = 74;
			}
			case "impact" -> {
				at = place.add(ahead.scale(-8.5)).add(side.scale(6)).add(0, 1.1 + 2.4 * t, 0);
				to = age < 9 ? body.lerp(place, 0.4) : place.add(0, 1, 0);
				view = 70;
			}
			case "plunge" -> {
				// From behind, so that one looks the same way as he does: first he is small in the sky, then he is there.
				// High enough to see down into the crater.
				at = place.add(ahead.scale(-11)).add(side.scale(2.5)).add(0, 7.5, 0);
				to = body;
				view = 66;
				pace = 22;
			}
			case "throw" -> {
				// Over the shoulder, and it stays there: so one sees how far somebody flies.
				at = place.add(ahead.scale(-5.5 * size)).add(side.scale(3.2 * size)).add(0, 2.4 * size, 0);
				to = (them == null ? body : body.lerp(them, age < 10 ? 0.5 : 0.85)).add(0, 0.4, 0);
				view = 64;
				pace = 9;
			}
			case "low" -> {
				Vec3 thing = them == null ? place : them;
				at = place.add(side.scale(4.6)).add(ahead.scale(2.3 + 1.2 * t)).add(0, 0.45, 0);
				to = body.lerp(thing, 0.35).add(0, 0.5 * size, 0);
				view = 66;
			}
			case "low_front" -> {
				at = feet.add(ahead.scale(2.7)).add(side.scale(0.7 - 1.4 * t)).add(0, 0.3, 0);
				to = body.add(0, 0.35, 0);
				view = 68;
			}
			case "rise" -> {
				double a = Math.toRadians(-yaw) + 0.6 + t * 1.6;
				double r = 4.6 + 3.5 * Style.easeInOut(t);
				at = body.add(Math.sin(a) * r, -2.8 + 4.4 * Style.easeInOut(t * 1.3F), Math.cos(a) * r);
				to = body.add(0, 0.4, 0);
				view = 68;
			}
			case "dive" -> {
				at = body.add(side.scale(2.4)).add(ahead.scale(-2.2)).add(0, 4.6, 0);
				to = body.add(0, -5, 0);
				view = 84;
			}
			case "hero" -> {
				at = feet.add(ahead.scale(4.4)).add(side.scale(-1.6 + 1.1 * t)).add(0, -0.5, 0);
				to = body.add(0, 0.3, 0);
				view = 54;
			}
			case "swarm" -> {
				// So small one sees nothing but dirt. From up here one sees where the ants run, and steers them like with the own eyes.
				Vec3 run = Vec3.directionFromRotation(0, player.getViewYRot(partial));
				at = feet.subtract(run.scale(4.6)).add(0, 4.4, 0);
				to = feet.add(run.scale(1.6)).add(0, 0.5, 0);
				view = 70;
				pace = 12;
			}
			case "above" -> {
				at = body.add(ahead.scale(-4.4)).add(0, 7.4 - 2 * t, 0);
				to = place;
				view = 76;
			}
			case "feast" -> {
				// From the side, so that one sees the mouth and who is in front of it.
				at = feet.add(ahead.scale((1.5 - 0.5 * t) * size)).add(side.scale((1.95 - 0.5 * t) * size)).add(0, 1.35 * size, 0);
				to = feet.add(ahead.scale((0.55 - 0.35 * t) * size)).add(0, (1.1 + 0.2 * t) * size, 0);
				view = 60;
				pace = 9;
			}
			default -> {
				return null;
			}
		}
		// What flies away is watched from one place. The camera only has to stand in the open, not to keep the thing in sight.
		if (film.equals("follow")) at = from == null ? place(player, body, at) : from;
		else at = place(player, film.equals("throw") ? body : film.equals("plunge") ? place.add(0, 2, 0) : film.equals("swarm") ? feet.add(0, 0.5, 0) : to, at);
		at = clear(player, at);
		boolean tight = at.distanceTo(to) < 1.7 && !film.equals("chest") || e != null && e.getBoundingBox().inflate(0.45).contains(at);
		if (from == null) room = tight ? 0 : 1;
		else room = Mth.lerp(1 - (float) Math.exp(-seconds * 9), room, tight ? 0 : 1);
		if (from == null) {
			from = at;
			target = to;
			lens = view;
		} else {
			double k = 1 - Math.exp(-seconds * pace);
			from = film.equals("dive") || film.equals("rise") ? at : from.lerp(at, k);
			target = film.equals("dive") || film.equals("rise") ? to : target.lerp(to, k);
			lens = Mth.lerp((float) k, lens, view);
		}
		// Out of the head in the beginning and back into it at the end, instead of a cut.
		float out = cut ? 1 : Style.easeInOut((age + 1) / 9), back = Style.easeInOut((until - now) / 9), in = Math.min(out, back) * room;
		Vec3 eye = player.getEyePosition(partial), spot = eye.lerp(from, in), way = target.subtract(from).normalize().scale(in).add(player.getViewVector(partial).scale(1 - in));
		if (way.lengthSqr() < 0.01) way = player.getViewVector(partial);
		if (in < 0.25F) return null;
		lensAt = spot;
		return new CameraRig.Shot(spot, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), Mth.lerp(in, Minecraft.getInstance().options.fov().get(), lens));
	}

	/** Not with the lens in high grass or below the surface of something, as long as there is air above. */
	private static Vec3 clear(LocalPlayer player, Vec3 at) {
		for (int i = 0; i < 4; i++) {
			var pos = net.minecraft.core.BlockPos.containing(at.add(0, -0.1, 0));
			var state = player.level().getBlockState(pos);
			if (state.isAir() || state.getFluidState().isEmpty() && !state.getCollisionShape(player.level(), pos).isEmpty()) return at;
			var above = pos.above();
			if (!player.level().getBlockState(above).getCollisionShape(player.level(), above).isEmpty()) return at;
			at = new Vec3(at.x, above.getY() + 0.3, at.z);
		}
		return at;
	}

	/** Never inside of a wall: as far from what it films as there is air, and up a little where a tunnel is too narrow. */
	static Vec3 free(LocalPlayer player, Vec3 from, Vec3 to) {
		double before = aside;
		aside = 0;
		Vec3 at = place(player, from, to);
		aside = before;
		return at;
	}

	private static Vec3 place(LocalPlayer player, Vec3 from, Vec3 to) {
		Vec3 best = null;
		double most = -1, wanted = from.distanceTo(to), turned = 0;
		for (int i = 0; i < 12; i++) {
			// Turned around what it films until there is room. Where it already stands it stays as long as it can, or the picture jumps.
			double a = aside + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 0.5;
			Vec3 off = to.subtract(from).yRot((float) a), goal = from.add(off);
			var hit = player.level().clip(new ClipContext(from, goal, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
			double far = hit.getType() == HitResult.Type.MISS ? wanted : hit.getLocation().distanceTo(from) - 0.3;
			double good = far - Math.abs(Mth.wrapDegrees(Math.toDegrees(a))) / 57.3 * wanted * 0.1 + (i == 0 ? wanted * 0.2 : 0);
			if (good > most) {
				most = good;
				turned = a;
				best = from.add(off.normalize().scale(Math.max(0.6, far)));
			}
			if (i == 0 && far >= wanted * 0.8) break;
		}
		aside = turned;
		if (best != null && best.distanceTo(from) > 2.4) return best;
		most = best == null ? 0 : best.distanceTo(from);
		// At the bottom of a shaft there is only room above.
		Vec3 flat = to.subtract(from).multiply(1, 0, 1);
		flat = flat.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : flat.normalize();
		for (double steep : new double[]{0.9, 1.2, 1.45}) {
			Vec3 off = flat.scale(Math.cos(steep)).add(0, Math.sin(steep), 0);
			double far = Math.max(wanted, 5);
			var hit = player.level().clip(new ClipContext(from, from.add(off.scale(far)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
			if (hit.getType() != HitResult.Type.MISS) far = hit.getLocation().distanceTo(from) - 0.3;
			if (far <= most + 0.5) continue;
			most = far;
			best = from.add(off.scale(far));
		}
		return best;
	}
}
