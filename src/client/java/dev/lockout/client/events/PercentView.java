package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Phase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Numbers over all heads, a row of fighters at the bottom and a star for everybody who has left the picture. */
final class PercentView {
	private static final Identifier DIGITS = Lockout.id("textures/event/percent.png");
	/** One digit on the sheet, and how much of that width it really needs. */
	private static final int CELL = 48, HIGH = 64;
	private static final float STEP = 0.56F;
	private static final double SIGHT = 44;

	private static final class Score {
		int percent;
		/** Runs after the real number. */
		float shown;
		float hit = -100;
	}

	private record Star(Vec3 at, float since) {
	}

	private static final Map<Integer, Score> SCORES = new HashMap<>();
	private static final List<Star> STARS = new ArrayList<>();
	private static boolean ghost;

	private PercentView() {
	}

	static void clear() {
		SCORES.clear();
		STARS.clear();
		release();
	}

	private static void release() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (ghost && player != null) Phase.ghost(player, 0);
		ghost = false;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		LocalPlayer own = Minecraft.getInstance().player;
		int id = tag.getIntOr("entity", -1);
		switch (what) {
			case "percent" -> {
				Score s = SCORES.computeIfAbsent(id, k -> new Score());
				s.percent = tag.getIntOr("percent", 0);
				if (!tag.getBooleanOr("hit", false)) return true;
				s.hit = now;
				if (own != null && own.getId() == id) EventCamera.shake(0.25F + Math.min(0.6F, s.percent / 400F));
			}
			case "percent_out" -> {
				Bodies.tumble(id, now, 7);
				boolean me = own != null && own.getId() == id;
				if (me) EventsHud.flash(0xFFFFFFFF, 420);
				if (own != null && at != null && own.position().distanceTo(at) < 30) EventCamera.shake(me ? 1.4F : 0.8F);
			}
			case "percent_star" -> STARS.add(new Star(at, now));
			case "percent_ghost" -> {
				if (own == null) return true;
				ghost = tag.getBooleanOr("on", false);
				Phase.ghost(own, ghost ? 2 : 0);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick(ClientLevel level, float now) {
		STARS.removeIf(s -> now > s.since + 30 || now < s.since - 5);
		if (EventView.get("percent") == null) {
			if (!SCORES.isEmpty() || ghost) {
				SCORES.clear();
				release();
			}
			return;
		}
		for (Score s : SCORES.values()) s.shown = Math.abs(s.percent - s.shown) < 1 ? s.percent : s.shown + (s.percent - s.shown) * 0.45F;
	}

	/** White, yellow, orange, red, and in the end nearly black. */
	private static int color(float percent) {
		float[] at = {0, 45, 100, 170, 300, 500};
		int[] colors = {0xFFFFFFFF, 0xFFFFE25A, 0xFFFF9A2E, 0xFFFF4030, 0xFFC01230, 0xFF7A0F3A};
		for (int i = 1; i < at.length; i++) if (percent < at[i]) return Style.mix(colors[i - 1], colors[i], (percent - at[i - 1]) / (at[i] - at[i - 1]));
		return colors[colors.length - 1];
	}

	// ------------------------------------------------------------------ over the heads

	private static boolean shows(Entity e) {
		return e instanceof LivingEntity living && living.isAlive() && !e.isInvisible() && !e.isSpectator() && !(e instanceof ArmorStand) && !(e instanceof EnderDragon) && !(e instanceof WitherBoss);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		for (Star s : STARS) star(pose, out, camera, s, now);
		if (!EventView.active("percent") || CameraRig.onStage()) return;
		Minecraft client = Minecraft.getInstance();
		float strength = EventView.strength("percent", 10, 8);
		for (Entity e : client.level.entitiesForRendering()) {
			if (!shows(e) || e == client.player && client.options.getCameraType().isFirstPerson()) continue;
			Vec3 at = e.getPosition(partial);
			double far = at.distanceTo(camera);
			Score s = SCORES.get(e.getId());
			if (far > SIGHT && (s == null || s.percent < 100)) continue;
			float value = s == null ? 0 : s.shown, age = s == null ? 100 : now - s.hit;
			float pop = EventView.calm() ? 1 : 1 + 0.7F * (float) Math.exp(-age * 0.32F);
			float size = (0.34F + Math.min(0.34F, value / 900)) * (1 + (float) Math.min(far, 60) / 22) * pop * strength;
			float shake = age < 9 && !EventView.calm() ? (9 - age) * 0.012F * Mth.sin(age * 5) : 0;
			// Names of players have their place below.
			label(pose, out, camera, at.add(shake, e.getBbHeight() + 0.42 + (e instanceof Player ? 0.3 : 0) + size * 0.45, 0), Math.round(value), size, color(value), value >= 300 ? 0.08F * Mth.sin(now * 0.9F) : 0);
		}
	}

	private static void label(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, int value, float size, int color, float turn) {
		String text = Integer.toString(value);
		float step = size * STEP, wide = size * CELL / HIGH, sign = 0.8F, width = step * (text.length() + sign);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		pose.rotate(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
		pose.rotate(com.mojang.math.Axis.ZP.rotation(turn));
		out.order(2).submitCustomGeometry(pose, RenderTypes.text(DIGITS), (p, buffer) -> {
			for (int i = 0; i <= text.length(); i++) {
				int digit = i < text.length() ? text.charAt(i) - '0' : 10;
				float x = -width / 2 + step * i + step / 2 - wide / 2 + (digit == 10 ? step * 0.12F : 0), y = size / 2, z = i * 0.002F, u = digit / 11F, v = (digit + 1) / 11F;
				buffer.addVertex(p, x, y, z).setColor(color).setUv(u, 0).setLight(LightCoordsUtil.FULL_BRIGHT);
				buffer.addVertex(p, x, y - size, z).setColor(color).setUv(u, 1).setLight(LightCoordsUtil.FULL_BRIGHT);
				buffer.addVertex(p, x + wide, y - size, z).setColor(color).setUv(v, 1).setLight(LightCoordsUtil.FULL_BRIGHT);
				buffer.addVertex(p, x + wide, y, z).setColor(color).setUv(v, 0).setLight(LightCoordsUtil.FULL_BRIGHT);
			}
		});
		pose.popPose();
	}

	/** A last twinkle: a cross of light that opens, turns and is gone. */
	private static void star(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Star s, float now) {
		float t = Math.clamp((now - s.since) / 24, 0, 1);
		if (t >= 1) return;
		float open = Mth.sin(t * (float) Math.PI);
		double far = Math.max(8, s.at.distanceTo(camera));
		float size = (float) (far * 0.16) * open;
		Vec3 way = s.at.subtract(camera).normalize(), side = way.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(way);
		World3D.flare(pose, out, camera, s.at, size * 0.5F, Style.alpha(0xFFFFFFFF, open), 0x00FFE27A);
		for (int i = 0; i < 4; i++) {
			double a = t * 2.4 + i * Math.PI / 2;
			Vec3 ray = side.scale(Math.cos(a)).add(up.scale(Math.sin(a))), wide = side.scale(-Math.sin(a)).add(up.scale(Math.cos(a))).scale(size * 0.09);
			Vec3 tip = s.at.add(ray.scale(size));
			World3D.glow(pose, out, camera, s.at.add(wide), s.at.subtract(wide), tip, tip, Style.alpha(0xFFFFF6D0, open), 0x00FFE27A);
		}
	}

	// ------------------------------------------------------------------ the fighters

	static void draw(Draw d, EventView.Live l) {
		if (CameraRig.onStage()) return;
		var list = l.data().getListOrEmpty("fighters");
		int n = list.size();
		if (n == 0) return;
		int left = n / 2, right = n - left;
		float room = d.width() / 2F - 91 - 34, wide = 78, size = Math.min(1, room / (wide * Math.max(left, right)));
		for (int i = 0; i < n; i++) {
			// The off hand has its place on the left, so that side starts further out.
			float x = i < left ? d.width() / 2F - 91 - 32 - (left - i) * wide * size : d.width() / 2F + 91 + 6 + (i - left) * wide * size;
			CompoundTag f = list.getCompoundOrEmpty(i);
			d.at(x, d.height() - 2 - 32 * size, size, () -> fighter(d, f));
		}
	}

	private static void fighter(Draw d, CompoundTag f) {
		Score s = SCORES.get(f.getIntOr("entity", -1));
		float value = s == null ? 0 : s.shown, age = s == null ? 100 : EventView.now() - s.hit;
		int color = color(value);
		boolean me = Minecraft.getInstance().player.getId() == f.getIntOr("entity", -1);
		d.rect(2, 6, 72, 25, 0xD0101217);
		d.rect(2, 29, 72, 2, me ? Style.GOLD : Style.mix(0xFF4DB8FF, color, Math.min(1, value / 100)));
		var connection = Minecraft.getInstance().getConnection();
		var info = connection == null ? null : connection.getPlayerInfo(UUID.fromString(f.getStringOr("uuid", new UUID(0, 0).toString())));
		if (info != null) {
			int jump = age < 7 && !EventView.calm() ? Math.round(3 * Mth.sin(age * 2.4F)) : 0;
			d.rect(3 + jump, 1, 26, 26, color);
			PlayerFaceExtractor.extractRenderState(d.g, info.getSkin(), 4 + jump, 2, 24);
		}
		String text = Integer.toString(Math.round(value));
		float size = 18 * (EventView.calm() ? 1 : 1 + 0.5F * (float) Math.exp(-age * 0.3F)), step = size * STEP;
		float x = 32;
		for (int i = 0; i <= text.length(); i++) {
			int digit = i < text.length() ? text.charAt(i) - '0' : 10;
			d.at(x + step * i, 12 - size / 2, size / HIGH, () -> d.g.blit(GuiPipeline.TEXTURED, DIGITS, 0, 0, digit * CELL, 0, CELL, HIGH, CELL * 11, HIGH, color));
		}
		d.fitted(Component.literal(f.getStringOr("name", "")), 32, 21, 0.75F, 40, me ? Style.GOLD : Style.WARM);
	}
}
