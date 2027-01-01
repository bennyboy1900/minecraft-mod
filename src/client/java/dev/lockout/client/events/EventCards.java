package dev.lockout.client.events;

import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** Cards on the screen that belong to one event: lights, signs, wires, cups and people with opinions. */
final class EventCards {
	private static final Identifier LIGHT = picture("traffic_light");
	private static final Identifier SIGNS = picture("signs");
	private static final Identifier CUP = picture("cup");
	private static final Identifier SIMON = picture("simon");
	private static final Identifier HEART = heart("full"), HEART_BLINKING = heart("full_blinking");
	private static final Identifier HEART_HALF = heart("half"), HEART_HALF_BLINKING = heart("half_blinking");
	private static final Identifier HEART_EMPTY = heart("container"), HEART_EMPTY_BLINKING = heart("container_blinking");
	private static final long MISTAKE_SHOWN = 2600;
	private static final int LED = 0xFFFF3B30;
	private static CompoundTag mistake;
	private static long mistakeSince;
	private static CompoundTag photo;
	private static long photoSince;
	private static String line;
	private static long lineSince;
	private static float work;
	private static long workSince;
	private static int answer = -1;
	private static String answered = "";
	private static double speed;
	private static Vec3 place;

	private EventCards() {
	}

	private static Identifier picture(String name) {
		return Lockout.id("textures/event/" + name + ".png");
	}

	/** From the health bar of the game, so a resource pack changes these as well. */
	private static Identifier heart(String name) {
		return Identifier.withDefaultNamespace("hud/heart/" + name);
	}

	static void clear() {
		mistake = null;
		photo = null;
		line = null;
		workSince = 0;
		answer = -1;
		place = null;
	}

	/** @return true if the message was meant for a card */
	static boolean accept(String what, CompoundTag tag) {
		long now = Util.getMillis();
		switch (what) {
			case "mistake" -> {
				mistake = tag;
				mistakeSince = now;
				EventCamera.kick(5);
				EventsHud.flash(0xFFFF3030, 220);
			}
			case "photo" -> {
				photo = tag;
				photoSince = now;
				EventsHud.flash(0xFFFFFFFF, 420);
			}
			case "line" -> {
				line = tag.getStringOr("line", "");
				lineSince = now;
				RoastVoice.say(line);
			}
			case "work" -> {
				work = tag.getFloatOr("work", 0);
				workSince = now;
			}
			case "answer" -> {
				answer = tag.getIntOr("slot", -1);
				answered = tag.getStringOr("id", "");
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** What the server has noted as the answer to an event, -1 for nothing yet. */
	static int answer(String event) {
		return answered.equals(event) ? answer : -1;
	}

	static void tick() {
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		Vec3 now = player.position().multiply(1, 0, 1);
		if (place != null) speed = Mth.lerp(0.18, speed, Math.min(99, now.distanceTo(place) * 72));
		place = now;
	}

	static void draw(Draw d, EventView.Live l) {
		switch (l.id()) {
			case "red_light" -> light(d, l);
			case "simon" -> simon(d, l);
			case "speed_limit" -> sign(d, l);
			case "shell_game" -> cups(d, l);
			case "bomb" -> bomb(d, l);
			case "minefield" -> detector(d);
			case "piano" -> {
				if (ClientMatch.running - l.begin() < 200) d.centeredShadowed(Component.translatable("event.lockout.piano.hint"), d.width() / 2F, d.height() - 74, 0.9F, Style.GOLD);
			}
			case "home_run" -> {
				int best = l.data().getIntOr("best", 0);
				if (best > 0) d.centeredShadowed(Component.translatable("event.lockout.home_run.best", best), d.width() / 2F, 30, 1.1F, Style.GOLD);
			}
			default -> {
			}
		}
	}

	/** On top of everything else, independent of what still runs. */
	static void drawAlways(Draw d) {
		countdown(d);
		mistake(d);
		photo(d);
		narrator(d);
	}

	// ------------------------------------------------------------------

	/** Five seconds, as large as possible. */
	private static void countdown(Draw d) {
		EventView.Live l = EventView.get("orbital");
		if (l == null || l.started()) return;
		float left = l.begin() - EventView.now();
		int second = Math.clamp((int) Math.ceil(left / 20), 1, 5);
		float part = 1 - (left % 20) / 20;
		int color = Style.mix(0xFFFFFFFF, 0xFFFF2A20, (5 - second) / 4F);
		float edge = 0.25F * (1 - part) * (6 - second) / 5F;
		d.g.fillGradient(0, 0, d.width(), d.height() / 3, Style.alpha(0xFFFF2010, edge), 0);
		d.g.fillGradient(0, d.height() * 2 / 3, d.width(), d.height(), 0, Style.alpha(0xFFFF2010, edge));
		float size = EventView.calm() ? 6 : 6 + 5 * (float) Math.exp(-part * 7);
		d.centeredShadowed(Component.literal("?"), d.width() / 2F, 12, 4, Style.alpha(0xFFFFFFFF, 0.9F));
		Component text = Component.literal(Integer.toString(second));
		d.at(d.width() / 2F, d.height() * 0.5F, size, () -> d.g.text(d.font, text, -d.font.width(text) / 2, -4, Style.alpha(color, Math.max(0.05F, 1 - part * part * 0.8F)), true));
	}

	/** The hearts this mistake has cost, blinking like the ones of the game, and below them what the next one costs. */
	private static void mistake(Draw d) {
		if (mistake == null) return;
		long age = Util.getMillis() - mistakeSince;
		if (age > MISTAKE_SHOWN) return;
		float alpha = Math.clamp((MISTAKE_SHOWN - age) / 300F, 0, 1);
		int x = d.width() / 2, y = d.height() - 108;
		int lost = mistake.getIntOr("lost", 0);
		if (lost > 0) {
			boolean blink = age < 600 && age / 150 % 2 == 0;
			d.at(x, y, 2, () -> {
				int from = -(heartsWidth(d, lost) + 7) / 2;
				d.g.text(d.font, "-", from, 1, Style.alpha(0xFFFFFFFF, Math.max(0.05F, alpha)), true);
				hearts(d, from + 7, 0, lost, blink, alpha);
			});
		}
		double next = mistake.getDoubleOr("next", 0);
		Component text = Component.translatable("lockout.events.next_mistake");
		int w = d.font.width(text) + 4, left = x - (w + heartsWidth(d, next)) / 2;
		d.g.text(d.font, text, left, y + 23, Style.alpha(0xFFFFFFFF, Math.max(0.05F, alpha)), true);
		hearts(d, left + w, y + 22, next, false, alpha);
	}

	/** Damage in half hearts. Whatever hurts at all is worth one. */
	private static int halves(double damage) {
		return damage <= 0.05 ? 0 : Math.max(1, (int) Math.round(damage));
	}

	/** More than one row of the health bar is written as a number. */
	private static Component heartCount(int halves) {
		return Component.literal((halves / 2) + (halves % 2 == 1 ? "½" : "") + "×");
	}

	private static int heartsWidth(Draw d, double damage) {
		int halves = halves(damage);
		return halves > 20 ? d.font.width(heartCount(halves)) + 11 : (halves + 1) / 2 * 8 + 1;
	}

	private static void hearts(Draw d, int x, int y, double damage, boolean blink, float alpha) {
		int halves = halves(damage), color = Style.alpha(0xFFFFFFFF, Math.max(0.05F, alpha));
		if (halves > 20) {
			Component count = heartCount(halves);
			d.g.text(d.font, count, x, y + 1, color, true);
			x += d.font.width(count) + 2;
			halves = 2;
		}
		for (int i = 0; i < halves; i += 2) {
			d.g.blitSprite(GuiPipeline.TEXTURED, blink ? HEART_EMPTY_BLINKING : HEART_EMPTY, x + i * 4, y, 9, 9, color);
			d.g.blitSprite(GuiPipeline.TEXTURED, i + 1 < halves ? blink ? HEART_BLINKING : HEART : blink ? HEART_HALF_BLINKING : HEART_HALF, x + i * 4, y, 9, 9, color);
		}
	}

	private static void light(Draw d, EventView.Live l) {
		int phase = l.data().getIntOr("phase", 0);
		float age = EventView.now() - l.data().getIntOr("since", l.begin());
		int color = phase == 2 ? 0xFFEE2E30 : phase == 1 ? 0xFFFFB828 : 0xFF38D668;
		int w = d.width(), h = d.height();
		float pulse = phase == 2 ? 0.34F + 0.1F * Mth.sin(Util.getMillis() / 110F) : phase == 1 ? 0.2F : 0.3F * Math.max(0, 1 - age / 14);
		int strong = Style.alpha(color, pulse);
		d.g.fillGradient(0, 0, w, h / 5, strong, 0);
		d.g.fillGradient(0, h * 4 / 5, w, h, 0, strong);
		float drop = EventView.calm() ? 1 : Style.easeBack((EventView.now() - l.begin()) / 14);
		float leave = Style.easeInOut((12 - l.left()) / 12F);
		// Hangs on a cable and swings a little after every change.
		float swing = EventView.calm() ? 0 : Mth.sin(age * 0.45F) * 5 * (float) Math.exp(-age * 0.07F);
		d.g.pose().pushMatrix();
		d.g.pose().translate(w / 2F, -8 - 96 * (1 - drop) - 96 * leave);
		d.g.pose().rotate((float) Math.toRadians(swing));
		d.rect(-1, -20, 2, 24, 0xFF4A4F58);
		int frame = (phase == 1 ? 2 : phase == 2 ? 3 : 1);
		// Amber blinks.
		if (phase == 1 && (int) age / 3 % 2 == 1) frame = 0;
		d.g.blit(GuiPipeline.TEXTURED, LIGHT, -20, 2, frame * 40, 0, 40, 88, 160, 88);
		if (frame > 0) for (int i = 4; i > 0; i--) disc(d, 0, 2 + 23 + (3 - frame) * 24, 9 + i * 3, Style.alpha(color, 0.07F));
		d.g.pose().popMatrix();
		float pop = 1.5F + 0.5F * Math.max(0, 1 - age / 5);
		if (leave <= 0 && drop > 0.9F) d.centeredShadowed(Component.translatable("event.lockout.red_light." + (phase == 2 ? "stop" : phase == 1 ? "wait" : "go")), w / 2F, 88, pop, color);
	}

	private static void disc(Draw d, float x, float y, float r, int color) {
		for (int i = -(int) r; i < r; i++) {
			float half = Mth.sqrt(Math.max(0, r * r - (i + 0.5F) * (i + 0.5F)));
			d.g.fill(Math.round(x - half), Math.round(y) + i, Math.round(x + half), Math.round(y) + i + 1, color);
		}
	}

	private static void simon(Draw d, EventView.Live l) {
		String order = l.data().getStringOr("order", "");
		if (order.isEmpty()) return;
		boolean says = l.data().getBooleanOr("says", true);
		int state = l.data().getIntOr("state", 0);
		float now = EventView.now(), age = now - l.data().getIntOr("from", 0), left = l.data().getIntOr("until", 0) - now;
		float in = EventView.calm() ? 1 : Style.easeBack(age / 7);
		if (left < -14) in = Math.max(0, 1 - (-14 - left) / 6);
		boolean over = left <= 0;
		int color = state == 1 ? Style.GOOD : state == 2 ? Style.BAD : Style.GOLD;
		boolean speaks = age < 16 && (int) age / 3 % 2 == 0;
		d.at(d.width() / 2F, 58, Math.max(0.01F, in), () -> {
			float w = 190;
			d.plate(-w / 2, -26, w, 52, 1);
			d.rect(-w / 2 + 1, -26, w - 2, 2, color);
			d.fade(-w / 2 + 1, -24, 50, 49, Style.alpha(color, 0.32F), Style.alpha(color, 0.08F));
			d.fade(-w / 2 + 51, -24, w - 52, 9, Style.alpha(color, 0.16F), 0);
			d.at(-w / 2 + 25, 2, 1.4F, () -> d.g.blit(GuiPipeline.TEXTURED, SIMON, -16, -16, (state == 2 ? 2 : speaks ? 0 : 1) * 32, 0, 32, 32, 96, 32));
			float middle = -w / 2 + 50 + (w - 50) / 2;
			// The whole trick: the first line is only there when Simon says so.
			if (says) d.fittedCentered(Component.translatable("event.lockout.simon.says"), middle, -18, 1, w - 60, Style.GOLD);
			d.fittedCentered(Component.translatable("event.lockout.simon." + order), middle, says ? -5 : -9, 1.6F, w - 60, 0xFFFFFFFF);
			if (state > 0) d.fittedCentered(Component.translatable("event.lockout.simon." + (state == 1 ? "good" : "bad")), middle, 12, 1, w - 60, color);
			else if (!over) d.bar(middle - 62, 15, 124, 3, left / Math.max(1, left + age), Style.GOLD);
		});
	}

	private static void sign(Draw d, EventView.Live l) {
		int limit = l.data().getIntOr("limit", -1);
		if (limit < 0) return;
		float age = EventView.now() - l.data().getIntOr("since", 0);
		float turn = EventView.calm() ? 1 : Math.clamp(age / 9, 0, 1);
		float x = d.width() / 2F;
		boolean fast = limit > 0 && speed > limit + 1.5;
		// A pole, and the sign that turns around once when it changes.
		d.rect(x - 1.5F, 46, 3, 14, 0xFF8A9099);
		d.g.pose().pushMatrix();
		d.g.pose().translate(x, 28);
		d.g.pose().scale(Math.max(0.04F, Math.abs(Mth.cos((1 - turn) * (float) Math.PI))), 1);
		d.g.blit(GuiPipeline.TEXTURED, SIGNS, -22, -22, (limit == 7 ? 0 : limit == 17 ? 1 : 2) * 44, 0, 44, 44, 132, 44);
		d.g.pose().popMatrix();
		int color = fast ? age < 34 ? 0xFFFFB03A : Style.BAD : Style.GOOD;
		d.plate(x - 32, 57, 64, 18, 1);
		d.rect(x - 31, 57, 62, 1, color);
		if (limit > 0) d.bar(x - 28, 71, 56, 2, (float) (speed / (limit * 1.5)), color);
		d.centered(Component.literal(Math.round(speed) + " km/h"), x, 61, 1, color);
	}

	/** A picture taken from the roadside. Nobody ever looks good on these. */
	private static void photo(Draw d) {
		if (photo == null) return;
		long age = Util.getMillis() - photoSince;
		if (age > 3600) return;
		float in = Math.min(Style.easeOut((age - 120) / 380F), Style.easeInOut((3600 - age) / 350F));
		if (in <= 0) return;
		int driven = photo.getIntOr("speed", 0), limit = photo.getIntOr("limit", 0), points = photo.getIntOr("points", 1);
		var player = Minecraft.getInstance().player;
		d.g.pose().pushMatrix();
		d.g.pose().translate(d.width() - 62, d.height() * 0.42F + (1 - in) * 160);
		d.g.pose().rotate((float) Math.toRadians(4));
		d.rect(-52, -50, 104, 104, 0xFFF1EEE6);
		d.rect(-47, -45, 94, 62, 0xFF7D8288);
		for (int i = 0; i < 31; i++) d.rect(-47, -45 + i * 2, 94, 1, 0x18000000);
		net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(d.g, player.getSkin(), -16, -34, 32);
		// Bar over the eyes, for data protection.
		d.rect(-19, -21, 38, 8, 0xFF000000);
		d.g.fill(-47, 8, 47, 17, 0xA0000000);
		d.text(Component.literal(driven + " km/h   (" + limit + ")"), -43, 9, 0.8F, 0xFFFFFFFF);
		d.fitted(Component.translatable("event.lockout.speed_limit.fine", driven - limit), -46, 22, 0.9F, 92, 0xFF24262B);
		d.fitted(Component.translatable("event.lockout.speed_limit.points", points), -46, 36, 0.9F, 92, 0xFFB3202A);
		d.g.pose().popMatrix();
	}

	// ------------------------------------------------------------------ cups

	private static int pace(int move) {
		return Math.max(7, 16 - move);
	}

	private static void cups(Draw d, EventView.Live l) {
		CompoundTag data = l.data();
		if (!data.contains("moves")) return;
		String moves = data.getStringOr("moves", "");
		int end = data.getIntOr("shuffled", 0), right = data.getIntOr("right", -1), prize = data.getIntOr("prize", 0);
		float t = EventView.now() - l.begin();
		float cy = d.height() * 0.56F, gap = 58, cx = d.width() / 2F;
		// A table with a wooden edge and a lamp above it.
		for (int i = 4; i > 0; i--) d.round(cx - 108 - i, cy - 36 - i, 216 + 2 * i, 74 + 2 * i, 4, Style.alpha(0xFF000000, 0.08F));
		d.round(cx - 108, cy - 38, 216, 76, 3, 0xFF3A220E);
		d.fade(cx - 106, cy - 36, 212, 72, 0xFFA66E36, 0xFF6E4420);
		d.rect(cx - 103, cy - 33, 206, 66, 0xFF2C1808);
		d.fade(cx - 102, cy - 32, 204, 64, 0xFF1E6A44, 0xFF0D3822);
		for (int i = 0; i < 6; i++) d.rect(cx - 80 + i * 10, cy - 32, 160 - i * 20, 64, 0x07FFF0B0);
		float[] x = {-1, 0, 1};
		float[] lift = new float[3];
		float[] front = new float[3];
		int[] at = {0, 1, 2};
		float clock = 40;
		for (int i = 0; i < moves.length() && t > clock; i++) {
			int pair = moves.charAt(i) - '0', a = pair == 1 ? 1 : 0, b = pair == 0 ? 1 : 2;
			float k = Style.easeInOut(Math.min(1, (t - clock) / pace(i)));
			int ca = at[a], cb = at[b];
			x[ca] = Mth.lerp(k, a - 1, b - 1);
			x[cb] = Mth.lerp(k, b - 1, a - 1);
			front[ca] = Mth.sin(k * (float) Math.PI);
			front[cb] = -front[ca];
			at[a] = cb;
			at[b] = ca;
			clock += pace(i);
		}
		boolean choose = t > end && right < 0;
		int mine = answer("shell_game");
		// Before and after the game the pearl may be seen.
		if (t < 40) lift[prize] = Math.min(Style.easeOut((t - 6) / 8), Style.easeInOut((38 - t) / 8));
		int found = right >= 0 ? at[right] : prize;
		if (right >= 0) for (int c = 0; c < 3; c++) {
			float since = t - end - 90;
			lift[c] = c == at[Math.clamp(mine, 0, 2)] ? Style.easeOut(since / 8) : Style.easeOut((since - 14) / 8);
		}
		if (lift[found] > 0.02F) d.item("ender_pearl", cx + x[found] * gap, cy + 16, 18);
		if (right >= 0 && found != at[Math.clamp(mine, 0, 2)] && mine >= 0) d.item("silverfish_spawn_egg", cx + x[at[mine]] * gap, cy + 16, 16);
		for (int pass = 0; pass < 2; pass++) for (int c = 0; c < 3; c++) {
			if ((front[c] >= 0) != (pass == 1)) continue;
			boolean hot = choose && at[Math.clamp(mine, 0, 2)] == c && mine >= 0;
			float px = cx + x[c] * gap, py = cy + 2 + front[c] * 9 - lift[c] * 30;
			d.at(px, py, 1 + front[c] * 0.12F, () -> {
				for (int i = 0; i < 3; i++) d.round(-19 + i * 2, 17 + i, 38 - i * 4, 7 - i * 2, 2, 0x30000000);
				if (hot) d.rect(-23, 24, 46, 2, Style.GOLD);
				d.g.blit(GuiPipeline.TEXTURED, CUP, -20, -22, 0, 0, 40, 44, 40, 44);
			});
		}
		if (choose) {
			for (int i = 0; i < 3; i++) d.key(Component.literal(Integer.toString(i + 1)), cx + (i - 1) * gap, cy + 40, 1.1F, mine == i, mine == i ? Style.GOLD : 0xFF4A4F5C);
			d.bar(cx - 104, cy + 56, 208, 3, 1 - (t - end) / 90, Style.GOLD);
		}
		String text = t < 40 ? "watch" : t < end ? "" : right < 0 ? "choose" : data.getBooleanOr("correct", false) ? "right" : "wrong";
		if (!text.isEmpty()) d.centeredShadowed(Component.translatable("event.lockout.shell_game." + text), cx, cy - 50, 1.2F, text.equals("right") ? Style.GOOD : text.equals("wrong") ? Style.BAD : Style.GOLD);
	}

	// ------------------------------------------------------------------ bomb

	private static int wire(String color) {
		return switch (color) {
			case "red" -> 0xFFE03A3A;
			case "blue" -> 0xFF3F7BFF;
			case "green" -> 0xFF3CC45A;
			case "yellow" -> 0xFFFFD23A;
			default -> 0xFFE9EBEE;
		};
	}

	private static Component colorName(String color) {
		return Component.translatable("event.lockout.bomb.color." + color).withColor(wire(color));
	}

	private static void bomb(Draw d, EventView.Live l) {
		CompoundTag data = l.data();
		if (!data.contains("wires")) return;
		String[] wires = data.getStringOr("wires", "red,blue,green").split(",");
		String clue = data.getStringOr("clue", "not");
		boolean judged = data.contains("correct"), good = data.getBooleanOr("correct", false);
		int mine = answer("bomb");
		float w = Math.min(d.width() - 20, 256), h = 108;
		float left = Math.max(0, l.end() - EventView.now());
		float jitter = !judged && left < 100 && !EventView.calm() ? Mth.sin(Util.getMillis() / 14F) * (1 - left / 100) * 1.6F : 0;
		float x = d.width() / 2F - w / 2 + jitter, y = Math.min(d.height() * 0.4F, d.height() - h - 64);
		int edge = judged ? good ? Style.GOOD : Style.BAD : left % 20 < 10 ? LED : 0xFF6A1A16;
		d.plate(x, y, w, h, 1);
		d.frame(x, y, w, h, edge);
		// The left side is the charge: four sticks, two straps and the clock.
		for (int i = 0; i < 4; i++) {
			d.rect(x + 7 + i * 12, y + 30, 11, 70, 0xFFB3261E);
			d.rect(x + 8 + i * 12, y + 30, 3, 70, 0xFFD9463C);
			d.rect(x + 16 + i * 12, y + 30, 2, 70, 0xFF7C1512);
			d.rect(x + 10 + i * 12, y + 26, 4, 4, 0xFFC9B48A);
		}
		d.rect(x + 5, y + 38, 51, 4, 0xFF2A2D33);
		d.rect(x + 5, y + 88, 51, 4, 0xFF2A2D33);
		d.rect(x + 9, y + 52, 42, 26, 0xFF3A3E46);
		d.rect(x + 12, y + 56, 36, 17, 0xFF190605);
		String clock = judged && good ? "OK" : String.format(Locale.ROOT, "%d.%d", (int) left / 20, (int) (left % 20) / 2);
		d.centered(Component.literal(clock), x + 30, y + 60, 1.2F, judged && good ? Style.GOOD : LED);
		Component[] args = {colorName(data.getStringOr("a", "red")), colorName(data.getStringOr("b", "red"))};
		String key = "event.lockout.bomb.clue." + clue + (clue.equals("beside") ? "." + data.getStringOr("side", "left") : clue.equals("riddle") ? "." + data.getStringOr("a", "red") : "");
		d.wrapped(Component.translatable(key, args[0], args[1]), x + 7, y + 6, 0.85F, w - 14, Style.WARM, false);
		for (int i = 0; i < 3; i++) {
			float wy = y + 38 + i * 19, wx = x + 62, ww = w - 74;
			boolean chosen = mine == i;
			int color = wire(wires[i]);
			if (chosen) d.rect(wx - 2, wy - 8, ww + 8, 18, 0x30FFC83D);
			d.key(Component.literal(Integer.toString(i + 1)), wx + 3, wy - 5, 0.9F, chosen, chosen ? Style.GOLD : 0xFF4A4F5C);
			d.rect(wx + 10, wy - 4, 5, 9, 0xFF8A9099);
			d.rect(wx + ww - 2, wy - 4, 5, 9, 0xFF8A9099);
			boolean cut = judged && chosen;
			int parts = (int) (ww - 17);
			for (int k = 0; k < parts; k += 2) {
				float q = k / (float) parts;
				if (cut && Math.abs(q - 0.5F) < 0.07F) continue;
				float sag = Mth.sin(q * (float) Math.PI * (1.5F + i * 0.5F)) * 3 + (cut ? Math.max(0, 0.25F - Math.abs(q - 0.5F)) * 16 : 0);
				d.rect(wx + 15 + k, wy - 2 + sag, 2, 3, color);
				d.rect(wx + 15 + k, wy + 1 + sag, 2, 1, Style.mix(color, 0xFF000000, 0.45F));
			}
			String says = clue.equals("liar") ? data.getIntOr("here", 0) == i ? "me" : data.getIntOr("solution", 0) == i ? "not_me" : "not"
					: clue.equals("labels") ? data.getIntOr("here", 0) == i ? "me" : data.getIntOr("there", 0) == i ? "that" : "not_me" : "";
			if (!says.isEmpty()) {
				Component text = Component.translatable("event.lockout.bomb.label." + says, colorName(clue.equals("labels") ? wires[data.getIntOr("here", 0)] : wires[data.getIntOr("here", 0)]));
				float tw = Math.min(ww - 30, d.font.width(text) * 0.75F + 8);
				d.rect(wx + 13 + (ww - 17 - tw) / 2, wy - 6, tw, 11, 0xFFF1EEE6);
				d.fittedCentered(Component.literal(text.getString()), wx + 13 + (ww - 17) / 2, wy - 3, 0.75F, tw - 6, 0xFF24262B);
			}
			if (chosen && !judged) d.item("shears", wx + ww - 14, wy + Mth.sin(Util.getMillis() / 150F), 14);
		}
		if (judged) d.centeredShadowed(Component.translatable("event.lockout.bomb." + (good ? "safe" : "boom")), d.width() / 2F, y + h + 5, 1.4F, edge);
	}

	private static void detector(Draw d) {
		int[] gauge = EventView.gauge("minefield");
		if (gauge == null) return;
		float x = d.width() / 2F;
		int lit = gauge[0] / 2;
		for (int i = 0; i < 10; i++) {
			int color = i < 4 ? 0xFF4CD070 : i < 7 ? 0xFFFFC83D : 0xFFFF4040;
			float h = 6 + i * 1.4F;
			d.rect(x - 40 + i * 8, 46 - h, 6, h, i < lit ? color : 0xA0202228);
		}
		boolean busy = Util.getMillis() - workSince < 300;
		d.centeredShadowed(Component.translatable("event.lockout.minefield." + (busy ? "working" : lit > 7 ? "close" : lit > 3 ? "near" : "far")), x, 51, 1, lit > 7 ? Style.BAD : Style.WARM);
		if (busy) d.bar(x - 40, 63, 80, 4, work, Style.GOOD);
	}

	private static void narrator(Draw d) {
		if (line == null) return;
		long age = Util.getMillis() - lineSince;
		Component text = Component.translatable("event.lockout.narrator." + line);
		int length = text.getString().length();
		long stay = 1600 + length * 62L;
		if (age > stay || !ClientOptions.get().cameraEvents || CameraRig.onStage()) return;
		// The words appear as if somebody was reading them out.
		String shown = text.getString().substring(0, (int) Math.min(length, age / 24));
		float out = Style.easeOut((stay - age) / 250F);
		float w = Math.min(d.width() - 30, 300);
		float x = d.width() / 2F - w / 2, y = d.height() - 100;
		int rows = d.font.split(text, (int) (w - 16)).size();
		d.plate(x, y - rows * 10, w, 14 + rows * 10, Style.GOLD, out);
		d.text(Component.translatable("event.lockout.narrator.who"), x + 8, y - rows * 10 + 3, 0.7F, Style.alpha(Style.GOLD, Math.max(0.05F, out)));
		d.wrapped(Component.literal(shown), x + 8, y - rows * 10 + 11, 1, w - 16, Style.alpha(0xFFF4EFE3, Math.max(0.05F, out)), false);
	}
}
