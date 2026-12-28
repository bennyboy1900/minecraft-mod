package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Hoop;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How a hoop goes around somebody. It rolls on the hips without slipping: the place where it touches runs around the body, the rest of it
 * hangs out on the other side, and the hoop itself turns only a little slower than that place does.
 */
final class HoopView {
	private static final float THICK = 0.85F;
	private static final int RISE = 7, FALL = 7, SETTLE = 26;

	private static final class Ring {
		float goal = 0.5F, pace = 0.5F, paceO = 0.5F;
		/** Where the far side is, and how far the hoop itself has turned. In radians. */
		float angle, angleO, spin, spinO, radius = 0.6F, radiusO = 0.6F;
		boolean down;
		int since, thrown = 1000, seen;
		Vec3 lies;
		float jolt, ahead;
		Vec3 last;
	}

	/** Where the hips are pushed to, in the space of the model, and how much of all this there is. */
	private record Look(float x, float z, float much, float time, float pace, float fling) {
	}

	/** Everything that is needed to draw a hoop. */
	private record Lie(Vec3 middle, float radius, float spin, Vec3 axis) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:hoop");
	private static final Map<Integer, Ring> RINGS = new HashMap<>();
	private static float rolled;

	private HoopView() {
	}

	static void clear() {
		RINGS.clear();
		rolled = 0;
	}

	static boolean any() {
		return !RINGS.isEmpty() || Math.abs(rolled) > 0.02F;
	}

	private static SoundEvent wood(String what) {
		return BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("block.bamboo_wood." + what));
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at) {
		if (!what.startsWith("hoop")) return false;
		ClientLevel level = Minecraft.getInstance().level;
		Entity e = level.getEntity(tag.getIntOr("entity", -1));
		if (e == null) return true;
		Ring r = RINGS.computeIfAbsent(e.getId(), id -> new Ring());
		r.seen = 0;
		switch (what) {
			case "hoop" -> {
				boolean down = tag.getBooleanOr("down", false);
				r.goal = (float) tag.getDoubleOr("pace", 0);
				if (down != r.down) {
					r.down = down;
					r.since = 0;
					r.lies = down ? e.position() : null;
					if (!down) r.pace = r.paceO = r.goal;
				}
			}
			case "hoop_throw" -> {
				r.thrown = 0;
				r.goal = 0.45F;
				if (e == Minecraft.getInstance().player) EventCamera.shake(0.45F);
			}
			case "hoop_hit" -> {
				float strong = (float) tag.getDoubleOr("strong", 0.5);
				r.jolt = strong;
				if (at == null) return true;
				for (int i = 0; i < 5; i++) level.addParticle(ParticleTypes.CRIT, at.x, at.y, at.z, level.getRandom().nextGaussian() * 0.35, 0.2, level.getRandom().nextGaussian() * 0.35);
				level.addParticle(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 0, 0, 0);
				ToyView.play(e, wood("hit"), 0.9F, 0.9F + strong * 0.5F);
				ToyView.play(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.5F, 1.2F);
				if (e == Minecraft.getInstance().player) EventCamera.shake(0.12F + 0.2F * strong);
			}
			default -> {
			}
		}
		return true;
	}

	static void tick(ClientLevel level) {
		boolean on = EventView.get("hula_hoop") != null;
		RINGS.entrySet().removeIf(entry -> {
			Ring r = entry.getValue();
			if (!on || !(level.getEntity(entry.getKey()) instanceof Player p) || !p.isAlive() || p.isSpectator() || ++r.seen > 60) return true;
			one(level, p, r);
			return false;
		});
	}

	private static void one(ClientLevel level, Player p, Ring r) {
		r.since++;
		r.thrown++;
		r.jolt *= 0.75F;
		Vec3 went = r.last == null ? Vec3.ZERO : p.position().subtract(r.last).multiply(1, 0, 1);
		r.last = p.position();
		// Swinging from side to side is done with the hips, the feet only shuffle along.
		r.ahead += ((went.length() < 0.03 ? 0 : (float) Math.abs(went.normalize().dot(Vec3.directionFromRotation(0, p.getYRot())))) - r.ahead) * 0.3F;
		r.paceO = r.pace;
		r.angleO = r.angle;
		r.spinO = r.spin;
		r.radiusO = r.radius;
		r.pace += (r.goal - r.pace) * 0.35F;
		if (r.down) {
			// Falls over its edge and comes to rest faster and faster, like a coin.
			if (r.since == FALL + 1) ToyView.play(p, wood("fall"), 0.8F, 1.5F);
			r.angle += 0.35F + 0.05F * r.since;
			return;
		}
		float turn = (float) (Math.PI * 2 / Hoop.period(r.pace)), before = r.angle;
		boolean flies = r.thrown <= Hoop.OUT + Hoop.HOME;
		r.angle += turn;
		float size = p.getBbHeight() / 1.8F, full = (float) Hoop.radius(r.pace) * size, waist = (float) Hoop.WAIST * size;
		// A wall pushes the hoop in on its side.
		Vec3 hips = p.position().add(0, Hoop.HIGH * size, 0), out = way(r.angle);
		double most = full * 2 - waist;
		HitResult wall = level.clip(new ClipContext(hips, hips.add(out.scale(most)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		float room = wall.getType() == HitResult.Type.MISS ? full : Math.max(waist + 0.12F, ((float) wall.getLocation().distanceTo(hips) - 0.06F + waist) / 2);
		if (room < full - 0.05F && !flies) {
			r.radius = Math.min(r.radius, room);
			if (level.getRandom().nextInt(3) == 0) level.addParticle(ParticleTypes.CRIT, wall.getLocation().x, wall.getLocation().y, wall.getLocation().z, -out.x * 0.2, 0.1, -out.z * 0.2);
			if (r.since % 4 == 0) ToyView.play(p, wood("hit"), 0.25F, 1.7F);
		}
		r.radius += (Math.min(full, room) - r.radius) * 0.3F;
		r.spin += turn * (r.radius - waist) / r.radius;
		if (flies) {
			r.spin += 0.35F;
			if (r.thrown == Hoop.OUT + Hoop.HOME) ToyView.play(p, wood("place"), 0.9F, 1.3F);
			return;
		}
		if (Mth.floor(before / Mth.TWO_PI) != Mth.floor(r.angle / Mth.TWO_PI)) {
			ToyView.play(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.1F + 0.16F * r.pace, 0.75F + 0.75F * r.pace);
			ToyView.play(p, wood("step"), 0.25F, 1.2F + 0.6F * r.pace);
		}
	}

	private static Vec3 way(double angle) {
		return new Vec3(Math.cos(angle), 0, Math.sin(angle));
	}

	/** Where the hoop is right now. */
	private static Lie lie(Entity e, Ring r, float partial) {
		float size = e.getBbHeight() / 1.8F, pace = Mth.lerp(partial, r.paceO, r.pace), angle = Mth.lerp(partial, r.angleO, r.angle), spin = Mth.lerp(partial, r.spinO, r.spin), age = r.since + partial;
		Vec3 feet = e.getPosition(partial), out = way(angle);
		float waist = (float) Hoop.WAIST * size;
		if (r.down && r.lies != null) {
			float fall = Math.min(1, age / FALL), radius = 0.62F * size;
			fall *= fall;
			float rest = Math.clamp((age - FALL) / SETTLE, 0, 1), tip = age < FALL ? 0.12F + 0.25F * fall : 0.37F * (1 - rest) * (1 - rest);
			// Whoever walks on leaves it lying where it is.
			Vec3 middle = feet.lerp(r.lies, fall).add(0, Mth.lerp(fall, 0.55F * size, 0.055F) + (age < FALL ? 0 : radius * Mth.sin(tip)), 0);
			return new Lie(middle, radius, spin, axis(out, tip));
		}
		float high = (float) Hoop.HIGH * size;
		if (r.thrown <= Hoop.OUT + Hoop.HOME) {
			float t = r.thrown + partial, near = Style.easeInOut(t / 3), home = Style.easeInOut((t - Hoop.OUT - Hoop.HOME + 4) / 4);
			float radius = (float) Hoop.thrown(t) * size, own = Mth.lerp(partial, r.radiusO, r.radius);
			radius = Mth.lerp(home, Mth.lerp(near, own, radius), own);
			float aside = (own - waist) * Math.max(1 - near, home);
			return new Lie(feet.add(out.scale(aside)).add(0, high, 0), radius, spin, axis(out, 0.05F));
		}
		float radius = Mth.lerp(partial, r.radiusO, r.radius), up = Style.easeOut(age / RISE);
		// The slower, the lower it hangs and the more it staggers.
		float slow = 1 - Math.min(1, pace / 0.55F), drop = slow * slow * 0.36F * size;
		float tip = 0.09F + 0.2F * slow + 0.12F * r.jolt, bob = Mth.sin(angle * 2 + 0.6F) * (0.018F + 0.05F * slow);
		high = Mth.lerp(up, 0.1F, high - drop + bob);
		return new Lie(feet.add(out.scale(radius - waist)).add(0, high - (radius - waist) * Mth.sin(tip), 0), radius, spin, axis(out, tip));
	}

	/** Upright, leaning outwards: the far side is the lower one. */
	private static Vec3 axis(Vec3 out, float tip) {
		return new Vec3(out.x * Math.sin(tip), Math.cos(tip), out.z * Math.sin(tip));
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (RINGS.isEmpty()) return;
		ClientLevel level = Minecraft.getInstance().level;
		RINGS.forEach((id, r) -> {
			Entity e = level.getEntity(id);
			if (e == null || e.isInvisible()) return;
			Lie l = lie(e, r, partial);
			float glow = r.down ? 0 : Math.clamp((Mth.lerp(partial, r.paceO, r.pace) - 0.6F) / 0.35F, 0, 1);
			boolean flies = r.thrown <= Hoop.OUT + Hoop.HOME;
			if (flies) glow = 1;
			int bright = Style.mix(ToyView.RED, 0xFFFF7A2A, glow * 0.6F), light = ToyView.light(e, r.down ? 0.3 : 0.95);
			float tx = (float) l.axis.z, tz = (float) -l.axis.x;
			ToyView.draw(pose, out, camera, l.middle, light, pen -> pen.turn((float) Math.asin(tx), 0, (float) Math.asin(tz)).turn(0, -l.spin, 0)
					// Tape wound around the tube, as on every real one.
					.ring(l.radius * 16, THICK + Math.max(0, l.radius - 1.7F) * 0.22F, l.radius > 3 ? 96 : 64, (u, v) -> Mth.positiveModulo(u * 12 + v * 0.9F, 1) < 0.34F ? ToyView.CREAM : bright));
			shadow(pose, out, camera, l);
			if (r.down) return;
			float strong = glow, turn = r.angle - r.angleO;
			World3D.lights(pose, out, camera, to -> {
				if (flies) band(to, l.middle, l.radius, l.axis, 0.5, 0xFFFFB03A, 0.85F);
				else for (int i = 1; i <= 4; i++) {
					// Where it was a moment ago.
					Vec3 was = way(Mth.lerp(partial, r.angleO, r.angle) - turn * 0.22 * i);
					Vec3 middle = e.getPosition(partial).add(was.scale(l.radius - Hoop.WAIST * e.getBbHeight() / 1.8)).add(0, l.middle.y - e.getPosition(partial).y, 0);
					band(to, middle, l.radius, l.axis, 0.035, Style.mix(0xFFFF6A50, 0xFFFFC040, strong), (0.16F + 0.4F * strong) * (1 - i / 5F));
				}
			});
		});
	}

	private static void band(World3D.Lights to, Vec3 middle, double radius, Vec3 axis, double wide, int color, float alpha) {
		Vec3 a = axis.cross(new Vec3(1, 0, 0)).normalize(), b = axis.cross(a);
		int parts = radius > 3 ? 72 : 40, full = Style.alpha(color, alpha), none = Style.alpha(color, 0);
		for (int i = 0; i < parts; i++) {
			double s = Math.PI * 2 * i / parts, t = Math.PI * 2 * (i + 1) / parts;
			Vec3 p = a.scale(Math.cos(s)).add(b.scale(Math.sin(s))), q = a.scale(Math.cos(t)).add(b.scale(Math.sin(t)));
			to.quad(middle.add(p.scale(radius)), middle.add(q.scale(radius)), middle.add(q.scale(radius - wide)), middle.add(p.scale(radius - wide)), full, none);
			to.quad(middle.add(p.scale(radius)), middle.add(q.scale(radius)), middle.add(q.scale(radius + wide * 0.4)), middle.add(p.scale(radius + wide * 0.4)), full, none);
		}
	}

	/** Its shadow on the ground, piece by piece, so that it goes down steps. */
	private static void shadow(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Lie l) {
		if (l.middle.distanceTo(camera) > 40) return;
		int parts = l.radius > 3 ? 48 : 28;
		Vec3[] at = new Vec3[parts];
		for (int i = 0; i < parts; i++) {
			double a = Math.PI * 2 * i / parts;
			at[i] = World3D.ground(l.middle.add(Math.cos(a) * l.radius, 0.1, Math.sin(a) * l.radius), 3);
		}
		World3D.tints(pose, out, camera, -1, to -> {
			for (int i = 0; i < parts; i++) {
				Vec3 a = at[i], b = at[(i + 1) % parts];
				if (a == null || b == null || Math.abs(a.y - b.y) > 0.01) continue;
				Vec3 in = new Vec3(l.middle.x, 0, l.middle.z), na = a.multiply(1, 0, 1).subtract(in).normalize().scale(0.06), nb = b.multiply(1, 0, 1).subtract(in).normalize().scale(0.06);
				int dark = 0x55000000;
				to.quad(a.subtract(na), b.subtract(nb), b.add(nb), a.add(na), dark, dark);
			}
		});
	}

	// ------------------------------------------------------------------ the body

	static void extract(Player p, AvatarRenderState s) {
		Ring r = RINGS.get(p.getId());
		if (r == null || r.down) {
			s.setData(LOOK, null);
			return;
		}
		s.walkAnimationSpeed *= 0.25F + 0.75F * r.ahead;
		float partial = ToyView.partial(), angle = Mth.lerp(partial, r.angleO, r.angle), much = Style.easeInOut((r.since + partial) / RISE), pace = Mth.lerp(partial, r.paceO, r.pace);
		// The hips push against the side that touches, a little ahead of it. That is what keeps it going.
		Vector3f to = ToyView.inModel(way(angle + Math.PI + 0.5), s.bodyRot);
		s.setData(LOOK, new Look(to.x, to.z, much, EventView.now(), pace, r.thrown > 9 ? 0 : Mth.sin(Mth.PI * Math.min(1, (r.thrown + partial) / 9))));
	}

	static void model(HumanoidModel<?> m, AvatarRenderState s) {
		Look l = s.getData(LOOK);
		if (l == null || s.isCrouching || s.isPassenger) return;
		float wide = (1.5F + 0.5F * l.pace) * l.much, x = l.x * wide, z = l.z * wide * 0.8F;
		// The shoulders stay, the hips go around, the feet stay again.
		m.body.zRot -= x / 12;
		m.body.xRot += z / 12;
		for (var leg : List.of(m.rightLeg, m.leftLeg)) {
			leg.x += x;
			leg.z += z;
			leg.zRot += x / 12;
			leg.xRot -= z / 12;
		}
		m.rightLeg.zRot += 0.07F * l.much;
		m.leftLeg.zRot -= 0.07F * l.much;
		// Arms up and out of the way, as everybody does it.
		float up = 1.32F + 0.07F * Mth.sin(l.time * 0.25F);
		for (int side = -1; side <= 1; side += 2) {
			var arm = side > 0 ? m.leftArm : m.rightArm;
			if (ToyView.works(s, side > 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT)) continue;
			arm.xRot = Mth.lerp(l.much, arm.xRot, -0.32F - 0.05F * l.z);
			arm.yRot = Mth.lerp(l.much, arm.yRot, 0);
			arm.zRot = Mth.lerp(l.much, arm.zRot, -side * (up + 0.09F * l.x * side) * (1 - 0.35F * l.fling));
			// Letting go is done with everything there is.
			arm.xRot -= 0.5F * l.fling;
			arm.zRot -= side * 0.75F * l.fling;
		}
	}

	// ------------------------------------------------------------------ the own view

	private static Ring own() {
		LocalPlayer p = Minecraft.getInstance().player;
		Ring r = p == null ? null : RINGS.get(p.getId());
		return r == null || r.down ? null : r;
	}

	static void frame(float seconds) {
		Ring r = own();
		LocalPlayer p = Minecraft.getInstance().player;
		float goal = 0;
		if (r != null && !EventView.calm()) {
			Vector3f to = ToyView.inModel(way(Mth.lerp(ToyView.partial(), r.angleO, r.angle)), p.getViewYRot(ToyView.partial()));
			goal = to.x * (0.5F + 0.5F * r.pace);
		}
		rolled += (goal - rolled) * (1 - (float) Math.exp(-seconds * 12));
	}

	static float roll() {
		return rolled;
	}

	static Vec3 offset(LocalPlayer p, float partial) {
		Ring r = own();
		if (r == null || EventView.calm()) return Vec3.ZERO;
		return way(Mth.lerp(partial, r.angleO, r.angle) + Math.PI).scale(0.022);
	}

	static void hints(List<EventKeys.Hint> list) {
		var o = Minecraft.getInstance().options;
		LocalPlayer p = Minecraft.getInstance().player;
		Ring r = RINGS.get(p.getId());
		if (r == null) return;
		if (r.down) list.add(new EventKeys.Hint(o.keyShift, "hoop_up"));
		else {
			list.add(new EventKeys.Hint(o.keyLeft.getTranslatedKeyMessage().copy().append(" ↔ ").append(o.keyRight.getTranslatedKeyMessage()), "hoop_swing"));
			if (r.pace > 0.87F) list.add(new EventKeys.Hint(o.keyShift, "hoop_throw"));
		}
	}
}
