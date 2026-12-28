package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.LastHeart;
import dev.lockout.events.LevelUp;
import dev.lockout.events.Momentum;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What hearts, speed and levels look like while they mean something else: veins and a pounding heart, wind, and rings of light. */
public final class StatView {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Identifier VEINS = Lockout.id("textures/entity/veins.png"), EDGE = Lockout.id("textures/event/veins_edge.png"),
			ORB = Identifier.withDefaultNamespace("textures/entity/experience/experience_orb.png");
	private static final int NUMBER = 22, RING = 11, RISE = 26, STREAK = 9;

	private static final class Body {
		float danger, dangerBefore, beat, beatBefore, lean, leanBefore, dive, diveBefore;
		Vec3 last;
	}

	private record Look(float danger, float beat, float lean, float dive, float time) {
	}

	private record Number(Vec3 at, Vec3 way, float amount, float strength, boolean own, float since) {
	}

	private record Ring(Vec3 at, float hard, float since) {
	}

	/** @param more how many levels it went up, or down */
	private record Rise(int entity, int level, int more, float since) {
	}

	private record Streak(Vec3 from, Vec3 to, float wide, float bright, float since) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:stats");
	private static final Map<Integer, Body> BODIES = new HashMap<>();
	private static final List<Number> NUMBERS = new ArrayList<>();
	private static final List<Ring> RINGS = new ArrayList<>();
	private static final List<Rise> RISES = new ArrayList<>();
	private static final List<Streak> STREAKS = new ArrayList<>();
	/** Orbs that are lying around, and when they vanish. */
	private static final Map<UUID, Float> LOOSE = new HashMap<>();
	private static float struck = -100, hard, grown = -100, spilt = -100;
	private static int container;

	private StatView() {
	}

	static void clear() {
		BODIES.clear();
		NUMBERS.clear();
		RINGS.clear();
		RISES.clear();
		STREAKS.clear();
		LOOSE.keySet().forEach(LevelUp.LOOSE::remove);
		LOOSE.clear();
		struck = grown = spilt = -100;
	}

	private static boolean on(String id) {
		return !CameraRig.onStage() && EventView.active(id);
	}

	private static LocalPlayer own() {
		return Minecraft.getInstance().player;
	}

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	// ------------------------------------------------------------------ news

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		LocalPlayer own = own();
		boolean me = own != null && own.getId() == tag.getIntOr("entity", -1);
		switch (what) {
			case "stat_hit" -> {
				float strength = (float) tag.getDoubleOr("strength", 1);
				Vec3 side = own == null ? Vec3.ZERO : at.subtract(own.position()).multiply(1, 0, 1).normalize().yRot(Mth.HALF_PI).scale(RANDOM.nextBoolean() ? 1 : -1);
				Vec3 from = at;
				if (me && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
					// Where the eyes are, or a blow from above shows its number outside of the picture.
					Vec3 seen = own.getEyePosition().add(own.getLookAngle().scale(Math.clamp(at.distanceTo(own.getEyePosition()), 1.8, 4)));
					from = at.lerp(seen, 0.7);
				}
				NUMBERS.add(new Number(from, side.scale(0.045 + RANDOM.nextDouble() * 0.03), tag.getFloatOr("amount", 0), strength, me, now));
				if (!me) return true;
				struck = now;
				hard = Math.clamp((strength - 1.5F) / 7, 0, 1);
				if (hard > 0.05F) EventCamera.shake(0.12F + hard * 0.6F);
			}
			case "momentum_ring" -> {
				// A sword sweeps through several at once, the ground shakes only once.
				if (RINGS.stream().noneMatch(r -> now - r.since < 3 && r.at.distanceToSqr(at) < 16)) RINGS.add(new Ring(at, (float) tag.getDoubleOr("hard", 0), now));
			}
			case "momentum_bounce" -> {
				Vec3 v = own.getDeltaMovement();
				own.setDeltaMovement(v.x, tag.getDoubleOr("up", 0.5), v.z);
				own.resetFallDistance();
			}
			case "level" -> {
				int more = tag.getIntOr("more", 0);
				RISES.removeIf(r -> r.entity == tag.getIntOr("entity", -1));
				RISES.add(new Rise(tag.getIntOr("entity", -1), tag.getIntOr("level", 0), more, now));
				if (me && more > 0) grown = now;
			}
			case "spill" -> {
				for (var id : tag.getListOrEmpty("orbs")) id.asString().ifPresent(s -> {
					LOOSE.put(UUID.fromString(s), now + tag.getIntOr("ticks", 100));
					LevelUp.LOOSE.add(UUID.fromString(s));
				});
				if (me) spilt = now;
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Before an orb is gone for good it flickers, faster and faster. */
	public static boolean hides(Entity e) {
		if (LOOSE.isEmpty()) return false;
		Float end = LOOSE.get(e.getUUID());
		if (end == null) return false;
		float left = end - EventView.now();
		return left > 0 && left < 44 && Mth.floor(left / (left < 18 ? 1.5F : 3)) % 2 == 0;
	}

	// ------------------------------------------------------------------ every tick

	/** Two beats close together, then a pause, like a real heart. */
	private static float pulse(float phase) {
		float f = phase - Mth.floor(phase), a = f / 0.075F, b = (f - 0.27F) / 0.08F;
		return Math.min(1, (f < 0.075F ? a : (float) Math.exp(-(a - 1) * 0.9F)) + (f < 0.27F ? 0 : 0.7F * (b < 1 ? b : (float) Math.exp(-(b - 1) * 0.9F))));
	}

	static void tick(ClientLevel level, float now) {
		NUMBERS.removeIf(n -> now - n.since > NUMBER || now < n.since - 5);
		RINGS.removeIf(r -> now - r.since > RING || now < r.since - 5);
		RISES.removeIf(r -> now - r.since > RISE + 12 || now < r.since - 5);
		STREAKS.removeIf(s -> now - s.since > STREAK || now < s.since - 5);
		LOOSE.entrySet().removeIf(e -> {
			if (now < e.getValue() + 20 && on("level_up")) return false;
			LevelUp.LOOSE.remove(e.getKey());
			return true;
		});
		boolean heart = on("last_heart"), wind = on("momentum");
		if (!heart && !wind && BODIES.isEmpty()) return;
		boolean any = false;
		for (AbstractClientPlayer p : level.players()) {
			Body b = BODIES.computeIfAbsent(p.getId(), i -> new Body());
			boolean there = p.isAlive() && !p.isSpectator();
			b.dangerBefore = b.danger;
			b.beatBefore = b.beat;
			b.leanBefore = b.lean;
			b.diveBefore = b.dive;
			b.danger += ((heart && there ? LastHeart.danger(p) : 0) - b.danger) * 0.14F;
			b.beat += 1 / Mth.lerp(b.danger, 27, 10.5F);
			Vec3 at = p.position(), way = b.last == null || b.last.distanceToSqr(at) > 30 ? Vec3.ZERO : at.subtract(b.last);
			b.last = at;
			float speed = wind && there && !p.isPassenger() ? (float) way.horizontalDistance() : 0;
			b.lean += (Math.clamp((speed - 0.24F) / 0.36F, 0, 1) * (p.onGround() ? 1 : 0.6F) - b.lean) * 0.22F;
			b.dive += ((wind && there && !p.onGround() && way.y < -0.45 ? Math.min(1, (float) (-way.y - 0.45) * 1.6F) : 0) - b.dive) * 0.3F;
			any |= b.danger > 0.004F || b.lean > 0.004F || b.dive > 0.004F;
			if (heart && there) steam(level, p, b);
			if (wind && there) wind(level, p, way, now);
		}
		if (!heart && !wind && !any) BODIES.clear();
	}

	/** Hot from the shoulders, more with every beat. The heart itself is only heard by its owner. */
	private static void steam(ClientLevel level, AbstractClientPlayer p, Body b) {
		boolean me = p == own(), eyes = me && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		boolean first = Mth.floor(b.beat - 0.0F) > Mth.floor(b.beatBefore), second = Mth.floor(b.beat - 0.27F) > Mth.floor(b.beatBefore - 0.27F);
		if (me && b.danger > 0.12F && (first || second))
			level.playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, (first ? 0.9F : 0.6F) * Math.min(1, 0.15F + b.danger), first ? 1.05F : 1.25F, false);
		if (eyes || b.danger < 0.3F || RANDOM.nextFloat() > b.danger * 0.55F) return;
		float side = RANDOM.nextBoolean() ? 1 : -1;
		Vec3 out = Vec3.directionFromRotation(0, p.yBodyRot + 90).scale(side * (0.16 + RANDOM.nextDouble() * 0.24));
		// The small smoke of a candle is a little violet, steam is not.
		var puff = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.WHITE_SMOKE, p.getX() + out.x, p.getY() + p.getBbHeight() * 0.8, p.getZ() + out.z, out.x * 0.03, 0.035 + RANDOM.nextDouble() * 0.03, out.z * 0.03);
		if (puff instanceof SingleQuadParticle quad) quad.setColor(0.94F, 0.96F, 1);
	}

	/** The air stays behind in strips. In front of the own eyes it comes towards one. */
	private static void wind(ClientLevel level, AbstractClientPlayer p, Vec3 way, float now) {
		double speed = Momentum.speed(way);
		if (speed < 0.31) return;
		float k = (float) Math.clamp((speed - 0.31) / 0.5, 0, 1);
		Vec3 dir = way.normalize(), side = dir.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(dir);
		boolean eyes = p == own() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		int count = eyes ? 1 + Math.round(k * 3) : 1 + Math.round(k * 2);
		for (int i = 0; i < count; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			if (eyes) {
				// Never through the middle of the picture, and not down in the ground.
				double r = 1.2 + RANDOM.nextDouble() * 1.7;
				Vec3 at = p.getEyePosition().add(dir.scale(3.5 + RANDOM.nextDouble() * 4)).add(side.scale(Math.cos(a) * r)).add(up.scale(Math.abs(Math.sin(a)) * r * (dir.y < -0.7 ? RANDOM.nextBoolean() ? 1 : -1 : 0.9) - 0.4));
				STREAKS.add(new Streak(at, at.add(dir.scale(-1.2 - k * 3)), 0.02F + k * 0.012F, 0.4F + k * 0.35F, now));
			} else {
				double r = p.getBbWidth() * (0.55 + RANDOM.nextDouble() * 0.35);
				Vec3 at = p.position().add(0, p.getBbHeight() * (0.15 + RANDOM.nextDouble() * 0.8), 0).add(side.scale(Math.cos(a) * r)).subtract(dir.scale(0.3));
				STREAKS.add(new Streak(at, at.add(dir.scale(-0.7 - k * 1.6)), 0.018F + k * 0.012F, 0.35F + k * 0.3F, now));
			}
		}
	}

	// ------------------------------------------------------------------ bodies

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(state instanceof AvatarRenderState)) return;
		Body b = BODIES.get(entity.getId());
		if (b == null) {
			state.setData(LOOK, null);
			return;
		}
		float t = partial();
		state.setData(LOOK, new Look(Mth.lerp(t, b.dangerBefore, b.danger), pulse(Mth.lerp(t, b.beatBefore, b.beat)), Mth.lerp(t, b.leanBefore, b.lean), Mth.lerp(t, b.diveBefore, b.dive), EventView.now()));
	}

	private static Look look(Object state) {
		return state instanceof EntityRenderState s ? s.getData(LOOK) : null;
	}

	/** Against the wind, from the feet. */
	public static void pose(LivingEntityRenderState state, PoseStack pose) {
		Look l = look(state);
		if (l == null || l.lean < 0.01F) return;
		pose.rotate(Axis.XP.rotationDegrees(-l.lean * 19));
	}

	public static void model(Model<?> model, Object state) {
		Look l = look(state);
		if (l == null || !(model instanceof HumanoidModel<?> m) || !(state instanceof AvatarRenderState s)) return;
		if (l.danger > 0.01F) spent(m, s, l);
		if (l.lean > 0.01F) {
			// The head looks ahead, whatever the body does.
			m.head.xRot -= l.lean * 19 * Mth.DEG_TO_RAD * 0.8F;
			for (int i = -1; i <= 1; i += 2) {
				ModelPart arm = i > 0 ? m.leftArm : m.rightArm;
				boolean busy = (s.mainArm == net.minecraft.world.entity.HumanoidArm.LEFT) == i > 0 && s.swingAnimation > 0;
				if (!busy) arm.xRot *= 1 + l.lean * 0.35F;
				arm.zRot += i * -0.1F * l.lean;
			}
		}
		if (l.dive > 0.01F) for (int i = -1; i <= 1; i += 2) {
			ModelPart arm = i > 0 ? m.leftArm : m.rightArm, leg = i > 0 ? m.leftLeg : m.rightLeg;
			boolean busy = (s.mainArm == net.minecraft.world.entity.HumanoidArm.LEFT) == i > 0 && s.swingAnimation > 0;
			float shake = 0.1F * Mth.sin(l.time * 1.7F + i * 1.3F);
			if (!busy) {
				arm.xRot = Mth.lerp(l.dive, arm.xRot, -0.25F + shake);
				arm.zRot = Mth.lerp(l.dive, arm.zRot, i * -(1.95F + shake));
			}
			leg.xRot = Mth.lerp(l.dive, leg.xRot, i * 0.28F + shake * 0.6F);
			leg.zRot = Mth.lerp(l.dive, leg.zRot, i * -0.12F);
		}
	}

	/** Bent forward, shoulders up, out of breath. Moving or hitting straightens it again. */
	private static void spent(HumanoidModel<?> m, AvatarRenderState s, Look l) {
		float still = 1 - Math.min(1, s.walkAnimationSpeed * 1.6F), d = l.danger * (0.35F + 0.65F * still);
		if (s.isCrouching || s.isVisuallySwimming || s.isPassenger || s.isFallFlying) return;
		float breath = Mth.sin(l.time * (0.24F + 0.22F * l.danger)), bend = 0.34F * d + 0.03F * d * breath;
		float back = 12 * Mth.sin(bend);
		m.body.xRot += bend;
		m.leftLeg.z += back;
		m.rightLeg.z += back;
		m.head.xRot += bend * 0.45F;
		for (int i = -1; i <= 1; i += 2) {
			ModelPart arm = i > 0 ? m.leftArm : m.rightArm;
			arm.y += -0.55F * d * (0.6F + 0.4F * breath);
			arm.zRot += i * -(0.17F * d + 0.035F * d * breath);
			arm.xRot += bend * 0.35F;
		}
	}

	private static int blood(float danger, float beat) {
		return Style.alpha(Style.mix(0xFF7A0A14, 0xFFFF3A2A, 0.25F + 0.75F * beat), Math.clamp((danger - 0.06F) * 1.7F, 0, 1) * (0.62F + 0.38F * beat));
	}

	/** They lie on top of the skin and light up with every beat. */
	public static void skin(LivingEntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out, int light) {
		Look l = look(state);
		if (l == null || l.danger < 0.07F || state.isInvisible || !(model instanceof PlayerModel player) || !(state instanceof AvatarRenderState body)) return;
		out.submitModel(player, body, pose, RenderTypes.entityTranslucent(VEINS), glow(light, l), OverlayTexture.NO_OVERLAY, blood(l.danger, l.beat), null, 0);
	}

	private static int glow(int light, Look l) {
		return LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(light), Math.round(15 * l.danger * l.beat)), LightCoordsUtil.sky(light));
	}

	private static Look mine() {
		LocalPlayer p = own();
		Body b = p == null ? null : BODIES.get(p.getId());
		float t = partial();
		return b == null ? null : new Look(Mth.lerp(t, b.dangerBefore, b.danger), pulse(Mth.lerp(t, b.beatBefore, b.beat)), Mth.lerp(t, b.leanBefore, b.lean), Mth.lerp(t, b.diveBefore, b.dive), EventView.now());
	}

	/** The own arm in front of the eyes. */
	public static void hand(ModelPart arm, PoseStack pose, SubmitNodeCollector out, int light) {
		Look l = mine();
		if (l != null && l.danger >= 0.07F) out.submitModelPart(arm, pose, RenderTypes.entityTranslucent(VEINS), glow(light, l), OverlayTexture.NO_OVERLAY, null, blood(l.danger, l.beat), 0);
	}

	// ------------------------------------------------------------------ in the world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		if (!STREAKS.isEmpty()) World3D.tints(pose, out, camera, 27, to -> {
			for (Streak s : STREAKS) {
				float t = (now - s.since) / STREAK, a = s.bright * Math.min(1, t * 5) * (1 - t);
				if (a <= 0.01F) continue;
				// They die from the end that is further behind.
				World3D.ray(to, camera, s.from, s.from.lerp(s.to, 1 - t * 0.5), s.wide, Style.alpha(0xFFFFFFFF, a), Style.alpha(0xFFFFFFFF, 0));
			}
		});
		for (Ring r : RINGS) ring(pose, out, camera, r, now);
		for (Rise r : RISES) rise(pose, out, camera, r, now, partial);
		// Small orbs in high grass: a soft light around each one that has to be fetched in time.
		for (UUID id : LOOSE.keySet()) {
			Entity orb = Minecraft.getInstance().level.getEntity(id);
			if (orb != null && !hides(orb)) World3D.flare(pose, out, camera, orb.getPosition(partial).add(0, 0.15, 0), 0.27F + 0.04F * Mth.sin(now * 0.3F + orb.getId()), 0x50B8FF3A, 0x00B8FF3A);
		}
		for (Number n : NUMBERS) number(pose, out, camera, n, now);
	}

	private static void ring(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Ring r, float now) {
		float t = (now - r.since) / RING;
		if (t < 0 || t > 1) return;
		double far = (1.6 + r.hard * 3.4) * Style.easeOut(t), wide = (0.35 + r.hard * 0.5) * (1 - t);
		Vec3 ground = World3D.ground(r.at.add(0, 0.3, 0), 3);
		Vec3 at = ground == null ? r.at.add(0, 0.6, 0) : ground.add(0, 0.05, 0);
		int color = Style.mix(0xFFFFF6DE, 0xFFFFB45A, r.hard), parts = 32;
		World3D.tints(pose, out, camera, 26, to -> {
			for (int i = 0; i < parts; i++) {
				double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
				Vec3 u = new Vec3(Math.cos(a), 0, Math.sin(a)), v = new Vec3(Math.cos(b), 0, Math.sin(b));
				to.quad(at.add(u.scale(far - wide)), at.add(v.scale(far - wide)), at.add(v.scale(far)), at.add(u.scale(far)), Style.alpha(color, 0), Style.alpha(color, 0.75F * (1 - t)));
				to.quad(at.add(u.scale(far)), at.add(v.scale(far)), at.add(v.scale(far + wide * 0.25)), at.add(u.scale(far + wide * 0.25)), Style.alpha(color, 0.75F * (1 - t)), Style.alpha(color, 0));
			}
		});
	}

	/** A ring of light runs up the body once, orbs whirl after it into the chest, and the new number stands above the head. */
	private static void rise(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Rise r, float now, float partial) {
		Entity e = Minecraft.getInstance().level.getEntity(r.entity);
		float age = now - r.since, t = age / RISE;
		if (e == null || age < 0 || r.more <= 0) return;
		boolean eyes = e == own() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		Vec3 feet = e.getPosition(partial);
		float tall = e.getBbHeight(), wide = e.getBbWidth();
		if (t < 0.6F) World3D.lights(pose, out, camera, to -> {
			float u = t / 0.6F, a = Math.min(1, u * 6) * (1 - Style.easeInOut((u - 0.3F) / 0.6F)) * (eyes ? 0.22F : 0.75F);
			double y = Style.easeOut(u) * tall * 0.78, radius = wide * (1.35 - 0.25 * u) + (eyes ? 0.5 : 0);
			int parts = 32;
			for (int i = 0; i < parts; i++) {
				double x = Math.PI * 2 * i / parts, z = Math.PI * 2 * (i + 1) / parts;
				Vec3 p = feet.add(Math.cos(x) * radius, y, Math.sin(x) * radius), q = feet.add(Math.cos(z) * radius, y, Math.sin(z) * radius);
				to.quad(p, q, q.add(0, -0.3 * tall * u, 0), p.add(0, -0.3 * tall * u, 0), Style.alpha(0xFF8CE83A, 0.55F * a), Style.alpha(0xFF8CE83A, 0));
				to.quad(p, q, q.add(0, 0.035, 0), p.add(0, 0.035, 0), Style.alpha(0xFFE8FF9A, a), Style.alpha(0xFFE8FF9A, 0.4F * a));
			}
		});
		if (eyes) return;
		for (int i = 0; i < 12; i++) {
			float u = (age - 1 - i * 0.9F) / 15;
			if (u <= 0 || u >= 1) continue;
			double turn = i * 2.4 + u * 5.5, radius = wide * 1.5 * (1 - u * u * u);
			Vec3 at = feet.add(Math.cos(turn) * radius, tall * (0.05 + 0.65 * Style.easeOut(u)), Math.sin(turn) * radius);
			orb(pose, out, camera, at, 0.24F * Math.min(1, u * 5) * (1 - 0.6F * u * u), i % 5, now + i * 3);
		}
		float away = Math.clamp((age - RISE) / 12, 0, 1), size = 1.15F * Style.easeBack(Math.min(1, age / 6)) * (1 - away);
		if (size > 0.05F) World3D.label(pose, out, camera, feet.add(0, tall + 0.75 + 0.12 * Style.easeOut(Math.min(1, age / 14)), 0), Component.translatable("event.lockout.level_up.up", r.level).withStyle(net.minecraft.ChatFormatting.BOLD), size * 0.026F, 0xFF9BFF3C);
	}

	/** Like the ones that lie on the ground, with their colours. */
	private static void orb(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float size, int kind, float time) {
		int red = (int) ((Mth.sin(time / 2) + 1) * 0.5F * 255), blue = (int) ((Mth.sin(time / 2 + 4.1887903F) + 1) * 0.1F * 255), color = 0xD0000000 | red << 16 | 0xFF00 | blue;
		float u = (kind % 4) / 4F, v = kind / 4 / 4F, s = size / 2;
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		out.submitCustomGeometry(pose, RenderTypes.text(ORB), (p, buffer) -> {
			buffer.addVertex(p, -s, s, 0).setColor(color).setUv(u, v).setLight(LightCoordsUtil.FULL_BRIGHT);
			buffer.addVertex(p, -s, -s, 0).setColor(color).setUv(u, v + 0.25F).setLight(LightCoordsUtil.FULL_BRIGHT);
			buffer.addVertex(p, s, -s, 0).setColor(color).setUv(u + 0.25F, v + 0.25F).setLight(LightCoordsUtil.FULL_BRIGHT);
			buffer.addVertex(p, s, s, 0).setColor(color).setUv(u + 0.25F, v).setLight(LightCoordsUtil.FULL_BRIGHT);
		});
		pose.popPose();
	}

	/** Small and grey for a tickle, big and red for a truck. */
	private static void number(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Number n, float now) {
		float age = now - n.since, t = age / NUMBER;
		if (t < 0 || t > 1) return;
		float k = Math.clamp((n.strength - 1) / 7, 0, 1);
		int color = n.strength < 0.6F ? 0xFFB8BCC4 : k < 0.5F ? Style.mix(0xFFFFFFFF, 0xFFFFC23A, k * 2) : Style.mix(0xFFFFC23A, 0xFFFF3A28, k * 2 - 1);
		Vec3 at = n.at.add(n.way.scale(age)).add(0, 0.35 + 0.085 * age - 0.0042 * age * age, 0);
		float far = (float) Math.clamp(at.distanceTo(camera) / 5, 0.55, 3), size = (0.021F + 0.022F * k) * far * Mth.lerp(Math.min(1, age / 5), 1.5F, 1) * Style.easeOut(age / 2) * (1 - Style.easeInOut((t - 0.7F) / 0.3F));
		if (size < 0.002F) return;
		String text = n.amount < 9.95F ? String.valueOf(Math.round(n.amount * 10) / 10F).replace(".0", "") : String.valueOf(Math.round(n.amount));
		World3D.label(pose, out, camera, at, Component.literal(text).withStyle(net.minecraft.ChatFormatting.BOLD), size, color);
	}

	// ------------------------------------------------------------------ on the screen

	/** Right over the world, below everything that has to be read. */
	static void cover(Draw d) {
		Look l = mine();
		if (l == null || l.danger < 0.05F) return;
		float a = Math.clamp(l.danger * 1.1F, 0, 1) * (EventView.calm() ? 0.55F : 0.5F + 0.5F * l.beat), grow = 1.22F - 0.2F * l.danger - (EventView.calm() ? 0 : 0.035F * l.beat * l.danger);
		int w = Math.round(d.width() * grow), h = Math.round(d.height() * grow);
		d.g.blit(GuiPipeline.TEXTURED, EDGE, (d.width() - w) / 2, (d.height() - h) / 2, 0, 0, w, h, 320, 180, 320, 180, Style.alpha(Style.mix(0xFF8A0612, 0xFFD8141C, l.beat), a));
	}

	/** Which of the hearts is about to be drawn. */
	public static void heart(int index) {
		container = index;
	}

	/** The hearts that are left pound, and a new one jumps into its place. */
	public static void heart(GuiGraphicsExtractor g, int x, int y, Runnable draw) {
		float size = 1;
		if (own() != null && !EventView.calm()) {
			Look l = mine();
			if (l != null && l.danger > 0.02F && container * 2 < Mth.ceil(own().getHealth())) size += 0.42F * l.danger * l.beat;
			float since = EventView.now() - grown;
			if (since >= 0 && since < 14 && container == Mth.ceil(own().getMaxHealth() / 2) - 1) size *= Math.max(0.05F, Style.easeBack(since / 9) + 0.5F * Mth.sin(Math.min(1, since / 14) * Mth.PI));
		}
		if (Math.abs(size - 1) < 0.004F) {
			draw.run();
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x + 4.5F, y + 4.5F);
		g.pose().scale(size, size);
		g.pose().translate(-x - 4.5F, -y - 4.5F);
		draw.run();
		g.pose().popMatrix();
	}

	/** The number above the bar grows with every level and shivers when some of it is knocked out. */
	public static void level(GuiGraphicsExtractor g, Runnable draw) {
		float now = EventView.now(), up = now - grown, down = now - spilt, size = 1, side = 0;
		if (on("level_up") && !EventView.calm()) {
			if (up >= 0 && up < 14) size += 1.1F * Mth.sin(Style.easeOut(up / 14) * Mth.PI);
			if (down >= 0 && down < 10) side = 2.4F * (1 - down / 10) * Mth.sin(down * 2.6F);
		}
		if (size == 1 && side == 0) {
			draw.run();
			return;
		}
		float x = g.guiWidth() / 2F, y = g.guiHeight() - 27;
		g.pose().pushMatrix();
		g.pose().translate(x + side, y);
		g.pose().scale(size, size);
		g.pose().translate(-x, -y);
		draw.run();
		g.pose().popMatrix();
	}

	/** A hard blow opens the picture for a moment. */
	static float zoom() {
		float t = EventView.now() - struck;
		return EventView.calm() || t < 0 || t > 7 ? 1 : 1 - 0.07F * hard * (1 - Style.easeOut(t / 7));
	}
}
