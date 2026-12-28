package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.Pogo;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** How somebody jumps on a pogo stick, because players move themselves in Minecraft, and what it looks like. */
final class PogoView {
	/** Pixels: how far the foot sticks out of the housing, and how much of that the spring gives at most. */
	private static final float FOOT = 5.5F, GIVE = 3.5F;
	/** In front of the body, where the hands hold it. */
	private static final float AHEAD = 3.6F, BAR = 13;

	private static final class Rider {
		float spring, springO, speed, leanX, leanXO, leanZ, leanZO;
		boolean ground = true, stomps, stompsO;
		int contact, air, charge, whirl = 100;
		double fell;
		Vec3 last;
		Vec3 went = Vec3.ZERO;
	}

	private record Look(float spring, float leanX, float leanZ, float air, float stomp) {
	}

	private record Wave(Vec3 at, float since, float far) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:pogo");
	private static final Map<Integer, Rider> RIDERS = new HashMap<>();
	private static final List<Wave> WAVES = new ArrayList<>();

	private static Input raw = Input.EMPTY;
	private static boolean riding, stomp, charged, shiftHeld;
	private static int contact, air, level, pressed = 100;
	private static double fromY, vx, vz;
	private static float zoomed, rolled;

	private PogoView() {
	}

	static void clear() {
		RIDERS.clear();
		WAVES.clear();
		riding = stomp = charged = false;
		contact = air = level = 0;
		vx = vz = 0;
		zoomed = rolled = 0;
	}

	static boolean any() {
		return riding || Math.abs(zoomed) > 0.002F || Math.abs(rolled) > 0.02F;
	}

	private static boolean fits(Player p) {
		return p.isAlive() && !p.isSpectator() && !p.isPassenger() && !p.isInWater() && !p.isInLava() && !p.onClimbable() && !p.isFallFlying() && !p.isSleeping() && !p.getAbilities().flying;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.startsWith("pogo_")) return false;
		ClientLevel level = Minecraft.getInstance().level;
		Entity e = level.getEntity(tag.getIntOr("entity", -1));
		if (e == null) return true;
		if (what.equals("pogo_jump")) {
			Rider r = RIDERS.get(e.getId());
			if (r != null) r.charge = tag.getIntOr("value", 0);
			boing(e, tag.getIntOr("value", 0));
		} else if (at != null) {
			float high = (float) tag.getDoubleOr("high", 0);
			WAVES.add(new Wave(at, now, 1.8F + Math.min(2.6F, high * 0.25F)));
			double near = Minecraft.getInstance().player.position().distanceTo(at);
			EventCamera.shake((float) Math.clamp((0.2 + high * 0.07) * (1 - near / 12), 0, 0.8));
		}
		return true;
	}

	/** Higher for every charge, so that one hears how full the spring is. */
	private static void boing(Entity e, int charge) {
		ToyView.play(e, SoundEvents.SLIME_JUMP, 0.55F, 0.9F + charge * 0.16F);
		ToyView.play(e, SoundEvents.IRON_TRAPDOOR_OPEN, 0.18F, 1.7F + charge * 0.06F);
		if (charge > 1) ToyView.play(e, SoundEvents.BREEZE_JUMP, 0.2F + charge * 0.08F, 1.4F);
	}

	// ------------------------------------------------------------------ the jumps

	/** The stick does the walking. */
	static Input walk(Input in) {
		raw = in;
		return riding ? Input.EMPTY : in;
	}

	/** After the tick of the player: the movement of the next one. */
	static void move(LocalPlayer p) {
		// Pressed a moment too early still counts.
		pressed = raw.shift() && !shiftHeld ? 0 : pressed + 1;
		shiftHeld = raw.shift();
		if (!EventView.active("pogo") || !fits(p) || Bodies.tumbles(p.getId())) {
			riding = stomp = false;
			contact = level = 0;
			return;
		}
		if (!riding) {
			riding = true;
			air = 0;
			vx = p.getDeltaMovement().x;
			vz = p.getDeltaMovement().z;
		}
		Vec3 now = p.getDeltaMovement();
		// Somebody or something has given it a push.
		if (now.horizontalDistance() > Math.hypot(vx, vz) + 0.25) {
			vx = now.x;
			vz = now.z;
		}
		if (p.horizontalCollision) {
			vx = Math.abs(p.getX() - p.xo) < 0.02 ? 0 : vx;
			vz = Math.abs(p.getZ() - p.zo) < 0.02 ? 0 : vz;
		}
		Vec3 wish = wish(p);
		if (p.onGround() && (contact > 0 || now.y <= 0)) {
			if (contact++ == 0) land(p);
			charged |= raw.jump();
			// The foot stands still, the body goes over it.
			vx *= 0.72;
			vz *= 0.72;
			if (contact < (stomp ? Pogo.STOMPED : Pogo.CONTACT)) {
				p.setDeltaMovement(vx * 0.5, -0.05, vz * 0.5);
				return;
			}
			leave(p, wish);
			return;
		}
		contact = 0;
		air++;
		if (pressed < 7 && air > 2 && !stomp) {
			stomp = true;
			pressed = 100;
			fromY = p.getY();
			air = 0;
			ToyView.play(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.5F);
		}
		if (stomp) {
			// A short breath at the top, then straight down.
			vx *= 0.5;
			vz *= 0.5;
			p.setDeltaMovement(vx, air < 4 ? 0.05 : -Pogo.DOWN, vz);
			p.fallDistance = 0;
			return;
		}
		double fast = 0.27 + 0.07 * level;
		if (wish == null) {
			vx *= 0.93;
			vz *= 0.93;
		} else {
			vx += (wish.x * fast - vx) * 0.16;
			vz += (wish.z * fast - vz) * 0.16;
		}
		p.setDeltaMovement(vx, now.y, vz);
		p.fallDistance = 0;
	}

	private static void land(LocalPlayer p) {
		charged = false;
		if (!stomp) return;
		ClientMatch.send("event", "pogo_stomp", (int) Math.round(Math.max(0, fromY - p.getY()) * 10));
	}

	private static void leave(LocalPlayer p, Vec3 wish) {
		// A stomp leaves the spring half full.
		level = stomp ? Math.max(level, 2) : charged ? Math.min(Pogo.JUMP.length - 1, level + 1) : Math.max(0, level - 1);
		boolean idle = level == 0 && wish == null && !charged;
		double fast = 0.27 + 0.07 * level;
		if (wish != null) {
			vx = Mth.lerp(0.75, vx, wish.x * fast);
			vz = Mth.lerp(0.75, vz, wish.z * fast);
		}
		p.setDeltaMovement(vx, idle ? Pogo.IDLE : Pogo.JUMP[level], vz);
		p.setOnGround(false);
		p.fallDistance = 0;
		contact = 0;
		air = 0;
		stomp = false;
		if (idle) return;
		boing(p, level);
		ClientMatch.send("event", "pogo_jump", level);
	}

	/** Where the keys point to, or null without any. */
	private static Vec3 wish(LocalPlayer p) {
		int ahead = (raw.forward() ? 1 : 0) - (raw.backward() ? 1 : 0), side = (raw.left() ? 1 : 0) - (raw.right() ? 1 : 0);
		return ahead == 0 && side == 0 ? null : Vec3.directionFromRotation(0, p.getYRot() - (float) Math.toDegrees(Math.atan2(side, ahead)));
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		float now = EventView.now();
		WAVES.removeIf(w -> now - w.since > 12 || now < w.since - 2);
		EventView.Live live = EventView.get("pogo");
		if (live == null || !live.started() || live.left() <= 0) {
			RIDERS.clear();
			return;
		}
		RIDERS.keySet().removeIf(id -> !(level.getEntity(id) instanceof Player p) || !fits(p));
		for (Player p : level.players()) if (fits(p) && ClientMatch.isEvents()) one(level, p, RIDERS.computeIfAbsent(p.getId(), id -> new Rider()));
	}

	private static void one(ClientLevel level, Player p, Rider r) {
		Vec3 at = p.position(), went = r.last == null || r.last.distanceToSqr(at) > 16 ? Vec3.ZERO : at.subtract(r.last);
		r.last = at;
		r.springO = r.spring;
		r.leanXO = r.leanX;
		r.leanZO = r.leanZ;
		r.stompsO = r.stomps;
		// On the pegs the whole body turns with the stick.
		p.yBodyRot += Mth.wrapDegrees(p.getYRot() - p.yBodyRot) * 0.5F;
		boolean ground = p.onGround();
		if (ground && !r.ground) {
			r.contact = 0;
			// The harder the landing, the deeper the spring goes in.
			r.speed = (float) Math.clamp(-r.fell * 1.1, 0.2, 0.9);
			dust(level, p, r.fell);
			ToyView.play(p, BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("block.slime_block.fall")), (float) Math.clamp(-r.fell * 0.7, 0.12, 0.8), 1.3F);
		}
		if (!ground && r.ground) r.speed = Math.min(r.speed, -0.3F);
		r.ground = ground;
		r.fell = went.y;
		if (ground) {
			r.contact++;
			r.air = 0;
			r.speed -= r.spring * 0.32F;
			r.spring = Math.clamp(r.spring + r.speed, 0.12F, 1);
		} else {
			// Rattles a little after it has left the ground.
			r.air++;
			r.speed = (r.speed - r.spring * 0.75F) * 0.55F;
			r.spring = Math.clamp(r.spring + r.speed, -0.14F, 1);
		}
		r.stomps = went.y < -1.2;
		r.went = r.went.lerp(went.multiply(1, 0, 1), 0.4);
		// Leans to where it goes. On the ground the body tips over the foot.
		Vec3 to = r.went.scale(ground ? 62 : 46);
		if (to.length() > 17) to = to.normalize().scale(17);
		r.leanX += ((float) to.x - r.leanX) * 0.35F;
		r.leanZ += ((float) to.z - r.leanZ) * 0.35F;
		if (r.stomps) for (int i = 0; i < 3; i++) level.addParticle(ParticleTypes.CLOUD, p.getRandomX(0.5), p.getY() + 1.5, p.getRandomZ(0.5), 0, 0.1, 0);
	}

	private static void dust(ClientLevel level, Player p, double fell) {
		BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.3, p.getZ());
		BlockState ground = level.getBlockState(under);
		if (ground.isAir()) return;
		int many = (int) Math.clamp(-fell * 14, 2, 16);
		for (int i = 0; i < many; i++) {
			double a = level.getRandom().nextDouble() * Math.PI * 2;
			level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.getX() + Math.cos(a) * 0.15, p.getY() + 0.05, p.getZ() + Math.sin(a) * 0.15, Math.cos(a) * 1.6, 1.2, Math.sin(a) * 1.6);
		}
	}

	// ------------------------------------------------------------------ the picture

	/** How far the frame with the pegs is above the ground, in pixels. */
	private static float lift(float spring) {
		return FOOT - GIVE * spring;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		for (Wave w : WAVES) {
			float t = (now - w.since) / 12;
			if (t < 0 || t > 1) continue;
			double far = w.far * (0.35 + 0.75 * Style.easeOut(t));
			World3D.ring(pose, out, camera, w.at.add(0, 0.07, 0), far * 0.7, far, 0x00FFD9A0, Style.alpha(0xFFFFE6C0, 0.8F * (1 - t)));
		}
		ClientLevel level = Minecraft.getInstance().level;
		RIDERS.forEach((id, r) -> {
			if (!(level.getEntity(id) instanceof Player p) || p.isInvisible() || ToyView.inside(p)) return;
			float spring = Mth.lerp(partial, r.springO, r.spring), yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
			float lx = Mth.lerp(partial, r.leanXO, r.leanX), lz = Mth.lerp(partial, r.leanZO, r.leanZ);
			Vec3 at = p.getPosition(partial);
			float size = p.getScale();
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			tip(pose, lx, lz);
			pose.rotate(Axis.YP.rotationDegrees(-yaw));
			pose.scale(size, size, size);
			int light = ToyView.light(p, 0.6);
			int charge = p == Minecraft.getInstance().player ? PogoView.level : r.charge;
			out.submitCustomGeometry(pose, Pen.ink(), (q, buffer) -> stick(new Pen(q, buffer, light).move(0, 0, AHEAD), spring, charge));
			pose.popPose();
		});
	}

	private static void tip(PoseStack pose, float x, float z) {
		float much = Mth.sqrt(x * x + z * z);
		if (much > 0.05F) pose.rotate(Axis.of(new Vector3f(z / much, 0, -x / much)).rotationDegrees(much));
	}

	/** From below: rubber foot, inner rod with the spring around it, housing with the pegs, two bars, handle. */
	private static void stick(Pen pen, float spring, int charge) {
		float f = lift(spring);
		pen.lathe(new float[][]{{0, 0}, {1.5F, 0}, {1.35F, 0.8F}, {0.75F, 2}, {0.6F, 2.2F}}, new int[]{ToyView.DARK, ToyView.DARK, 0xFF3A3C44, 0xFF3A3C44}, 12);
		pen.lathe(new float[][]{{0.55F, 1.6F}, {0.55F, f + 11}}, new int[]{ToyView.STEEL}, 10);
		// The spring gets shorter, but it never loses a coil.
		float low = 1.9F, high = f + 0.4F;
		int coils = 5, parts = coils * 9;
		Vector3f before = null;
		for (int i = 0; i <= parts; i++) {
			float a = Mth.TWO_PI * i / 9, y = Mth.lerp((float) i / parts, low, high);
			Vector3f next = new Vector3f(Mth.cos(a) * 1.05F, y, Mth.sin(a) * 1.05F);
			if (before != null) pen.rod(before, next, 0.2F, 0xFFE9ECF2);
			before = next;
		}
		pen.push().move(0, f, 0);
		int glow = charge >= 4 ? ToyView.GOLD : charge >= 2 ? 0xFFF0823A : ToyView.RED;
		pen.lathe(new float[][]{{0.6F, 0.1F}, {1.7F, 0.1F}, {1.7F, 1.1F}, {1.4F, 1.3F}, {1.4F, 7.6F}, {1.7F, 7.8F}, {1.7F, 8.6F}, {0.5F, 8.6F}}, new int[]{ToyView.DEEP, ToyView.DEEP, ToyView.DEEP, glow, ToyView.CREAM, ToyView.CREAM, ToyView.CREAM}, 14);
		pen.box(-1.46F, 3.4F, -1.46F, 1.46F, 4.3F, 1.46F, ToyView.CREAM);
		for (int side = -1; side <= 1; side += 2) {
			// Pegs with grip, a little turned up at the ends.
			pen.push().move(side * 1.4F, 0.6F, 0).turn(0, 0, side * 0.05F);
			pen.box(side > 0 ? 0 : -4.4F, -0.45F, -1.5F, side > 0 ? 4.4F : 0, 0.15F, 1.5F, ToyView.STEEL);
			for (int i = 0; i < 4; i++) pen.box(side > 0 ? 0.6F + i : -1.2F - i, 0.15F, -1.4F, side > 0 ? 1.2F + i : -0.6F - i, 0.45F, 1.4F, ToyView.DARK);
			pen.pop();
			pen.rod(new Vector3f(side * 0.85F, 8.4F, 0), new Vector3f(side * 0.85F, BAR, 0), 0.38F, ToyView.STEEL);
			pen.rod(new Vector3f(side * 1.6F, BAR, 0), new Vector3f(side * 7.4F, BAR, 0), 0.72F, ToyView.DARK);
			pen.push().move(side * 7.4F, BAR, 0).ball(0, 0, 0, 1, glow).pop();
		}
		pen.rod(new Vector3f(-1.7F, BAR, 0), new Vector3f(1.7F, BAR, 0), 0.55F, ToyView.STEEL);
		pen.pop();
	}

	static void extract(Player p, AvatarRenderState s) {
		Rider r = RIDERS.get(p.getId());
		if (r == null) {
			s.setData(LOOK, null);
			return;
		}
		float partial = ToyView.partial();
		s.setData(LOOK, new Look(Mth.lerp(partial, r.springO, r.spring), Mth.lerp(partial, r.leanXO, r.leanX), Mth.lerp(partial, r.leanZO, r.leanZ), r.air + partial, r.stomps ? 1 : 0));
		s.walkAnimationSpeed = 0;
		s.isCrouching = false;
	}

	/** Knees: how much shorter the legs are. */
	private static float knees(Look l) {
		return Math.clamp(0.06F + 0.17F * l.spring, 0, 0.25F);
	}

	static void pose(LivingEntityRenderState s, PoseStack pose) {
		Look l = s.getData(LOOK);
		if (l == null) return;
		// The pose is already turned with the body here, so the lean has to be turned back.
		Vec3 ahead = Vec3.directionFromRotation(0, s.bodyRot), right = Vec3.directionFromRotation(0, s.bodyRot + 90), lean = new Vec3(l.leanX, 0, l.leanZ);
		double front = lean.dot(ahead), side = lean.dot(right);
		pose.rotate(Axis.XP.rotationDegrees((float) -front));
		pose.rotate(Axis.ZP.rotationDegrees((float) -side));
		// On the pegs instead of on the ground.
		pose.translate(0, (lift(l.spring) + 1 - knees(l) * 12) / 16, 0);
	}

	static void model(HumanoidModel<?> m, AvatarRenderState s) {
		Look l = s.getData(LOOK);
		if (l == null) return;
		float bent = knees(l), forward = (float) Math.asin(AHEAD / 12);
		m.body.xRot = 0.05F + 0.12F * l.spring;
		m.rightLeg.setRotation(-forward, 0, 0.09F);
		m.leftLeg.setRotation(-forward, 0, -0.09F);
		m.rightLeg.yScale = m.leftLeg.yScale = 1 - bent;
		// From the shoulder to the handle.
		float shoulder = 22 + 1 - bent * 12;
		for (int side = -1; side <= 1; side += 2) {
			var arm = side > 0 ? m.leftArm : m.rightArm;
			HumanoidArm which = side > 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
			if (ToyView.works(s, which)) continue;
			boolean free = !(side > 0 ? s.leftHandItemState : s.rightHandItemState).isEmpty();
			// With something in it one hand is for the balance.
			if (free) arm.setRotation(-0.35F, 0, -side * (0.75F + 0.3F * Math.min(1, l.air / 6) - 0.25F * l.spring));
			else TempoView.bend(arm, TempoView.aim(new Vector3f(side * 0.1F, shoulder - BAR, -AHEAD - 0.6F), new Vector3f(side, 0, 0.1F), side), 1);
		}
	}

	// ------------------------------------------------------------------ the own hands

	/** The same stick in the own view. It stands a little further ahead, so that the handle stays in the picture. */
	static void arms(PoseStack pose, SubmitNodeCollector out, AvatarRenderState body) {
		Rider r = own();
		LocalPlayer p = Minecraft.getInstance().player;
		if (r == null || body.isInvisible) return;
		float partial = ToyView.partial(), spring = Mth.lerp(partial, r.springO, r.spring), pitch = p.getViewXRot(partial), rise = 24 * (1 - Math.clamp(pitch / 75, 0, 1));
		float turn = (float) Math.toRadians(Math.max(-20, pitch) + rise), down = 26.9F + lift(spring) - 2 * spring, ahead = 10.5F;
		int light = body.lightCoords, charge = level;
		pose.pushPose();
		pose.rotate(Axis.XP.rotation(turn));
		out.submitCustomGeometry(pose, Pen.ink(), (q, buffer) -> stick(new Pen(q, buffer, light).move(0, -down, -ahead), spring, charge));
		float high = lift(spring) + BAR - down;
		for (int side = -1; side <= 1; side += 2) {
			boolean main = side > 0 == (body.mainArm == HumanoidArm.RIGHT);
			if (main && !hides(true)) continue;
			Vector3f shoulder = new Vector3f(side * 9.5F, high + 7, 5), palm = new Vector3f(side * 5, high - 1.2F, -ahead - 0.6F), outer = new Vector3f(side, 0.3F, 0);
			// Two pieces, so that the arm does not end in the middle of the picture when one looks down at it.
			HardwareView.limb(pose, out, light, body, side < 0, shoulder, new Vector3f(palm).lerp(shoulder, 0.32F), outer, 0.76F);
			HardwareView.limb(pose, out, light, body, side < 0, shoulder, palm, outer, 0.8F);
		}
		pose.popPose();
	}

	/** Whatever is held needs its hand, the other one stays on the handle. */
	static boolean hides(boolean main) {
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && own() != null && (!main || p.getMainHandItem().isEmpty() && p.getSwingAnimation(1) <= 0);
	}

	// ------------------------------------------------------------------ camera

	private static Rider own() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p == null || !riding ? null : RIDERS.get(p.getId());
	}

	/** The eyes go down with the spring. */
	static double up(LocalPlayer p, float partial) {
		Rider r = own();
		if (r == null) return 0;
		float spring = Mth.lerp(partial, r.springO, r.spring);
		return (lift(EventView.calm() ? 0 : spring) + 1 - (EventView.calm() ? 0 : spring) * 2) / 16;
	}

	static void frame(float seconds) {
		Rider r = own();
		boolean calm = EventView.calm();
		float wide = r == null || calm ? 0 : stomp && air >= 4 ? 0.14F : level * 0.018F, lean = 0;
		if (r != null && !calm) lean = (float) new Vec3(r.leanX, 0, r.leanZ).dot(Vec3.directionFromRotation(0, Minecraft.getInstance().player.getViewYRot(1) + 90)) * 0.13F;
		zoomed += (wide - zoomed) * (1 - (float) Math.exp(-seconds * 8));
		rolled += (lean - rolled) * (1 - (float) Math.exp(-seconds * 8));
	}

	static float zoom() {
		return 1 + zoomed;
	}

	static float roll() {
		return rolled;
	}

	static void hints(List<EventKeys.Hint> list) {
		if (!riding) return;
		var o = Minecraft.getInstance().options;
		list.add(new EventKeys.Hint(o.keyJump, "pogo_high"));
		list.add(new EventKeys.Hint(o.keyShift, "pogo_stomp"));
	}
}
