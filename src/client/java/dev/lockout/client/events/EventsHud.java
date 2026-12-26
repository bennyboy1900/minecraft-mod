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

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Countdown, announcement and the small cards of running events. */
public final class EventsHud {
	private static final int SHOW = 5200;
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm:ss");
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
	private static final long[] CHANGED = new long[9];
	private static long headshotSince = -10000;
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

	static void changed(int slot) {
		if (slot >= 0 && slot < 9) CHANGED[slot] = Util.getMillis();
	}

	/** Red letters above the head that was hit. */
	static void headshot(net.minecraft.world.phys.Vec3 at) {
		headshotSince = Util.getMillis();
	}

	private static void marks(Draw d) {
		long now = Util.getMillis();
		for (int i = 0; i < 9; i++) {
			float t = (now - CHANGED[i]) / 420F;
			if (t < 1) d.rect(d.width() / 2F - 90 + i * 20, d.height() - 21 - 8 * Mth.sin((float) Math.PI * t), 20, 20, Style.alpha(0xFFC77DFF, 0.7F * (1 - t)));
		}
		float t = (now - headshotSince) / 700F;
		if (t < 1) d.centeredShadowed(Component.translatable("event.lockout.big_heads.shot"), d.width() / 2F, d.height() / 2F - 34 - 10 * t, 1.6F * Style.easeBack(Math.min(1, t * 4)), Style.alpha(0xFFFF5040, Math.max(0.05F, 1 - t * t)));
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
		EventCards.tick();
		int left = ClientMatch.raw.getCompoundOrEmpty("events").getIntOr("next", 0) - ClientMatch.running;
		if (ClientMatch.raw.getCompoundOrEmpty("events").contains("paused")) left = 1000;
		for (EventView.Live live : EventView.live()) {
			if (!live.started()) left = Math.min(left, live.begin() - ClientMatch.running);
		}
		int second = (left + 19) / 20;
		if (second != lastSecond && second > 0 && second <= 3) UiSounds.play(Sounds.TICK, 0.9F + (3 - second) * 0.15F, 0.5F);
		lastSecond = second;
	}

	/** How long the description of an event without announcement stays open in the list. */
	private static final int UNFOLDED = 9000;

	/** Starts right away, so there is no card in the middle. The list on the left says at once what is going on. */
	private static boolean instant(EventView.Live l) {
		return l.def().quiet() || l.def().warning() == 0;
	}

	private static Component name(EventView.Live l) {
		return l.data().contains("variant") ? Component.translatable("event.lockout." + l.id() + (l.data().getBooleanOr("fooled", false) ? ".fooled" : ".t" + l.data().getIntOr("variant", 0))) : name(l.id());
	}

	private static Component text(EventView.Live l) {
		return Component.translatable("event.lockout." + l.id() + (l.data().contains("variant") ? l.data().getBooleanOr("fooled", false) ? ".fooled.desc" : ".d" + l.data().getIntOr("variant", 0) : ".desc"));
	}

	private static float folded;

	public static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying()) return;
		Draw d = new Draw(g);
		DreamView.overlay(d);
		overlays(d);
		HeroHud.draw(d);
		Trip.draw(d);
		BangView.draw(d);
		List<EventView.Live> live = EventView.live();
		SEEN.keySet().removeIf(id -> live.stream().noneMatch(l -> l.id().equals(id)));
		live.forEach(l -> SEEN.putIfAbsent(l.id(), Util.getMillis()));
		if (DuoView.filming()) {
			for (EventView.Live l : live) if (l.started()) DuoView.draw(d, l);
			return;
		}
		timer(d);
		float y = 25;
		folded = 25 + 26 * live.size() + (SEEN.isEmpty() ? 0 : 9) + (EventProps.snailDistance() == -1 || EventView.get("snail") != null ? 0 : 17);
		for (EventView.Live l : live) {
			chip(d, l, y);
			boolean open = details() || instant(l) && Util.getMillis() - SEEN.get(l.id()) < UNFOLDED;
			y += 26 + (open ? describe(d, l, y + 24) + 2 : 0);
		}
		if (!SEEN.isEmpty()) hint(d, y);
		snail(d, y + (SEEN.isEmpty() || details() ? 0 : 9));
		HeroHud.panel(d, folded + 2, y + 2);
		if (!details()) live.stream().filter(l -> !instant(l) && !l.id().equals("orbital") && Util.getMillis() - SEEN.get(l.id()) < SHOW).max((a, b) -> Long.compare(SEEN.get(a.id()), SEEN.get(b.id()))).ifPresent(l -> card(d, l));
		for (EventView.Live l : live) if (l.started()) extras(d, l);
		EventKeys.draw(d);
		dev.lockout.client.ui.gamble.GambleScreen.hud(d);
		slots(d);
		marks(d);
		EventCards.drawAlways(d);
		toast(d);
	}

	// ------------------------------------------------------------------ always there

	private static final float LEFT = 5;
	private static final float WIDTH = 122;

	/** Top left: when the next event comes. Everything that still runs hangs below it. */
	private static void timer(Draw d) {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		boolean paused = events.contains("paused");
		int left = Math.max(0, paused ? events.getIntOr("paused", 0) : events.getIntOr("next", 0) - ClientMatch.running);
		int total = Math.max(1, events.getIntOr("interval", 1200));
		boolean soon = left <= 100 && !paused;
		float pulse = soon && !EventView.calm() ? 1 + 0.12F * (left % 20) / 20F : 1;
		d.rect(LEFT, 5, WIDTH, 17, Style.PANEL);
		d.item("clock", LEFT + 11, 13, 12);
		d.fitted(Component.translatable("lockout.events.next"), LEFT + 22, 10, 0.8F, WIDTH - 62, Style.MUTED);
		// Two bars, like on a player.
		boolean shown = !paused || Util.getMillis() / 600 % 2 == 0;
		if (paused && !shown) {
			d.rect(LEFT + WIDTH - 23, 9, 3, 9, Style.WARM);
			d.rect(LEFT + WIDTH - 17, 9, 3, 9, Style.WARM);
		}
		Component time = shown ? Component.literal(Style.time(left)) : Component.empty();
		d.at(LEFT + WIDTH - 19, 13.5F, 1.1F * pulse, () -> d.g.text(d.font, time, -d.font.width(time) / 2, -4, soon ? Style.GOLD : Style.WARM, false));
		d.bar(LEFT, 21, WIDTH, 1.5F, 1 - left / (float) total, soon ? Style.GOLD : 0xFF7A8090);
		int lives = events.getIntOr("lives", -1);
		for (int i = 0; i < Math.min(10, lives); i++) d.item("totem_of_undying", LEFT + WIDTH + 9 + i * 10, 13, 10);
	}

	/** Belongs to nobody's list of events any more, but it is still out there. */
	private static void snail(Draw d, float y) {
		int distance = EventProps.snailDistance();
		if (distance == -1 || EventView.get("snail") != null) return;
		boolean near = distance >= 0 && distance < 12;
		boolean beat = near && ClientMatch.running / 5 % 2 == 0;
		d.rect(LEFT, y, WIDTH, 15, beat ? 0xE0501418 : Style.PANEL);
		d.rect(LEFT, y, 2.5F, 15, near ? Style.BAD : 0xFF78C060);
		d.item("nautilus_shell", LEFT + 13, y + 7.5F, 11);
		d.fitted(name("snail"), LEFT + 23, y + 4, 0.8F, 56, Style.WARM);
		d.right(distance < 0 ? Component.translatable("event.lockout.snail.elsewhere") : Component.literal(distance + " m"), LEFT + WIDTH - 5, y + 4, 0.8F, near ? Style.BAD : Style.MUTED);
	}

	/** The descriptions stay out of the way until somebody holds the key of the player list. */
	public static boolean details() {
		return ClientMatch.isEvents() && ClientMatch.state.isPlaying() && Minecraft.getInstance().options.keyPlayerList.isDown();
	}

	/** Unfolds below the chip of the event and returns its height. */
	private static float describe(Draw d, EventView.Live l, float y) {
		float w = Math.max(WIDTH, Math.min(190, d.width() * 0.42F));
		Component text = text(l);
		float h = d.font.split(text, (int) ((w - 14) / 0.8F)).size() * 8.5F + 7;
		d.rect(LEFT, y, w, h, 0xF0101217);
		d.rect(LEFT, y, 2.5F, h, color(l));
		d.wrapped(text, LEFT + 8, y + 4, 0.8F, w - 14, Style.WARM, false);
		return h;
	}

	/** Tells that there is more to read. */
	private static void hint(Draw d, float y) {
		if (!details()) d.fitted(Component.translatable("lockout.events.details", Minecraft.getInstance().options.keyPlayerList.getTranslatedKeyMessage()), LEFT + 2, y, 0.65F, WIDTH, Style.MUTED);
	}

	/** Slides in from the left and shows what is still to come of the event. */
	private static void chip(Draw d, EventView.Live l, float y) {
		long age = Util.getMillis() - SEEN.getOrDefault(l.id(), 0L);
		float in = EventView.calm() ? 1 : Style.easeOut((age + 60) / 220F);
		if (in <= 0) return;
		float shown = Mth.lerp(0.2F, PLACE.getOrDefault(l.id(), y), y);
		PLACE.put(l.id(), shown);
		float w = WIDTH;
		float x = LEFT - (1 - in) * (w + 8);
		int color = color(l);
		boolean started = l.started();
		d.rect(x, shown, w, 24, Style.PANEL);
		d.rect(x, shown, 2.5F, 24, color);
		d.item(l.def().icon(), x + 14, shown + 11, 15);
		d.fitted(name(l), x + 26, shown + 4, 0.9F, w - 54, Style.WARM);
		int seconds = started ? (l.left() + 19) / 20 : (l.begin() - ClientMatch.running + 19) / 20;
		// Ticks say nothing about time there.
		boolean tempo = started && l.id().equals("tickspeed");
		if (tempo) seconds = TempoView.seconds();
		int[] gauge = EventView.gauge(l.id());
		if (!started) {
			boolean blink = ClientMatch.running / 5 % 2 == 0;
			d.right(Component.literal(Integer.toString(Math.max(0, seconds))), x + w - 6, shown + 3, 1.2F, blink ? Style.BAD : Style.GOLD);
			d.fitted(Component.translatable("lockout.events.warning"), x + 26, shown + 14, 0.7F, w - 32, Style.BAD);
		} else {
			if (l.def().seconds() > 0 && !l.data().getBooleanOr("open", false)) d.right(Component.literal(Integer.toString(Math.max(0, seconds))), x + w - 6, shown + 4, 0.9F, seconds <= 5 ? Style.GOLD : Style.MUTED);
			if (gauge != null && gauge[1] > 0) d.bar(x + 26, shown + 15, w - 32, 3.5F, gauge[0] / (float) gauge[1], color);
			else if (gauge != null) d.text(Component.translatable("lockout.events.distance", gauge[0]), x + 26, shown + 14, 0.75F, color);
			else if (l.data().contains("holder")) d.fitted(Component.literal(l.data().getStringOr("holder", "")), x + 26, shown + 14, 0.8F, w - 32, color);
		}
		if (l.def().seconds() > 0) d.rect(x, shown + 23, w * (tempo ? Math.clamp(TempoView.part(), 0, 1) : started ? Math.clamp(l.left() / (float) Math.max(1, l.end() - l.begin()), 0, 1) : 1), 1, Style.alpha(color, 0.8F));
	}

	// ------------------------------------------------------------------ announcement

	/** Whether the card in the middle still says what this event is. */
	static boolean introduces(String id) {
		Long seen = SEEN.get(id);
		return seen != null && Util.getMillis() - seen < SHOW;
	}

	/** Every category has its own entrance. */
	private static void card(Draw d, EventView.Live l) {
		long age = Util.getMillis() - SEEN.get(l.id());
		boolean calm = EventView.calm();
		float in = Style.easeOut(age / 420F);
		float out = Style.easeInOut((age - SHOW + 450) / 450F);
		boolean special = l.def().special();
		int color = color(l);
		Component name = name(l);
		Component text = text(l);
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
		float middle = Math.min(Math.max(d.width() / 2F, LEFT + WIDTH + 8 + w / 2), d.width() - 5 - w / 2);
		float cx = Mth.lerp(out, middle + dx, 64);
		float cy = Mth.lerp(out, d.height() * 0.25F + dy, 25 + 12);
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
		if (l.def().deadly()) {
			Component deadly = Component.translatable("lockout.events.deadly");
			float tw = d.font.width(deadly) * 0.8F + 18;
			d.rect(w / 2 - tw, -h / 2 - 12, tw, 12, 0xFFB01E1E);
			d.item("skeleton_skull", w / 2 - tw + 8, -h / 2 - 6, 10);
			d.text(deadly, w / 2 - tw + 15, -h / 2 - 9, 0.8F, 0xFFFFFFFF);
		}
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
		// Pictures in several strengths come and go softly by themselves.
		wanted.removeIf(p -> p.getPath().matches(".*_[1-4]"));
		if (!wanted.equals(pictures)) {
			// Unannounced events change it without any sign.
			boolean loud = EventView.live().stream().noneMatch(l -> l.def().quiet() && l.started() && ClientMatch.running - l.begin() < 40);
			pictures = wanted;
			if (loud) pictureSince = now;
		}
		float blink = 1 - (now - pictureSince) / 380F;
		if (blink > 0 && !CameraRig.onStage()) d.rect(0, 0, d.width(), d.height(), Style.alpha(ClientOptions.get().reducedMotion ? 0xFF000000 : 0xFFF4EFE3, blink * (ClientOptions.get().reducedMotion ? 0.3F : 0.75F)));
		float flash = 1 - (now - flashSince) / (float) flashTime;
		if (flash > 0) d.rect(0, 0, d.width(), d.height(), Style.alpha(flashColor, flash * (ClientOptions.get().reducedMotion ? 0.15F : 0.4F)));
	}

	private static void extras(Draw d, EventView.Live l) {
		switch (l.id()) {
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
			case "fruit_ninja" -> FruitNinjaGame.draw(d, l);
			case "bodycam" -> bodycam(d);
			case "google_maps" -> map(d);
			case "time_rewind" -> rewind(d, l);
			case "portal_gun" -> sights(d, l);
			case "tickspeed" -> TempoView.draw(d);
			case "rule_vote", "bans" -> CouncilView.draw(d, l);
			case "betting" -> CouncilView.bets(d, l);
			case "mixer" -> MixerView.draw(d);
			case "body_swap", "random_pov" -> {
				if (l.data().contains("holder")) d.centeredShadowed(Component.translatable("event.lockout." + l.id() + ".whose", l.data().getStringOr("holder", "")), d.width() / 2F, 30, 1.1F, Style.GOLD);
			}
			case "legs_swap" -> {
				if (!l.data().contains("boss")) return;
				d.centeredShadowed(Component.translatable("event.lockout.legs_swap.boss", l.data().getStringOr("boss", "")), d.width() / 2F, 28, 1.1F, Style.GOLD);
				d.centeredShadowed(Component.translatable("event.lockout.legs_swap.you", l.data().getStringOr("holder", "")), d.width() / 2F, 41, 0.9F, Style.WARM);
			}
			case "hotbar_control" -> remoteBar(d, l);
			case "sahur", "self_duel", "super_rod" -> Figures.draw(d, l);
			case "backrooms" -> BackroomsView.draw(d, l);
			case "ice_slide" -> Slides.draw(d);
			case "rollercoaster" -> Coaster.draw(d, l);
			case "musical_chairs" -> ChairsView.draw(d, l);
			case "old_movie" -> movie(d, l);
			case "hotbar_shuffle" -> {
				float t = (Util.getMillis() - shuffleSince) / 450F;
				if (t < 1) for (int i = 0; i < 9; i++) d.rect(d.width() / 2F - 90 + i * 20, d.height() - 21 - 10 * Mth.sin((float) Math.PI * Math.clamp(t * 1.6F - i * 0.07F, 0, 1)), 20, 20, Style.alpha(Style.GOLD, 0.5F * (1 - t)));
			}
			default -> {
				if (!DuoView.draw(d, l) && !TossView.draw(d, l) && !TwistHud.draw(d, l) && !Rush.draw(d, l) && !EventGear.draw(d, l) && !EventCarnival.draw(d, l)) EventCards.draw(d, l);
			}
		}
	}

	/** The hotbar of somebody else, which this mouse wheel turns now. */
	private static void remoteBar(Draw d, EventView.Live l) {
		if (!l.data().contains("bar")) return;
		var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		float x = d.width() / 2F - 90, y = 40;
		d.centeredShadowed(Component.translatable("event.lockout.hotbar_control.theirs", l.data().getStringOr("holder", "")), d.width() / 2F, 28, 1, Style.GOLD);
		d.rect(x - 2, y - 2, 184, 24, 0xE0101217);
		var bar = l.data().getListOrEmpty("bar");
		int slot = l.data().getIntOr("slot", 0);
		for (int i = 0; i < bar.size(); i++) {
			d.rect(x + i * 20 + 1, y + 1, 18, 18, i == slot ? 0xFF4A4020 : 0xFF23262D);
			net.minecraft.world.item.ItemStack stack = ((CompoundTag) bar.get(i)).read("item", net.minecraft.world.item.ItemStack.CODEC, ops).orElse(net.minecraft.world.item.ItemStack.EMPTY);
			if (stack.isEmpty()) continue;
			d.g.item(stack, (int) x + i * 20 + 2, (int) y + 2);
			d.g.itemDecorations(d.font, stack, (int) x + i * 20 + 2, (int) y + 2);
		}
		d.frame(x + slot * 20, y, 20, 20, Style.GOLD);
		d.centeredShadowed(Component.translatable("event.lockout.hotbar_control.yours", l.data().getStringOr("boss", "")), d.width() / 2F, d.height() - 74, 0.85F, Style.MUTED);
	}

	private static void quiz(Draw d, EventView.Live l) {
		if (!l.data().contains("order")) return;
		int question = l.data().getIntOr("question", 0);
		String order = l.data().getStringOr("order", "012");
		int right = l.data().getIntOr("right", -1);
		// What the server has noted counts, not what the hand holds at the moment.
		int selected = EventCards.answer("quiz");
		boolean correct = l.data().getBooleanOr("correct", false);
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
		else d.centeredShadowed(Component.translatable(correct ? "event.lockout.quiz.right" : "event.lockout.quiz.wrong"), d.width() / 2F, y + 56, 1.6F, correct ? Style.GOOD : Style.BAD);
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
		// These cards tell the result themselves.
		if (age > 1900 || EventView.live().stream().anyMatch(l -> l.id().equals("shell_game") || l.id().equals("bomb") || l.id().equals("quiz"))) return;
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

	private static void bodycam(Draw d) {
		if (!ClientOptions.get().cameraEvents) return;
		int white = 0xE0FFFFFF;
		boolean blink = Util.getMillis() / 600 % 2 == 0;
		float x = d.width() - 8;
		d.right(Component.literal(LocalDateTime.now().format(STAMP)), x, 10, 1, white);
		d.right(Component.literal("BODYCAM 03  X" + String.format(Locale.ROOT, "%07d", Math.abs(ClientMatch.seed.hashCode()) % 10000000)), x, 21, 0.8F, white);
		if (blink) d.rect(x - 34, 33, 6, 6, 0xFFFF2A2A);
		d.right(Component.literal("REC"), x, 32, 1, white);
		// Battery, slowly getting empty like on every real one.
		d.frame(x - 60, 32, 16, 8, white);
		d.rect(x - 44, 34, 2, 4, white);
		d.rect(x - 58, 34, 9, 4, 0xFF78E070);
	}

	/** Looks like a map service, belongs to nobody. */
	private static void map(Draw d) {
		if (!ClientOptions.get().cameraEvents) return;
		var player = Minecraft.getInstance().player;
		float w = Math.min(190, d.width() - 2 * (LEFT + WIDTH + 12));
		float x = d.width() / 2F - w / 2;
		d.rect(x, 7, w, 18, 0xFFFFFFFF);
		d.frame(x, 7, w, 18, 0xFFD0D4DA);
		var biome = Minecraft.getInstance().level.getBiome(player.blockPosition()).unwrapKey();
		Component place = biome.map(k -> (Component) Component.translatable(k.identifier().toLanguageKey("biome"))).orElse(Component.literal("?"));
		d.fitted(Component.translatable("event.lockout.google_maps.search", place), x + 7, 12, 1, w - 32, 0xFF3C4043);
		d.rect(x + w - 19, 10, 12, 12, 0xFF2F7DE1);
		d.centered(Component.literal("➤"), x + w - 12.5F, 12, 1, 0xFFFFFFFF);
		d.rect(x, 28, 74, 13, 0xFFFFFFFF);
		d.text(Component.literal(player.getBlockX() + ", " + player.getBlockZ()), x + 5, 31, 0.85F, 0xFF5F6368);
		// The own position: the arrow always points up, because the map turns.
		float cx = d.width() / 2F, cy = d.height() / 2F;
		float pulse = Util.getMillis() / 1800F % 1;
		disc(d, cx, cy, 8 + pulse * 14, Style.alpha(0xFF2F7DE1, 0.35F * (1 - pulse)));
		disc(d, cx, cy, 6.5F, 0xFFFFFFFF);
		disc(d, cx, cy, 5, 0xFF2F7DE1);
		d.centered(Component.literal("▲"), cx + 0.5F, cy - 15, 0.9F, 0xFF2F7DE1);
		// Zoom buttons and scale for the look.
		float bx = d.width() - 24, by = d.height() - 74;
		d.rect(bx, by, 16, 33, 0xFFFFFFFF);
		d.rect(bx + 3, by + 16, 10, 1, 0xFFD0D4DA);
		d.centered(Component.literal("+"), bx + 8.5F, by + 4, 1.1F, 0xFF5F6368);
		d.centered(Component.literal("-"), bx + 8.5F, by + 21, 1.1F, 0xFF5F6368);
		float blocks = 10 * d.height() / (2 * 46 * (float) Math.tan(Math.toRadians(26)));
		float sx = d.width() - 34 - blocks;
		d.rect(sx, d.height() - 46, blocks, 2, 0xFF3C4043);
		d.rect(sx, d.height() - 50, 1, 6, 0xFF3C4043);
		d.rect(sx + blocks, d.height() - 50, 1, 6, 0xFF3C4043);
		d.centered(Component.literal("10 m"), sx + blocks / 2, d.height() - 56, 0.8F, 0xFF202124);
	}

	private static void disc(Draw d, float x, float y, float r, int color) {
		for (int i = Math.round(-r); i < r; i++) {
			float half = Mth.sqrt(Math.max(0, r * r - (i + 0.5F) * (i + 0.5F)));
			d.g.fill(Math.round(x - half), Math.round(y) + i, Math.round(x + half), Math.round(y) + i + 1, color);
		}
	}

	private static void rewind(Draw d, EventView.Live l) {
		boolean blink = Util.getMillis() / 350 % 2 == 0;
		if (blink) d.shadowed(Component.literal("◀◀"), d.width() - 98, 12, 1.6F, 0xFFFFFFFF);
		d.shadowed(Component.translatable("event.lockout.time_rewind.label"), d.width() - 68, 12, 1.6F, 0xFFFFFFFF);
		int left = Math.max(0, l.left());
		d.shadowed(Component.literal(String.format(Locale.ROOT, "SP  0:%02d:%02d", left / 20, left % 20 * 5)), d.width() - 98, 28, 1.1F, 0xFFFFFFFF);
	}

	/** Two arcs around the crosshair, each filled when its portal is open. */
	private static void sights(Draw d, EventView.Live l) {
		var player = Minecraft.getInstance().player;
		if (!player.getMainHandItem().is(dev.lockout.game.Marks.PORTAL_GUN)) return;
		float cx = d.width() / 2F, cy = d.height() / 2F;
		for (int side = 0; side < 2; side++) {
			int color = side == 0 ? 0xFF35A7FF : 0xFFFF8A1E;
			for (int i = -7; i <= 7; i++) {
				double a = i * 0.16;
				float x = cx + (side == 0 ? -1 : 1) * (float) Math.cos(a) * 11, y = cy + (float) Math.sin(a) * 13;
				d.rect(x - 1, y - 1, 2, 2, color);
			}
		}
		if (ClientMatch.running - l.begin() < 160) d.centeredShadowed(Component.translatable("event.lockout.portal_gun.keys", Minecraft.getInstance().options.keyAttack.getTranslatedKeyMessage(), Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage()), cx, d.height() - 74, 0.9F, Style.GOLD);
	}
}
