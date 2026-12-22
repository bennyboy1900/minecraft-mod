package dev.lockout.client.events;

import dev.lockout.Sounds;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Countdown, announcement and the small cards of running events. */
public final class EventsHud {
	private static final int SHOW = 5200;
	private static final Map<String, Long> SEEN = new HashMap<>();
	private static final Map<String, Float> PLACE = new HashMap<>();
	private static List<Identifier> pictures = List.of();
	private static long pictureSince = -1000;
	private static long flashSince = -10000;
	private static int flashColor;
	private static int flashTime = 1;
	private static long toastSince = -10000;
	private static boolean toastGood;
	private static long shuffleSince = -10000;
	private static CompoundTag spin;
	private static long spinSince;
	private static int lastSecond;

	private EventsHud() {
	}

	public static void clear() {
		SEEN.clear();
		PLACE.clear();
		pictures = List.of();
		spin = null;
		toastSince = -10000;
		shuffleSince = -10000;
		flashSince = -10000;
	}

	static void flash(int color, int millis) {
		flashSince = Util.getMillis();
		flashColor = color;
		flashTime = millis;
	}

	static void success() {
		toastSince = Util.getMillis();
		toastGood = true;
	}

	static void failed() {
		toastSince = Util.getMillis();
		toastGood = false;
	}

	static void shuffled() {
		shuffleSince = Util.getMillis();
	}

	static void spin(CompoundTag tag) {
		spin = tag;
		spinSince = Util.getMillis();
	}

	public static int color(EventView.Live live) {
		return color(live.def().category());
	}

	public static int color(String category) {
		return switch (category) {
			case "physics" -> 0xFF8A7BFF;
			case "body" -> 0xFFFF8FB8;
			case "mechanics" -> 0xFFFFA64D;
			case "challenge" -> 0xFFFFC83D;
			case "world" -> 0xFF5CD07A;
			case "loot" -> 0xFFFFE27A;
			case "camera" -> 0xFF5CC8FF;
			case "mobs" -> 0xFFE8604C;
			case "multiplayer" -> 0xFF48E0C8;
			case "rules" -> 0xFFB8C0D0;
			default -> 0xFFFF6BFF;
		};
	}

	public static MutableComponent name(String id) {
		return Component.translatable("event.lockout." + id);
	}

	/** Ticks of the last seconds before the next event, and of the start of an announced one. */
	public static void tick() {
		if (!ClientMatch.isEvents() || !ClientMatch.state.isPlaying()) return;
		int left = ClientMatch.raw.getCompoundOrEmpty("events").getIntOr("next", 0) - ClientMatch.running;
		for (EventView.Live live : EventView.live()) {
			if (!live.started()) left = Math.min(left, live.begin() - ClientMatch.running);
		}
		int second = (left + 19) / 20;
		if (second != lastSecond && second > 0 && second <= 3) UiSounds.play(Sounds.TICK, 0.9F + (3 - second) * 0.15F, 0.5F);
		lastSecond = second;
	}

	public static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying()) return;
		Draw d = new Draw(g);
		overlays(d);
		List<EventView.Live> live = EventView.live();
		SEEN.keySet().removeIf(id -> live.stream().noneMatch(l -> l.id().equals(id)));
		live.forEach(l -> SEEN.putIfAbsent(l.id(), Util.getMillis()));
		timer(d);
		float y = 5;
		for (EventView.Live l : live) {
			chip(d, l, y);
			y += 27;
		}
		live.stream().filter(l -> Util.getMillis() - SEEN.get(l.id()) < SHOW).max((a, b) -> Long.compare(SEEN.get(a.id()), SEEN.get(b.id()))).ifPresent(l -> card(d, l));
		for (EventView.Live l : live) if (l.started()) extras(d, l);
		slots(d);
		toast(d);
	}

	// ------------------------------------------------------------------ always there

	private static void timer(Draw d) {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		int left = Math.max(0, events.getIntOr("next", 0) - ClientMatch.running);
		int total = Math.max(1, events.getIntOr("interval", 1200));
		int seconds = (left + 19) / 20;
		boolean soon = seconds <= 5;
		float w = 92;
		float x = d.width() / 2F - w / 2;
		float pulse = soon && !EventView.calm() ? 1 + 0.08F * (left % 20) / 20F : 1;
		d.at(d.width() / 2F, 11, pulse, () -> {
			d.rect(-w / 2, -7, w, 14, Style.PANEL);
			d.text(Component.translatable("lockout.events.next"), -w / 2 + 6, -3, 0.75F, Style.MUTED);
			d.right(Component.literal(Style.time(left)), w / 2 - 6, -4, 1, soon ? Style.GOLD : Style.WARM);
			d.bar(-w / 2, 7, w, 2, 1 - left / (float) total, soon ? Style.GOLD : 0xFF7A8090);
		});
		int lives = events.getIntOr("lives", -1);
		if (lives < 0) return;
		for (int i = 0; i < Math.min(10, lives); i++) d.item("totem_of_undying", x + w + 11 + i * 10, 11, 10);
	}

	/** Slides in from the left and shows what is still to come of the event. */
	private static void chip(Draw d, EventView.Live l, float y) {
		long age = Util.getMillis() - SEEN.get(l.id());
		float in = EventView.calm() ? 1 : Style.easeOut((age - 500) / 350F);
		if (in <= 0) return;
		float shown = Mth.lerp(0.2F, PLACE.getOrDefault(l.id(), y), y);
		PLACE.put(l.id(), shown);
		float w = 118;
		float x = 5 - (1 - in) * (w + 8);
		int color = color(l);
		boolean started = l.started();
		d.rect(x, shown, w, 24, Style.PANEL);
		d.rect(x, shown, 2.5F, 24, color);
		d.item(l.def().icon(), x + 14, shown + 11, 15);
		d.fitted(name(l.id()), x + 26, shown + 4, 0.9F, w - 54, Style.WARM);
		int seconds = started ? (l.left() + 19) / 20 : (l.begin() - ClientMatch.running + 19) / 20;
		int[] gauge = EventView.gauge(l.id());
		if (!started) {
			boolean blink = ClientMatch.running / 5 % 2 == 0;
			d.right(Component.literal(Integer.toString(Math.max(0, seconds))), x + w - 6, shown + 3, 1.2F, blink ? Style.BAD : Style.GOLD);
			d.fitted(Component.translatable("lockout.events.warning"), x + 26, shown + 14, 0.7F, w - 32, Style.BAD);
		} else {
			if (l.def().seconds() > 0) d.right(Component.literal(Integer.toString(Math.max(0, seconds))), x + w - 6, shown + 4, 0.9F, seconds <= 5 ? Style.GOLD : Style.MUTED);
			if (gauge != null && gauge[1] > 0) d.bar(x + 26, shown + 15, w - 32, 3.5F, gauge[0] / (float) gauge[1], color);
			else if (gauge != null) d.text(Component.translatable("lockout.events.distance", gauge[0]), x + 26, shown + 14, 0.75F, color);
			else if (l.data().contains("holder")) d.fitted(Component.literal(l.data().getStringOr("holder", "")), x + 26, shown + 14, 0.8F, w - 32, color);
		}
		if (l.def().seconds() > 0) d.rect(x, shown + 23, w * (started ? Math.clamp(l.left() / (l.def().seconds() * 20F), 0, 1) : 1), 1, Style.alpha(color, 0.8F));
	}

	// ------------------------------------------------------------------ announcement

	/** Every category has its own entrance. */
	private static void card(Draw d, EventView.Live l) {
		long age = Util.getMillis() - SEEN.get(l.id());
		boolean calm = EventView.calm();
		float in = Style.easeOut(age / 420F);
		float out = Style.easeInOut((age - SHOW + 450) / 450F);
		boolean special = l.def().special();
		int color = color(l);
		Component name = name(l.id());
		Component text = Component.translatable("event.lockout." + l.id() + ".desc");
		float w = Math.min(d.width() - 40, 250);
		int lines = d.font.split(text, (int) ((w - 58) / 0.85F)).size();
		float h = Math.max(40, 27 + lines * 8.5F);
		float dx = 0, dy = 0, turn = 0, scale = 1;
		if (!calm) switch (l.def().category()) {
			case "physics" -> dy = (Style.easeBack(age / 520F) - 1) * -d.height() * 0.45F;
			case "body" -> scale = Style.easeBack(age / 480F);
			case "camera" -> turn = (1 - Style.easeOut(age / 650F)) * 180;
			case "mobs" -> dx = age < 520 ? (1 - in) * d.width() * 0.6F : age < 900 ? Mth.sin(age / 18F) * 3 * (900 - age) / 380F : 0;
			case "challenge" -> dy = (1 - Style.easeBack(age / 520F)) * -70;
			case "rules" -> scale = 1 + (1 - in) * 1.6F;
			case "world" -> dy = (1 - in) * d.height() * 0.4F;
			case "special" -> scale = 0.4F + 0.6F * Style.easeBack(age / 700F);
			default -> dx = (1 - Style.easeBack(age / 520F)) * -d.width() * 0.6F;
		}
		// On the way out the card flies to its place in the list.
		float middle = EventView.live().size() > 1 ? Math.min(Math.max(d.width() / 2F, 130 + w / 2), d.width() - 5 - w / 2) : d.width() / 2F;
		float cx = Mth.lerp(out, middle + dx, 64);
		float cy = Mth.lerp(out, d.height() * 0.25F + dy, 5 + 12);
		scale *= 1 - out * 0.75F;
		if (scale <= 0.02F || out >= 1) return;
		float glow = special ? 1 : 0;
		if (special && out <= 0) {
			float stripe = d.width() * Style.easeOut(age / 500F);
			d.rect(d.width() / 2F - stripe / 2, cy - h / 2 - 7, stripe, 1.5F, color);
			d.rect(d.width() / 2F - stripe / 2, cy + h / 2 + 6, stripe, 1.5F, color);
			d.centeredShadowed(Component.translatable("lockout.events.rare"), d.width() / 2F, cy - h / 2 - 19, 0.9F, color);
		}
		float lift = turn;
		d.g.pose().pushMatrix();
		d.g.pose().translate(cx, cy);
		d.g.pose().rotate((float) Math.toRadians(lift));
		d.g.pose().scale(scale, scale);
		d.rect(-w / 2, -h / 2, w, h, 0xF0101217);
		d.rect(-w / 2, -h / 2, w * Style.easeOut(age / 700F), 2, color);
		d.rect(-w / 2, -h / 2, 40, h, Style.alpha(color, 0.18F));
		if (glow > 0) d.frame(-w / 2, -h / 2, w, h, Style.mix(color, 0xFFFFFFFF, 0.5F + 0.5F * Mth.sin(age / 120F)));
		float pop = calm ? 1 : 1 + 0.35F * Math.max(0, 1 - age / 600F) + 0.04F * Mth.sin(age / 180F);
		d.item(l.def().icon(), -w / 2 + 20, 0, 27 * pop);
		d.fitted(name, -w / 2 + 49, -h / 2 + 7, 1.4F, w - 58, l.def().mood().equals("bad") ? 0xFFFF7A66 : l.def().mood().equals("good") ? 0xFF8CF0A0 : Style.GOLD);
		// Text appears line by line.
		float shown = calm ? 1 : Style.easeOut((age - 250) / 350F);
		if (shown > 0) d.wrapped(text, -w / 2 + 49, -h / 2 + 22, 0.85F, w - 58, Style.alpha(Style.WARM, Math.max(0.05F, shown)), false);
		int wait = l.begin() - ClientMatch.running;
		if (wait > 0 && l.def().warning() > 0) d.bar(-w / 2, h / 2 - 2, w, 2, wait / (l.def().warning() * 20F), Style.BAD);
		d.g.pose().popMatrix();
	}

	// ------------------------------------------------------------------ single events

	private static void overlays(Draw d) {
		long now = Util.getMillis();
		// The picture changes behind a short blink.
		List<Identifier> wanted = EventCamera.pictures();
		if (!wanted.equals(pictures)) {
			pictures = wanted;
			pictureSince = now;
		}
		float blink = 1 - (now - pictureSince) / 380F;
		if (blink > 0 && !CameraRig.onStage()) d.rect(0, 0, d.width(), d.height(), Style.alpha(ClientOptions.get().reducedMotion ? 0xFF000000 : 0xFFF4EFE3, blink * (ClientOptions.get().reducedMotion ? 0.3F : 0.75F)));
		float flash = 1 - (now - flashSince) / (float) flashTime;
		if (flash > 0) d.rect(0, 0, d.width(), d.height(), Style.alpha(flashColor, flash * (ClientOptions.get().reducedMotion ? 0.15F : 0.4F)));
	}

	private static void extras(Draw d, EventView.Live l) {
		switch (l.id()) {
			case "red_light" -> redLight(d, l);
			case "quiz" -> quiz(d, l);
			case "disco_floor" -> {
				String color = l.data().getStringOr("color", "");
				int left = l.data().getIntOr("change", 0) - ClientMatch.running;
				if (color.isEmpty() || left < -20) return;
				int tone = switch (color) {
					case "red" -> 0xFFC0392B;
					case "yellow" -> 0xFFF0C020;
					case "lime" -> 0xFF62C020;
					default -> 0xFF30A0E0;
				};
				float x = d.width() / 2F;
				d.rect(x - 52, 28, 104, 24, tone);
				d.frame(x - 52, 28, 104, 24, Style.WARM);
				d.centeredShadowed(Component.translatable("event.lockout.disco_floor.stand"), x, 32, 0.8F, 0xFFFFFFFF);
				d.bar(x - 46, 45, 92, 3, left / 80F, 0xFFFFFFFF);
			}
			case "scavenger" -> {
				String item = l.data().getStringOr("item", "minecraft:stick");
				float x = d.width() / 2F;
				d.rect(x - 60, 28, 120, 28, Style.PANEL);
				d.item(item.replace("minecraft:", ""), x - 44, 42, 20);
				d.text(Component.translatable("event.lockout.scavenger.bring"), x - 28, 32, 0.75F, Style.MUTED);
				d.fitted(dev.lockout.client.ui.Panel.stack(item.replace("minecraft:", "")).getHoverName(), x - 28, 42, 0.95F, 84, Style.GOLD);
			}
			case "cursed_slot" -> {
				int slot = l.data().getIntOr("slot", -1);
				if (slot < 0 || CameraRig.onStage()) return;
				float x = d.width() / 2F - 91 + slot * 20;
				float a = 0.45F + 0.25F * Mth.sin(Util.getMillis() / 160F);
				d.rect(x + 1, d.height() - 21, 20, 20, Style.alpha(0xFF6A1030, a));
				d.item("wither_rose", x + 11, d.height() - 29 + 2 * Mth.sin(Util.getMillis() / 260F), 12);
			}
			case "devils_pact", "slot_machine" -> d.centeredShadowed(Component.translatable("event.lockout." + l.id() + ".key", Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage()), d.width() / 2F, d.height() - 74, 0.9F, Style.GOLD);
			case "only_forward" -> arrow(d);
			case "old_movie" -> movie(d, l);
			case "hotbar_shuffle" -> {
				float t = (Util.getMillis() - shuffleSince) / 450F;
				if (t < 1) for (int i = 0; i < 9; i++) d.rect(d.width() / 2F - 90 + i * 20, d.height() - 21 - 10 * Mth.sin((float) Math.PI * Math.clamp(t * 1.6F - i * 0.07F, 0, 1)), 20, 20, Style.alpha(Style.GOLD, 0.5F * (1 - t)));
			}
			default -> {
			}
		}
	}

	private static void redLight(Draw d, EventView.Live l) {
		boolean red = l.data().getBooleanOr("red", false);
		int color = red ? 0xFFE8303A : 0xFF3CD070;
		int w = d.width(), h = d.height();
		float pulse = red ? 0.4F + 0.12F * Mth.sin(Util.getMillis() / 90F) : 0.22F;
		int strong = Style.alpha(color, pulse);
		d.g.fillGradient(0, 0, w, h / 4, strong, 0);
		d.g.fillGradient(0, h * 3 / 4, w, h, 0, strong);
		float x = w / 2F;
		d.rect(x - 13, 26, 26, 46, 0xF0101217);
		d.rect(x - 8, 30, 16, 16, red ? color : 0xFF3A1518);
		d.rect(x - 8, 51, 16, 16, red ? 0xFF153A20 : color);
		d.centeredShadowed(Component.translatable(red ? "event.lockout.red_light.stop" : "event.lockout.red_light.go"), x, 77, 1.6F, color);
	}

	private static void quiz(Draw d, EventView.Live l) {
		if (!l.data().contains("order")) return;
		int question = l.data().getIntOr("question", 0);
		String order = l.data().getStringOr("order", "012");
		int right = l.data().getIntOr("right", -1);
		int selected = Minecraft.getInstance().player.getInventory().getSelectedSlot();
		float w = Math.min(d.width() - 30, 320);
		float x = d.width() / 2F - w / 2;
		float y = d.height() * 0.42F;
		Component text = Component.translatable("event.lockout.quiz.q" + question);
		d.rect(x, y, w, 20, 0xF0101217);
		d.rect(x, y, w, 2, Style.GOLD);
		d.fittedCentered(text, d.width() / 2F, y + 7, 1, w - 14, Style.WARM);
		float bw = (w - 8) / 3;
		for (int i = 0; i < 3; i++) {
			float bx = x + i * (bw + 4);
			boolean chosen = selected == i;
			int fill = right < 0 ? chosen ? 0xFF4A3F1C : 0xF0181A20 : i == right ? 0xFF1F6B38 : chosen ? 0xFF7A2020 : 0xF0181A20;
			d.rect(bx, y + 24, bw, 26, fill);
			d.frame(bx, y + 24, bw, 26, right < 0 ? chosen ? Style.GOLD : Style.LINE : i == right ? Style.GOOD : Style.LINE);
			d.text(Component.literal(Integer.toString(i + 1)), bx + 5, y + 33, 1, chosen ? Style.GOLD : Style.MUTED);
			d.fittedCentered(Component.translatable("event.lockout.quiz.q" + question + "." + order.charAt(i)), bx + bw / 2 + 5, y + 33, 0.9F, bw - 22, Style.WARM);
		}
		int left = l.left() - 50;
		if (right < 0) d.bar(x, y + 53, w, 3, left / 270F, left < 100 ? Style.BAD : Style.GOLD);
		else d.centeredShadowed(Component.translatable(selected == right ? "event.lockout.quiz.right" : "event.lockout.quiz.wrong"), d.width() / 2F, y + 56, 1.2F, selected == right ? Style.GOOD : Style.BAD);
	}

	private static void slots(Draw d) {
		if (spin == null) return;
		long age = Util.getMillis() - spinSince;
		if (age > 4600) {
			spin = null;
			return;
		}
		float in = Math.min(Style.easeBack(age / 300F), Style.easeOut((4600 - age) / 250F));
		List<String> all = List.of("diamond", "gold_ingot", "apple", "tnt", "ender_pearl");
		String[] result = {spin.getStringOr("a", ""), spin.getStringOr("b", ""), spin.getStringOr("c", "")};
		d.at(d.width() / 2F, d.height() * 0.62F, in, () -> {
			d.rect(-62, -24, 124, 48, 0xFF7A1E2A);
			d.rect(-62, -24, 124, 4, Style.GOLD);
			d.rect(-62, 20, 124, 4, Style.GOLD);
			for (int i = 0; i < 3; i++) {
				float x = -38 + i * 38;
				d.rect(x - 16, -16, 32, 32, 0xFFF4EFE3);
				int stop = 1000 + i * 700;
				if (age >= stop) {
					d.item(result[i], x, 0, 24 * (1 + 0.3F * Math.max(0, 1 - (age - stop) / 200F)));
					continue;
				}
				d.g.enableScissor((int) x - 16, -16, (int) x + 16, 16);
				float roll = (age * 0.11F + i * 11) % 30;
				int first = (int) ((age * 0.11F + i * 11) / 30);
				for (int k = -1; k <= 1; k++) d.item(all.get(Math.floorMod(first - k, 5)), x, roll + k * 30 - 0, 22);
				d.g.disableScissor();
			}
			boolean win = result[0].equals(result[1]) && result[1].equals(result[2]);
			if (age > 2450 && win && !result[0].equals("tnt") && (age / 120) % 2 == 0) d.frame(-64, -26, 128, 52, Style.GOLD);
		});
	}

	private static void toast(Draw d) {
		long age = Util.getMillis() - toastSince;
		if (age > 1900) return;
		float in = Math.min(Style.easeBack(age / 260F), Style.easeOut((1900 - age) / 260F));
		int color = toastGood ? 0xFF8CF0A0 : 0xFFFF7A66;
		Component text = Component.translatable(toastGood ? "lockout.events.success" : "lockout.events.failed");
		d.at(d.width() / 2F, d.height() * 0.56F, Math.max(0.01F, in) * 1.6F, () -> d.g.text(d.font, text, -d.font.width(text) / 2, -4, color, true));
	}

	private static void arrow(Draw d) {
		float x = d.width() / 2F;
		for (int i = 0; i < 3; i++) {
			float t = (Util.getMillis() / 700F + i / 3F) % 1;
			d.centered(Component.literal("▲"), x, d.height() * 0.5F - 26 - t * 26, 1.4F, Style.alpha(Style.GOLD, Mth.sin(t * (float) Math.PI) * 0.8F));
		}
	}

	/** Title cards of a silent film. */
	private static void movie(Draw d, EventView.Live l) {
		int age = ClientMatch.running - l.begin();
		int scene = age / 200;
		int at = age % 200;
		if (at > 60 || !ClientOptions.get().cameraEvents) return;
		float in = Math.min(Style.easeOut(at / 10F), Style.easeOut((60 - at) / 10F));
		Component text = Component.translatable("event.lockout.old_movie.title" + scene % 4);
		float w = Math.min(d.width() - 60, d.font.width(text) * 1.2F + 50);
		float x = d.width() / 2F - w / 2;
		float y = d.height() - 92;
		d.rect(x, y, w, 30, Style.alpha(0xFF0C0B0A, in * 0.92F));
		d.frame(x + 3, y + 3, w - 6, 24, Style.alpha(0xFFE8E0CC, in));
		d.fittedCentered(text, d.width() / 2F, y + 11, 1.2F, w - 20, Style.alpha(0xFFE8E0CC, Math.max(0.05F, in)));
	}
}
