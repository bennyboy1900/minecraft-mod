package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Wings of Fire: real wings with bones and three rows of burning feathers. They grow out of the back, fold on the ground and beat with every jump. */
public final class WingView {
	private static final float BEAT = 13;
	/** From the root of a feather to its tip. */
	private static final int[] FIRE = {0xFFFFE9A0, 0xFFFFB52A, 0xFFFF7A14, 0xFFE8380E, 0xFFA3130F};

	/** How far the wings are open, eased from tick to tick. */
	private static final class Fold {
		float open, before;
		int tick = -1;
	}

	private record Look(float open, float beat, float grown, float time, float speed) {
	}

	private static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "lockout:wings");
	private static final Map<Integer, Fold> FOLDS = new HashMap<>();
	private static final Map<Integer, Float> BEATS = new HashMap<>();

	private WingView() {
	}

	static void clear() {
		FOLDS.clear();
		BEATS.clear();
	}

	static void flap(int entity, float now) {
		BEATS.put(entity, now);
	}

	private static Look look(AbstractClientPlayer p, float partial) {
		EventView.Live live = EventView.active("phoenix") ? EventView.get("phoenix") : null;
		if (live == null || !live.started() || p.isSpectator()) return null;
		Fold f = FOLDS.computeIfAbsent(p.getId(), id -> new Fold());
		if (f.tick != p.tickCount) {
			f.tick = p.tickCount;
			f.before = f.open;
			f.open += ((p.onGround() || p.isPassenger() ? 0 : 1) - f.open) * 0.28F;
		}
		float now = EventView.now(), beat = (now - BEATS.getOrDefault(p.getId(), -100F)) / BEAT;
		float grown = Math.min(Style.easeBack((now - live.begin()) / 18), Style.easeOut(live.left() / 14F));
		return new Look(Mth.lerp(partial, f.before, f.open), beat < 0 || beat > 1 ? -1 : beat, grown, now, (float) p.getDeltaMovement().horizontalDistance());
	}

	public static void extract(Entity entity, EntityRenderState state) {
		if (!(state instanceof AvatarRenderState avatar)) return;
		Look l = entity instanceof AbstractClientPlayer p ? look(p, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true)) : null;
		state.setData(LOOK, l);
		if (l != null) avatar.showCape = false;
	}

	public static void skin(EntityRenderState state, Model<?> model, PoseStack pose, SubmitNodeCollector out) {
		Look l = state.getData(LOOK);
		if (l == null || l.grown < 0.03F || state.isInvisible || !(model instanceof HumanoidModel<?> m)) return;
		pose.pushPose();
		m.body.translateAndRotate(pose);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> {
			Pen pen = new Pen(p, buffer, LightCoordsUtil.FULL_BRIGHT);
			for (int s = -1; s <= 1; s += 2) {
				pen.push().move(s * 1.6F, 1.8F, 2).size(l.grown);
				wing(pen, s, l, Mth.lerp(l.open, 0.62F, 0.3F));
				pen.pop();
			}
			tail(pen, l);
		});
		pose.popPose();
	}

	/** From the inside one sees them left and right of the picture, reaching forward. */
	static void own(PoseStack pose, SubmitNodeCollector out, Vec3 camera, LocalPlayer player, float partial) {
		if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		Look l = look(player, partial);
		if (l == null || l.open < 0.05F) return;
		Vec3 eye = player.getEyePosition(partial);
		pose.pushPose();
		pose.translate(eye.x - camera.x, eye.y - camera.y, eye.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(180 - player.getViewYRot(partial)));
		pose.scale(-1 / 16F, -1 / 16F, 1 / 16F);
		out.submitCustomGeometry(pose, Pen.ink(), (p, buffer) -> {
			Pen pen = new Pen(p, buffer, LightCoordsUtil.FULL_BRIGHT);
			for (int s = -1; s <= 1; s += 2) {
				// They slide in from the side when they open.
				pen.push().move(s * (15 + 14 * (1 - l.open)), 5 + 8 * (1 - l.open), -17).size(l.grown * 0.8F);
				wing(pen, s, l, -0.15F);
				pen.pop();
			}
		});
		pose.popPose();
	}

	private static float deg(float degrees) {
		return degrees * Mth.DEG_TO_RAD;
	}

	/** Everything hangs on the bone before it and points down its own y axis, so both sides are only turned the other way. */
	private static void wing(Pen pen, int s, Look l, float back) {
		float o = l.open, breath = Mth.sin(l.time * 0.09F);
		// Down hard, up again softly. The outer bones follow a little later.
		float beat = l.beat < 0 ? 0 : beat(l.beat), late = l.beat < 0 ? 0 : beat(Math.max(0, l.beat - 0.13F));
		float glide = o * 4 * Mth.sin(l.time * 0.13F) + (1 - o) * 2 * breath;
		float upper = Mth.lerp(o, -58, -48) + glide, fore = Mth.lerp(o, 82, -20) + glide * 0.6F, hand = Mth.lerp(o, 97, 4) + glide * 0.4F;
		pen.turn(0, -s * back, s * deg(46 * beat));
		pen.push().turn(0, 0, s * deg(upper - 90));
		bone(pen, 8.5F, 1.25F);
		// The short feathers close the gap to the body.
		for (int i = 0; i < 5; i++) feather(pen, s, i / 4F * 7, Mth.lerp(o, 88, 84 - i * 3) - upper, 7.5F + i * 0.9F, 2.3F, 0.55F - 0.04F * i, l, i + 40, 1);
		pen.move(0, 8.3F, 0).turn(0, 0, s * deg(fore - upper + 16 * late));
		bone(pen, 9.5F, 1.05F);
		int n = 8;
		for (int i = 0; i < n; i++) {
			float q = i / (n - 1F), at = q * 9.2F, down = Mth.lerp(o, 90 + 2 * q, 80 - 18 * q) - fore;
			feather(pen, s, at, down, Mth.lerp(q, 13.5F, 16.5F), 2.5F, 0.1F + 0.03F * i, l, i, 0);
			feather(pen, s, at, down - 3 * o, Mth.lerp(q, 8, 9.5F), 2.35F, 0.55F + 0.03F * i, l, i + 20, 1);
			feather(pen, s, at, down - 5 * o, Mth.lerp(q, 4.2F, 4.8F), 2.1F, 1 + 0.03F * i, l, i + 30, 2);
		}
		pen.move(0, 9.3F, 0).turn(0, 0, s * deg(hand - fore + 14 * late));
		bone(pen, 5.5F, 0.85F);
		n = 7;
		for (int i = 0; i < n; i++) {
			// The long ones at the tip open like fingers.
			float q = i / (n - 1F), at = q * 5.2F, down = Mth.lerp(o, 93 - 4 * q, Mth.lerp(q, 58, -12)) - hand;
			feather(pen, s, at, down, Mth.lerp(o, 14 + 3 * q, 18.5F + 4 * Mth.sin(q * 2.4F)), 2.3F, 0.35F + 0.05F * i, l, i + 50, 0);
			feather(pen, s, at, down - 2, Mth.lerp(q, 8.5F, 7), 2.1F, 0.85F + 0.03F * i, l, i + 60, 1);
		}
		pen.pop();
	}

	private static float beat(float t) {
		return t < 0.18F ? -0.5F * Style.easeOut(t / 0.18F) : t < 0.5F ? Mth.lerp(Style.easeInOut((t - 0.18F) / 0.32F), -0.5F, 1) : 1 - Style.easeInOut((t - 0.5F) / 0.5F);
	}

	private static void bone(Pen pen, float length, float thick) {
		pen.glow(true).box(-thick, -thick * 0.6F, -thick, thick, length + thick * 0.4F, thick, 0xFFFFC23C);
		pen.box(-thick * 0.55F, 0, -thick - 0.25F, thick * 0.55F, length, thick + 0.25F, 0xFFFFE27A);
	}

	/**
	 * One feather with a shaft, a blade that gets narrower and a tip of embers.
	 *
	 * @param at   how far along the bone
	 * @param turn degrees away from the bone
	 * @param over how far in front of the bone, so no two feathers ever lie in the same place
	 * @param row  0 the long ones, 1 and 2 the short ones on top, brighter each time
	 */
	private static void feather(Pen pen, int s, float at, float turn, float length, float wide, float over, Look l, int seed, int row) {
		float flicker = 0.5F + 0.5F * Mth.sin(l.time * 0.35F + seed * 1.9F), ruffle = (1.3F + 2.5F * Math.min(1, l.speed * 1.6F)) * l.open * Mth.sin(l.time * 0.5F + seed * 1.3F);
		pen.push().move(0, at, 0).turn(0, 0, s * deg(turn + ruffle));
		int parts = row == 0 ? 5 : row == 1 ? 3 : 2;
		for (int side = -1; side <= 1; side += 2) {
			// On both sides of the wing, so it looks the same from the front and from the back.
			float z = side * (0.2F + over * 0.75F);
			for (int k = 0; k < parts; k++) {
				float a = k / (float) parts, b = (k + 1F) / parts, w = wide / 2 * (k == parts - 1 ? 0.55F : k == 0 ? 0.8F : 1);
				float heat = Math.min(3.99F, a * (row == 0 ? 4.6F : 3) + (row == 0 ? 0.8F : row == 1 ? 0.5F : 0) + 0.35F * flicker);
				int c = Style.mix(FIRE[(int) heat], FIRE[(int) heat + 1], heat - (int) heat);
				pen.box(-w, a * length, z - 0.14F, w, b * length + 0.02F, z + 0.14F, c);
			}
			if (row == 0) pen.box(-0.16F, 0, z - 0.2F, 0.16F, length * 0.86F, z + 0.2F, Style.mix(0xFFFFB63A, 0xFFFFF0B0, flicker));
			if (row == 0) pen.box(-wide * 0.16F, length, z - 0.12F, wide * 0.16F, length + 0.7F + 0.9F * flicker, z + 0.12F, Style.mix(0xFFFF9A1E, 0xFFFFF3B8, flicker));
		}
		pen.pop();
	}

	/** Three long feathers with an eye at the end, like in the old pictures. */
	private static void tail(Pen pen, Look l) {
		for (int i = -1; i <= 1; i++) {
			pen.push().move(i * 1.4F, 10.6F, 2.1F).size(l.grown);
			float bend = 0.3F + 0.45F * l.open + Math.min(0.5F, l.speed);
			for (int k = 0; k < 6; k++) {
				float t = k / 5F, wave = 0.07F * Mth.sin(l.time * 0.22F - k * 0.8F + i);
				pen.turn(k == 0 ? bend : -0.07F + wave, 0, k == 0 ? -i * 0.22F : wave);
				float w = 0.75F - 0.08F * k, heat = Math.min(3.99F, t * 3.6F + 0.4F);
				pen.glow(true).box(-w, 0, -0.2F, w, 2.75F, 0.2F, Style.mix(FIRE[(int) heat], FIRE[(int) heat + 1], heat - (int) heat));
				pen.move(0, 2.7F, 0);
			}
			pen.box(-1.2F, 0, -0.25F, 1.2F, 2.4F, 0.25F, 0xFFFF7A14).box(-0.65F, 0.5F, -0.35F, 0.65F, 1.8F, 0.35F, 0xFFFFF0A8);
			pen.pop();
		}
	}
}
