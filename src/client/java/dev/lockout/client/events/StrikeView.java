package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.ChainStrike;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Jumping from enemy to enemy: who is next, the flight there, the blows, and those who do not know yet that they have lost. */
public final class StrikeView {
	/** The way there takes this long for the eye, and this long a blow is seen. */
	private static final int FLIGHT = 4, BLOW = 7, TRAIL = 13;
	/** How far from the middle of the picture somebody may be, in radians. */
	private static final double WIDE = 0.3;
	private static final int[] COLORS = {0xFFFFD35A, 0xFF6FE3FF, 0xFFFF5A4A};

	private record Blow(int step, float since) {
	}

	/** Copies of the one who jumped, and the cut in the one who was hit. */
	private record Trail(Vec3 from, Vec3 to, float yaw, Vec3 hit, int step, boolean own, float since) {
	}

	private record Cut(Vec3 at, double size, float turn, float since) {
	}

	private record Look(Blow blow, float lost) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:chain");
	private static final Map<Integer, Blow> BLOWS = new HashMap<>();
	private static final Map<Integer, Float> DOOMED = new HashMap<>();
	private static final List<Trail> TRAILS = new ArrayList<>();
	private static final List<Cut> CUTS = new ArrayList<>();
	private static int aim = -1, turning = -1, victim = -1, hits, lost, step;
	private static float aimSince, last = -1000, ended = -1000, punch;
	private static Vec3 from;
	private static boolean pressed;

	private StrikeView() {
	}

	static void clear() {
		BLOWS.clear();
		DOOMED.clear();
		TRAILS.clear();
		CUTS.clear();
		aim = turning = victim = -1;
		hits = lost = 0;
		last = ended = -1000;
		punch = 0;
		from = null;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		LocalPlayer player = Minecraft.getInstance().player;
		int entity = tag.getIntOr("entity", -1), other = tag.getIntOr("other", -1);
		boolean own = player != null && player.getId() == entity;
		switch (what) {
			case "chain" -> {
				ClientLevel level = Minecraft.getInstance().level;
				Entity who = level.getEntity(entity), enemy = level.getEntity(other);
				int blow = tag.getIntOr("step", 0);
				Vec3 start = EventView.point(tag.getCompoundOrEmpty("from")), hit = enemy == null ? at.add(0, 1, 0) : enemy.getBoundingBox().getCenter();
				BLOWS.put(entity, new Blow(blow, now));
				TRAILS.add(new Trail(start, at, who == null ? 0 : who.getYRot(), hit, blow, own, now));
				if (tag.getBooleanOr("doomed", false)) DOOMED.put(other, now);
				if (!own) return true;
				hits = tag.getIntOr("hits", 1);
				lost = tag.getIntOr("lost", 0);
				step = blow;
				last = now;
				from = start;
				turning = victim = other;
				punch = 1;
				EventCamera.shake(0.22F + blow * 0.12F);
				if (tag.getBooleanOr("doomed", false)) EventsHud.flash(0xFFFFFFFF, 90);
			}
			case "chain_end" -> {
				if (own) {
					ended = now;
					lost = tag.getIntOr("lost", 0);
				}
			}
			case "chain_cut" -> {
				DOOMED.remove(other);
				CUTS.add(new Cut(at, tag.getDoubleOr("size", 1.8), (other * 47 % 90) - 45, now));
				if (player != null && player.position().distanceTo(at) < 30) EventCamera.shake(0.25F);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ who is next

	private static LivingEntity find(LocalPlayer player) {
		Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
		LivingEntity best = null;
		double most = 0;
		for (Entity e : player.level().getEntities(player, player.getBoundingBox().inflate(ChainStrike.REACH), e -> ChainStrike.target(e) && !DOOMED.containsKey(e.getId()))) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double far = to.length();
			if (far > ChainStrike.REACH || far < 0.1) continue;
			double angle = Math.acos(Math.clamp(to.scale(1 / far).dot(look), -1, 1)) - Math.atan2(Math.max(e.getBbWidth(), e.getBbHeight()) / 2, Math.max(0.5, far));
			// Whoever stands right in front is hard to miss.
			double wide = far < 5 ? WIDE * 2 : WIDE;
			if (angle > wide || !player.hasLineOfSight(e)) continue;
			// The one who was already chosen stays it, otherwise the mark jumps to and fro.
			double score = 3 - Math.max(0, angle) * 2.4 / wide - far / ChainStrike.REACH * 0.7 + (e.getId() == aim ? 0.25 : 0);
			if (score <= most) continue;
			most = score;
			best = (LivingEntity) e;
		}
		return best;
	}

	private static boolean on() {
		LocalPlayer player = Minecraft.getInstance().player;
		EventView.Live live = EventView.get("chain_strike");
		return EventView.active("chain_strike") && live.left() > 30 && player != null && player.isAlive() && !player.isSpectator();
	}

	static void tick(ClientLevel level, float now) {
		TRAILS.removeIf(t -> now - t.since > TRAIL || now < t.since - 5);
		CUTS.removeIf(c -> now - c.since > 12 || now < c.since - 5);
		BLOWS.values().removeIf(b -> now - b.since > BLOW + 2 || now < b.since - 5);
		if (EventView.get("chain_strike") == null) DOOMED.clear();
		DOOMED.keySet().removeIf(id -> level.getEntity(id) == null);
		LivingEntity e = on() ? find(Minecraft.getInstance().player) : null;
		int id = e == null ? -1 : e.getId();
		if (id != aim) aimSince = now;
		aim = id;
		if (!Minecraft.getInstance().options.keyAttack.isDown()) pressed = false;
		for (int doomed : DOOMED.keySet()) if (level.getRandom().nextInt(7) == 0) {
			Entity d = level.getEntity(doomed);
			if (d != null) level.addParticle(ParticleTypes.WHITE_ASH, d.getRandomX(0.6), d.getRandomY(), d.getRandomZ(0.6), 0, 0.02, 0);
		}
	}

	/** @return true if this click was for somebody far away and not for the game */
	static boolean click() {
		if (aim < 0 || !on()) return false;
		LocalPlayer player = Minecraft.getInstance().player;
		if (EventView.now() - last < 3) return true;
		pressed = true;
		ClientMatch.send("event", "chain", aim);
		player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		return true;
	}

	/** As long as the button from such a click is down, nothing is mined with it. */
	static boolean holds() {
		return pressed;
	}

	// ------------------------------------------------------------------ the own eyes

	static void frame(float seconds) {
		punch *= (float) Math.exp(-seconds * 9);
		LocalPlayer player = Minecraft.getInstance().player;
		float since = EventView.now() - last;
		if (turning < 0 || player == null) return;
		Entity e = player.level().getEntity(turning);
		if (since > 7 || e == null) {
			turning = -1;
			return;
		}
		// The view goes along with whoever was hit, softly enough that the hand on the mouse still has its say.
		Vec3 to = e.position().add(0, e.getBbHeight() * 0.72, 0).subtract(player.getEyePosition());
		if (to.lengthSqr() < 0.3) return;
		float k = 1 - (float) Math.exp(-seconds * (EventView.calm() ? 5 : 11));
		float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)), pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
		player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * k);
		player.setXRot(Math.clamp(player.getXRot() + (pitch - player.getXRot()) * k * 0.7F, -90, 90));
	}

	/** The eye flies the whole way instead of being there at once. */
	static Vec3 offset(LocalPlayer player, float partial) {
		float t = (EventView.now() - last) / FLIGHT;
		if (from == null || t < 0 || t >= 1 || EventView.calm()) return Vec3.ZERO;
		return from.subtract(player.getPosition(partial)).scale(1 - Style.easeOut(t));
	}

	static float zoom() {
		if (EventView.calm()) return 1;
		float t = Math.clamp((EventView.now() - last) / FLIGHT, 0, 1);
		return 1 + (last > 0 ? 0.3F * Mth.sin((float) Math.PI * t) : 0) - 0.05F * punch;
	}

	static float roll() {
		return EventView.calm() ? 0 : punch * (step == 0 ? -3.5F : step == 1 ? 3 : -6);
	}

	// ------------------------------------------------------------------ blows

	public static boolean swings() {
		LocalPlayer player = Minecraft.getInstance().player;
		Blow b = player == null || BLOWS.isEmpty() ? null : BLOWS.get(player.getId());
		return b != null && EventView.now() - b.since < BLOW;
	}

	/** One across, one upwards, one from above. */
	public static void blow(PoseStack pose, int side) {
		Blow b = BLOWS.get(Minecraft.getInstance().player.getId());
		float t = Math.clamp((EventView.now() - b.since) / BLOW, 0, 1);
		// Through at once, then slowly back.
		float cut = Style.easeOut(t / 0.45F), back = Style.easeInOut((t - 0.5F) / 0.5F), k = 1 - back;
		switch (b.step) {
			case 0 -> {
				pose.translate(side * (0.35F - 1.25F * cut) * k, 0.12F * k, -0.25F * k);
				pose.rotateDegrees(Axis.YP, side * (-35 + 100 * cut) * k);
				pose.rotateDegrees(Axis.ZP, side * 58 * k);
			}
			case 1 -> {
				pose.translate(-side * 0.3F * k, (-0.7F + 1.15F * cut) * k, -0.3F * k);
				pose.rotateDegrees(Axis.XP, (-60 + 105 * cut) * k);
				pose.rotateDegrees(Axis.ZP, side * -22 * k);
			}
			default -> {
				pose.translate(-side * 0.35F * k, (0.75F - 1.0F * cut) * k, -0.35F * k);
				pose.rotateDegrees(Axis.XP, (50 - 125 * cut) * k);
				pose.rotateDegrees(Axis.ZP, side * 14 * k);
			}
		}
	}

	public static void extract(LivingEntity entity, EntityRenderState state) {
		Blow blow = entity instanceof Player ? BLOWS.get(entity.getId()) : null;
		Float since = DOOMED.get(entity.getId());
		state.setData(LOOK, blow == null && since == null ? null : new Look(blow, since == null ? -1 : EventView.now() - since));
	}

	/** Without colour, like a picture that has stopped. White right after the hit. */
	public static int tint(EntityRenderState state) {
		Look look = state.getData(LOOK);
		if (look == null || look.lost < 0) return 0;
		return Style.mix(0xFFFFFFFF, 0xFF6C7488, Style.easeOut(look.lost / 6));
	}

	public static void model(Model<?> model, Object state) {
		if (!(model instanceof HumanoidModel<?> m) || !(state instanceof EntityRenderState s)) return;
		Look look = s.getData(LOOK);
		if (look == null || look.blow == null) return;
		float t = (EventView.now() - look.blow.since) / BLOW;
		if (t < 0 || t > 1) return;
		float cut = Style.easeOut(t / 0.45F), k = 1 - Style.easeInOut((t - 0.55F) / 0.45F);
		switch (look.blow.step) {
			case 0 -> {
				turn(m.rightArm, k, -1.5F, 0.9F - 1.9F * cut, 0);
				turn(m.leftArm, k, 0.7F, 0, -0.5F);
				turn(m.body, k, 0.12F, 0.5F - 0.9F * cut, 0);
			}
			case 1 -> {
				turn(m.rightArm, k, 0.5F - 3.3F * cut, -0.2F, 0.1F);
				turn(m.leftArm, k, 0.4F, 0, -0.7F);
				turn(m.rightLeg, k, -0.9F * cut, 0, 0);
				turn(m.leftLeg, k, 0.5F * cut, 0, 0);
			}
			default -> {
				turn(m.rightArm, k, -3.1F + 2.6F * cut, -0.35F, 0);
				turn(m.leftArm, k, -3.1F + 2.6F * cut, 0.35F, 0);
				turn(m.body, k, 0.35F * cut, 0, 0);
				turn(m.rightLeg, k, 0.6F, 0, 0.1F);
				turn(m.leftLeg, k, -0.5F, 0, -0.1F);
			}
		}
	}

	private static void turn(ModelPart part, float amount, float x, float y, float z) {
		part.xRot = Mth.lerp(amount, part.xRot, x);
		part.yRot = Mth.lerp(amount, part.yRot, y);
		part.zRot = Mth.lerp(amount, part.zRot, z);
	}

	// ------------------------------------------------------------------ world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		var eye = Minecraft.getInstance().gameRenderer.mainCamera().rotation();
		var r = new org.joml.Vector3f(1, 0, 0).rotate(eye);
		var u = new org.joml.Vector3f(0, 1, 0).rotate(eye);
		Vec3 right = new Vec3(r.x, r.y, r.z), up = new Vec3(u.x, u.y, u.z);
		Entity next = aim < 0 ? null : level.getEntity(aim);
		if (next != null) mark(pose, out, camera, next, right, up, now, partial);
		for (Trail t : TRAILS) trail(pose, out, camera, t, now);
		if (!DOOMED.isEmpty()) World3D.lights(pose, out, camera, to -> DOOMED.forEach((id, since) -> {
			Entity e = level.getEntity(id);
			if (e == null) return;
			// The cut is already there.
			float age = now - since, shine = 0.55F + 0.25F * Mth.sin(age * 0.5F);
			double angle = Math.toRadians((id * 47 % 90) - 45), size = e.getBbHeight() * 0.62;
			Vec3 way = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))).scale(size * Style.easeOut(age / 3)), at = e.getPosition(partial).add(0, e.getBbHeight() / 2, 0);
			at = at.add(camera.subtract(at).normalize().scale(e.getBbWidth() * 0.75));
			World3D.ray(to, camera, at.subtract(way), at, 0.045, Style.alpha(0xFFBFF3FF, 0), Style.alpha(0xFFFFFFFF, shine));
			World3D.ray(to, camera, at, at.add(way), 0.045, Style.alpha(0xFFFFFFFF, shine), Style.alpha(0xFFBFF3FF, 0));
		}));
		for (Cut c : CUTS) {
			float t = (now - c.since) / 12, left = (1 - t) * (1 - t);
			World3D.flare(pose, out, camera, c.at, (float) (0.5 + c.size * 0.9 * Style.easeOut(t * 2)), Style.alpha(0xFFFFFFFF, left), Style.alpha(0xFF7FE0FF, 0));
			double angle = Math.toRadians(c.turn), size = c.size * (0.9 + 1.1 * Style.easeOut(t * 2));
			Vec3 way = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))).scale(size);
			World3D.lights(pose, out, camera, to -> {
				World3D.ray(to, camera, c.at.subtract(way), c.at, 0.16 * left, Style.alpha(0xFF7FE0FF, 0), Style.alpha(0xFFFFFFFF, left));
				World3D.ray(to, camera, c.at, c.at.add(way), 0.16 * left, Style.alpha(0xFFFFFFFF, left), Style.alpha(0xFF7FE0FF, 0));
			});
		}
	}

	/** Four corners that close around whoever is next. */
	private static void mark(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Entity e, Vec3 right, Vec3 up, float now, float partial) {
		Vec3 at = e.getPosition(partial).add(0, e.getBbHeight() / 2, 0);
		at = at.add(camera.subtract(at).normalize().scale(e.getBbWidth() * 0.8));
		float in = Style.easeOut((now - aimSince) / 4);
		double far = at.distanceTo(camera), half = Math.max(e.getBbWidth(), e.getBbHeight()) * 0.56 + 0.12 + (1 - in) * 0.9, thick = 0.018 + far * 0.0028, arm = half * 0.42;
		int color = Style.alpha(COLORS[e.getId() == victim && now - last < ChainStrike.WINDOW ? (step + 1) % 3 : 0], 0.95F * in);
		Vec3 middle = at;
		World3D.lights(pose, out, camera, to -> {
			for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2) {
				Vec3 corner = middle.add(right.scale(x * half)).add(up.scale(y * half));
				bar(to, corner, right.scale(-x * arm), up.scale(-y * thick), color);
				bar(to, corner, up.scale(-y * arm), right.scale(-x * thick), color);
			}
		});
	}

	private static void bar(World3D.Lights to, Vec3 from, Vec3 along, Vec3 across, int color) {
		to.quad(from, from.add(along), from.add(along).add(across), from.add(across), color, color);
	}

	private static void trail(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Trail s, float now) {
		float t = (now - s.since) / TRAIL;
		if (t < 0 || t > 1) return;
		int color = COLORS[s.step];
		Vec3 way = s.to.subtract(s.from);
		boolean first = s.own && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		if (way.length() > 1.5) {
			Vec3 dir = way.normalize(), side = dir.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
			Vec3 up = side.cross(dir), across = side;
			World3D.lights(pose, out, camera, to -> {
				for (int i = 0; i < 10; i++) {
					// In first person around the head, not through it.
					double a = i * 2.4, r = (first ? 0.75 : 0.25) + i % 3 * 0.25;
					Vec3 off = across.scale(Math.cos(a) * r).add(up.scale(Math.sin(a) * r)).add(0, first ? 1.5 : 0.95, 0);
					World3D.ray(to, camera, s.from.lerp(s.to, Math.min(0.95, t * 1.6)).add(off), s.to.add(off), 0.03, Style.alpha(color, 0), Style.alpha(0xFFFFFFFF, 0.55F * (1 - t)));
				}
			});
			Vec3 face = Vec3.directionFromRotation(0, s.yaw + 90);
			int copies = (int) Math.clamp(way.length() / 1.8, 2, 8);
			if (!first) for (int i = 0; i < copies; i++) {
				float k = i / (float) copies, a = Math.max(0, 0.4F * (1 - t * (1.7F - k * 0.7F)));
				if (a > 0.02F) Rush.figure(pose, out, camera, s.from.lerp(s.to, k), face, Style.alpha(color, a * (0.35F + 0.65F * k)));
			}
		}
		// The blow itself: across, upwards, downwards.
		Vec3 ahead = s.hit.subtract(s.to.add(0, 1.2, 0)).multiply(1, 0.3, 1);
		ahead = ahead.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, s.yaw) : ahead.normalize();
		Vec3 across = ahead.cross(new Vec3(0, 1, 0)).normalize(), upwards = across.cross(ahead);
		Vec3 swing = switch (s.step) {
			case 0 -> across.scale(0.94).add(upwards.scale(0.34));
			case 1 -> upwards.scale(-0.95).add(across.scale(0.3));
			default -> upwards.scale(0.97).add(across.scale(0.24));
		};
		Vec3 forward = ahead, middle = s.hit.subtract(ahead.scale(1.5));
		World3D.lights(pose, out, camera, to -> BigTools.arc(to, middle, forward, swing, 0.85, 1.75, 1.35, Math.min(1, t * 1.35F), 0xFFFFFFFF, color));
		if (t < 0.4F) World3D.flare(pose, out, camera, s.hit.subtract(ahead.scale(0.5)), 0.35F + 1.5F * t, Style.alpha(0xFFFFFFFF, 0.8F * (1 - t / 0.4F)), Style.alpha(color, 0));
	}

	// ------------------------------------------------------------------ display

	static boolean draw(Draw d, EventView.Live l) {
		if (!l.id().equals("chain_strike")) return false;
		float now = EventView.now(), since = now - last, left = 1 - since / ChainStrike.WINDOW;
		boolean over = now - ended < 24 && ended > last;
		if (hits < 2 && !over || left <= 0 && !over) return true;
		float pop = EventView.calm() ? 1 : 1 + 0.55F * (float) Math.exp(-since * 0.45F), out = over ? Math.clamp((24 - now + ended) / 10, 0, 1) : 1;
		float x = d.width() / 2F + 62, y = d.height() / 2F - 26;
		int color = hits >= 12 ? COLORS[2] : hits >= 6 ? 0xFFFF9A3D : Style.GOLD;
		Component number = Component.literal(hits + "x");
		float size = 2.6F * pop;
		d.shadowed(number, x, y - (size - 2.6F) * 4, size, Style.alpha(color, out));
		int word = hits >= 25 ? 4 : hits >= 18 ? 3 : hits >= 12 ? 2 : hits >= 7 ? 1 : hits >= 4 ? 0 : -1;
		if (word >= 0) d.shadowed(Component.translatable("event.lockout.chain_strike.word" + word), x + 1, y + 23, 1, Style.alpha(Style.WARM, out));
		if (!over) {
			d.rect(x, y + 34, 46, 2.5F, 0x90101114);
			d.rect(x, y + 34, 46 * Math.clamp(left, 0, 1), 2.5F, color);
		}
		if (lost > 0) {
			d.item("skeleton_skull", x + 5, y + 45, 10);
			d.shadowed(Component.literal(String.valueOf(lost)), x + 13, y + 41, 1, Style.alpha(Style.WARM, out));
		}
		return true;
	}
}
