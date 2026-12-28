package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.YoYo;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The yo-yo in the left hand, on its way out and back, and the string in between. */
final class YoYoView {
	private static final float BIG = 1.15F, SMALL = 0.62F;

	private static final class Toy {
		int phase, age, seen, caught = 100, hit = 100;
		Vec3 at, before;
		float turn, turnO, spin;
		boolean saws;
		/** Which way the axle points. It turns slowly, a spinning yo-yo is a gyroscope. */
		Vec3 axle = new Vec3(1, 0, 0);
		final ArrayDeque<Vec3> trail = new ArrayDeque<>();
	}

	/** Where the arm goes: to the yo-yo, or how far it is on its way back for the throw. */
	private record Look(Vector3f to, float aim, float windup, boolean here, float tug) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:yo_yo");
	private static final Map<Integer, Toy> TOYS = new HashMap<>();
	private static final Toy REST = new Toy();

	private YoYoView() {
	}

	static void clear() {
		TOYS.clear();
	}

	private static boolean on() {
		EventView.Live l = EventView.get("yo_yo");
		return l != null && l.started() && l.left() > 0;
	}

	/** Everybody has one, even if it has never been thrown. */
	private static Toy toy(Entity e) {
		return !on() || !(e instanceof Player p) || p.isSpectator() || !p.isAlive() ? null : TOYS.getOrDefault(e.getId(), REST);
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at) {
		if (!what.startsWith("yoyo")) return false;
		ClientLevel level = Minecraft.getInstance().level;
		int id = tag.getIntOr("entity", -1);
		Entity e = level.getEntity(id);
		if (e == null || at == null) return true;
		Toy t = TOYS.computeIfAbsent(id, i -> new Toy());
		if (what.equals("yoyo_hit")) {
			t.hit = 0;
			for (int i = 0; i < 6; i++) level.addParticle(ParticleTypes.CRIT, at.x, at.y, at.z, level.getRandom().nextGaussian() * 0.3, level.getRandom().nextGaussian() * 0.3, level.getRandom().nextGaussian() * 0.3);
			level.playLocalSound(at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_CRIT, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.3F, false);
			return true;
		}
		int phase = tag.getIntOr("phase", 0);
		if (phase != t.phase) {
			if (phase == YoYo.HOME) t.caught = 0;
			if (t.phase == YoYo.HOME) {
				t.at = t.before = null;
				t.trail.clear();
			}
			t.phase = phase;
			t.age = 0;
		}
		t.before = t.at == null ? at : t.at;
		t.at = at;
		t.seen = 0;
		t.spin = (float) tag.getDoubleOr("spin", 1);
		t.saws = tag.getBooleanOr("saws", false);
		return true;
	}

	static void tick(ClientLevel level) {
		if (!on()) {
			TOYS.clear();
			return;
		}
		TOYS.entrySet().removeIf(entry -> {
			Toy t = entry.getValue();
			Entity e = level.getEntity(entry.getKey());
			if (e == null) return true;
			t.age++;
			t.caught++;
			t.hit++;
			t.turnO = t.turn;
			if (t.phase == YoYo.HOME || t.at == null) return false;
			// Nothing new for a while: the string hangs straight for as long as it takes.
			if (t.seen++ > 0) t.before = t.at;
			if (t.phase == YoYo.OUT && t.age <= YoYo.WINDUP) return false;
			t.turn += 0.9F + 0.9F * Math.max(0, t.spin);
			t.trail.addFirst(t.at);
			while (t.trail.size() > 7) t.trail.removeLast();
			Vec3 string = t.at.subtract(e.getEyePosition()), wish = string.cross(new Vec3(0, 1, 0));
			if (wish.lengthSqr() > 0.05) {
				wish = wish.normalize();
				if (wish.dot(t.axle) < 0) wish = wish.scale(-1);
				t.axle = t.axle.lerp(wish, 0.35).normalize();
			}
			int id = e.getId();
			var hum = HardwareView.loop(e, "drone", 0.1F, () -> TOYS.containsKey(id) && TOYS.get(id).phase == YoYo.SLEEP);
			if (hum != null) {
				hum.loud = 0.16F;
				hum.tone = 1.1F + 0.7F * Math.max(0, t.spin);
			}
			if (t.phase == YoYo.SLEEP && World3D.ground(t.at, 0.6) != null && level.getRandom().nextInt(2) == 0) level.addParticle(ParticleTypes.CLOUD, t.at.x, t.at.y - 0.2, t.at.z, level.getRandom().nextGaussian() * 0.04, 0.03, level.getRandom().nextGaussian() * 0.04);
			return false;
		});
	}

	// ------------------------------------------------------------------ the thing itself

	/** Two round halves with a gap for the string. The axle is the y axis, everything in pixels. */
	private static void model(Pen pen) {
		for (int side = -1; side <= 1; side += 2) {
			pen.push();
			if (side < 0) pen.turn(Mth.PI, 0, 0);
			pen.lathe(new float[][]{{0.7F, 0.28F}, {3.5F, 0.28F}, {3.9F, 0.6F}, {4.1F, 1.35F}, {3.95F, 2.1F}, {3.4F, 2.65F}, {2.5F, 2.85F}, {2.4F, 2.7F}, {1.2F, 2.75F}, {0, 2.8F}},
					new int[]{ToyView.DEEP, ToyView.DEEP, ToyView.RED, ToyView.RED, ToyView.RED, ToyView.RED, ToyView.CREAM, ToyView.CREAM, ToyView.GOLD}, 18);
			// Rays on the face, so that the turning can be seen.
			for (int i = 0; i < 4; i++) {
				pen.push().turn(0, Mth.HALF_PI * i, 0).box(1.35F, 2.5F, -0.3F, 2.3F, 2.86F, 0.3F, ToyView.RED).pop();
			}
			pen.pop();
		}
		pen.lathe(new float[][]{{0.75F, -0.4F}, {0.75F, 0.4F}}, new int[]{ToyView.STEEL}, 8);
		pen.lathe(new float[][]{{1.5F, -0.28F}, {1.5F, 0.28F}}, new int[]{ToyView.COTTON}, 10);
	}

	/** Where the string begins. In the own view on the line from the eye through the drawn hand. */
	private static Vec3 hand(Entity e, Toy t, float partial) {
		if (ToyView.inside(e)) {
			var client = Minecraft.getInstance();
			var camera = client.gameRenderer.mainCamera();
			float yaw = e.getViewYRot(partial), pitch = e.getViewXRot(partial), wide = (float) (Math.tan(Math.toRadians(client.options.fov().get() / 2.0)) / Math.tan(Math.toRadians(35)));
			Vector3f palm = palm(t, t.age + partial);
			Vec3 ahead = Vec3.directionFromRotation(pitch, yaw), right = Vec3.directionFromRotation(0, yaw + 90), up = right.cross(ahead);
			return camera.position().add(ahead.scale(-palm.z / 16)).add(right.scale(palm.x / 16 * wide)).add(up.scale(palm.y / 16 * wide));
		}
		float yaw = e instanceof Player p ? Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot) : e.getViewYRot(partial);
		double size = e.getBbHeight() / 1.8;
		Vec3 shoulder = e.getPosition(partial).add(Vec3.directionFromRotation(0, yaw - 90).scale(0.33 * size)).add(0, (e.isCrouching() ? 1.15 : 1.36) * size, 0);
		Vec3 to = t.at == null ? Vec3.directionFromRotation(0, yaw) : t.before.lerp(t.at, partial).subtract(shoulder);
		return shoulder.add(to.normalize().scale(0.62 * size));
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (!on()) return;
		ClientLevel level = Minecraft.getInstance().level;
		TOYS.forEach((id, t) -> {
			Entity e = level.getEntity(id);
			if (e == null || t.at == null || t.phase == YoYo.HOME || t.phase == YoYo.OUT && t.age + partial < YoYo.WINDUP) return;
			Vec3 at = t.before.lerp(t.at, partial), hand = hand(e, t, partial);
			if (t.saws) at = at.add(new Vec3(Mth.sin(EventView.now() * 5), Mth.sin(EventView.now() * 7), Mth.cos(EventView.now() * 6)).scale(0.012));
			// Close by it is as small as in the hand, and it leaves from where the hand is drawn and not from where the server thinks it is.
			float away = Style.easeInOut((float) (at.distanceTo(e.getEyePosition(partial)) - 0.7) / 2.6F);
			Vec3 place = ToyView.inside(e) ? hand.add(e.getViewVector(partial).scale(0.25)).lerp(at, away) : at;
			float big = Mth.lerp(away, SMALL, BIG);
			int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at));
			float turn = Mth.lerp(partial, t.turnO, t.turn);
			pose.pushPose();
			pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
			pose.mulPose(new org.joml.Matrix4f().rotation(new org.joml.Quaternionf().rotationTo(0, 1, 0, (float) t.axle.x, (float) t.axle.y, (float) t.axle.z)));
			pose.rotate(Axis.YP.rotation(turn));
			pose.scale(big, big, big);
			out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> model(new Pen(p, buffer, light)));
			pose.popPose();
			string(pose, out, camera, hand, place, t, partial);
			// A red streak behind it, and the shine of something that turns very fast.
			World3D.tints(pose, out, camera, 5, to -> {
				Vec3 from = place;
				int i = 0;
				for (Vec3 next : t.trail) {
					if (i++ == 0) continue;
					if (from.distanceToSqr(next) > 0.002) World3D.ray(to, camera, from, next, 0.2 * (1 - i / 8.0), Style.alpha(0xFFFF6A52, 0.4F * (1 - (i - 1) / 7F)), Style.alpha(0xFFFF6A52, 0.4F * (1 - i / 7F)));
					from = next;
				}
			});
			float fast = Math.clamp(t.spin, 0, 1);
			Vec3 a = t.axle.cross(new Vec3(0, 1, 0)).normalize(), b = t.axle.cross(a);
			World3D.lights(pose, out, camera, to -> {
				for (int i = 0; i < 3; i++) for (int k = 0; k < 7; k++) {
					double s = turn * 0.8 + i * Math.PI * 2 / 3 + k * 0.13, u = s + 0.13, r = 0.27 * big, w = 0.055 * big;
					Vec3 p = a.scale(Math.cos(s)).add(b.scale(Math.sin(s))), q = a.scale(Math.cos(u)).add(b.scale(Math.sin(u)));
					to.quad(place.add(p.scale(r)), place.add(q.scale(r)), place.add(q.scale(r + w)), place.add(p.scale(r + w)), Style.alpha(0xFFFFF2D8, 0.4F * fast * k / 7), Style.alpha(0xFFFFF2D8, 0));
				}
			});
		});
	}

	/** Tight while it pulls, a little loose on the way out. Thin, but never thinner than a pixel. */
	private static void string(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 from, Vec3 to, Toy t, float partial) {
		int parts = 32;
		Vec3 way = to.subtract(from);
		if (way.lengthSqr() < 0.01) return;
		Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize();
		float loose = t.phase == YoYo.OUT ? Math.max(0, 1 - (t.age + partial - YoYo.WINDUP) / 9) * 0.09F : t.phase == YoYo.BACK ? 0.05F : 0.012F;
		Vec3[] at = new Vec3[parts + 1];
		for (int i = 0; i <= parts; i++) {
			double k = i / (double) parts, belly = Math.sin(k * Math.PI);
			at[i] = from.add(way.scale(k)).add(side.scale(belly * loose * Math.sin(k * 9 - EventView.now() * 1.7))).add(0, -belly * way.length() * (t.phase == YoYo.SLEEP ? 0.006 : 0.014), 0);
		}
		World3D.tints(pose, out, camera, 4, lines -> {
			for (int i = 0; i < parts; i++) {
				Vec3 a = at[i], b = at[i + 1], across = b.subtract(a).cross(a.subtract(camera));
				if (across.lengthSqr() < 1e-9) continue;
				across = across.normalize().scale(Math.max(0.011, a.distanceTo(camera) * 0.0016));
				// Twisted out of light and darker cotton.
				int color = World3D.tone(a, i % 2 == 0 ? 0xFFFFFAEE : 0xFFE4D8BE);
				lines.quad(a.subtract(across), b.subtract(across), b.add(across), a.add(across), color, color);
			}
		});
	}

	// ------------------------------------------------------------------ the arm, seen by others

	static void extract(Player p, AvatarRenderState s) {
		Toy t = toy(p);
		if (t == null) {
			s.setData(LOOK, null);
			return;
		}
		float partial = ToyView.partial(), age = t.age + partial;
		boolean out = t.phase != YoYo.HOME;
		float windup = t.phase == YoYo.OUT ? Math.clamp(age < YoYo.WINDUP ? age / YoYo.WINDUP : 1 - (age - YoYo.WINDUP) / 2, 0, 1) : 0;
		Vec3 to = out && t.at != null ? t.before.lerp(t.at, partial).subtract(p.getPosition(partial).add(0, 1.36, 0)) : p.getLookAngle();
		float aim = t.phase == YoYo.OUT ? Style.easeOut((age - YoYo.WINDUP) / 2) : out ? 1 : Math.max(0, 1 - (t.caught + partial) / 6);
		float tug = t.phase == YoYo.BACK ? Mth.sin(Math.min(1, age / 5) * Mth.PI) : 0;
		s.setData(LOOK, new Look(ToyView.inModel(to.normalize(), s.bodyRot), aim, windup, !out || t.phase == YoYo.OUT && age < YoYo.WINDUP, tug));
		if (out) s.leftHandItemState.clear();
	}

	static void model(HumanoidModel<?> m, AvatarRenderState s) {
		Look l = s.getData(LOOK);
		if (l == null) return;
		// Ready in front of the body, the hand turned up.
		m.leftArm.xRot = Mth.lerp(0.75F, m.leftArm.xRot, -0.55F);
		m.leftArm.zRot = -0.06F;
		// Up to the ear, then forward out of the wrist.
		if (l.windup > 0) TempoView.bend(m.leftArm, TempoView.aim(new Vector3f(0.25F, -0.95F, 0.35F), new Vector3f(1, 0, 0.1F), 1), Style.easeInOut(l.windup));
		if (l.aim > 0) TempoView.bend(m.leftArm, TempoView.aim(new Vector3f(l.to).add(0, -0.45F * l.tug, 0), new Vector3f(1, 0.1F, 0.1F), 1), Style.easeInOut(l.aim) * (1 - l.windup));
	}

	/** In the hand of others as long as it is at home. */
	static void skin(HumanoidModel<?> m, AvatarRenderState s, PoseStack pose, SubmitNodeCollector out, int light) {
		Look l = s.getData(LOOK);
		if (l == null || !l.here) return;
		// The model still stands as the last one who was drawn with it.
		((PlayerModel) m).setupAnim(s);
		model(m, s);
		pose.pushPose();
		m.leftArm.translateAndRotate(pose);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> model(new Pen(p, buffer, light).move(1, 11.2F, -1).turn(0, 0, Mth.HALF_PI).size(SMALL)));
		pose.popPose();
	}

	// ------------------------------------------------------------------ the arm, seen by oneself

	/** Pixels from the eye: x to the right, y up, z to the back. */
	private static Vector3f palm(Toy t, float age) {
		Vector3f rest = new Vector3f(-8.6F, -7.6F, -14), ear = new Vector3f(-10.5F, -3.2F, -13), far = new Vector3f(-5.6F, -4.6F, -18), hold = new Vector3f(-7.2F, -5.8F, -15.5F);
		return switch (t.phase) {
			case YoYo.OUT -> age < YoYo.WINDUP ? rest.lerp(ear, Style.easeInOut(age / YoYo.WINDUP)) : age < YoYo.WINDUP + 2 ? ear.lerp(far, Style.easeOut((age - YoYo.WINDUP) / 2)) : far.lerp(hold, Style.easeInOut((age - YoYo.WINDUP - 2) / 6));
			case YoYo.SLEEP -> hold.add(0, Mth.sin(EventView.now() * 0.2F) * 0.15F, 0);
			// A short tug, and it comes.
			case YoYo.BACK -> hold.add(0, 2.4F * Mth.sin(Math.min(1, age / 5) * Mth.PI), 1.5F * Mth.sin(Math.min(1, age / 5) * Mth.PI));
			default -> {
				float back = Math.min(1, (t.caught + ToyView.partial()) / 7), dip = Mth.sin(back * Mth.PI) * 1.6F;
				yield hold.lerp(rest, Style.easeInOut(back)).add(0, -dip, dip * 0.6F);
			}
		};
	}

	/** The left hand is there in addition to whatever the right one does. */
	public static void arm(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body) {
		LocalPlayer me = Minecraft.getInstance().player;
		Toy t = me == null ? null : toy(me);
		if (t == null || body.isInvisible) return;
		float age = t.age + ToyView.partial(), bob = Mth.sin(EventView.now() * 0.08F) * 0.12F;
		Vector3f palm = palm(t, age).add(0, bob, 0), shoulder = new Vector3f(-13.5F, -19, -3);
		HardwareView.limb(pose, out, body.lightCoords, body, true, shoulder, palm, new Vector3f(-1, 0.25F, 0.2F), 0.85F);
		boolean here = t.phase == YoYo.HOME || t.phase == YoYo.OUT && age < YoYo.WINDUP;
		int light = body.lightCoords;
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> {
			Pen pen = new Pen(p, buffer, light);
			// The loop around the finger.
			pen.push().move(palm.x + 0.6F, palm.y + 0.6F, palm.z - 0.3F).turn(0.5F, 0, 0.3F).ring(0.95F, 0.16F, 12, (u, v) -> ToyView.COTTON).pop();
			if (here) model(pen.push().move(palm.x + 1, palm.y + 2.3F, palm.z - 1).turn(0.25F, 0.5F, Mth.HALF_PI - 0.35F).size(0.62F));
		});
	}

	/** Two things in one hand do not work. */
	public static boolean hides(boolean main) {
		LocalPlayer me = Minecraft.getInstance().player;
		return !main && me != null && toy(me) != null;
	}

	static void hints(List<EventKeys.Hint> list) {
		LocalPlayer p = Minecraft.getInstance().player;
		Toy t = toy(p);
		if (t != null) list.add(new EventKeys.Hint(Minecraft.getInstance().options.keyShift, t.phase == YoYo.HOME ? "yoyo_throw" : "yoyo_hold"));
	}
}
