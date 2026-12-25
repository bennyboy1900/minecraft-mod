package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.core.Pace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What "No Limit" looks like: trails, shock waves, explosions, and the film of the own crash. */
final class Sonic {
	/** A wall of air that somebody broke through. */
	private record Boom(Vec3 pos, Vec3 dir, float at, int stage) {
		float life() {
			return 22 + stage * 5;
		}
	}

	/** @param big size for the picture: grows with the force, but slower */
	private record Blast(Vec3 pos, Vec3 dir, float at, float force, float big, boolean clash, String rubble) {
		float life() {
			return 24 + Math.min(110, Math.max(0, big - 1) * 12);
		}
	}

	/** Ring that is left hanging in the air. */
	private record Ring(Vec3 pos, Vec3 dir, float at, int stage) {
	}

	private record Step(Vec3 pos, float at, int stage) {
	}

	/** The own crash as others would film it. */
	private static final class Film {
		private final Vec3 spot, dir;
		private Vec3 side;
		private final float at, force;
		private Vec3 eye;

		private Film(Vec3 spot, Vec3 dir, Vec3 side, float at, float force) {
			this.spot = spot;
			this.dir = dir;
			this.side = side;
			this.at = at;
			this.force = force;
		}
	}

	private static final int[] COLORS = {0xFFFFFFFF, 0xFFFF9A4A, 0xFF7FD8FF, 0xFF8FC0FF, 0xFFB79CFF, 0xFFD08AFF, 0xFFFF62D2, 0xFFFF5058, 0xFFFFC83D, 0xFF5FFFE0};
	private static final float RING = 16;
	private static final List<Boom> BOOMS = new ArrayList<>();
	private static final List<Blast> BLASTS = new ArrayList<>();
	private static final List<Ring> RINGS = new ArrayList<>();
	private static final Map<Integer, Deque<Step>> TRAILS = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static Film film;
	private static float reached = -100;
	private static int reachedStage;

	private Sonic() {
	}

	static void clear() {
		BOOMS.clear();
		BLASTS.clear();
		RINGS.clear();
		TRAILS.clear();
		film = null;
		reached = -100;
	}

	/** Each stage has a colour of its own, the last ones have all of them. */
	private static int color(int stage, float now, float shift) {
		if (stage < COLORS.length) return COLORS[Math.max(0, stage)];
		return 0xFF000000 | Mth.hsvToRgb(Mth.positiveModulo(now * 0.045F + shift, 1), stage >= Pace.LAST ? 0.45F : 0.7F, 1);
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		LocalPlayer me = Minecraft.getInstance().player;
		Vec3 dir = new Vec3(tag.getDoubleOr("dx", 0), 0, tag.getDoubleOr("dz", 1));
		switch (what) {
			case "boom" -> {
				int stage = tag.getIntOr("stage", 1);
				BOOMS.add(new Boom(at, dir, now, stage));
				double far = me.position().distanceTo(at);
				if (far < 40) EventCamera.shake(Math.min(3, 0.6F + 0.3F * stage));
				if (stage > 2 && far < 12) EventsHud.flash(Style.mix(0xFFFFFFFF, color(stage, now, 0), 0.35F), 200 + stage * 25);
				if (tag.getIntOr("entity", -1) == me.getId()) {
					reached = now;
					reachedStage = stage;
				}
			}
			case "crash" -> {
				float force = (float) tag.getDoubleOr("force", 1), big = (float) Pace.heavy(force);
				boolean clash = tag.getBooleanOr("clash", false);
				BLASTS.add(new Blast(at, dir, now, force, big, clash, rubble(at.add(dir.scale(1.2)))));
				double far = me.position().distanceTo(at);
				EventCamera.shake((float) Math.clamp(force * 1.4 - far * 0.04, 0, 5));
				if (far < 6 + big * 6 && force > 0.75) EventsHud.flash(0xFFFFF0D0, (int) (300 + big * 130));
				if (force < 0.75) return true;
				for (int id : tag.getIntArray("who").orElse(new int[0])) {
					Bodies.tumble(id, now, force);
					TRAILS.remove(id);
					if (id != me.getId()) continue;
					Rush.halt();
					// The first moment on the ground would take away half of the swing.
					me.setOnGround(false);
					// In a clash each one looks at it from the own side.
					Vec3 ahead = clash && me.position().subtract(at).dot(dir) > 0 ? dir.scale(-1) : dir;
					Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
					film = force < 1.1F ? null : new Film(at, ahead, room(at.add(0, 1.5, 0), side) < room(at.add(0, 1.5, 0), side.scale(-1)) ? side.scale(-1) : side, now, force);
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** What the pieces are made of: the wall, or else the ground. */
	private static String rubble(Vec3 at) {
		ClientLevel level = Minecraft.getInstance().level;
		BlockPos pos = BlockPos.containing(at);
		for (int down = 0; down < 5; down++) {
			BlockState state = level.getBlockState(pos.below(down));
			if (!state.isAir() && state.getFluidState().isEmpty() && state.isSolidRender()) return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
		}
		return "minecraft:cobblestone";
	}

	private static double room(Vec3 from, Vec3 way) {
		var hit = Minecraft.getInstance().level.clip(new ClipContext(from, from.add(way.scale(14)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, Minecraft.getInstance().player));
		return hit.getType() == HitResult.Type.MISS ? 14 : hit.getLocation().distanceTo(from);
	}

	// ------------------------------------------------------------------ camera

	/** From the front and to the side: the body comes flying out of the fireball, and the camera keeps ahead of it. */
	static CameraRig.Shot shot(LocalPlayer player, float seconds, float partial) {
		if (film == null) return null;
		float now = EventView.now(), age = now - film.at, back = Bodies.rising(player.getId(), now);
		if (EventView.calm() || !ClientOptions.get().cameraEvents || !player.isAlive() || !Bodies.tumbles(player.getId()) || back > 0.9F) {
			film = null;
			return null;
		}
		Vec3 body = player.getPosition(partial).add(0, 0.9, 0);
		double wide = Math.min(10, film.force);
		Vec3 goal = body.subtract(film.dir.scale(4 + wide * 0.45)).add(film.side.scale(3.2 + wide * 0.35)).add(0, 0.9 - Math.min(2.4, age * 0.05), 0);
		film.eye = film.eye == null ? body.add(film.side.scale(3)).subtract(film.dir.scale(1.5)).add(0, 0.4, 0) : film.eye.lerp(goal, 1 - Math.exp(-seconds * 10));
		Vec3 eye = film.eye;
		var hit = Minecraft.getInstance().level.clip(new ClipContext(body, eye, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.MISS) {
			eye = hit.getLocation().lerp(body, 0.12);
			// Too close to see anything: a cut to the other side, if there is more room.
			if (eye.distanceTo(body) < 2.5 && room(body, film.side.scale(-1)) > room(body, film.side) + 2) {
				film.side = film.side.scale(-1);
				film.eye = null;
			}
		}
		// The body is what matters, but the fire behind it should be in the picture too.
		Vec3 way = body.lerp(film.spot, 0.15 * Math.max(0, 1 - age / 70)).subtract(eye);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		float fov = 62 + 26 * Math.max(0, 1 - age / 8);
		if (back > 0) {
			float k = Style.easeInOut(back / 0.9F);
			eye = eye.lerp(player.getEyePosition(partial), k);
			yaw = Mth.rotLerp(k, yaw, player.getViewYRot(partial));
			pitch = Mth.lerp(k, pitch, player.getViewXRot(partial));
			fov = Mth.lerp(k, fov, Minecraft.getInstance().options.fov().get());
		}
		return new CameraRig.Shot(eye.add(EventCamera.offset(partial)), yaw, pitch, fov);
	}

	static float roll() {
		if (film == null) return 0;
		float age = EventView.now() - film.at;
		return 9 * Mth.sin(age * 0.09F) * Math.max(0, 1 - age / 60);
	}

	static void pictures(List<Identifier> list) {
		if (!EventView.active("no_limit") || EventView.calm()) return;
		int level = film != null ? (int) (6 * Math.max(0, 1 - (EventView.now() - film.at) / 12)) : Math.min(12, Math.round((Rush.shown() - 2.6F) * 1.08F));
		if (level > 0) list.add(Lockout.id("warp_" + level));
	}

	// ------------------------------------------------------------------ tick

	static void tick(ClientLevel level, float now) {
		BOOMS.removeIf(b -> now > b.at + b.life());
		BLASTS.removeIf(b -> now > b.at + b.life());
		RINGS.removeIf(r -> now > r.at + RING);
		for (Blast b : BLASTS) embers(level, b, now - b.at);
		if (!EventView.active("no_limit")) {
			TRAILS.clear();
			return;
		}
		TRAILS.values().forEach(t -> t.removeIf(s -> now > s.at + life(s.stage)));
		TRAILS.values().removeIf(Deque::isEmpty);
		for (var p : level.players()) {
			Vec3 way = p.position().subtract(p.xo, p.yo, p.zo).multiply(1, 0, 1);
			double fast = way.length();
			if (fast < 0.7 || fast > 40 || Bodies.tumbles(p.getId())) continue;
			int stage = Pace.stage(fast);
			if (stage > 0) TRAILS.computeIfAbsent(p.getId(), i -> new ArrayDeque<>()).add(new Step(p.position(), now, stage));
			if (stage >= 5 && Mth.floor(now) % (stage >= 8 ? 2 : 3) == 0) RINGS.add(new Ring(p.position().add(0, 0.95, 0), way.scale(1 / fast), now, stage));
			for (int i = 0; i < Math.min(44, fast * 5); i++) {
				double back = RANDOM.nextDouble();
				Vec3 at = new Vec3(Mth.lerp(back, p.getX(), p.xo), p.getY() + 0.1, Mth.lerp(back, p.getZ(), p.zo)).add(RANDOM.nextGaussian() * 0.15, 0, RANDOM.nextGaussian() * 0.15);
				// Shoes begin to glow, later they burn, and in the end there is only light left of them.
				ParticleOptions type = stage >= 8 && i % 3 == 0 ? ParticleTypes.END_ROD : stage >= 6 && i % 3 == 1 ? ParticleTypes.ELECTRIC_SPARK : fast > 2 ? ParticleTypes.SOUL_FIRE_FLAME : fast > 1.15 ? ParticleTypes.FLAME : ParticleTypes.CLOUD;
				double wild = stage >= 6 ? 0.12 : 0;
				level.addAlwaysVisibleParticle(type, true, at.x, at.y, at.z, RANDOM.nextGaussian() * wild, 0.03 + RANDOM.nextDouble() * wild * 2, RANDOM.nextGaussian() * wild);
			}
		}
	}

	private static float life(int stage) {
		return 8 + stage * 3;
	}

	/** Smoke and sparks that rain down again long after the bang. */
	private static void embers(ClientLevel level, Blast b, float age) {
		if (b.force < 1.8F || age > b.life() * 0.7F) return;
		double wide = b.big * 1.3;
		for (int i = 0; i < Math.min(14, b.big * 1.4); i++) {
			Vec3 at = b.pos.add(RANDOM.nextGaussian() * wide, RANDOM.nextDouble() * b.big * 1.5, RANDOM.nextGaussian() * wide);
			level.addAlwaysVisibleParticle(i % 4 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : i % 4 == 1 ? ParticleTypes.LAVA : i % 4 == 2 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, true, at.x, at.y, at.z, RANDOM.nextGaussian() * 0.05, 0.05 + RANDOM.nextDouble() * 0.1, RANDOM.nextGaussian() * 0.05);
		}
	}

	// ------------------------------------------------------------------ picture

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		for (Boom b : BOOMS) boom(pose, out, camera, b, now);
		for (Blast b : BLASTS) blast(pose, out, camera, b, now - b.at);
		if (!EventView.active("no_limit")) return;
		Minecraft client = Minecraft.getInstance();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true), shown = Rush.shown();
		boolean inside = client.options.getCameraType().isFirstPerson() && CameraRig.shot() == null;
		if (!RINGS.isEmpty()) {
			List<Ring> rings = List.copyOf(RINGS);
			World3D.lights(pose, out, camera, l -> {
				for (Ring r : rings) hoop(l, r, now, inside);
			});
		}
		TRAILS.forEach((id, steps) -> {
			var p = client.level.getEntity(id);
			if (p != null && steps.size() > 0) trail(pose, out, camera, List.copyOf(steps), p.getPosition(partial), now);
		});
		if (shown > 0.55F && film == null) lines(pose, out, camera, now, shown, inside);
		for (var p : client.level.players()) {
			Vec3 way = p.position().subtract(p.xo, p.yo, p.zo).multiply(1, 0, 1);
			if (way.length() > 1.6 && way.length() < 40 && !Bodies.tumbles(p.getId())) head(pose, out, camera, p.getPosition(partial).add(0, 0.95, 0), way.normalize(), (float) way.length(), now, p == client.player && inside);
		}
	}

	private static Vec3 around(Vec3 side, double angle, double radius) {
		return side.scale(Math.cos(angle) * radius).add(0, Math.sin(angle) * radius, 0);
	}

	private static void hoop(World3D.Lights l, Ring r, float now, boolean inside) {
		float t = (now - r.at) / RING;
		if (t < 0 || t > 1) return;
		Vec3 side = new Vec3(-r.dir.z, 0, r.dir.x);
		double wide = (1.2 + Style.easeOut(t) * (1.5 + r.stage * 0.5)) * (inside ? 1.3 : 1), thick = 0.25 + r.stage * 0.05;
		int bright = Style.alpha(color(r.stage, r.at, 0), (1 - t) * (1 - t) * 0.75F), gone = Style.alpha(bright, 0);
		for (int i = 0; i < 28; i++) {
			double a = Math.PI * 2 * i / 28, b = Math.PI * 2 * (i + 1) / 28;
			Vec3 a1 = r.pos.add(around(side, a, wide)), b1 = r.pos.add(around(side, b, wide));
			l.quad(a1, b1, r.pos.add(around(side, b, wide - thick)), r.pos.add(around(side, a, wide - thick)), bright, gone);
			l.quad(a1, b1, r.pos.add(around(side, b, wide + thick * 0.4)), r.pos.add(around(side, a, wide + thick * 0.4)), bright, gone);
		}
	}

	/** Curtains of light over the way that somebody has run. At the very end two spirals wind around it. */
	private static void trail(PoseStack pose, SubmitNodeCollector out, Vec3 camera, List<Step> steps, Vec3 feet, float now) {
		World3D.lights(pose, out, camera, l -> {
			for (int i = 0; i < steps.size(); i++) {
				Step a = steps.get(i);
				boolean newest = i == steps.size() - 1;
				Vec3 end = newest ? feet : steps.get(i + 1).pos;
				float endAt = newest ? now : steps.get(i + 1).at;
				Vec3 way = end.subtract(a.pos);
				if (endAt - a.at > 3 || way.horizontalDistanceSqr() < 0.01 || way.length() > 60) continue;
				Vec3 dir = way.normalize(), side = new Vec3(-dir.z, 0, dir.x).normalize();
				float fa = Math.max(0, 1 - (now - a.at) / life(a.stage)), fb = Math.max(0, 1 - (now - endAt) / life(a.stage));
				int ca = color(a.stage, a.at, 0), cb = color(a.stage, endAt, 0);
				double high = 0.25 + a.stage * 0.17;
				for (int s = -1; s <= 1; s += 2) {
					Vec3 off = side.scale(s * (0.22 + a.stage * 0.05));
					Vec3 a0 = a.pos.add(off).add(0, 0.06, 0), b0 = end.add(off).add(0, 0.06, 0);
					// Bright at the bottom, gone at the top. In between the light gets weaker along the way, so it is cut into pieces.
					int cuts = 4;
					for (int k = 0; k < cuts; k++) {
						double from = k / (double) cuts, to = (k + 1) / (double) cuts;
						float f = Mth.lerp((float) (from + to) / 2, fa, fb);
						int c = Style.mix(ca, cb, (float) from);
						Vec3 p = a0.lerp(b0, from), q = a0.lerp(b0, to);
						l.quad(p, q, q.add(0, high * f, 0), p.add(0, high * f, 0), Style.alpha(c, f * 0.55F), Style.alpha(c, 0));
						l.quad(p, q, q.add(side.scale(s * 0.5)), p.add(side.scale(s * 0.5)), Style.alpha(c, f * 0.4F), Style.alpha(c, 0));
					}
					World3D.ray(l, camera, a0, b0, 0.05 + a.stage * 0.012, Style.alpha(0xFFFFFFFF, fa), Style.alpha(0xFFFFFFFF, fb));
				}
				if (a.stage < 8) continue;
				int turns = 14;
				Vec3 middle = new Vec3(0, 1, 0);
				for (int s = 0; s < 2; s++) for (int k = 0; k < turns; k++) {
					double from = k / (double) turns, to = (k + 1) / (double) turns;
					double w1 = (i + from) * 4.4 + s * Math.PI, w2 = (i + to) * 4.4 + s * Math.PI;
					float f = Mth.lerp((float) from, fa, fb);
					double r = 1.1 + (1 - f) * 1.6;
					World3D.ray(l, camera, a.pos.lerp(end, from).add(middle).add(around(side, w1, r)), a.pos.lerp(end, to).add(middle).add(around(side, w2, r)), 0.09,
							Style.alpha(color(a.stage, a.at, s * 0.5F), f * 0.9F), Style.alpha(color(a.stage, a.at, s * 0.5F), f * 0.9F));
				}
			}
		});
	}

	/** Lines that shoot past the face, and from 700 km/h on a tunnel of them. */
	private static void lines(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float shown, boolean inside) {
		LocalPlayer player = Minecraft.getInstance().player;
		Vec3 v = player.getDeltaMovement().multiply(1, 0, 1);
		Vec3 dir = (v.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, player.getYRot()) : v).normalize();
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		int stage = Pace.stage(shown), count = (int) Math.min(150, (shown - 0.4F) * 20);
		float alpha = Math.min(0.8F, (shown - 0.5F) * 0.7F) * (inside ? 1 : 0.55F);
		World3D.lights(pose, out, camera, l -> {
			for (int i = 0; i < count; i++) {
				double angle = i * 2.399963, r = 2.6 + i * 7 % 11 * 0.45;
				double pass = Mth.frac(now * (0.05 + Math.min(shown, 6) * 0.045) + i * 0.618);
				Vec3 at = camera.add(around(side, angle, r)).add(dir.scale(26 - pass * 36));
				int c = i % 4 == 0 ? 0xFFFFFFFF : color(stage, now, i * 0.02F);
				float soft = alpha * (float) Math.min(1, Math.min(pass, 1 - pass) * 6);
				World3D.ray(l, camera, at, at.add(dir.scale(1.5 + Math.min(shown, 8) * 2.2)), 0.03 + shown * 0.002, Style.alpha(c, soft), Style.alpha(c, 0));
			}
			if (stage < 7 || !inside) return;
			for (int ring = 0; ring < 6; ring++) {
				double pass = Mth.frac(now * 0.11 + ring / 6.0), wide = 5.2 + Math.sin(ring * 2.1) * 0.8;
				float soft = (float) (Math.min(pass, 1 - pass) * 2) * (0.1F + 0.05F * (stage - 6));
				Vec3 middle = camera.add(dir.scale(46 - pass * 50));
				int c = color(stage, now, ring * 0.16F);
				for (int i = 0; i < 26; i++) {
					double a = Math.PI * 2 * i / 26 + ring, b = Math.PI * 2 * (i + 1) / 26 + ring;
					l.quad(middle.add(around(side, a, wide)), middle.add(around(side, b, wide)), middle.add(around(side, b, wide)).add(dir.scale(5)), middle.add(around(side, a, wide)).add(dir.scale(5)), Style.alpha(c, soft), Style.alpha(c, 0));
				}
			}
		});
	}

	/** Hot air piles up in front of the runner like in front of a spaceship. Lightning joins it, and at last the runner is a comet. */
	private static void head(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Vec3 dir, float fast, float now, boolean own) {
		int stage = Pace.stage(fast);
		float heat = Math.min(1, (fast - 1.6F) / 4F);
		int hot = stage < 3 ? 0xFFFFB060 : color(stage, now, 0);
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		int shells = stage >= 7 ? 4 : stage >= 5 ? 3 : 2;
		World3D.lights(pose, out, camera, l -> {
			int parts = 24;
			if (!own) for (int shell = 0; shell < shells; shell++) for (int i = 0; i < parts; i++) {
				double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
				double fa = 1 + 0.08 * Math.sin(now * 2.3 + i * 1.9 + shell), fb = 1 + 0.08 * Math.sin(now * 2.3 + (i + 1) % parts * 1.9 + shell);
				double r1 = 1 + 0.35 * shell, r2 = 1.15 + 0.35 * heat + 0.45 * shell;
				Vec3 tip = at.add(dir.scale(1.5 + 0.25 * shell)), mid = at.add(dir.scale(0.5)), end = at.subtract(dir.scale(1.2 + heat * 1.1 + Math.max(0, stage - 4) * 0.7));
				int c = Style.alpha(shell == 0 ? hot : color(Math.max(stage, 3), now, shell * 0.12F), (0.25F + 0.25F * heat) / (1 + shell * 0.35F));
				l.quad(tip.add(around(side, a, 0.2)), tip.add(around(side, b, 0.2)), mid.add(around(side, b, r1 * fb)), mid.add(around(side, a, r1 * fa)), Style.alpha(0xFFFFFFFF, (0.3F + 0.4F * heat) / (1 + shell * 0.5F)), c);
				l.quad(mid.add(around(side, a, r1 * fa)), mid.add(around(side, b, r1 * fb)), end.add(around(side, b, r2 * fb)), end.add(around(side, a, r2 * fa)), c, Style.alpha(c, 0));
			}
			if (stage < 3) return;
			// Lightning in the hot air, later all around on the ground.
			int bolts = Math.min(14, stage * 3 / 2 - 1);
			for (int bolt = 0; bolt < bolts; bolt++) {
				RandomSource r = RandomSource.create((long) (now / 2) * 31 + bolt * 977L);
				boolean ground = stage >= 7 && bolt % 2 == 0;
				double a = r.nextDouble() * Math.PI * 2;
				Vec3 from = ground ? at.add(side.scale(Math.cos(a))).add(dir.scale(Math.sin(a) + (own ? 5 : 0))) : at.add(dir.scale(own ? 4 : 1)).add(around(side, a, 1.6));
				Vec3 way = ground ? side.scale(Math.cos(a)).add(dir.scale(Math.sin(a))).add(0, -0.12, 0) : dir.scale(own ? 1.2 : -1);
				for (int k = 0; k < (ground ? 8 : 6); k++) {
					Vec3 to = from.add(way).add(r.nextGaussian() * 0.45, r.nextGaussian() * 0.35, r.nextGaussian() * 0.45);
					World3D.ray(l, camera, from, to, 0.16, Style.alpha(hot, 0.7F), Style.alpha(hot, 0.7F));
					World3D.ray(l, camera, from, to, 0.05, 0xFFFFFFFF, 0xFFFFFFFF);
					from = to;
				}
			}
			if (stage < 8 || own) return;
			for (int i = 0; i < 12; i++) {
				double a = Math.PI * 2 * i / 12 + now * 0.13, far = 2.2 + 1.6 * Math.abs(Math.sin(now * 0.37 + i * 2.7)) + (stage - 8) * 0.8;
				World3D.ray(l, camera, at.add(around(side, a, 0.5)), at.add(around(side, a, far)).subtract(dir.scale(1.5)), 0.22, Style.alpha(color(stage, now, i / 12F), 0.8F), Style.alpha(hot, 0));
			}
		});
		if (own || stage < 6) return;
		World3D.flare(pose, out, camera, at.add(dir.scale(0.6)), 1.2F + (stage - 5) * 0.55F, Style.alpha(0xFFFFFFFF, 0.55F), Style.alpha(hot, 0));
		World3D.flare(pose, out, camera, at, 2 + (stage - 5) * 1.3F, Style.alpha(hot, 0.4F), Style.alpha(hot, 0));
	}

	/** The cone of air that everybody knows from jets, with a wave over the ground, and later with a dome and light up to the sky. */
	private static void boom(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Boom b, float now) {
		float age = now - b.at, t = age / b.life();
		if (t < 0 || t > 1) return;
		float fade = 1 - t, grow = Style.easeOut(t);
		int tone = color(b.stage, b.at, 0);
		Vec3 side = new Vec3(-b.dir.z, 0, b.dir.x);
		int rings = Math.min(9, 2 + b.stage);
		World3D.lights(pose, out, camera, l -> {
			for (int ring = 0; ring < rings; ring++) {
				double r = (0.8 + grow * (4 + Math.min(8, b.stage) * 3)) * (1 - ring * 0.8 / rings);
				Vec3 middle = b.pos.subtract(b.dir.scale(ring * 1.4 - grow * 2));
				int c = Style.alpha(Style.mix(0xFFEAF8FF, tone, ring / (float) rings), fade * 0.7F);
				for (int i = 0; i < 36; i++) {
					double a = Math.PI * 2 * i / 36, k = Math.PI * 2 * (i + 1) / 36;
					Vec3 back = middle.subtract(b.dir.scale(0.7 + b.stage * 0.08));
					l.quad(middle.add(around(side, a, r)), middle.add(around(side, k, r)), back.add(around(side, k, r * 0.78)), back.add(around(side, a, r * 0.78)), c, Style.alpha(tone, 0));
				}
			}
			if (b.stage < 4) return;
			wave(l, b.pos.add(0, -0.8, 0), Style.easeOut(Math.min(1, t * 1.4F)) * (5 + b.stage * 2.4), 1 + b.stage * 0.3, Style.alpha(tone, fade * 0.8F));
			if (b.stage < 6) return;
			dome(l, b.pos.add(0, -0.9, 0), grow * (3 + b.stage * 1.5), Style.alpha(tone, fade * fade * 0.5F));
			RandomSource r = RandomSource.create((long) (b.at * 100));
			float beam = Math.max(0, 1 - age / (10 + b.stage * 2));
			for (int i = 0; i < b.stage - 4 && beam > 0; i++) {
				double a = r.nextDouble() * Math.PI * 2, far = 1.5 + r.nextDouble() * b.stage;
				bolt(l, camera, b.pos.add(Math.cos(a) * far, 45, Math.sin(a) * far), b.pos.add(Math.cos(a) * far, -0.9, Math.sin(a) * far), r.nextLong() + (long) (age / 3), 0.3, Style.alpha(color(b.stage, b.at, i * 0.13F), beam));
			}
		});
		if (b.stage < 6) return;
		World3D.flare(pose, out, camera, b.pos, b.stage * 2.2F * Math.max(0, 1 - age / 10), 0xFFFFFFFF, Style.alpha(tone, 0));
	}

	/** A wave over the ground: a sharp edge outside, and inside it fades away. */
	private static void wave(World3D.Lights l, Vec3 at, double far, double thick, int color) {
		if (far <= 0) return;
		Vec3 x = new Vec3(1, 0, 0), up = new Vec3(0, Math.min(2.5, thick * 0.4), 0);
		for (int i = 0; i < 48; i++) {
			double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
			Vec3 pa = new Vec3(Math.cos(a), 0, Math.sin(a)), pb = new Vec3(Math.cos(b), 0, Math.sin(b));
			Vec3 oa = at.add(pa.scale(far)), ob = at.add(pb.scale(far));
			l.quad(oa, ob, at.add(pb.scale(Math.max(0, far - thick * 2))), at.add(pa.scale(Math.max(0, far - thick * 2))), color, Style.alpha(color, 0));
			l.quad(oa, ob, ob.add(up), oa.add(up), color, Style.alpha(color, 0));
		}
	}

	/** Pressed air as half a ball: hardly there in the middle, bright along the ground. */
	private static void dome(World3D.Lights l, Vec3 at, double wide, int color) {
		int rows = 7, parts = 30;
		for (int row = 0; row < rows; row++) {
			double low = Math.PI / 2 * row / rows, high = Math.PI / 2 * (row + 1) / rows;
			int c1 = Style.alpha(color, (float) Math.pow(1 - row / (double) rows, 1.6)), c2 = Style.alpha(color, (float) Math.pow(1 - (row + 1) / (double) rows, 1.6));
			for (int i = 0; i < parts; i++) {
				double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
				l.quad(ball(at, a, low, wide), ball(at, b, low, wide), ball(at, b, high, wide), ball(at, a, high, wide), c1, c2);
			}
		}
	}

	private static Vec3 ball(Vec3 at, double turn, double lift, double wide) {
		return at.add(Math.cos(turn) * Math.cos(lift) * wide, Math.sin(lift) * wide, Math.sin(turn) * Math.cos(lift) * wide);
	}

	private static void bolt(World3D.Lights l, Vec3 camera, Vec3 from, Vec3 to, long seed, double width, int color) {
		RandomSource r = RandomSource.create(seed);
		int parts = 12;
		double wild = from.distanceTo(to) * 0.03;
		Vec3 last = from;
		for (int i = 1; i <= parts; i++) {
			Vec3 next = i == parts ? to : from.lerp(to, i / (double) parts).add(r.nextGaussian() * wild, 0, r.nextGaussian() * wild);
			World3D.ray(l, camera, last, next, width * 3, Style.alpha(color, 0.5F), Style.alpha(color, 0.5F));
			World3D.ray(l, camera, last, next, width, Style.alpha(0xFFFFFFFF, (color >>> 24) / 255F), Style.alpha(0xFFFFFFFF, (color >>> 24) / 255F));
			last = next;
		}
	}

	/** Fireball, dome of pressed air, waves on the ground, glowing pieces, whole blocks, and a mushroom for the big ones. */
	private static void blast(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Blast b, float age) {
		float t = age / b.life();
		if (t < 0 || t > 1) return;
		float big = b.big, fade = 1 - t, grow = Style.easeOut(Math.min(1, age / (10 + big * 3)));
		int cold = b.clash ? 0xFF7FB8FF : 0xFFFFB060;
		// The first blink: a white ball, and a line of light across like in a lens.
		float blink = Math.max(0, 1 - age / 9);
		World3D.flare(pose, out, camera, b.pos, big * 9 * blink, Style.alpha(0xFFFFFFFF, clear(camera, b.pos, big * 5)), Style.alpha(cold, 0));
		RandomSource r = RandomSource.create((long) (b.at * 100));
		int balls = (int) (10 + big * 5);
		for (int i = 0; i < balls; i++) {
			double a = r.nextDouble() * Math.PI * 2, h = r.nextDouble() * 1.2 - 0.2, far = 0.35 + r.nextDouble() * 0.65, size = 0.6 + r.nextDouble() * 0.7;
			Vec3 at = b.pos.add(new Vec3(Math.cos(a), h, Math.sin(a)).scale(grow * far * (1.2 + big * 1.7))).add(0, t * big * (0.5 + far), 0);
			float own = Math.max(0, 1 - t * (float) (1.1 + far * 0.9)), wide = (float) (size * (1 + big * 0.55) * (0.5 + grow * 0.5));
			int color = b.clash && i % 3 == 0 ? t < 0.25F ? 0xFFD8F0FF : 0xFF5088FF : t < 0.15F ? 0xFFFFF0B0 : t < 0.4F ? 0xFFFF9A30 : 0xFFD03A10;
			own *= clear(camera, at, wide);
			World3D.flare(pose, out, camera, at, wide, Style.alpha(color, own * 0.7F), Style.alpha(0xFFB02808, 0));
			// The heart of each cloud stays hot for longer than its edge.
			World3D.flare(pose, out, camera, at, wide * 0.45F, Style.alpha(0xFFFFE8A0, own * own * 0.8F), Style.alpha(color, 0));
		}
		// From the inside there would be nothing but white.
		float seen = clear(camera, b.pos, 4 + big * 2);
		World3D.lights(pose, out, camera, l -> {
			RandomSource s = RandomSource.create((long) (b.at * 100) + 7);
			Vec3 ground = b.pos.add(0, -0.7, 0);
			if (blink > 0) {
				Vec3 across = b.pos.subtract(camera).cross(new Vec3(0, 1, 0));
				if (across.lengthSqr() > 0.001) {
					across = across.normalize().scale(big * 16 * (0.4 + blink * 0.6));
					World3D.ray(l, camera, b.pos, b.pos.add(across), big * 0.45 * blink, Style.alpha(0xFFFFFFFF, blink), Style.alpha(cold, 0));
					World3D.ray(l, camera, b.pos, b.pos.subtract(across), big * 0.45 * blink, Style.alpha(0xFFFFFFFF, blink), Style.alpha(cold, 0));
				}
			}
			for (int i = 0; i < (b.clash ? 5 : 3); i++) {
				double wave = Style.easeOut(Math.min(1, age / (16 + big * 4) - i * 0.12F)) * (4 + big * 6);
				if (wave > 0) wave(l, ground.add(0, i * 0.35, 0), wave, 1 + big * 0.3, Style.alpha(i % 2 == 1 ? cold : 0xFFFFE8C0, fade * fade * 0.8F * seen));
			}
			if (b.force > 1.8F) dome(l, ground, Style.easeOut(Math.min(1, age / (9 + big * 1.6F))) * (3 + big * 3.4), Style.alpha(Style.mix(0xFFFFFFFF, cold, 0.4F), (float) Math.pow(Math.max(0, 1 - age / (14 + big * 2.2F)), 1.5) * 0.6F * seen));
			int pieces = (int) (12 + big * 9);
			for (int i = 0; i < pieces; i++) {
				double a = s.nextDouble() * Math.PI * 2, wide = (0.25 + s.nextDouble() * 0.5) * (0.6 + big * 0.25), up = (0.4 + s.nextDouble() * 0.8) * (0.6 + big * 0.2);
				if (age <= 2.2F) continue;
				Vec3 here = flown(b.pos, a, wide, up, age), old = flown(b.pos, a, wide, up, age - 2.6F);
				World3D.ray(l, camera, old, here, 0.09 + big * 0.02, 0x00FF6A20, Style.alpha(i % 3 == 0 ? cold : 0xFFFFD890, fade));
			}
			if (b.clash) {
				// Two walls of air that ran into each other stand up as one great ring between the players.
				Vec3 side = new Vec3(-b.dir.z, 0, b.dir.x);
				for (int k = 0; k < 3; k++) {
					double wide = Style.easeOut(Math.min(1, Math.max(0, age - k * 3) / (14 + big * 2))) * (3 + big * (3.6 - k * 0.8));
					int c = Style.alpha(k == 1 ? 0xFFFFB060 : 0xFFBFE4FF, fade * fade * 0.8F * seen);
					for (int i = 0; i < 48; i++) {
						double a = Math.PI * 2 * i / 48, z = Math.PI * 2 * (i + 1) / 48;
						l.quad(b.pos.add(around(side, a, wide)), b.pos.add(around(side, z, wide)), b.pos.add(around(side, z, wide * 0.82)), b.pos.add(around(side, a, wide * 0.82)), c, Style.alpha(c, 0));
					}
				}
			}
			if (b.force < 2.6F) return;
			// Light up to the sky that can be seen from everywhere.
			float beam = Math.max(0, 1 - age / (18 + big * 2));
			if (beam > 0) {
				World3D.ray(l, camera, b.pos, b.pos.add(0, 120, 0), big * 0.8 * beam, Style.alpha(cold, beam * seen), Style.alpha(cold, 0));
				World3D.ray(l, camera, b.pos, b.pos.add(0, 120, 0), big * 0.25 * beam, Style.alpha(0xFFFFFFFF, beam * seen), Style.alpha(0xFFFFFFFF, 0));
			}
			if (b.force < 6) return;
			float storm = Math.max(0, 1 - age / (30 + big * 2));
			for (int i = 0; i < Math.min(12, big * 0.8) && storm > 0; i++) {
				double a = s.nextDouble() * Math.PI * 2, far = (0.6 + s.nextDouble()) * big * 1.6;
				// Not all at once: each one flickers on its own.
				if ((int) (age / 3 + i * 1.7) % 3 != 0) continue;
				Vec3 foot = ground.add(Math.cos(a) * far, 0, Math.sin(a) * far);
				bolt(l, camera, b.pos.add(Math.cos(a) * far * 0.3, 30 + big * 2, Math.sin(a) * far * 0.3), foot, s.nextLong() + (long) (age / 2), 0.14 + big * 0.02, Style.alpha(i % 2 == 0 ? 0xFFB79CFF : cold, storm));
			}
		});
		if (b.force > 1.5F) for (int i = 0; i < Math.min(34, 5 + big * 2.4); i++) {
			double a = r.nextDouble() * Math.PI * 2, wide = (0.15 + r.nextDouble() * 0.45) * (0.6 + big * 0.16), up = (0.4 + r.nextDouble() * 0.7) * (0.6 + big * 0.14);
			float size = (float) (0.25 + r.nextDouble() * 0.55) * Math.min(1, fade * 4), spin = r.nextFloat() * 40 - 20;
			World3D.block(pose, out, camera, flown(b.pos, a, wide, up, age), b.rubble, size, size, size, age * spin, age * spin * 0.7F);
		}
		if (b.force < 2.6F) return;
		float rise = Style.easeOut(t) * (4 + big * 4.5F), cap = 1.5F + big * 1.5F * Style.easeOut(Math.min(1, t * 1.6F));
		for (int i = 0; i < 26; i++) {
			double a = Math.PI * 2 * i / 26 + t;
			float roll = 0.8F + 0.2F * Mth.sin(i * 2.4F + age * 0.25F);
			World3D.flare(pose, out, camera, b.pos.add(Math.cos(a) * cap * roll, rise + roll * 1.2, Math.sin(a) * cap * roll), big * 0.62F, Style.alpha(Style.mix(0xFFFFB040, 0xFF802010, t), fade * 0.6F * seen), 0x00802010);
			World3D.flare(pose, out, camera, b.pos.add(Math.cos(a) * cap * 0.5 * roll, rise + big * 0.5 * roll, Math.sin(a) * cap * 0.5 * roll), big * 0.5F, Style.alpha(Style.mix(0xFFFFE090, 0xFFA03010, t), fade * 0.5F * seen), 0x00802010);
			World3D.flare(pose, out, camera, b.pos.add(Math.cos(a * 3) * cap * 0.28, rise * (i / 26F), Math.sin(a * 3) * cap * 0.28), big * 0.4F, Style.alpha(Style.mix(0xFFFFD070, 0xFF802010, t), fade * 0.6F * seen), 0x00802010);
		}
	}

	/** Light that surrounds the camera is thinned out. */
	private static float clear(Vec3 camera, Vec3 at, double wide) {
		return (float) Math.clamp(camera.distanceTo(at) / (wide * 1.8), 0.12, 1);
	}

	private static Vec3 flown(Vec3 from, double turn, double wide, double up, float age) {
		return from.add(Math.cos(turn) * wide * age, up * age - 0.022 * age * age, Math.sin(turn) * wide * age);
	}

	// ------------------------------------------------------------------ display

	static void draw(Draw d) {
		float shown = Rush.shown(), now = EventView.now();
		int kmh = Pace.shown(shown), stage = Pace.stage(shown);
		if (kmh < 12 || film != null) return;
		int color = stage == 0 ? shown > 0.6F ? Style.GOLD : Style.WARM : color(stage, now, 0);
		float wild = EventView.calm() ? 0 : Math.min(3.5F, Math.max(0, shown - 0.8F)), jitter = wild * Mth.sin(now * 3.1F);
		float size = 1.3F + Math.min(1.9F, shown * 0.35F) + Math.clamp((shown - 5.5F) * 0.09F, 0, 0.75F), y = d.height() - 78 - Math.max(0, size - 3.2F) * 9;
		d.centeredShadowed(Component.literal(kmh + " km/h"), d.width() / 2F + jitter, y + (stage >= 8 ? wild * 0.4F * Mth.sin(now * 4.3F) : 0), size, color);
		// One field for each stage.
		float wide = 9, left = d.width() / 2F - Pace.LAST * wide / 2;
		for (int i = 0; i < Pace.LAST; i++) {
			double part = Math.clamp((shown - Pace.from(i)) / (Pace.from(i + 1) - Pace.from(i)), 0, 1);
			d.rect(left + i * wide, y - 6, wide - 1.5F, 2.5F, 0x70000000);
			if (part > 0) d.rect(left + i * wide, y - 6, (float) ((wide - 1.5F) * part), 2.5F, color(i + 1, now, i * 0.03F));
		}
		float age = now - reached;
		if (reachedStage < 5 || age < 0 || age > 34) return;
		float in = Style.easeBack(Math.min(1, age / 6)), gone = Math.min(1, (34 - age) / 8);
		d.centeredShadowed(Component.translatable("event.lockout.no_limit.stage" + reachedStage), d.width() / 2F, d.height() * 0.24F, (EventView.calm() ? 2.4F : 1 + 1.6F * in), Style.alpha(color(reachedStage, now, 0), gone));
	}
}
