package dev.lockout.client.review;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventCamera;
import dev.lockout.client.events.EventKeys;
import dev.lockout.client.events.EventView;
import dev.lockout.client.events.EventWorld;
import dev.lockout.client.events.EventsHud;
import dev.lockout.client.render.WorldEffects;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Notebook;
import dev.lockout.events.Catalog;
import dev.lockout.events.ReviewDesk;
import dev.lockout.net.NotePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** The review as one player sees it: the notes of everybody, the two keys, and what stands in the corners meanwhile. */
public final class ReviewClient {
	/** Colours nothing else in the mod has, so that everybody sees at once what belongs to the review. */
	public static final int ACCENT = 0xFFB86BFF, SECOND = 0xFFFF5C9E;
	private static Notebook book = new Notebook(null);
	/** Whoever plays in the world of somebody else keeps a copy of all notes on their own computer. */
	private static Notebook copy;
	private static boolean open;
	private static long cut = -10000;
	private static int ticks;

	private ReviewClient() {
	}

	// ------------------------------------------------------------------ state

	/** What the server says about the review, empty if none is on. */
	public static CompoundTag state() {
		return ClientMatch.raw.getCompoundOrEmpty("events").getCompoundOrEmpty("review");
	}

	public static boolean on() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && ClientMatch.raw.getCompoundOrEmpty("events").contains("review");
	}

	public static String current() {
		return state().getStringOr("current", "");
	}

	public static Notebook book() {
		return book;
	}

	/** Events that exist today and have been looked at. */
	public static int looked() {
		return (int) Catalog.ALL.keySet().stream().filter(book::seen).count();
	}

	public static void clear() {
		keep();
		book = new Notebook(null);
		copy = null;
		open = false;
	}

	static void send(String action, String target, int value) {
		ClientMatch.send(action, target, value);
	}

	static void write(String event, String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !on() || !Catalog.ALL.containsKey(event)) return;
		String id = client.player.getUUID().toString();
		Notebook.Note before = book.all().getOrDefault(event, java.util.Map.of()).get(id);
		String tidy = Notebook.tidy(text);
		if (tidy.equals(before == null ? "" : before.text())) return;
		// Shown right away. What the server sends back has its own, later time.
		book.write(event, id, new Notebook.Note(client.player.getGameProfile().name(), tidy, before == null ? 0 : before.when()));
		ClientPlayNetworking.send(new NotePayload(event, tidy));
	}

	/** What this player has written about an event. */
	static String own(String event) {
		var player = Minecraft.getInstance().player;
		Notebook.Note note = player == null ? null : book.of(event).get(player.getUUID().toString());
		return note == null ? "" : note.text();
	}

	// ------------------------------------------------------------------ from the server

	public static void accept(CompoundTag tag) {
		Minecraft client = Minecraft.getInstance();
		Screen screen = client.gui.screen();
		switch (tag.getStringOr("what", "")) {
			case "password", "wrong", "welcome" -> {
				String what = tag.getStringOr("what", "");
				if (screen instanceof ReviewStartScreen start) start.answer(what);
				else if (!what.equals("wrong")) client.gui.setScreen(new ReviewStartScreen(screen, what.equals("welcome")));
			}
			case "all" -> {
				book = new Notebook(null);
				merge(tag.getCompoundOrEmpty("notes"));
				tag.getListOrEmpty("seen").stream().map(Tag::asString).flatMap(Optional::stream).forEach(ReviewClient::see);
			}
			case "note" -> merge(tag.getCompoundOrEmpty("notes"));
			case "seen" -> see(tag.getStringOr("id", ""));
			case "cut" -> cut(client, screen);
			default -> {
			}
		}
	}

	private static void merge(CompoundTag notes) {
		for (String event : notes.keySet()) {
			CompoundTag of = notes.getCompoundOrEmpty(event);
			for (String id : of.keySet()) {
				CompoundTag n = of.getCompoundOrEmpty(id);
				Notebook.Note note = new Notebook.Note(n.getStringOr("player", "?"), n.getStringOr("text", ""), n.getLongOr("when", 0));
				book.write(event, id, note);
				if (own() != null) copy.write(event, id, note);
			}
		}
	}

	private static void see(String id) {
		book.see(id);
		if (own() != null) copy.see(id);
	}

	private static Notebook own() {
		// The world on this computer writes the file itself.
		if (Minecraft.getInstance().hasSingleplayerServer()) return null;
		if (copy == null) {
			copy = new Notebook(ReviewDesk.folder());
			try {
				copy.load();
			} catch (IOException e) {
				Lockout.LOGGER.error("The copy of the notes could not be read", e);
			}
		}
		return copy;
	}

	private static void keep() {
		if (copy == null) return;
		try {
			copy.save(id -> EventsHud.name(id).getString(), Catalog.ALL.size());
		} catch (IOException e) {
			Lockout.LOGGER.error("The copy of the notes could not be written", e);
		}
	}

	/** The event is gone from one moment to the next, with everything one could see and hear of it. */
	private static void cut(Minecraft client, Screen screen) {
		EventView.clear();
		EventWorld.clear();
		EventsHud.clear();
		EventCamera.reset();
		WorldEffects.clear();
		if (screen instanceof BaseScreen && !(screen instanceof ReviewScreen)) screen.onClose();
		client.getSoundManager().stop();
		UiSounds.play(Sounds.QZ_WHOOSH, 1.2F, 0.7F);
		cut = Util.getMillis();
	}

	// ------------------------------------------------------------------ keys

	public static void tick(Minecraft client) {
		if (++ticks % 20 == 0) keep();
		if (!on()) {
			open = false;
			while (Keys.REVIEW_NEXT.consumeClick() || Keys.REVIEW_MENU.consumeClick()) ;
			return;
		}
		if (client.gui.screen() == null) {
			while (Keys.REVIEW_NEXT.consumeClick()) next();
			while (Keys.REVIEW_MENU.consumeClick()) open = true;
		}
		if (!open) return;
		open = false;
		if (!(client.gui.screen() instanceof ReviewScreen)) client.gui.setScreen(new ReviewScreen(null));
	}

	/** Also works while an event has a window open, unless somebody is typing. */
	public static boolean key(KeyEvent event, int action) {
		Minecraft client = Minecraft.getInstance();
		Screen screen = client.gui.screen();
		if (action != 1 || screen == null || !on() || screen.isInputCaptured()) return false;
		if (!(screen instanceof BaseScreen) && !(screen instanceof AbstractContainerScreen<?>)) return false;
		if (Keys.REVIEW_MENU.matches(event)) {
			if (screen instanceof ReviewScreen) screen.onClose();
			// Not before the letter of this key has gone by, or it would stand in the note.
			else open = true;
			return true;
		}
		if (!Keys.REVIEW_NEXT.matches(event)) return false;
		if (screen instanceof ReviewScreen review) review.next();
		else next();
		return true;
	}

	static void next() {
		send("review_next", "", 0);
	}

	// ------------------------------------------------------------------ in the corners

	/** Instead of the countdown at the top left: how far along everybody is, and when it goes on. */
	public static void plate(Draw d, float x, float y, float w) {
		CompoundTag s = state();
		int all = Catalog.ALL.size(), looked = s.getIntOr("looked", 0);
		boolean paused = s.getBooleanOr("paused", false);
		float fresh = 1 - Math.clamp((Util.getMillis() - cut) / 500F, 0, 1);
		d.plate(x, y, w, 17, 1);
		if (fresh > 0) d.rect(x + 1, y + 1, w - 2, 15, Style.alpha(ACCENT, 0.5F * fresh));
		d.item("writable_book", x + 11, y + 8, 12);
		Component side = Component.empty();
		int color = Style.WARM;
		boolean wide = false;
		if (paused) {
			if (Util.getMillis() / 600 % 2 == 0) for (int i = 0; i < 2; i++) d.rect(x + w - 14 + i * 5, y + 4, 3, 8, Style.WARM);
		} else if (s.getBooleanOr("searching", false)) side = Component.literal(".".repeat((int) (Util.getMillis() / 300 % 3) + 1));
		else if (s.contains("due")) {
			side = Component.translatable("lockout.review.hud.next", Style.time(s.getIntOr("due", 0) - ClientMatch.running));
			color = Style.GOLD;
			wide = true;
		}
		float size = Math.min(0.8F, 52F / Math.max(1, d.font.width(side)));
		d.right(side, x + w - 5, y + 5, size, color);
		Component title = Component.translatable("lockout.review.hud", looked, all);
		d.fitted(title, x + 21, y + 5, 0.8F, w - 26 - (wide ? d.font.width(side) * size + 4 : 14), Style.WARM);
		gradient(d, x + 1, y + 15, (w - 2) * looked / Math.max(1, all), 1.5F, 1);
	}

	/** Always the lowest lines at the bottom left. @return how much room they take */
	public static float hints(Draw d, float x, float floor, float room) {
		float y = floor;
		boolean host = ClientMatch.host;
		y -= 11;
		line(d, Keys.REVIEW_MENU, "menu", x, y, room, Style.mix(ACCENT, Style.LINE, 0.35F));
		if (host) {
			y -= 13;
			line(d, Keys.REVIEW_NEXT, "next", x, y, room, SECOND);
		}
		return floor - y + 4;
	}

	private static void line(Draw d, net.minecraft.client.KeyMapping key, String name, float x, float y, float room, int color) {
		Component cap = EventKeys.name(key), label = Component.translatable("lockout.review.key." + name);
		float w = Math.max(11, Math.round(d.font.width(cap) * 0.7F) + 6);
		d.plate(x, y, w, 11, 1);
		d.rect(x + 1, y + 1, w - 2, 9, Style.alpha(color, 0.35F));
		d.frame(x, y, w, 11, color);
		d.centered(cap, x + (w + 0.7F) / 2, y + 3.05F, 0.7F, 0xFFFFFFFF);
		d.shadowed(label, x + w + 4, y + 2.6F, d.fit(label, 0.8F, Math.max(30, room - w - 4)), 0xFFFFFFFF);
	}

	/** From violet to pink. */
	public static void gradient(Draw d, float x, float y, float w, float h, float alpha) {
		if (w <= 0) return;
		int parts = Math.clamp((int) (w / 6), 1, 48);
		for (int i = 0; i < parts; i++) d.rect(x + w * i / parts, y, w / parts, h, Style.alpha(Style.mix(ACCENT, SECOND, (i + 0.5F) / parts), alpha));
	}

	/** The button nobody can miss. */
	public static void big(Draw d, Component label, Component below, float x, float y, float w, float h, float over) {
		float calm = EventView.calm() ? 0 : 1;
		for (int i = 3; i > 0; i--) d.round(x - i, y - i, w + 2 * i, h + 2 * i, 2, Style.alpha(Style.mix(ACCENT, SECOND, 0.5F), (0.05F + 0.09F * over) * 1.2F));
		gradient(d, x, y, w, h, 1);
		d.fade(x, y, w, h, 0x28FFFFFF, 0x38000000);
		d.rect(x, y, w, h, Style.alpha(0xFFFFFFFF, 0.14F * over));
		// A light runs over it every few seconds.
		float at = (Util.getMillis() % 3600) / 900F;
		if (at < 1 && calm > 0) {
			for (int i = 0; i < 14; i++) {
				float sx = x + at * (w + 42) - 42 + i * 3, from = Math.max(x, sx), to = Math.min(x + w, sx + 3);
				d.rect(from, y, to - from, h, Style.alpha(0xFFFFFFFF, 0.16F * Mth.sin((i + 0.5F) / 14 * Mth.PI)));
			}
		}
		d.frame(x, y, w, h, Style.alpha(0xFFFFFFFF, 0.3F + 0.6F * over));
		float size = Math.min(h > 26 ? 1.6F : 1.2F, (w - 16) / d.font.width(label));
		float ty = y + h / 2 - 4 * size - (below == null ? 0 : 4);
		d.centeredShadowed(label, x + w / 2, ty, size, 0xFFFFFFFF);
		if (below != null) {
			float s = d.fit(below, 0.7F, w - 12);
			d.centered(below, x + w / 2, ty + 9 * size + 1, s, 0xE0FFFFFF);
		}
	}

	/** One line per point, the way the notes stand in the file. @return height used */
	static float points(Draw d, List<String> points, float x, float y, float w, float size, int color) {
		float at = y;
		for (String point : points) {
			d.rect(x + 1, at + 3 * size, 2, 2, ACCENT);
			at += d.wrapped(Component.literal(point), x + 7, at, size, w - 7, color, false) + 1.5F;
		}
		return at - y;
	}
}
