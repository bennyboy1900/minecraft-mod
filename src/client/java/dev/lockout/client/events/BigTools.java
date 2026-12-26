package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.events.GrowingTools.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tools and blades in the size they have grown to, and the light behind a really big blade. */
public final class BigTools {
	private static final int GROWS = 9, SWING = 11;

	/** @param from what it was before, so that it swells and does not jump */
	private record Size(float from, float to, float since) {
		float at(float now) {
			float t = Math.clamp((now - since) / GROWS, 0, 1);
			return from + (to - from) * Style.easeBack(t);
		}
	}

	private record Swing(Vec3 at, float yaw, float pitch, double reach, double wide, float since) {
	}

	private static final Map<Integer, Size[]> SIZES = new HashMap<>();
	private static final List<Swing> SWINGS = new ArrayList<>();

	private BigTools() {
	}

	static void clear() {
		SIZES.clear();
		SWINGS.clear();
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		int entity = tag.getIntOr("entity", -1);
		LocalPlayer player = Minecraft.getInstance().player;
		if (what.equals("grown")) {
			int kind = tag.getIntOr("kind", 0);
			Size[] own = SIZES.computeIfAbsent(entity, id -> new Size[Kind.values().length]);
			if (kind < 0 || kind >= own.length) return true;
			own[kind] = new Size(own[kind] == null ? 0 : own[kind].at(now), (float) tag.getDoubleOr("size", 0), now);
			if (tag.getBooleanOr("step", false) && player != null && player.getId() == entity) {
				EventsHud.flash(0xFFFFE08A, 220);
				EventCamera.shake(0.3F);
			}
			return true;
		}
		if (!what.equals("big_swing")) return false;
		SWINGS.add(new Swing(at, (float) tag.getDoubleOr("yaw", 0), (float) tag.getDoubleOr("pitch", 0), tag.getDoubleOr("reach", 3), tag.getDoubleOr("wide", 1), now));
		return true;
	}

	static boolean digs(LocalPlayer player) {
		Kind kind = Kind.of(player.getMainHandItem());
		return kind != null && kind != Kind.BLADE && size(player.getId(), player.getMainHandItem()) >= 1;
	}

	/** 0 for a tool like any other, 5 for the biggest. Shrinks again in the last second. */
	private static float size(int entity, ItemStack stack) {
		if (SIZES.isEmpty()) return 0;
		EventView.Live live = EventView.get("growing_tools");
		Size[] sizes = SIZES.get(entity);
		if (live == null || !live.started() || sizes == null) return 0;
		Kind kind = Kind.of(stack);
		Size size = kind == null ? null : sizes[kind.ordinal()];
		if (size == null) return 0;
		float now = EventView.now();
		return Math.max(0, size.at(now)) * Style.easeInOut((live.end() - now) / 20);
	}

	/** In front of the own eyes. Not as big as for the others, there has to be room for the world as well. */
	public static void own(PoseStack pose, ItemStack stack) {
		LocalPlayer player = Minecraft.getInstance().player;
		float size = player == null ? 0 : size(player.getId(), stack);
		if (size <= 0) return;
		float s = 1 + size * 0.22F;
		pose.translate(-0.03F * size, -0.02F * size, -0.1F * size);
		pose.scale(s, s, s);
	}

	public static void held(PoseStack pose, int entity, ItemStack stack) {
		float size = size(entity, stack);
		if (size <= 0) return;
		float s = 1 + size * 0.6F;
		pose.translate(0, 0.08F * size, -0.02F * size);
		pose.scale(s, s, s);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		SWINGS.removeIf(s -> now - s.since > SWING || now < s.since - 5);
		if (SWINGS.isEmpty()) return;
		World3D.lights(pose, out, camera, to -> {
			for (Swing s : SWINGS) {
				Vec3 ahead = Vec3.directionFromRotation(s.pitch, s.yaw), right = Vec3.directionFromRotation(0, s.yaw + 90);
				// Tilted a little, a flat one would only be a line for its owner.
				Vec3 side = right.scale(0.97).add(right.cross(ahead).scale(-0.24)).normalize();
				arc(to, s.at, ahead, side, s.reach * 0.45, s.reach, s.wide, (now - s.since) / SWING, 0xFFFFE9A8, 0xFFFF9A2E);
			}
		});
	}

	/**
	 * The light behind a blade: runs from one side to the other and fades behind itself.
	 *
	 * @param wide angle to each side
	 * @param t    0 to 1 for the whole of it
	 */
	static void arc(World3D.Lights to, Vec3 at, Vec3 ahead, Vec3 side, double inner, double outer, double wide, float t, int bright, int dark) {
		int parts = 28;
		float head = Style.easeOut(t / 0.55F), fade = 1 - Style.easeInOut((t - 0.35F) / 0.65F);
		for (int i = 0; i < parts; i++) {
			float a = i / (float) parts, b = (i + 1) / (float) parts;
			if (a > head) break;
			b = Math.min(b, head);
			float shine = Math.clamp(1 - (head - a) * 1.15F, 0, 1) * fade;
			if (shine <= 0.01F) continue;
			// Pointed at both ends like a crescent.
			double thickA = Math.sin(Math.PI * Math.min(1, a * 0.92 + 0.06)), thickB = Math.sin(Math.PI * Math.min(1, b * 0.92 + 0.06));
			Vec3 one = way(ahead, side, wide * (1 - 2 * a)), two = way(ahead, side, wide * (1 - 2 * b));
			double lowA = outer - (outer - inner) * thickA, lowB = outer - (outer - inner) * thickB, edgeA = outer - (outer - lowA) * 0.22, edgeB = outer - (outer - lowB) * 0.22;
			both(to, at.add(one.scale(outer)), at.add(two.scale(outer)), at.add(two.scale(edgeB)), at.add(one.scale(edgeA)), Style.alpha(bright, shine), Style.alpha(bright, shine * 0.8F));
			both(to, at.add(one.scale(edgeA)), at.add(two.scale(edgeB)), at.add(two.scale(lowB)), at.add(one.scale(lowA)), Style.alpha(dark, shine * 0.55F), Style.alpha(dark, 0));
		}
	}

	/** Seen from both sides. */
	static void both(World3D.Lights to, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int near, int far) {
		to.quad(a, b, c, d, near, far);
		to.quad(b, a, d, c, near, far);
	}

	private static Vec3 way(Vec3 ahead, Vec3 side, double angle) {
		return ahead.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
	}
}
