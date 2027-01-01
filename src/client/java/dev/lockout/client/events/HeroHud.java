package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.Hero;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What a hero sees more than others: the rim of the picture, targets, the wheel of the belt and how full the ulti is. */
public final class HeroHud {
	/** Attack, skill key, sneak and swap hands of everybody, in the order of the heroes. */
	private static final String[][] ICONS = {{"spider_eye", "string", "lead", "cobweb"}, {"redstone_lamp", "firework_rocket", "blaze_powder", "beacon"}, {"cobblestone", "anvil", "rabbit_foot", "bell"},
			{"sugar", "lightning_rod", "powder_snow_bucket", "glass"}, {"iron_nugget", "firework_star", "feather", "shield"}, {"piston", "ender_eye", "elytra", "blue_ice"},
			{"leather_boots", "spider_spawn_egg", "rabbit_foot", "red_mushroom"}, {"iron_sword", "ink_sac", "slime_block", "black_dye"}};
	private static final String[] BELT = {"gray_dye", "tnt", "bat_spawn_egg"};
	private static final int[] FACES = {0, 5, 2, 3, 7, 1, 6, 4};

	private static List<Integer> marks = List.of();
	private static float marked = -100, markedUntil = -100;
	private static Vec3 danger;
	private static float sensed = -100;
	private static float aimUntil = -100;
	private static int sentAim;
	private static boolean wheel;
	private static float wheelSince = -100;
	private static double handX, handY;
	private static int belt, pointed = -1;
	private static float ulti = -100, rim;

	private HeroHud() {
	}

	static void clear() {
		marks = List.of();
		markedUntil = sensed = aimUntil = ulti = -100;
		wheel = false;
		belt = 0;
		pointed = -1;
		part = 0;
		full = false;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		switch (what) {
			case "hero_marks" -> {
				List<Integer> next = new ArrayList<>();
				tag.getListOrEmpty("list").forEach(t -> {
					if (t instanceof CompoundTag c) next.add(c.getIntOr("other", -1));
				});
				if (!next.equals(marks) || now > markedUntil) marked = now;
				marks = next;
				markedUntil = now + tag.getIntOr("ticks", 20);
			}
			case "hero_sense" -> {
				danger = at;
				sensed = now;
				HeroCamera.jerk(at);
			}
			case "hero_belt" -> belt = tag.getIntOr("belt", 0);
			case "hero_target" -> {
				aimUntil = now + tag.getIntOr("ticks", 60);
				LocalPlayer player = Minecraft.getInstance().player;
				player.setXRot(88);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void ulti(float now) {
		ulti = now;
		Hero hero = HeroView.hero();
		if (hero != null) EventsHud.flash(hero.color, 320);
	}

	// ------------------------------------------------------------------ belt

	static void wheel(boolean open) {
		if (open == wheel) return;
		wheel = open;
		if (open) {
			wheelSince = EventView.now();
			handX = handY = 0;
			pointed = -1;
		} else if (pointed >= 0 && HeroView.hero() == Hero.BATMAN) {
			belt = pointed;
			ClientMatch.send("event", "hero_belt", pointed);
		}
	}

	/** @return true while the mouse chooses from the wheel. The head stands still then. */
	static boolean mouse(double x, double y) {
		if (!wheel) return false;
		handX += x;
		handY += y;
		double far = Math.hypot(handX, handY);
		if (far > 60) {
			handX *= 60 / far;
			handY *= 60 / far;
		}
		// Three thirds, the first one at the top.
		if (far > 18) pointed = Math.floorMod(Math.round((float) (Math.atan2(handX, -handY) / (Math.PI * 2 / 3))), 3);
		return true;
	}

	static boolean choosing() {
		return wheel;
	}

	// ------------------------------------------------------------------ the great leap

	static boolean aiming() {
		return EventView.now() < aimUntil;
	}

	/** High above everything: whatever the eyes point at is where the green one comes down. */
	static void tick(LocalPlayer player) {
		if (!aiming() || --sentAim > 0) return;
		sentAim = 2;
		Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
		// Up there he passes through everything. So the ray must not ask for him, or it goes straight through the ground.
		var hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(150)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
		if (hit.getType() == HitResult.Type.MISS) return;
		Vec3 at = hit.getLocation();
		ClientMatch.send("event", String.format(Locale.ROOT, "hero_aim:%.1f,%.1f,%.1f", at.x, at.y, at.z), 0);
	}

	// ------------------------------------------------------------------ keys

	private static final int HIGH = 91, SHEET_W = 512, SHEET_H = 576;
	private static float part, last, out, filled = -100;
	private static boolean full;

	/** At the bottom left, where all keys are: the ring of the ulti, and the four powers around it. The chat is above.
	 * @param top   where the list ends
	 * @param taken where it ends while it is unfolded
	 * @param low   lower edge
	 * @return upper edge */
	static float panel(Draw d, float top, float taken, float low) {
		Minecraft mc = Minecraft.getInstance();
		HeroView.Figure f = HeroView.own();
		float now = EventView.now(), dt = Math.clamp(now - last, 0, 4);
		last = now;
		if (HeroView.hero() == null || f == null || f.hero == null || CameraRig.onStage() || HeroView.lottery() && now < f.since || mc.gui.screen() instanceof ChatScreen) {
			out = 0;
			return low;
		}
		// One step smaller if there is no room, so that every pixel still has a full one of the screen.
		int gui = mc.getWindow().getGuiScale();
		float k = low - top < HIGH && gui > 2 ? (gui - 1F) / gui : 1;
		// With many events at once only the pictures are left.
		boolean tight = low - top < HIGH * k - 1;
		float y = Math.max(top, low - (tight ? 64 : HIGH) * k);
		// Makes room for whoever reads about the events.
		float goal = taken > y + 1 ? 0 : f.grown(now);
		out = EventView.calm() ? goal : Mth.lerp(1 - (float) Math.exp(-dt * 0.35F), out, goal);
		if (out < 0.02F) return low;
		d.at(5 - Math.round((1 - out) * 170), Math.round(y), k, () -> {
			ring(d, f.hero, now, dt, tight);
			powers(d, f.hero, now, tight);
		});
		return goal > 0 ? y : Mth.lerp(out, low, y);
	}

	private static void sheet(Draw d, Hero hero, float x, float y, int u, int v, int size, int color) {
		d.g.blit(GuiPipeline.TEXTURED, Lockout.id("textures/gui/hero/ring_" + hero.key() + ".png"), Math.round(x), Math.round(y), u, v, size, size, size, size, SHEET_W, SHEET_H, color);
	}

	/** How full the ulti is. */
	private static void ring(Draw d, Hero hero, float now, float dt, boolean tight) {
		boolean calm = EventView.calm();
		float goal = Math.clamp(HeroView.energy() / (float) Hero.FULL, 0, 1);
		part = Math.abs(goal - part) < 0.004F ? goal : Mth.lerp(1 - (float) Math.exp(-dt * 0.3F), part, goal);
		if (goal >= 1 && !full) filled = now;
		full = goal >= 1;
		float age = now - filled, pop = full && !calm && age < 9 ? 1 + 0.16F * Mth.sin(age / 9 * (float) Math.PI) : 1;
		d.at(32, tight ? 32 : 40, pop, () -> {
			sheet(d, hero, -32, -32, 0, 0, 64, 0xFFFFFFFF);
			int step = part >= 1 ? 63 : part <= 0 ? 0 : Math.clamp(Math.round(part * 63), 1, 62);
			sheet(d, hero, -32, -32, step % 8 * 64, 64 + step / 8 * 64, 64, 0xFFFFFFFF);
			if (full) sheet(d, hero, -32, -32, 64, 0, 64, Style.alpha(0xFFFFFFFF, calm ? 0.6F : Math.max(1 - age / 14, 0.5F + 0.35F * Mth.sin(now * 0.22F))));
		});
		if (tight) return;
		Component name = Component.translatable("event.lockout.hero." + hero.key() + ".ulti");
		d.centeredShadowed(name, 32, 75, d.fit(name, 0.75F, 62), full ? Style.WARM : 0xFFB4B8C2);
		if (!full) return;
		Component keys = EventKeys.both(Minecraft.getInstance().options.keyShift, EventKeys.name(Keys.SKILL));
		float size = d.fit(keys, 0.65F, 56);
		EventKeys.cap(d, keys, Math.round(32 - (d.font.width(keys) * size + 6) / 2), 82, 9, size, true);
	}

	/** What the four keys do. */
	private static void powers(Draw d, Hero hero, float now, boolean tight) {
		var o = Minecraft.getInstance().options;
		KeyMapping[] keys = {o.keyAttack, Keys.SKILL, o.keyShift, o.keySwapOffhand};
		for (int i = 0; i < 4; i++) {
			boolean gadget = hero == Hero.BATMAN && i == 1;
			// The slots lie around the ring.
			float x = tight ? 68 + i % 2 * 24 : i == 0 || i == 3 ? 65 : 70, y = tight ? 9 + i / 2 * 24 : i * 23, wait = EventKeys.waiting(hero.power(i), now);
			sheet(d, hero, x, y, 128, 0, 22, 0xFFFFFFFF);
			d.item(gadget ? BELT[belt] : ICONS[hero.ordinal()][i], x + 11, y + 11, 15);
			if (wait > 0) {
				float high = Math.round(16 * wait);
				d.rect(x + 3, y + 19 - high, 16, high, 0xB4101114);
				d.rect(x + 3, y + 19 - high, 16, 1, Style.alpha(hero.color, 0.9F));
			} else if (wait > -1 && !EventView.calm()) d.rect(x + 3, y + 3, 16, 16, Style.alpha(0xFFFFFFFF, 0.7F * (1 + wait)));
			if (tight) continue;
			Component name = Component.translatable("lockout.events.power." + (gadget ? "batman_belt" + belt : hero.power(i)));
			float big = d.fit(name, 0.8F, 84);
			d.rect(x + 22, y + 1, d.font.width(name) * big + 7, 19, 0x78101217);
			d.shadowed(name, x + 25, y + 3, big, wait > 0 ? 0xFFA0A4AE : Style.WARM);
			EventKeys.cap(d, EventKeys.name(keys[i]), x + 25, y + 11, 9, 0.6F, wait <= 0);
		}
	}

	// ------------------------------------------------------------------ on the screen

	private static void piece(Draw d, Hero hero, int x, int y, int u, int v, int w, int h) {
		if (w > 0 && h > 0) d.g.blit(GuiPipeline.TEXTURED, Lockout.id("textures/gui/hero/frame_" + hero.key() + ".png"), x, y, u, v, w, h, w, h, 256, 288, 0xFFFFFFFF);
	}

	/** Around the whole screen, below hearts and hotbar. Nothing is stretched, the edges repeat between the corners. It comes in from outside, and a bit further while something great happens. */
	public static void frame(Draw d) {
		HeroView.Figure f = HeroView.own();
		float now = EventView.now();
		if (!ClientMatch.isEvents() || f == null || f.hero == null || CameraRig.onStage() || HeroView.lottery() && now < f.since) return;
		float in = f.grown(now);
		if (in <= 0) return;
		Hero hero = f.hero;
		int out = Math.round((EventView.calm() ? 0 : 60 * (1 - Style.easeOut(in))) + 4 * (1 - rim)), x = -out, y = -out, w = d.width() + 2 * out, h = d.height() + 2 * out, mid = w / 2, half = h / 2, right = x + w, low = y + h;
		for (int at = 96; at < mid; at += 32) {
			int part = Math.min(32, mid - at);
			piece(d, hero, x + at, y, 192, 0, part, 24);
			piece(d, hero, x + at, low - 24, 192, 24, part, 24);
			piece(d, hero, right - at - part, y, 224 - part, 0, part, 24);
			piece(d, hero, right - at - part, low - 24, 224 - part, 24, part, 24);
		}
		for (int at = 96; at < half; at += 32) {
			int part = Math.min(32, half - at);
			piece(d, hero, x, y + at, 192, 48, 24, part);
			piece(d, hero, right - 24, y + at, 216, 48, 24, part);
			piece(d, hero, x, low - at - part, 192, 80 - part, 24, part);
			piece(d, hero, right - 24, low - at - part, 216, 80 - part, 24, part);
		}
		piece(d, hero, x, y, 0, 0, 96, 96);
		piece(d, hero, right - 96, y, 96, 0, 96, 96);
		piece(d, hero, x, low - 96, 0, 96, 96, 96);
		piece(d, hero, right - 96, low - 96, 96, 96, 96, 96);
		piece(d, hero, x, y + half - 24, 0, 240, 24, 48);
		piece(d, hero, right - 24, y + half - 24, 24, 240, 24, 48);
		piece(d, hero, x + mid - 64, y, 0, 192, 128, 48);
		piece(d, hero, x + mid - 64, low - 48, 128, 192, 128, 48);
	}

	/** The hotbar in the colours of the own hero, or the one of the game. */
	public static Identifier hotbar(Identifier real) {
		Hero hero = HeroView.hero();
		if (hero == null || !ClientMatch.isEvents()) return real;
		return switch (real.getPath()) {
			case "hud/hotbar" -> Lockout.id("hero/" + hero.key() + "_hotbar");
			case "hud/hotbar_selection" -> Lockout.id("hero/" + hero.key() + "_selection");
			case "hud/hotbar_offhand_left" -> Lockout.id("hero/" + hero.key() + "_left");
			case "hud/hotbar_offhand_right" -> Lockout.id("hero/" + hero.key() + "_right");
			default -> real;
		};
	}

	/** The same for the window of the inventory. */
	public static Identifier inventory(Identifier real) {
		Hero hero = HeroView.hero();
		return hero == null || !ClientMatch.isEvents() ? real : Lockout.id("textures/gui/hero/inventory_" + hero.key() + ".png");
	}

	static void draw(Draw d) {
		LocalPlayer player = Minecraft.getInstance().player;
		HeroView.Figure f = HeroView.own();
		if (player == null || f == null || f.hero == null) return;
		float now = EventView.now(), w = d.width(), h = d.height();
		boolean calm = EventView.calm();
		if (HeroView.lottery() && now < f.since) {
			// From outside the drum turns above the own head.
			if (Minecraft.getInstance().options.getCameraType().isFirstPerson()) reel(d, f, now, w, h);
			return;
		}
		float in = f.grown(now);
		if (in <= 0) return;
		boolean night = now < f.nightUntil, strong = now < ulti + 60 || night || now < f.fireUntil || now < f.frozenUntil || HeroCamera.filming();
		rim = Mth.lerp(0.06F, rim, strong ? 1 : 0);
		if (night) d.rect(0, 0, w, h, 0x24101830);
		if (now < f.frozenUntil) d.rect(0, 0, w, h, 0x14FFE070);
		if (HeroView.hero() == null || CameraRig.onStage()) return;
		if (now < sensed + 16 && danger != null) sense(d, player, now, w, h);
		if (aiming()) {
			float left = (aimUntil - now) / 60;
			d.centeredShadowed(Component.translatable("event.lockout.hero.land"), w / 2, h / 2 + 26, 1, Style.WARM);
			d.bar(w / 2 - 40, h / 2 + 38, 80, 3, left, f.hero.color);
		}
		if (wheel) wheel(d, now, w, h);
		banner(d, f.hero, now, w, h, calm);
	}

	/** Zigzag lines on the side the danger comes from. */
	private static void sense(Draw d, LocalPlayer player, float now, float w, float h) {
		float t = (now - sensed) / 16, a = 1 - t;
		Vec3 way = danger.subtract(player.getEyePosition());
		float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z)) - player.getYRot());
		d.g.pose().pushMatrix();
		d.g.pose().translate(w / 2, h / 2);
		d.g.pose().rotate((float) Math.toRadians(turn));
		for (int i = -3; i <= 3; i++) {
			d.g.pose().pushMatrix();
			d.g.pose().rotate(i * 0.17F);
			float shake = EventView.calm() ? 0 : Mth.sin(now * 3 + i) * 1.5F, far = 46 + shake + 6 * t;
			for (int k = 0; k < 4; k++) d.rect(-1 + (k % 2 == 0 ? -1.5F : 1.5F), -far - k * 4 - 4, 2, 5, Style.alpha(i % 2 == 0 ? 0xFFFFFFFF : 0xFFFF4040, a));
			d.g.pose().popMatrix();
		}
		d.g.pose().popMatrix();
	}

	private static void wheel(Draw d, float now, float w, float h) {
		float in = EventView.calm() ? 1 : Style.easeBack(Math.min(1, (now - wheelSince) / 3));
		for (int i = 0; i < 3; i++) {
			double a = i * Math.PI * 2 / 3;
			float x = w / 2 + (float) Math.sin(a) * 52 * in, y = h / 2 - (float) Math.cos(a) * 46 * in;
			boolean on = i == pointed, now_ = i == belt;
			float s = on ? 22 : 18;
			d.rect(x - s, y - s, s * 2, s * 2, on ? 0xF02A2F40 : Style.PANEL);
			d.frame(x - s, y - s, s * 2, s * 2, on ? Style.GOLD : now_ ? 0xFF8FA8D0 : Style.LINE);
			d.item(BELT[i], x, y - 3, on ? 24 : 18);
			Component name = Component.translatable("lockout.events.power.batman_belt" + i);
			d.centeredShadowed(name, x, y + s - 9, d.fit(name, 0.7F, s * 2 - 4), on ? Style.WARM : Style.MUTED);
		}
		d.rect(w / 2 + (float) handX * 0.4F - 1.5F, h / 2 + (float) handY * 0.4F - 1.5F, 3, 3, Style.GOLD);
	}

	/** The name of the ulti flies through the picture on a slanted band. */
	private static void banner(Draw d, Hero hero, float now, float w, float h, boolean calm) {
		float t = (now - ulti) / 34;
		if (t < 0 || t >= 1) return;
		float in = calm ? 1 : Style.easeOut(Math.min(1, t * 5)), out = Math.clamp((1 - t) * 5, 0, 1), y = h * 0.27F;
		Component name = Component.translatable("event.lockout.hero." + hero.key() + ".ulti");
		d.g.pose().pushMatrix();
		d.g.pose().translate(w / 2, y);
		d.g.pose().rotate(calm ? 0 : -0.07F);
		float high = 15 * out, slide = calm ? 0 : (1 - in) * -w + (t - 0.5F) * 16;
		d.rect(-w, -high - 2, w * 2, 2, Style.alpha(hero.color, out));
		d.rect(-w, -high, w * 2, high * 2, Style.alpha(0xFF101116, 0.82F * out));
		d.rect(-w, high, w * 2, 2, Style.alpha(hero.color, out));
		if (out > 0.3F) d.centeredShadowed(name, slide, -9, d.fit(name, 2.4F, w * 0.8F), Style.mix(hero.color, 0xFFFFFFFF, 0.35F));
		d.g.pose().popMatrix();
	}

	// ------------------------------------------------------------------ lottery

	/** Place on the drum, in faces. Ends exactly on the right one. */
	private static float drum(HeroView.Figure f, float now) {
		float t = Math.clamp(1 - (f.since - now) / Hero.REEL, 0, 1);
		int goal = 0;
		for (int i = 0; i < 8; i++) if (FACES[i] == f.hero.ordinal()) goal = i;
		float eased = 1 - (float) Math.pow(1 - Math.min(1, t / 0.86F), 2.6);
		return goal - 40 * (1 - eased);
	}

	private static void reel(Draw d, HeroView.Figure f, float now, float w, float h) {
		float at = drum(f, now), y = h * 0.56F, s = 40;
		boolean done = f.since - now < Hero.REEL * 0.14F;
		d.plate(w / 2 - 28, y - 56, 56, 112, 1);
		int low = Mth.floor(at) - 1;
		for (int i = low; i <= low + 3; i++) {
			float off = i - at;
			if (Math.abs(off) > 1.35F) continue;
			Hero hero = Hero.of(FACES[Math.floorMod(i, 8)]);
			float a = Math.clamp(1.3F - Math.abs(off) * 0.8F, 0, 1);
			face(d, hero, w / 2, y + off * 38, s * (1 - Math.abs(off) * 0.32F), a);
		}
		d.frame(w / 2 - 24, y - 24, 48, 48, done ? f.hero.color : Style.GOLD);
		if (done) d.centeredShadowed(EventsHud.name("hero_" + f.hero.key()), w / 2, y + 62, 1.5F, Style.mix(f.hero.color, 0xFFFFFFFF, 0.3F));
	}

	private static void face(Draw d, Hero hero, float x, float y, float size, float alpha) {
		d.at(x, y, size / 8, () -> {
			d.g.blit(GuiPipeline.TEXTURED, HeroView.texture(hero), -4, -4, 8, 8, 8, 8, 8, 8, 64, 64, Style.alpha(0xFFFFFFFF, alpha));
			d.g.blit(GuiPipeline.TEXTURED, HeroView.texture(hero), -4, -4, 40, 8, 8, 8, 8, 8, 64, 64, Style.alpha(0xFFFFFFFF, alpha));
		});
	}

	// ------------------------------------------------------------------ in the world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		if (HeroView.lottery()) for (HeroView.Figure f : HeroView.figures()) {
			if (f.gone >= 0 || now >= f.since || now < f.since - Hero.REEL || !(level.getEntity(f.entity) instanceof Entity e)) continue;
			if (e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) continue;
			drum(pose, out, camera, f, e.getPosition(partial).add(0, e.getBbHeight() + 0.95, 0), now);
		}
		if (now < markedUntil) for (int i = 0; i < marks.size(); i++) if (level.getEntity(marks.get(i)) instanceof Entity e) mark(pose, out, camera, e, now, now - marked - i * 2.2F, partial);
		if (aiming()) {
			LocalPlayer player = Minecraft.getInstance().player;
			Vec3 eye = player.getEyePosition(partial), look = player.getViewVector(partial);
			var hit = level.clip(new ClipContext(eye, eye.add(look.scale(150)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
			if (hit.getType() != HitResult.Type.MISS) for (int i = 0; i < 3; i++) {
				double r = 9 - i * 3 + 0.4 * Math.sin(now * 0.4 - i);
				World3D.ring(pose, out, camera, hit.getLocation().add(0, 0.6 + i * 0.1, 0), r - 0.9, r, 0x6040FF40, 0xFF8CF05A);
			}
		}
	}

	/** Eight faces on a drum that turns above the head. */
	private static void drum(PoseStack pose, SubmitNodeCollector out, Vec3 camera, HeroView.Figure f, Vec3 at, float now) {
		float turn = drum(f, now);
		Vec3 look = camera.subtract(at).multiply(1, 0, 1);
		look = look.lengthSqr() < 0.001 ? new Vec3(0, 0, 1) : look.normalize();
		Vec3 side = new Vec3(look.z, 0, -look.x), ahead = look;
		double r = 0.62, half = 0.27;
		float pop = f.since - now < 8 ? 1 + 0.25F * Mth.sin((float) Math.PI * (8 - (f.since - now)) / 8) : 1;
		for (int i = 0; i < 8; i++) {
			double a = (i - turn) * Math.PI / 4;
			if (Math.cos(a) < -0.1) continue;
			double a0 = a - Math.PI / 8, a1 = a + Math.PI / 8;
			Vec3 top = at.add(ahead.scale(Math.cos(a0) * r * pop)).subtract(0, Math.sin(a0) * r * pop, 0), low = at.add(ahead.scale(Math.cos(a1) * r * pop)).subtract(0, Math.sin(a1) * r * pop, 0), x = side.scale(half * pop);
			int shade = Style.mix(0xFF000000, 0xFFFFFFFF, (float) (0.35 + 0.65 * Math.max(0, Math.cos(a))));
			pose.pushPose();
			pose.translate(-camera.x, -camera.y, -camera.z);
			out.submitCustomGeometry(pose, RenderTypes.entityCutout(HeroView.texture(Hero.of(FACES[i]))), (p, b) -> {
				for (int layer = 0; layer < 2; layer++) {
					float u = layer == 0 ? 0.125F : 0.625F, v = 0.125F;
					Vec3 off = ahead.scale(layer * 0.012);
					Vec3[] c = {top.subtract(x), low.subtract(x), low.add(x), top.add(x)};
					float[][] uv = {{u, v}, {u, v + 0.125F}, {u + 0.125F, v + 0.125F}, {u + 0.125F, v}};
					for (int k = 0; k < 4; k++) b.addVertex(p, (float) (c[k].x + off.x), (float) (c[k].y + off.y), (float) (c[k].z + off.z)).setColor(shade).setUv(uv[k][0], uv[k][1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
				}
			});
			pose.popPose();
		}
	}

	/** Four corners that shoot in from outside, turn and click into place. */
	private static void mark(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Entity e, float now, float age, float partial) {
		if (age < 0) return;
		Vec3 at = e.getPosition(partial).add(0, e.getBbHeight() * 0.55, 0), look = camera.subtract(at).normalize(), side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look);
		float in = Style.easeOut(Math.min(1, age / 5));
		double r = (0.35 + 0.5 * Math.max(e.getBbWidth(), e.getBbHeight() * 0.7)) * (3 - 2 * in), turn = (1 - in) * 2.4 + (EventView.calm() ? 0 : now * 0.03), far = Math.max(1, camera.distanceTo(at) / 12), thick = 0.045 * far;
		int color = in < 1 ? 0xFFFFD070 : (int) (now / 3) % 2 == 0 ? 0xFFFF5038 : 0xFFFF8A60;
		Vec3 near = at.add(look.scale(e.getBbWidth() * 0.7));
		World3D.lights(pose, out, camera, l -> {
			for (int i = 0; i < 4; i++) {
				double a = turn + Math.PI / 4 + i * Math.PI / 2;
				Vec3 x = side.scale(Math.cos(a)).add(up.scale(Math.sin(a))), corner = near.add(x.scale(r));
				for (int s = -1; s <= 1; s += 2) {
					double b = a + Math.PI + s * Math.PI / 4;
					Vec3 leg = side.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
					World3D.ray(l, camera, corner, corner.add(leg.scale(r * 0.5)), thick, color, color);
				}
			}
		});
	}
}
