package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What the screen shows while somebody is after you: the eyes in the dark, the warning, the health of the twin. */
final class Figures {
	/** Same as on the server: how long everybody has to look at him. */
	private static final int STARE = 64;
	private static final int[] KNOCKS = {14, 26, 38};

	private static float near;
	private static ItemStack caught = ItemStack.EMPTY;
	private static Component caughtName = Component.empty();
	private static int catches;
	private static long caughtAt;
	private static Vec3 bite;
	private static float biteAt;
	private static float bonk;
	private static float shown = 20;

	private Figures() {
	}

	static void clear() {
		near = 0;
		bonk = 0;
		shown = 20;
		caught = ItemStack.EMPTY;
		bite = null;
	}

	static boolean accept(String what, CompoundTag tag) {
		if (what.equals("catch")) {
			var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
			caught = tag.read("item", ItemStack.CODEC, ops).orElse(ItemStack.EMPTY);
			caughtName = tag.read("name", net.minecraft.network.chat.ComponentSerialization.CODEC, ops).orElse(caught.getHoverName());
			catches = tag.getIntOr("n", 1);
			caughtAt = Util.getMillis();
			bite = null;
			EventCamera.shake(0.18F);
			return true;
		}
		if (what.equals("bite")) {
			bite = EventView.point(tag);
			biteAt = EventView.now();
			return true;
		}
		if (!what.equals("bonk")) return false;
		bonk = 1;
		EventCamera.shake(1);
		EventCamera.kick(16);
		EventsHud.flash(0xFFFFFFFF, 220);
		return true;
	}

	/** 0 to 1 while he holds the view, or -1. */
	static float stare() {
		EventView.Live l = EventView.get("sahur");
		if (l == null || !l.data().contains("from")) return -1;
		float t = (EventView.now() - l.begin()) / STARE;
		return t >= 0 && t < 1 ? t : -1;
	}

	/** Turns the view to him, whatever the mouse does. */
	static void frame(float seconds) {
		bonk = Math.max(0, bonk - seconds * 0.9F);
		LocalPlayer player = Minecraft.getInstance().player;
		if (stare() < 0 || player == null) return;
		EventView.Live l = EventView.get("sahur");
		Entity e = player.level().getEntity(l.data().getIntOr("sahur", -1));
		Vec3 at = (e == null ? EventView.point(l.data().getCompoundOrEmpty("from")) : e.position()).add(0, 1.55, 0), d = at.subtract(player.getEyePosition());
		float pull = 1 - (float) Math.exp(-seconds * 9);
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
		player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * pull);
		player.setXRot(player.getXRot() + (pitch - player.getXRot()) * pull);
	}

	static float zoom() {
		float t = stare();
		return t < 0 || EventView.calm() ? 1 : 1 - 0.55F * Style.easeInOut(Math.min(1, t * 1.25F));
	}

	static float roll() {
		return bonk <= 0 || EventView.calm() ? 0 : Mth.sin(bonk * 14) * 14 * bonk;
	}

	static void draw(Draw d, EventView.Live l) {
		if (l.id().equals("super_rod")) {
			rod(d);
			return;
		}
		if (l.id().equals("self_duel")) {
			twin(d, l);
			return;
		}
		float w = d.width(), h = d.height(), mid = w / 2;
		float t = stare();
		if (t >= 0) {
			// Everything black, only the eyes are left. They open on the first knock.
			float ticks = t * STARE, out = Math.clamp((ticks - 56) / 8F, 0, 1);
			d.rect(0, 0, w, h, Style.alpha(0xFF000000, 0.97F * Math.min(1, ticks / 5) * (1 - out)));
			float open = Math.clamp((ticks - 12) / 5F, 0, 1);
			float blink = ticks > 30 && ticks < 34 ? 0.1F : 1, grow = 0.8F + t * 1.5F, knock = 0;
			for (int k : KNOCKS) if (ticks >= k) knock = Math.max(knock, 1 - (ticks - k) / 9F);
			float size = 11 * grow, y = h / 2 - size * 0.7F, alpha = 1 - out;
			for (int side = -1; side <= 1; side += 2) {
				float x = mid + side * size * 1.25F, tall = size * 1.25F * open * blink;
				for (int ring = 5; ring >= 1; ring--) d.rect(x - size / 2 - ring * 3, y - tall / 2 - ring * 3, size + ring * 6, tall + ring * 6, Style.alpha(0xFFFF7A26, (0.035F + 0.03F * knock) * alpha * open));
				d.rect(x - size / 2, y - tall / 2, size, tall, Style.alpha(Style.mix(0xFFFFB060, 0xFFFFFFFF, knock), alpha));
				float pupil = size * (0.42F - 0.12F * knock);
				if (tall > pupil) d.rect(x - pupil / 2, y - pupil * 0.7F, pupil, pupil * 1.4F, Style.alpha(0xFF120400, alpha));
			}
			for (int i = 0; i < 3; i++) {
				float since = ticks - KNOCKS[i];
				if (since < 0) continue;
				float pop = 1 + 0.5F * Math.max(0, 1 - since / 5);
				float x = mid + (i - 1) * 78;
				d.at(x, h * 0.72F, 2.4F * pop, () -> d.centeredShadowed(Component.translatable("event.lockout.sahur.tung"), 0, -4, 1, Style.alpha(0xFFFFB060, alpha)));
			}
			if (ticks > 50) d.at(mid, h * 0.72F + 30, 3.2F, () -> d.centeredShadowed(Component.translatable("event.lockout.sahur.sahur"), 0, -4, 1, Style.alpha(Style.BAD, alpha)));
			return;
		}
		if (!l.started()) return;
		CompoundTag tag = l.data();
		Minecraft client = Minecraft.getInstance();
		Entity e = client.level.getEntity(tag.getIntOr("sahur", -1));
		boolean you = tag.getBooleanOr("you", false);
		float close = e == null ? 0 : Math.clamp(1 - (e.distanceTo(client.player) - 3) / 20, 0, 1) * (you ? 1 : 0.35F);
		near += (close - near) * 0.06F;
		float beat = 0.6F + 0.4F * Math.abs(Mth.sin(EventView.now() * (0.12F + 0.2F * near)));
		edge(d, 0xFF8A1200, near * 0.6F * beat);
		if (tag.getBooleanOr("caught", false)) d.centeredShadowed(Component.translatable("event.lockout.sahur.done"), mid, 28, 1, Style.GOOD);
		else if (you && e != null) {
			float shake = EventView.calm() ? 0 : Mth.sin(EventView.now() * 2.4F) * near * 1.5F;
			d.centeredShadowed(Component.translatable("event.lockout.sahur.you", (int) e.distanceTo(client.player)), mid + shake, 28, 1.2F, Style.mix(0xFFFFB060, Style.BAD, near));
			behind(d, e, client.player);
		} else if (tag.contains("target")) d.centeredShadowed(Component.translatable("event.lockout.sahur.other", tag.getStringOr("target", "")), mid, 28, 1, Style.WARM);
	}

	/** A little sign on the edge that says where he comes from. */
	private static void behind(Draw d, Entity e, LocalPlayer player) {
		Vec3 way = e.position().subtract(player.position());
		float angle = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z)) - player.getYRot());
		if (Math.abs(angle) < 42) return;
		float x = angle > 0 ? d.width() - 26 : 26, y = d.height() / 2F, pulse = 1 + 0.12F * Mth.sin(EventView.now() * 0.5F);
		d.at(x, y, pulse, () -> {
			for (int i = 0; i < 9; i++) d.rect(angle > 0 ? 8 - i : -9 + i, -i, 1.2F, i * 2 + 1, Style.alpha(Style.BAD, 0.9F));
		});
		d.item(new ItemStack(dev.lockout.events.Stuff.BAT), x + (angle > 0 ? -14 : 14), y, 16);
	}

	static void edge(Draw d, int color, float alpha) {
		if (alpha < 0.01F) return;
		int steps = 14;
		for (int i = 0; i < steps; i++) {
			float a = alpha * (float) Math.pow(1 - i / (float) steps, 2) * 0.55F, s = 5;
			int c = Style.alpha(color, a);
			float at = i * s;
			d.rect(at, at, d.width() - 2 * at, s, c);
			d.rect(at, d.height() - at - s, d.width() - 2 * at, s, c);
			d.rect(at, at + s, s, d.height() - 2 * at - 2 * s, c);
			d.rect(d.width() - at - s, at + s, s, d.height() - 2 * at - 2 * s, c);
		}
	}

	/** The catch swings into the picture on a line. */
	private static void rod(Draw d) {
		if (bite != null && EventView.now() - biteAt < 45) {
			float pop = 1 + 0.12F * Mth.sin(EventView.now() * 0.9F);
			d.at(d.width() / 2F, d.height() * 0.36F, 1.9F * pop, () -> d.centeredShadowed(Component.translatable("event.lockout.super_rod.pull"), 0, -4, 1, Style.GOLD));
		}
		float age = (Util.getMillis() - caughtAt) / 1000F;
		if (caught.isEmpty() || age > 2.4F) return;
		float in = Style.easeBack(Math.min(1, age / 0.4F)), away = Style.easeInOut(Math.clamp((age - 2) / 0.4F, 0, 1));
		float x = d.width() / 2F, y = -40 + in * 92 - away * 100, sway = EventView.calm() ? 0 : Mth.sin(age * 7) * 7 * Math.max(0, 1 - age / 1.6F);
		for (int i = 0; i < 24; i++) d.rect(x + sway * i / 24F, (y - 14) * i / 24F, 0.8F, (y - 14) / 24F + 0.5F, 0xC0FFFFFF);
		for (int ring = 4; ring > 0; ring--) d.rect(x + sway - 16 - ring * 2, y - 16 - ring * 2, 32 + ring * 4, 32 + ring * 4, Style.alpha(Style.GOLD, 0.07F));
		d.item(caught, x + sway, y, 34);
		d.at(x + sway, y + 25, 1.2F, () -> d.centeredShadowed(caught.getCount() > 1 ? Component.literal(caught.getCount() + "x ").append(caughtName) : caughtName, 0, -4, 1, Style.WARM));
		if (catches > 1) d.centeredShadowed(Component.translatable("event.lockout.super_rod.count", catches), x + sway, y + 34, 0.8F, Style.MUTED);
	}

	static void render(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out, Vec3 camera, float now) {
		if (bite == null) return;
		float t = now - biteAt;
		if (t > 45 || !EventView.active("super_rod")) {
			bite = null;
			return;
		}
		for (int i = 0; i < 3; i++) {
			float r = (t * 0.06F + i / 3F) % 1;
			dev.lockout.client.render.World3D.ring(pose, out, camera, bite.add(0, 0.06, 0), r * 1.7, r * 1.7 + 0.18, Style.alpha(0xFFFFD23D, (1 - r) * 0.9F), Style.alpha(0xFFFFD23D, 0));
		}
		dev.lockout.client.render.World3D.label(pose, out, camera, bite.add(0, 0.9 + 0.08 * Math.sin(now), 0), Component.literal("!"), 0.07F, 0xFFFFD23D);
	}

	/** Two names, two bars, like in a fighting game. */
	private static void twin(Draw d, EventView.Live l) {
		CompoundTag tag = l.data();
		if (!l.started() || !tag.contains("twin") || tag.getBooleanOr("over", false)) return;
		LocalPlayer player = Minecraft.getInstance().player;
		float mid = d.width() / 2F, y = 26, wide = Math.clamp(d.width() / 2F - 172, 50, 120), theirs = tag.getFloatOr("health", 20) / 20;
		shown += (theirs * 20 - shown) * 0.08F;
		float mine = Math.min(1, player.getHealth() / player.getMaxHealth());
		d.at(mid, y + 5, 1.5F, () -> d.centeredShadowed(Component.literal("VS"), 0, -4, 1, Style.GOLD));
		for (int side = -1; side <= 1; side += 2) {
			float value = side < 0 ? mine : Math.min(1, theirs), x = side < 0 ? mid - 18 - wide : mid + 18;
			d.rect(x - 1, y - 1, wide + 2, 12, 0xE0101217);
			if (side > 0) d.rect(x, y, wide * Math.min(1, shown / 20), 10, 0xFFFFFFFF);
			float w = wide * value;
			int color = value < 0.3F ? Style.BAD : side < 0 ? Style.GOOD : 0xFFE06A4A;
			d.rect(side < 0 ? x + wide - w : x, y, w, 10, color);
			d.rect(side < 0 ? x + wide - w : x, y, w, 3, Style.alpha(0xFFFFFFFF, 0.25F));
			Component name = side < 0 ? Component.translatable("event.lockout.self_duel.you") : tag.contains("foe") ? Component.literal(tag.getStringOr("foe", "")) : Component.translatable("event.lockout.self_duel.twin");
			d.fittedCentered(name, x + wide / 2, y + 14, 0.8F, wide, Style.WARM);
		}
		if (EventView.now() - l.begin() < 34) d.at(mid, d.height() * 0.4F, 3.4F, () -> d.centeredShadowed(Component.translatable("event.lockout.self_duel.fight"), 0, -4, 1, Style.BAD));
	}
}
