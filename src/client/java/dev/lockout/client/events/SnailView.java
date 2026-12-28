package dev.lockout.client.events;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;

/** The snail: small, slow, polite. The boxes come from tools/make_snail.py, everything that moves is in here. */
final class SnailView {
	/** Per bone boxes of 31 numbers: middle, half size, turn around x, then four texture edges for each of the six faces. */
	private record Model(int size, Map<String, float[][]> bones) {
	}

	/** A place on the slime trail with the direction across it. */
	private record Slime(Vec3 at, Vec3 side, float born) {
	}

	private static final Identifier SKIN = Lockout.id("textures/entity/snail.png");
	private static final float UNIT = 1 / 32F;
	/** Where the slices of the foot are, from the tail to the chest. */
	private static final float[] SLICES = {-15, -11.5F, -8, -4.5F, -1, 2.5F, 6, 9.5F};
	private static final int DRY = 240;
	/** Left, right, up, down, front, back: the way out, the way right in the picture, the way up in the picture. */
	private static final int[][][] FACES = {{{1, 0, 0}, {0, 0, 1}, {0, 1, 0}}, {{-1, 0, 0}, {0, 0, 1}, {0, 1, 0}}, {{0, 1, 0}, {1, 0, 0}, {0, 0, 1}},
			{{0, -1, 0}, {1, 0, 0}, {0, 0, 1}}, {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}}, {{0, 0, -1}, {1, 0, 0}, {0, 1, 0}}};
	private static final ArrayDeque<Slime> TRAIL = new ArrayDeque<>();
	private static Model model;

	private static Vec3 at;
	private static Vec3 goal;
	private static float yaw;
	private static float goalYaw;
	private static boolean climbing;
	private static boolean waiting;
	private static String level = "";
	/** How far it has come, which drives the ripple. */
	private static float crawled;
	/** 0 on the ground, 1 on a wall. */
	private static float lean;
	/** 0 friendly, 1 somebody is close. */
	private static float anger;
	/** 1 when it sits in its shell. */
	private static float hidden;

	private SnailView() {
	}

	static void clear() {
		at = null;
		goal = null;
		TRAIL.clear();
	}

	static void moved(CompoundTag tag) {
		goal = EventView.point(tag);
		goalYaw = tag.getFloatOr("yaw", 0);
		climbing = tag.getBooleanOr("climb", false);
		waiting = tag.getBooleanOr("wait", false);
		String now = tag.getStringOr("level", "");
		if (at != null && now.equals(level) && at.distanceTo(goal) <= 6) return;
		level = now;
		at = goal;
		yaw = goalYaw;
		hidden = waiting ? 1 : 0;
		TRAIL.clear();
	}

	/** -1 if there is none, -2 if it is in another world. */
	static int distance() {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		if (!events.contains("snail")) {
			clear();
			return -1;
		}
		if (goal == null) moved(events.getCompoundOrEmpty("snail"));
		return Minecraft.getInstance().level.dimension().identifier().toString().equals(level) ? (int) goal.distanceTo(Minecraft.getInstance().player.position()) : -2;
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds, float now) {
		if (distance() < 0) return;
		Vec3 before = at;
		at = at.lerp(goal, 1 - Math.exp(-seconds * 6));
		crawled += (float) at.distanceTo(before);
		yaw += Mth.wrapDegrees(goalYaw - yaw) * (float) (1 - Math.exp(-seconds * 4));
		Vec3 eye = Minecraft.getInstance().player.getEyePosition(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
		boolean near = at.distanceTo(eye) < 9;
		lean += ((climbing ? 1 : 0) - lean) * (float) (1 - Math.exp(-seconds * 5));
		anger += ((near && !waiting ? 1 : 0) - anger) * (float) (1 - Math.exp(-seconds * 4));
		hidden += ((waiting ? 1 : 0) - hidden) * (float) (1 - Math.exp(-seconds * (waiting ? 9 : 2.2)));
		slime(pose, out, camera, now);
		if (at.distanceTo(camera) > 140) return;
		draw(pose, out, camera, eye, now);
		if (lean < 0.5F) World3D.shadow(pose, out, camera, at.add(0, 0.02, 0), 0.62, 0.55F * (1 - 2 * lean));
		float danger = anger * (1 - lean);
		if (danger > 0.02F) World3D.ring(pose, out, camera, at.add(0, 0.03, 0), 0.55, 0.8, Style.alpha(0xFFFF3030, 0.5F * danger), 0x00FF3030);
	}

	/** Wet and shiny where it has just been, dry a few blocks further back. */
	private static void slime(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		double turn = Math.toRadians(-yaw);
		Vec3 ahead = new Vec3(Math.sin(turn), 0, Math.cos(turn)), side = new Vec3(ahead.z, 0, -ahead.x);
		Vec3 here = at.add(ahead.scale(-0.2 * (1 - lean) + 0.4 * lean)).add(0, 0.022 * (1 - lean), 0);
		// Nothing to smear on while it falls or swims.
		boolean holds = lean > 0.5F || World3D.ground(here, 0.3) != null;
		if (holds && (TRAIL.isEmpty() || TRAIL.getLast().at.distanceTo(here) > 0.2)) TRAIL.add(new Slime(here, side, now));
		// A game that was halted or loaded again starts its clock somewhere else.
		TRAIL.removeIf(s -> now - s.born > DRY || s.born > now + 1);
		if (TRAIL.size() < 2) return;
		// Drawn later, when nobody knows about the light of the surroundings any more, so the colours are mixed now.
		List<Slime> trail = List.copyOf(TRAIL);
		int[] wet = trail.stream().mapToInt(s -> World3D.tone(s.at, 0xFFCFE6B8)).toArray(), shine = trail.stream().mapToInt(s -> World3D.tone(s.at, 0xFFFFFFFF)).toArray();
		World3D.tints(pose, out, camera, 0, to -> {
			for (int i = 1; i < trail.size(); i++) {
				Slime a = trail.get(i - 1), b = trail.get(i);
				if (a.at.distanceTo(b.at) > 1 || a.side.dot(b.side) < 0.2) continue;
				float old = 1 - (now - a.born) / DRY, young = 1 - (now - b.born) / DRY;
				strip(to, a, b, 0, 0, 0.15 + 0.025 * Math.sin(i * 1.9 - 1.9), 0.15 + 0.025 * Math.sin(i * 1.9), Style.alpha(wet[i - 1], 0.3F * old), Style.alpha(wet[i], 0.3F * young));
				// A streak of light on it
				strip(to, a, b, 0.05 * Math.sin(i * 0.8 - 0.8), 0.05 * Math.sin(i * 0.8), 0.03, 0.03, Style.alpha(shine[i - 1], 0.32F * old * old), Style.alpha(shine[i], 0.32F * young * young));
			}
		});
	}

	private static void strip(World3D.Lights to, Slime a, Slime b, double offA, double offB, double wideA, double wideB, int from, int till) {
		to.quad(a.at.add(a.side.scale(offA + wideA)), a.at.add(a.side.scale(offA - wideA)), b.at.add(b.side.scale(offB - wideB)), b.at.add(b.side.scale(offB + wideB)), from, till);
	}

	private static Model model() {
		if (model == null) try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(Lockout.id("snail.json"))) {
			model = new Gson().fromJson(reader, Model.class);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return model;
	}

	private static void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 eye, float now) {
		Model model = model();
		int light = World3D.around(at.add(0, 0.3, 0));
		double a = Math.toRadians(-yaw);
		Vec3 ahead = new Vec3(Math.sin(a), 0, Math.cos(a));
		// On a wall the belly is where the wall begins, not in the middle of the block in front of it.
		Vec3 place = at.add(ahead.scale(0.42 * lean)).add(0, 0.4 * lean, 0);
		pose.pushPose();
		pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
		pose.rotate(Axis.YP.rotationDegrees(-yaw));
		pose.rotate(Axis.XP.rotationDegrees(-90 * lean));
		pose.scale(UNIT, UNIT, UNIT);

		float phase = crawled * 9 + now * 0.04F, out1 = 1 - hidden, breath = Mth.sin(now * 0.07F);
		// The body gathers and stretches while a ripple runs through it to the front.
		float stretch = (1 + 0.05F * Mth.sin(phase)) * (1 - 0.3F * hidden);
		for (int i = 0; i < SLICES.length; i++) {
			float ripple = Mth.sin(phase - i * 0.95F), thin = i < 6 ? 1 : out1;
			if (thin < 0.05F) continue;
			pose.pushPose();
			pose.translate(Mth.sin(phase * 0.5F - i * 0.5F) * 0.3F * (SLICES.length - i) / 4, 0, SLICES[i] * stretch - (i < 6 ? 0 : 6 * hidden));
			pose.scale(thin, (1 + 0.09F * ripple) * thin, stretch);
			bone(pose, out, model, "foot" + i, light);
			pose.popPose();
		}

		pose.pushPose();
		pose.translate(0, 4.2F + 0.25F * Mth.sin(phase - 4), -6);
		pose.rotate(Axis.XP.rotationDegrees(-3 + 2.5F * Mth.sin(phase - 3)));
		pose.rotate(Axis.ZP.rotationDegrees(2.2F * Mth.sin(phase * 0.5F)));
		pose.translate(0, 7.2F - 1.6F * hidden, 0);
		bone(pose, out, model, "shell", light);
		pose.popPose();

		if (out1 > 0.04F) front(pose, out, model, eye, ahead, place, now, phase, breath, out1, light);
		pose.popPose();
	}

	/** Neck, head and everything on it. It looks at whoever is watching. */
	private static void front(PoseStack pose, SubmitNodeCollector out, Model model, Vec3 eye, Vec3 ahead, Vec3 place, float now, float phase, float breath, float size, int light) {
		Vec3 look = eye.subtract(place.add(0, 0.5, 0));
		double front = look.dot(ahead), left = look.dot(new Vec3(ahead.z, 0, -ahead.x)), up = look.y;
		if (lean > 0.5F) {
			double swap = front;
			front = up;
			up = -swap;
		}
		float turn = (float) Math.toDegrees(Math.atan2(left, front)), tilt = (float) Math.toDegrees(Math.atan2(up, Math.sqrt(front * front + left * left)));
		// Whoever stands behind it is out of reach of its neck, not of its eyes.
		float headTurn = Math.clamp(turn, -28, 28), eyeTurn = Math.clamp(turn - headTurn, -75, 75), headTilt = Math.clamp(tilt * 0.4F, -10, 16), eyeTilt = Math.clamp(tilt - headTilt, -40, 40);
		pose.pushPose();
		pose.translate(0, 2.6F, 9.2F - 9 * (1 - size));
		pose.scale(size, size, size);
		pose.rotate(Axis.XP.rotationDegrees(16 + 3 * Mth.sin(phase - 6) + 9 * anger));
		pose.rotate(Axis.YP.rotationDegrees(headTurn * 0.35F));
		bone(pose, out, model, "neck", light);
		pose.translate(0, 6.6F, 0.6F);
		pose.rotate(Axis.YP.rotationDegrees(headTurn * 0.65F));
		pose.rotate(Axis.XP.rotationDegrees(-16 - 9 * anger - headTilt + breath * 1.5F));
		bone(pose, out, model, "head", light);
		if (anger > 0.05F) {
			pose.pushPose();
			pose.translate(0, 0.9F, 7.5F);
			pose.scale(1, anger * (0.85F + 0.15F * Mth.sin(now * 0.35F)), 1);
			bone(pose, out, model, "mouth", light);
			pose.popPose();
		}
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 2.6F, -0.4F, 6.6F);
			pose.rotate(Axis.YP.rotationDegrees(s * 24));
			pose.rotate(Axis.XP.rotationDegrees(28 + 9 * Mth.sin(now * 0.16F + s)));
			bone(pose, out, model, "feeler", light);
			pose.popPose();

			pose.pushPose();
			pose.translate(s * 2.5F, 6, 3.6F);
			pose.rotate(Axis.ZP.rotationDegrees(-s * (13 - 4 * anger) + 3 * Mth.sin(now * 0.09F + s * 1.3F)));
			pose.rotate(Axis.XP.rotationDegrees(-10 + 26 * anger + 4 * Mth.sin(now * 0.11F + s)));
			bone(pose, out, model, "stalk", light);
			pose.translate(0, 4.9F, 0);
			pose.rotate(Axis.ZP.rotationDegrees(s * 7 + 3 * Mth.sin(now * 0.09F + s * 1.3F - 0.8F)));
			pose.rotate(Axis.XP.rotationDegrees(12 - 20 * anger + 5 * Mth.sin(now * 0.11F + s - 0.8F)));
			bone(pose, out, model, "tip", light);
			pose.translate(0, 6, 0);
			pose.rotate(Axis.YP.rotationDegrees(eyeTurn));
			pose.rotate(Axis.XP.rotationDegrees(-eyeTilt));
			bone(pose, out, model, "eye", light, Style.mix(0xFFFFFFFF, 0xFFFF8A7A, anger));
			// The lids come down in a blink, and halfway and crooked when it means it.
			float blink = (now + 11) % 94 < 5 ? 1 : 0;
			pose.translate(0, 2.1F - 0.7F * anger - 1.3F * blink, 0);
			pose.rotate(Axis.ZP.rotationDegrees(s * 15 * anger));
			pose.scale(1, 1 + 0.8F * blink, 1);
			bone(pose, out, model, "lid", light);
			pose.popPose();
		}
		pose.popPose();
	}

	private static void bone(PoseStack pose, SubmitNodeCollector out, Model model, String name, int light) {
		bone(pose, out, model, name, light, 0xFFFFFFFF);
	}

	private static void bone(PoseStack pose, SubmitNodeCollector out, Model model, String name, int light, int colour) {
		float[][] boxes = model.bones.get(name);
		float size = model.size;
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(SKIN), (p, buffer) -> {
			for (float[] b : boxes) box(p, buffer, b, size, light, colour);
		});
	}

	private static void box(PoseStack.Pose pose, VertexConsumer buffer, float[] b, float size, int light, int colour) {
		float c = Mth.cos(b[6] * Mth.DEG_TO_RAD), s = Mth.sin(b[6] * Mth.DEG_TO_RAD);
		for (int f = 0; f < 6; f++) {
			int[] n = FACES[f][0], r = FACES[f][1], u = FACES[f][2];
			// Corners run against the clock when seen from outside.
			boolean flip = (r[1] * u[2] - r[2] * u[1]) * n[0] + (r[2] * u[0] - r[0] * u[2]) * n[1] + (r[0] * u[1] - r[1] * u[0]) * n[2] < 0;
			for (int k = 0; k < 4; k++) {
				int q = flip ? 3 - k : k, right = q == 1 || q == 2 ? 1 : -1, up = q >= 2 ? 1 : -1;
				float x = (n[0] + r[0] * right + u[0] * up) * b[3], y = (n[1] + r[1] * right + u[1] * up) * b[4], z = (n[2] + r[2] * right + u[2] * up) * b[5];
				buffer.addVertex(pose, b[0] + x, b[1] + y * c - z * s, b[2] + y * s + z * c).setColor(colour)
						.setUv(b[right > 0 ? 9 + f * 4 : 7 + f * 4] / size, b[up > 0 ? 8 + f * 4 : 10 + f * 4] / size)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n[0], n[1] * c - n[2] * s, n[1] * s + n[2] * c);
			}
		}
	}
}
