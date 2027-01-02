package dev.lockout.client.events;

import dev.lockout.Sounds;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.review.ReviewClient;
import dev.lockout.client.hud.Room;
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
		LAST.clear();
		LEAVING.clear();
		VEILED.clear();
		SayView.clear();
		SpellView.clear();
		MobCallView.clear();
		ForbiddenView.clear();
		VoiceView.clear();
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

	private static final java.util.Set<String> VEILED = new java.util.HashSet<>();

	private static String icon(EventView.Live l) {
		return VoiceView.veiled(l) ? "ender_eye" : l.def().icon();
	}

	private static Component text(EventView.Live l) {
		return Component.translatable("event.lockout." + l.id() + (l.data().contains("variant") ? l.data().getBooleanOr("fooled", false) ? ".fooled.desc" : ".d" + l.data().getIntOr("variant", 0) : ".desc"));
	}

	private static float folded;

	/** An event that has just ended slides out of the list instead of vanishing. */
	private record Leaving(EventView.Live live, float y, long since) {
	}

	private static final int LEAVE = 380;
	private static final Map<String, EventView.Live> LAST = new HashMap<>();
	private static final List<Leaving> LEAVING = new java.util.ArrayList<>();

	private static void leaving(Draw d, List<EventView.Live> live) {
		long now = Util.getMillis();
		LAST.forEach((id, l) -> {
			if (live.stream().noneMatch(o -> o.id().equals(id)) && PLACE.containsKey(id)) LEAVING.add(new Leaving(l, PLACE.remove(id), now));
		});
		LAST.clear();
		live.forEach(l -> LAST.put(l.id(), l));
		LEAVING.removeIf(l -> now - l.since > LEAVE);
		if (EventView.calm()) return;
		for (Leaving l : LEAVING) {
			float t = (now - l.since) / (float) LEAVE;
			float x = LEFT - Style.easeInOut(t) * (WIDTH + 14);
			d.plate(x, l.y, WIDTH, 24, color(l.live), 1 - t * 0.5F);
			d.item(icon(l.live), x + 14, l.y + 12, 15);
			d.fitted(name(l.live), x + 26, l.y + 8, 0.9F, WIDTH - 34, Style.alpha(Style.MUTED, 1 - t * 0.6F));
		}
	}

	public static void draw(GuiGraphicsExtractor g) {
		if (!ClientMatch.state.isPlaying()) return;
		Draw d = new Draw(g);
		DreamView.overlay(d);
		overlays(d);
		DroneView.cover(d);
		HeroHud.draw(d);
		Trip.draw(d);
		BangView.draw(d);
		List<EventView.Live> live = EventView.live();
		SEEN.keySet().removeIf(id -> live.stream().noneMatch(l -> l.id().equals(id)));
		for (EventView.Live l : live) {
			// Once it shows its true name it is introduced like a new one.
			if (VoiceView.veiled(l)) VEILED.add(l.id());
			else if (VEILED.remove(l.id())) SEEN.remove(l.id());
		}
		live.forEach(l -> SEEN.putIfAbsent(l.id(), Util.getMillis()));
		if (DuoView.filming() || RailgunView.filming()) {
			for (EventView.Live l : live) if (l.started()) DuoView.draw(d, l);
			return;
		}
		// With F3 or the coordinates of another mod in this corner the whole list hangs lower.
		float down = Room.below(d, 0, LEFT + WIDTH);
		Room.aside(d, 0, LEFT + WIDTH, () -> timer(d));
		leaving(d, live);
		float y = 25 + down;
		folded = y + 26 * live.size() + (SEEN.isEmpty() ? 0 : 9) + (SnailView.distance() == -1 || EventView.get("snail") != null ? 0 : 17) + (EventProps.hunterDistance() == -1 ? 0 : 17);
		for (EventView.Live l : live) {
			chip(d, l, y);
			boolean open = details() || instant(l) && Util.getMillis() - SEEN.get(l.id()) < UNFOLDED;
			y += 26 + (open ? describe(d, l, y + 24) + 2 : 0);
		}
		if (!SEEN.isEmpty()) hint(d, y);
		float row = y + (SEEN.isEmpty() || details() ? 0 : 9);
		snail(d, row);
		hunter(d, row + (SnailView.distance() == -1 || EventView.get("snail") != null ? 0 : 17));
		float list = y + 2;
		if (!details()) live.stream().filter(l -> !instant(l) && !l.id().equals("orbital") && Util.getMillis() - SEEN.get(l.id()) < SHOW).max((a, b) -> Long.compare(SEEN.get(a.id()), SEEN.get(b.id()))).ifPresent(l -> card(d, l));
		for (EventView.Live l : live) if (l.started()) extras(d, l);
		CouncilView.kept(d);
		EventKeys.draw(d, folded + 2, list);
		dev.lockout.client.ui.gamble.GambleScreen.hud(d);
		MogView.hud(d);
		slots(d);
		BodyPowers.draw(d);
		marks(d);
		EventCards.drawAlways(d);
		SayView.draw(d);
		SpellView.draw(d);
		MobCallView.draw(d);
		LondonView.draw(d);
		ForbiddenView.draw(d);
		VoiceView.draw(d);
		toast(d);
	}

	// ------------------------------------------------------------------ always there

	private static final float LEFT = 5;
	private static final float WIDTH = 122;

	/** Top left: when the next event comes. Everything that still runs hangs below it. */
	private static void timer(Draw d) {
		if (ReviewClient.on()) {
			ReviewClient.plate(d, LEFT, 5, WIDTH);
			return;
		}
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		boolean paused = events.contains("paused");
		int left = Math.max(0, paused ? events.getIntOr("paused", 0) : events.getIntOr("next", 0) - ClientMatch.running);
		int total = Math.max(1, events.getIntOr("interval", 1200));
		boolean soon = left <= 100 && !paused;
		float pulse = soon && !EventView.calm() ? 1 + 0.12F * (left % 20) / 20F : 1;
		d.plate(LEFT, 5, WIDTH, 17, 1);
		if (soon) d.frame(LEFT, 5, WIDTH, 17, Style.alpha(Style.GOLD, 0.25F + 0.45F * (left % 20) / 20F));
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
		d.bar(LEFT + 1, 20, WIDTH - 2, 1.5F, 1 - (left - (paused ? 0 : EventView.now() - ClientMatch.running)) / total, soon ? Style.GOLD : 0xFF7A8090);
		int lives = events.getIntOr("lives", -1);
		for (int i = 0; i < Math.min(10, lives); i++) d.item("totem_of_undying", LEFT + WIDTH + 9 + i * 10, 13, 10);
	}

	/** Belongs to nobody's list of events any more, but it is still out there. */
	private static void snail(Draw d, float y) {
		int distance = SnailView.distance();
		if (distance == -1 || EventView.get("snail") != null) return;
		boolean near = distance >= 0 && distance < 12;
		boolean beat = near && ClientMatch.running / 5 % 2 == 0;
		d.plate(LEFT, y, WIDTH, 15, near ? Style.BAD : 0xFF78C060, 1);
		if (beat) d.rect(LEFT + 1, y + 1, WIDTH - 2, 13, 0x50D02028);
		d.item("nautilus_shell", LEFT + 13, y + 7.5F, 11);
		d.fitted(name("snail"), LEFT + 23, y + 4, 0.8F, 56, Style.WARM);
		d.right(distance < 0 ? Component.translatable("event.lockout.snail.elsewhere") : Component.literal(distance + " m"), LEFT + WIDTH - 5, y + 4, 0.8F, near ? Style.BAD : Style.MUTED);
	}

	/** Like the snail he stays when his event is over, until somebody kills him. */
	private static void hunter(Draw d, float y) {
		int distance = EventProps.hunterDistance();
		if (distance == -1) return;
		boolean near = distance >= 0 && distance < 16;
		d.plate(LEFT, y, WIDTH, 15, near ? Style.BAD : 0xFFC0604A, 1);
		d.item("compass", LEFT + 13, y + 7.5F, 11);
		d.fitted(Component.translatable("event.lockout.hunter.name"), LEFT + 23, y + 4, 0.8F, 40, Style.WARM);
		Component where = distance == -3 ? Component.translatable("event.lockout.hunter.away") : distance < 0 ? Component.translatable("event.lockout.snail.elsewhere") : Component.literal(distance + " m");
		d.right(where, LEFT + WIDTH - 5, y + 4, 0.8F, near ? Style.BAD : Style.MUTED);
		// How much of him is left.
		d.bar(LEFT + 1, y + 13, WIDTH - 2, 1.5F, EventProps.hunterHealth() / 20, Style.BAD);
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
		float in = details() || EventView.calm() ? 1 : Math.min(Style.easeOut((Util.getMillis() - SEEN.get(l.id()) - 160) / 260F), Style.easeInOut((UNFOLDED - Util.getMillis() + SEEN.get(l.id())) / 260F));
		if (in <= 0.02F) return 0;
		float open = h * in;
		d.plate(LEFT, y + 1, w, open, color(l), in);
		if (in > 0.75F) d.wrapped(text, LEFT + 8, y + 5, 0.8F, w - 14, Style.alpha(Style.WARM, Math.max(0.05F, (in - 0.75F) * 4)), false);
		h = open + 1;
		return h;
	}

	/** Tells that there is more to read. */
	private static void hint(Draw d, float y) {
		if (!details()) d.shadowed(Component.translatable("lockout.events.details", Minecraft.getInstance().options.keyPlayerList.getTranslatedKeyMessage()), LEFT + 2, y + 1, 0.65F, 0xFFD8DAE0);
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
		d.plate(x, shown, w, 24, color, 1);
		float fresh = 1 - (age - 160) / 700F;
		if (fresh > 0 && fresh < 1 && !EventView.calm()) {
			// A light runs over it once.
			float at = (1 - fresh) * (w + 30) - 30;
			for (int i = 0; i < 6; i++) {
				float a = Math.max(1, at + i * 5), b = Math.min(w - 1, at + i * 5 + 5);
				if (b > a) d.rect(x + a, shown + 1, b - a, 22, Style.alpha(0xFFFFFFFF, 0.13F * Mth.sin((i + 0.5F) / 6 * (float) Math.PI)));
			}
		}
		float last = started && l.def().seconds() > 0 && l.left() < 100 && !EventView.calm() ? (l.left() % 20) / 20F : 0;
		if (last > 0) d.frame(x, shown, w, 24, Style.alpha(color, 0.55F * last));
		d.item(icon(l), x + 14, shown + 11.5F, 15 * (1 + 0.5F * Math.max(0, 1 - age / 420F)));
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
		if (l.def().seconds() > 0) d.rect(x + 1, shown + 22.5F, (w - 2) * (tempo ? Math.clamp(TempoView.part(), 0, 1) : started ? Math.clamp((l.left() - EventView.now() + ClientMatch.running) / Math.max(1, l.end() - l.begin()), 0, 1) : 1), 1, Style.alpha(color, 0.9F));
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
		// The card of rare events is made of whole pixels, so it has even sides.
		float w = special ? Math.min(d.width() - 40, 250) / 2 * 2 : Math.min(d.width() - 40, 250);
		int lines = d.font.split(text, (int) ((w - 58) / 0.85F)).size();
		float h = Math.max(40, 27 + lines * 8.5F);
		if (special) h = 54 + d.font.split(text, (int) w - 62).size() * 10;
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
		if (special && out <= 0) {
			cx = Math.round(cx);
			cy = Math.round(cy);
		}
		float lift = turn;
		d.g.pose().pushMatrix();
		d.g.pose().translate(cx, cy);
		d.g.pose().rotate((float) Math.toRadians(lift));
		d.g.pose().scale(scale, scale);
		if (special) {
			rareCard(d, l, name, text, (int) w, (int) h, age);
			d.g.pose().popMatrix();
			return;
		}
		d.plate(-w / 2, -h / 2, w, h, 1);
		float wide = (w - 2) * Style.easeOut(age / 700F);
		d.rect(-w / 2 + 1, -h / 2, wide, 2, color);
		d.fade(-w / 2 + 1, -h / 2 + 2, wide, 9, Style.alpha(color, 0.22F), 0);
		d.fade(-w / 2 + 1, -h / 2 + 2, 40, h - 3, Style.alpha(color, 0.34F), Style.alpha(color, 0.1F));
		if (!calm) for (int i = 0; i < 8; i++) {
			// Rays turn slowly behind the picture.
			d.g.pose().pushMatrix();
			d.g.pose().translate(-w / 2 + 21, 1);
			d.g.pose().rotate((float) (age / 2600F + i * Math.PI / 4));
			for (int k = 0; k < 4; k++) d.rect(-1 - k * 0.55F, 5 + k * 3.2F, 2 + k * 1.1F, 3.2F, Style.alpha(color, 0.3F * (1 - k / 4F)));
			d.g.pose().popMatrix();
		}
		float sweep = (age - 380) / 620F;
		if (!calm && sweep > 0 && sweep < 1) for (int i = 0; i < 9; i++) {
			float a = Math.max(-w / 2 + 1, -w / 2 - 50 + sweep * (w + 50) + i * 6), b = Math.min(w / 2 - 1, -w / 2 - 44 + sweep * (w + 50) + i * 6);
			if (b > a) d.rect(a, -h / 2 + 2, b - a, h - 3, Style.alpha(0xFFFFFFFF, 0.1F * Mth.sin((i + 0.5F) / 9 * (float) Math.PI)));
		}
		float pop = calm ? 1 : 1 + 0.35F * Math.max(0, 1 - age / 600F) + 0.04F * Mth.sin(age / 180F);
		d.item(icon(l), -w / 2 + 21, 1, 27 * pop);
		d.fitted(name, -w / 2 + 49, -h / 2 + 7, 1.4F, w - 58, l.def().mood().equals("bad") && !VoiceView.veiled(l) ? 0xFFFF7A66 : l.def().mood().equals("good") ? 0xFF8CF0A0 : Style.GOLD);
		if (l.def().deadly() && !VoiceView.veiled(l)) {
			Component deadly = Component.translatable("lockout.events.deadly");
			float tw = d.font.width(deadly) * 0.8F + 18;
			d.round(w / 2 - tw - 1, -h / 2 - 12, tw, 13, 1, 0xFF5A0C0E);
			d.fade(w / 2 - tw, -h / 2 - 11, tw - 2, 11, 0xFFD8302C, 0xFF9A1618);
			d.item("skeleton_skull", w / 2 - tw + 8, -h / 2 - 6, 10);
			d.text(deadly, w / 2 - tw + 15, -h / 2 - 9, 0.8F, 0xFFFFFFFF);
		}
		// Text appears line by line.
		float shown = calm ? 1 : Style.easeOut((age - 250) / 350F);
		if (shown > 0) d.wrapped(text, -w / 2 + 49, -h / 2 + 22, 0.85F, w - 58, Style.alpha(Style.WARM, Math.max(0.05F, shown)), false);
		int wait = l.begin() - ClientMatch.running;
		if (wait > 0 && l.def().warning() > 0) d.bar(-w / 2 + 1, h / 2 - 3, w - 2, 2, (l.begin() - EventView.now()) / (l.def().warning() * 20F), Style.BAD);
		d.g.pose().popMatrix();
	}

	/** Rare events: a plain card with a thin golden line around it. Its middle is at zero, and everything on it is made of whole pixels. */
	private static void rareCard(Draw d, EventView.Live l, Component name, Component text, int w, int h, long age) {
		layer(d, w, h, 3, 1, 0xFF1C1206);
		layer(d, w, h, 2, 0, 0xFFF7BE34);
		layer(d, w, h, 1, -1, 0xFFA86A18);
		layer(d, w, h, 0, -1, 0xFF18191E);
		int x = -w / 2 + 52, y = -h / 2, right = w / 2 - 10;
		d.item(icon(l), -w / 2 + 28, 0, 32);
		d.text(Component.translatable("lockout.events.rare"), x, y + 9, 1, 0xFFF7BE34);
		if (l.def().deadly() && !VoiceView.veiled(l)) d.right(Component.translatable("lockout.events.deadly"), right, y + 9, 1, Style.BAD);
		// Letters twice as big if the name has room for them, nothing in between.
		boolean big = d.font.width(name) * 2 <= right - x;
		d.text(name, x, y + (big ? 21 : 25), big ? 2 : 1, 0xFFFFFFFF);
		float shown = EventView.calm() ? 1 : Style.easeOut((age - 250) / 350F);
		if (shown > 0) d.wrapped(text, x, y + 41, 1, right - x, Style.alpha(0xFFB9BCC6, Math.max(0.05F, shown)), false);
		if (l.begin() <= ClientMatch.running || l.def().warning() <= 0) return;
		int full = right - x;
		d.rect(x, h / 2 - 9, full, 2, 0xFF33353D);
		d.rect(x, h / 2 - 9, Math.round(full * Math.clamp((l.begin() - EventView.now()) / (l.def().warning() * 20F), 0F, 1F)), 2, 0xFFF7BE34);
	}

	/** One colour of the frame, so far outside the card. In the middle, above and below, it gets a little thicker in two steps, unless the edge is negative. */
	private static void layer(Draw d, int w, int h, int out, int edge, int color) {
		int x = w / 2 + out, y = h / 2 + out;
		d.rect(1 - x, -y, 2 * x - 2, 2 * y, color);
		d.rect(-x, 1 - y, 2 * x, 2 * y - 2, color);
		for (int i = 1; edge >= 0 && i <= 2; i++) {
			int half = w * (5 - i) / 12 - w / 12 * (i - 1) + edge;
			d.rect(-half, -y - i, 2 * half, 2 * y + 2 * i, color);
		}
	}

	// ------------------------------------------------------------------ single events

	private static void overlays(Draw d) {
		long now = Util.getMillis();
		// The picture changes behind a short blink.
		List<Identifier> wanted = EventCamera.pictures();
		// Pictures in several strengths come and go softly by themselves.
		wanted.removeIf(p -> p.getPath().matches(".*_[0-9]+|drone"));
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
			case "nanobots" -> NanoView.draw(d, l);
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
				float hurry = left < 30 && left > 0 && !EventView.calm() ? 1 + 0.07F * Math.abs(Mth.sin(EventView.now() * 0.5F)) : 1;
				d.at(x, 40, hurry, () -> {
					d.plate(-55, -13, 110, 27, 1);
					d.fade(-53, -11, 106, 23, Style.mix(tone, 0xFFFFFFFF, 0.2F), Style.mix(tone, 0xFF000000, 0.25F));
					d.rect(-53, -11, 106, 1, Style.mix(tone, 0xFFFFFFFF, 0.6F));
					d.centeredShadowed(Component.translatable("event.lockout.disco_floor.stand"), 0, -7, 0.9F, 0xFFFFFFFF);
					d.bar(-46, 5, 92, 3, (l.data().getIntOr("change", 0) - EventView.now()) / 80F, 0xFFFFFFFF);
				});
			}
			case "jump_tax" -> bill(d);
			case "scavenger" -> {
				String item = l.data().getStringOr("item", "minecraft:stick");
				float x = d.width() / 2F;
				d.plate(x - 62, 27, 124, 30, Style.GOLD, 1);
				d.item(item.replace("minecraft:", ""), x - 44, 42 + (EventView.calm() ? 0 : 1.2F * Mth.sin(Util.getMillis() / 300F)), 20);
				d.text(Component.translatable("event.lockout.scavenger.bring"), x - 28, 32, 0.75F, Style.MUTED);
				d.fitted(dev.lockout.client.ui.Panel.stack(item.replace("minecraft:", "")).getHoverName(), x - 28, 42, 0.95F, 84, Style.GOLD);
			}
			case "cursed_slot" -> cursed(d, l);
			case "only_forward" -> arrow(d);
			case "fruit_ninja" -> FruitNinjaGame.draw(d, l);
			case "bodycam" -> bodycam(d);
			case "google_maps" -> map(d);
			case "time_rewind" -> rewind(d, l);
			case "portal_gun" -> sights(d);
			case "tickspeed" -> TempoView.draw(d);
			case "rule_vote", "bans" -> CouncilView.draw(d, l);
			case "betting" -> CouncilView.bets(d, l);
			case "mixer" -> MixerView.draw(d);
			case "body_swap", "random_pov" -> {
				if (l.data().contains("holder")) d.centeredShadowed(Component.translatable("event.lockout." + l.id() + ".whose", l.data().getStringOr("holder", "")), d.width() / 2F, 50, 1.1F, Style.GOLD);
			}
			case "legs_swap" -> {
				if (!l.data().contains("boss")) return;
				d.centeredShadowed(Component.translatable("event.lockout.legs_swap.boss", l.data().getStringOr("boss", "")), d.width() / 2F, 48, 1.1F, Style.GOLD);
				d.centeredShadowed(Component.translatable("event.lockout.legs_swap.you", l.data().getStringOr("holder", "")), d.width() / 2F, 61, 0.9F, Style.WARM);
			}
			case "hotbar_control" -> remoteBar(d, l);
			case "sahur", "self_duel", "super_rod" -> Figures.draw(d, l);
			case "backrooms" -> BackroomsView.draw(d, l);
			case "ice_slide" -> Slides.draw(d);
			case "bunny_hop" -> HopView.draw(d);
			case "arrow_rider" -> RideView.draw(d);
			case "drone" -> DroneView.draw(d);
			case "diseases" -> SickView.draw(d);
			case "supersonic" -> SkyHud.draw(d);
			case "rollercoaster" -> Coaster.draw(d, l);
			case "musical_chairs" -> ChairsView.draw(d, l);
			case "old_movie" -> movie(d, l);
			case "hotbar_shuffle" -> {
				float shake = BodyPowers.rattle(l);
				if (shake != 0) for (int i = 0; i < 9; i++) d.frame(d.width() / 2F - 90 + i * 20 + shake * (i % 2 == 0 ? 1 : -1), d.height() - 21 + shake * 0.5F * (i % 3 - 1), 20, 20, Style.alpha(Style.GOLD, 0.6F * Math.abs(shake)));
			}
			default -> {
				if (!PrizeView.draw(d, l) && !StrikeView.draw(d, l) && !GunView.draw(d, l) && !SniperView.draw(d, l) && !RailgunView.draw(d, l) && !PrismView.draw(d, l) && !DuoView.draw(d, l) && !TossView.draw(d, l) && !TwistHud.draw(d, l) && !Rush.draw(d, l) && !EventGear.draw(d, l) && !EventCarnival.draw(d, l)) EventCards.draw(d, l);
			}
		}
	}

	/** The hotbar of somebody else, which this mouse wheel turns now. */
	private static void remoteBar(Draw d, EventView.Live l) {
		if (!l.data().contains("bar")) return;
		var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		float x = d.width() / 2F - 90, y = 40;
		d.centeredShadowed(Component.translatable("event.lockout.hotbar_control.theirs", l.data().getStringOr("holder", "")), d.width() / 2F, 28, 1, Style.GOLD);
		d.plate(x - 3, y - 3, 186, 26, 1);
		var bar = l.data().getListOrEmpty("bar");
		int slot = Hands.theirs();
		for (int i = 0; i < bar.size(); i++) {
			d.rect(x + i * 20 + 1, y + 1, 18, 18, i == slot ? 0xFF4A4020 : 0xFF23262D);
			net.minecraft.world.item.ItemStack stack = ((CompoundTag) bar.get(i)).read("item", net.minecraft.world.item.ItemStack.CODEC, ops).orElse(net.minecraft.world.item.ItemStack.EMPTY);
			if (stack.isEmpty()) continue;
			d.g.item(stack, (int) x + i * 20 + 2, (int) y + 2);
			d.g.itemDecorations(d.font, stack, (int) x + i * 20 + 2, (int) y + 2);
		}
		PLACE.put("#bar", Mth.lerp(0.6F, PLACE.getOrDefault("#bar", (float) slot), slot));
		d.frame(x + PLACE.get("#bar") * 20, y, 20, 20, Style.GOLD);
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
		boolean calm = EventView.calm();
		float age = EventView.now() - l.begin();
		float show = calm ? 1 : Style.easeBack(age / 9);
		if (show <= 0.02F) return;
		if (right >= 0 && ASKED != question) {
			ASKED = question;
			answered = Util.getMillis();
		}
		float told = right < 0 ? 0 : (Util.getMillis() - answered) / 1000F;
		float shake = right >= 0 && !correct && !calm ? Mth.sin(told * 60) * 4 * Math.max(0, 1 - told * 2.5F) : 0;
		float cx = d.width() / 2F + shake;
		d.at(cx, y + 11, show, () -> {
			d.plate(-w / 2, -11, w, 22, 1);
			d.rect(-w / 2 + 1, -11, w - 2, 2, Style.GOLD);
			d.fade(-w / 2 + 1, -9, w - 2, 7, Style.alpha(Style.GOLD, 0.2F), 0);
			d.fittedCentered(text, 0, -3, 1, w - 14, Style.WARM);
		});
		float bw = (w - 8) / 3;
		for (int i = 0; i < 3; i++) {
			float in = calm ? 1 : Style.easeBack((age - 4 - i * 3) / 9);
			if (in <= 0.02F) continue;
			boolean chosen = selected == i;
			float raise = Mth.lerp(0.3F, LIFTS[i], chosen ? 1 : 0);
			LIFTS[i] = raise;
			boolean good = right == i, bad = right >= 0 && chosen && !good;
			int tone = good ? Style.GOOD : bad ? Style.BAD : right < 0 && chosen ? Style.GOLD : 0;
			float pop = good && !calm ? 0.08F * Math.max(0, 1 - told * 2) : 0;
			int number = i;
			d.at(x + shake + i * (bw + 4) + bw / 2, y + 39 - raise * 2, in * (1 + pop + raise * 0.02F), () -> {
				d.plate(-bw / 2, -13, bw, 26, 1);
				if (tone != 0) {
					d.fade(-bw / 2 + 1, -12, bw - 2, 24, Style.alpha(tone, 0.4F), Style.alpha(tone, 0.14F));
					d.frame(-bw / 2, -13, bw, 26, tone);
				}
				d.key(Component.literal(Integer.toString(number + 1)), -bw / 2 + 11, -6, 1, chosen, chosen ? Style.GOLD : 0xFF4A4F5C);
				d.fittedCentered(Component.translatable("event.lockout.quiz.q" + question + "." + order.charAt(number)), 8, -3.5F, 0.9F, bw - 28, right >= 0 && !good && !chosen ? Style.MUTED : Style.WARM);
			});
		}
		float left = l.left() - 50 - EventView.now() + ClientMatch.running;
		if (right < 0) d.bar(x, y + 56, w, 3, left / 270F, left < 100 ? Style.BAD : Style.GOLD);
		else d.at(d.width() / 2F, y + 63, calm ? 1 : Style.easeBack(told * 4), () -> d.centeredShadowed(Component.translatable(correct ? "event.lockout.quiz.right" : "event.lockout.quiz.wrong"), 0, -6, 1.6F, correct ? Style.GOOD : Style.BAD));
	}

	private static final float[] LIFTS = new float[3];
	private static int ASKED = -1;
	private static long answered;

private static final List<String> REEL = List.of("diamond", "gold_ingot", "apple", "tnt", "ender_pearl");

	/** A real machine: cabinet, lamps all around, a lever that goes down, and reels that run out and snap in. */
	private static void slots(Draw d) {
		if (spin == null) return;
		long age = Util.getMillis() - spinSince;
		if (age > 4600) {
			spin = null;
			return;
		}
		boolean calm = EventView.calm();
		float in = Math.min(Style.easeBack(age / 300F), Style.easeOut((4600 - age) / 250F));
		String[] result = {spin.getStringOr("a", ""), spin.getStringOr("b", ""), spin.getStringOr("c", "")};
		boolean same = result[0].equals(result[1]) && result[1].equals(result[2]), over = age > 2400;
		boolean win = same && over && !result[0].equals("tnt"), boom = same && over && !win;
		// The third reel makes it exciting when the first two are alike.
		boolean hope = age > 1700 && !over && result[0].equals(result[1]);
		float shake = calm ? 0 : hope ? Mth.sin(age / 13F) * 0.8F : boom ? Mth.sin(age / 11F) * 2.5F : 0;
		d.at(d.width() / 2F + shake, d.height() * 0.6F, in, () -> {
			int red = boom && age / 100 % 2 == 0 ? 0xFFE03028 : 0xFF9A1E2C;
			for (int i = 3; i > 0; i--) d.round(-70 - i, -38 - i + 2, 140 + 2 * i, 72 + 2 * i, 4, Style.alpha(0xFF000000, 0.09F));
			d.round(-70, -38, 140, 72, 3, 0xFF4A0C16);
			d.fade(-68, -36, 136, 68, Style.mix(red, 0xFFFFFFFF, 0.14F), Style.mix(red, 0xFF000000, 0.35F));
			// Head with the name of the game in light.
			d.round(-40, -48, 80, 15, 3, 0xFF6E4A10);
			d.fade(-38, -46, 76, 11, 0xFFFFE08A, 0xFFE09A20);
			d.fittedCentered(Component.translatable(win ? "event.lockout.trapped_blocks.jackpot" : "event.lockout.slot_machine"), 0, -44, 0.9F, 70, win && age / 120 % 2 == 0 ? 0xFFB01020 : 0xFF3A2206);
			d.rect(-60, -26, 120, 40, 0xFFB57A1E);
			d.rect(-59, -25, 118, 38, 0xFFFFD766);
			d.rect(-57, -23, 114, 34, 0xFF1A0D08);
			for (int i = 0; i < 3; i++) {
				float x = -38 + i * 38;
				d.rect(x - 17, -22, 34, 32, 0xFFF7F2E4);
				int stop = 1000 + i * 700;
				float since = age - stop;
				d.g.enableScissor((int) x - 17, -22, (int) x + 17, 10);
				if (since >= 0) {
					// Runs a little too far and is pulled back.
					float over2 = calm ? 0 : Mth.sin(since / 48F) * 7 * (float) Math.exp(-since / 90F);
					d.item(result[i], x, -6 + over2, 24);
					d.item(REEL.get((i + 1) % 5), x, -36 + over2, 22);
				} else {
					// Slower and slower towards the stop.
					float left = -since / 1000F, way = 330 * left + 40 * Math.min(left, 0.35F) * 1.2F;
					int first = (int) (way / 30);
					for (int k = -1; k <= 2; k++) {
						float py = -6 - (way - (first + k) * 30);
						if (py < -40 || py > 28) continue;
						// Blurred by drawing it a few times on its way.
						int n = first + k;
						d.item(n == 0 ? result[i] : REEL.get(Math.floorMod(n + i * 2, 5)), x, py, 22);
					}
					for (int k = 0; k < 4; k++) d.rect(x - 15 + k * 8, -22, 4, 32, 0x22FFFFFF);
				}
				d.g.disableScissor();
				d.fade(x - 17, -22, 34, 10, 0xB0301808, 0x00301808);
				d.fade(x - 17, 0, 34, 10, 0x00301808, 0xB0301808);
				if (since >= 0 && since < 200) d.rect(x - 17, -22, 34, 32, Style.alpha(0xFFFFFFFF, 0.7F * (1 - since / 200)));
			}
			int line = win ? Style.GOLD : boom ? 0xFFFF3020 : 0x80D02030;
			d.rect(-58, -6.5F, 116, 1, line);
			// Lamps run around, all of them blink for a win.
			int lamps = 26;
			for (int i = 0; i < lamps; i++) {
				float q = i / (float) lamps * 2 * (132 + 64), px, py;
				if (q < 132) { px = -66 + q; py = -34; }
				else if (q < 196) { px = 66; py = -34 + q - 132; }
				else if (q < 328) { px = 66 - (q - 196); py = 30; }
				else { px = -66; py = 30 - (q - 328); }
				boolean on = win || hope ? age / 90 % 2 == i % 2 : (i + age / 80) % 4 == 0;
				if (on) d.round(px - 2.5F, py - 2.5F, 5, 5, 1, 0x60FFE890);
				d.rect(px - 1, py - 1, 2, 2, on ? 0xFFFFF6C0 : 0xFF7A5A18);
			}
			d.centered(Component.literal(over ? win ? "★ ★ ★" : boom ? "☠" : "–" : "● ● ●".substring(0, 1 + 2 * (int) (age / 250 % 3))), 0, 18, 1, win ? 0xFFFFE890 : 0xFFFFC8A0);
			// The lever.
			float pull = age < 220 ? Style.easeOut(age / 220F) : 1 - Style.easeBack((age - 220) / 420F);
			d.rect(70, -6, 5, 12, 0xFF3A3E46);
			float top = Mth.lerp(pull, -30, 22);
			d.rect(75, Math.min(top, 0), 3, Math.abs(top), 0xFFB9BEC8);
			d.rect(76, Math.min(top, 0), 1, Math.abs(top), 0xFFF0F2F6);
			d.round(72, top - 5, 9, 9, 3, 0xFF7A1016);
			d.round(73, top - 4, 7, 7, 2, 0xFFE8303A);
			d.rect(74, top - 3, 2, 2, 0xFFFFB0B0);
			if (win && !calm) for (int i = 0; i < 34; i++) {
				// Coins fly out.
				float t = (age - 2400) / 1000F - i * 0.022F;
				if (t < 0 || t > 1.4F) continue;
				float a = i * 2.4F, vx = Mth.sin(a) * (50 + i % 5 * 18), vy = -120 - i % 7 * 16;
				float px = vx * t, py = 10 + vy * t + 170 * t * t, turn = Math.abs(Mth.cos(t * 14 + i));
				d.rect(px - 3 * turn, py - 3, 6 * turn + 0.6F, 6, i % 3 == 0 ? 0xFFFFF0A0 : Style.GOLD);
				d.rect(px - 1.5F * turn, py - 1.5F, 3 * turn, 3, 0xFFC88410);
			}
		});
	}

private static void toast(Draw d) {
		long age = Util.getMillis() - toastSince;
		// These cards tell the result themselves.
		if (age > 1900 || EventView.live().stream().anyMatch(l -> l.id().equals("shell_game") || l.id().equals("bomb") || l.id().equals("quiz"))) return;
		boolean calm = EventView.calm();
		float in = Math.min(calm ? 1 : Style.easeBack(age / 260F), Style.easeOut((1900 - age) / 260F));
		int color = toastGood ? 0xFF8CF0A0 : 0xFFFF7A66;
		Component text = Component.translatable(toastGood ? "lockout.events.success" : "lockout.events.failed");
		float w = d.font.width(text) + 26, shake = toastGood || calm ? 0 : Mth.sin(age / 16F) * 3 * Math.max(0, 1 - age / 420F);
		d.at(d.width() / 2F + shake, d.height() * 0.58F, Math.max(0.01F, in) * 1.5F, () -> {
			if (!calm) {
				// Light opens to both sides.
				float open = Style.easeOut(age / 500F) * (w / 2 + 34);
				for (int i = 0; i < 8; i++) d.rect(-open * (8 - i) / 8, -0.5F, 2 * open * (8 - i) / 8, 1, Style.alpha(color, 0.13F));
				if (toastGood) for (int i = 0; i < 18; i++) {
					float t = Math.min(1, age / 800F), a = i * 0.349F, r = (w / 2 + 8 + i % 3 * 9) * Style.easeOut(t);
					float s = 2.2F * (1 - t);
					d.rect(Mth.cos(a) * r - s / 2, Mth.sin(a) * r * 0.42F - s / 2, s, s, i % 2 == 0 ? color : Style.GOLD);
				}
			}
			d.plate(-w / 2, -8, w, 16, 1);
			d.fade(-w / 2 + 1, -7, w - 2, 14, Style.alpha(color, 0.3F), Style.alpha(color, 0.08F));
			d.frame(-w / 2, -8, w, 16, Style.alpha(color, 0.8F));
			d.g.text(d.font, text, -d.font.width(text) / 2, -4, color, true);
		});
	}

	private static float tollAt = -100;
	private static int toll;
	private static boolean tollBlood;

	static void toll(CompoundTag tag) {
		tollAt = EventView.now();
		toll = tag.getIntOr("amount", 1);
		tollBlood = tag.getBooleanOr("blood", false);
	}

	/** What the jump cost breaks out of the bar it was taken from and drops off the screen. */
	private static void bill(Draw d) {
		float t = EventView.now() - tollAt;
		if (t < 0 || t > 26 || CameraRig.onStage()) return;
		float x = tollBlood ? d.width() / 2F - 50 : d.width() / 2F, y = d.height() - (tollBlood ? 36 : 28), out = Math.clamp((26 - t) / 8, 0, 1);
		if (!EventView.calm()) for (int i = 0; i < 9; i++) {
			float side = (i - 4) * 2.1F, up = 3.2F + i * 37 % 5 * 0.5F, turn = Math.abs(Mth.cos(t * 0.5F + i));
			float cx = x + side * t, cy = y - up * t + 0.24F * t * t;
			int color = tollBlood ? 0xFFE0322E : 0xFF7DF02A;
			d.rect(cx - 2.5F * turn - 0.5F, cy - 3, 5 * turn + 1, 6, Style.alpha(Style.mix(color, 0xFF000000, 0.5F), out));
			d.rect(cx - 1.7F * turn, cy - 2.2F, 3.4F * turn, 4.4F, Style.alpha(color, out));
		}
		float pop = Style.easeBack(Math.clamp(t / 5, 0, 1)), rise = 20 + 12 * Style.easeOut(Math.clamp(t / 16, 0, 1));
		d.at(x, y - rise, 1.5F * pop, () -> d.centeredShadowed(Component.translatable("event.lockout.jump_tax." + (tollBlood ? "blood" : "xp"), toll), 0, -4, 1, Style.alpha(tollBlood ? 0xFFFF6A5E : 0xFFB6FF6A, out)));
	}

	/** Violet flames over the slot, chains across it, and a wither rose above it that swells when it bites. */
	private static void cursed(Draw d, EventView.Live l) {
		int slot = l.data().getIntOr("slot", -1);
		if (slot < 0 || CameraRig.onStage()) return;
		float now = EventView.now(), phase = Math.max(0, now - l.begin()) % 160, warn = Style.easeOut(phase / 40);
		boolean bites = Minecraft.getInstance().player.getInventory().getSelectedSlot() == slot;
		float x = d.width() / 2F - 90 + slot * 20, y = d.height() - 21, beat = 0.5F + 0.5F * Mth.sin(now * (bites ? 0.9F : 0.3F));
		if (!EventView.calm() && phase < 40) x += Mth.sin(now * 2.7F) * (1 - warn) * 1.6F;
		d.fade(x + 1, y + 1, 18, 18, Style.alpha(0xFF3A0A5A, 0.35F * warn), Style.alpha(0xFF9A2AE0, (0.55F + 0.25F * beat) * warn));
		d.frame(x, y, 20, 20, Style.alpha(0xFFC05AFF, 0.45F + 0.5F * beat));
		for (int i = 0; i < 10; i++) {
			float t = (now * 0.05F + i * 0.37F) % 1, w = 3.4F * (1 - t), up = 17 * t * (0.5F + 0.5F * warn);
			d.rect(x + 1.5F + i * 1.9F + Mth.sin(now * 0.25F + i * 2) * 1.6F - w / 2, y - up, w, w, Style.alpha(Style.mix(0xFFE9B0FF, 0xFF5A18A0, t), (1 - t) * 0.9F));
		}
		for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 5; i++) {
			float q = (i + 0.5F) / 5, cx = x + 1 + 18 * q, cy = y + 10 + side * (9 - 18 * q);
			d.rect(cx - 1.6F, cy - 1.6F, 3.2F, 3.2F, 0xFF17131C);
			d.rect(cx - 1, cy - 1, 2, 2, i % 2 == 0 ? 0xFF8C8799 : 0xFF625D70);
		}
		float size = 16 * (bites ? 1.15F + 0.12F * beat : 1);
		d.item("wither_rose", x + 10, y - 11 + (EventView.calm() ? 0 : 1.4F * Mth.sin(now * 0.16F)), size);
	}

	private static void arrow(Draw d) {
		float x = d.width() / 2F;
		for (int i = 0; i < 3; i++) {
			float t = (Util.getMillis() / 700F + i / 3F) % 1;
			d.centered(Component.literal("▲"), x, d.height() * 0.5F - 26 - t * 26, 1.4F, Style.alpha(Style.GOLD, Mth.sin(t * (float) Math.PI) * 0.8F));
		}
	}

	private static final int TITLES = 40;

	/** One of the players is the star of every scene. Everybody reads the same about them, and nothing twice. */
	private static Component title(int begin, int scene) {
		java.util.Random random = new java.util.Random(ClientMatch.seed.hashCode() * 31L + begin);
		List<Integer> order = new java.util.ArrayList<>();
		for (int i = 0; i < TITLES; i++) order.add(i);
		java.util.Collections.shuffle(order, random);
		List<String> cast = new java.util.ArrayList<>(Minecraft.getInstance().level.players().stream().filter(p -> !p.isSpectator()).map(p -> p.getName().getString()).sorted().toList());
		if (cast.isEmpty()) cast.add(Minecraft.getInstance().player.getName().getString());
		java.util.Collections.shuffle(cast, random);
		return Component.translatable("event.lockout.old_movie.title" + order.get(scene % TITLES), cast.get(scene % cast.size()));
	}

	/** Title cards of a silent film. */
	private static void movie(Draw d, EventView.Live l) {
		int age = ClientMatch.running - l.begin();
		int scene = age / 130;
		int at = age % 130;
		if (at > 80 || !ClientOptions.get().cameraEvents) return;
		float in = Math.min(Style.easeOut(at / 10F), Style.easeOut((80 - at) / 10F));
		Component text = title(l.begin(), scene);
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
		float cx = d.width() / 2F, cy = d.height() / 2F, high = MapsView.height();
		float pulse = Util.getMillis() / 1800F % 1;
		disc(d, cx, cy, 8 + pulse * 14, Style.alpha(0xFF2F7DE1, 0.35F * (1 - pulse)));
		disc(d, cx, cy, 6.5F, 0xFFFFFFFF);
		disc(d, cx, cy, 5, 0xFF2F7DE1);
		d.centered(Component.literal("▲"), cx + 0.5F, cy - 15, 0.9F, 0xFF2F7DE1);
		// Zoom buttons and scale for the look.
		float bx = d.width() - 24, by = d.height() - 74;
		d.rect(bx, by, 16, 33, 0xFFFFFFFF);
		d.rect(bx + 3, by + 16, 10, 1, 0xFFD0D4DA);
		int pressed = MapsView.pressed();
		if (pressed != 0) d.rect(bx, pressed > 0 ? by : by + 17, 16, 16, 0xFFCFE0FA);
		d.centered(Component.literal("↑"), bx - 6, by + 4, 1, 0xFFFFFFFF);
		d.centered(Component.literal("↓"), bx - 6, by + 21, 1, 0xFFFFFFFF);
		d.centered(Component.literal("+"), bx + 8.5F, by + 4, 1.1F, 0xFF5F6368);
		d.centered(Component.literal("-"), bx + 8.5F, by + 21, 1.1F, 0xFF5F6368);
		// The longest round number that fits next to the buttons.
		float one = d.height() / (2 * high * (float) Math.tan(Math.toRadians(MapsView.FOV / 2)));
		int length = 5;
		for (int i = 0; length * one < 34; i++) length = length * (i % 3 == 1 ? 5 : 4) / 2;
		float blocks = length * one;
		int ink = Style.mix(0xFF202124, 0xFFFFFFFF, MapsView.space());
		float sx = d.width() - 34 - blocks;
		d.rect(sx, d.height() - 46, blocks, 2, ink);
		d.rect(sx, d.height() - 50, 1, 6, ink);
		d.rect(sx + blocks, d.height() - 50, 1, 6, ink);
		d.centered(Component.literal(length < 1000 ? length + " m" : length / 1000F % 1 == 0 ? length / 1000 + " km" : length / 1000F + " km"), sx + blocks / 2, d.height() - 56, 0.8F, ink);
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
	private static void sights(Draw d) {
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
	}
}
