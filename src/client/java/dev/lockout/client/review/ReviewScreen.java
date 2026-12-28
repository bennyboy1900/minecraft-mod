package dev.lockout.client.review;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventKeys;
import dev.lockout.client.events.EventsHud;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Notebook;
import dev.lockout.events.Catalog;
import dev.lockout.events.EventDef;
import dev.lockout.events.ReviewItems;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Everything one needs while going through all events: write down what is wrong, go on, look things up, get items. */
public final class ReviewScreen extends BaseScreen {
	private static final List<String> TABS = List.of("event", "notes", "items"), FILTERS = List.of("written", "open", "all");
	/** Seconds without a new letter until the text goes off. */
	private static final float QUIET = 0.5F;
	private static final Map<String, ItemStack> STACKS = new HashMap<>();
	private static String filter = "";

	/** Where to go back to if this is only a look at the notes from the lobby, else null. */
	private final Screen parent;
	private String tab;
	/** The event the text belongs to. Stays the same when the next one starts in the middle of a sentence. */
	private String about = "", current = "";
	private MultiLineEditBox box;
	private int[] place = new int[4];
	private String text = "";
	private float typed = -1;
	private EditBox search;
	private String wanted = "";
	private float scroll, shownScroll, high, sideScroll, sideHigh;
	private float sideX = Float.MAX_VALUE;
	private boolean sure, left;
	private String given = "";
	private float givenAt = -10;

	ReviewScreen(Screen parent) {
		super(Component.translatable("lockout.review.title"));
		this.parent = parent;
		tab = parent == null ? "event" : "notes";
		current = ReviewClient.current();
		turn(current);
		if (parent == null) ReviewClient.send("review_menu", "", 1);
	}

	private boolean live() {
		return parent == null;
	}

	// ------------------------------------------------------------------ the text

	/** To the page of another event. */
	private void turn(String event) {
		flush();
		about = event;
		text = ReviewClient.own(event);
		if (box != null) box.setValue(text);
		typed = -1;
	}

	private void flush() {
		if (typed >= 0) ReviewClient.write(about, text);
		typed = -1;
	}

	void next() {
		if (!live() || !ClientMatch.host) return;
		UiSounds.click();
		flush();
		ReviewClient.next();
		onClose();
	}

	@Override
	public void tick() {
		super.tick();
		if (live() ? !ReviewClient.on() : !ClientMatch.present || ClientMatch.state != dev.lockout.core.GameState.LOBBY) {
			minecraft.gui.setScreen(null);
			return;
		}
		if (typed >= 0 && age - typed > QUIET) flush();
		String now = ReviewClient.current();
		if (now.equals(current)) return;
		// Somebody else has gone on. Whoever was writing about the last one may finish.
		boolean follow = about.equals(current) && (text.isBlank() || !tab.equals("event"));
		current = now;
		if (follow || about.isEmpty()) turn(now);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void removed() {
		flush();
		if (live() && !left) ReviewClient.send("review_menu", "", 0);
		left = true;
	}

	@Override
	protected void init() {
		box = null;
		place = new int[4];
		search = null;
		if (tab.equals("notes")) {
			search = new EditBox(font, 0, 0, 90, 14, Component.translatable("lockout.codex.search"));
			search.setHint(Component.translatable("lockout.codex.search").withColor(Style.MUTED));
			search.setMaxLength(32);
			search.setValue(wanted);
			search.setResponder(s -> {
				wanted = s;
				scroll = 0;
			});
			addRenderableWidget(search);
		}
	}

	private void tab(String id) {
		flush();
		tab = id;
		scroll = shownScroll = 0;
		sideX = Float.MAX_VALUE;
		if (id.equals("event") && !Catalog.ALL.containsKey(about)) turn(current);
		rebuildWidgets();
	}

	/** The field of the game knows its size only from the beginning, so a new one comes when it changes. */
	private void field(int x, int y, int w, int h) {
		if (box != null && place[0] == x && place[1] == y && place[2] == w && place[3] == h) return;
		boolean focus = box == null || getFocused() == box;
		if (box != null) removeWidget(box);
		place = new int[]{x, y, w, h};
		box = MultiLineEditBox.builder().setX(x).setY(y).setPlaceholder(Component.translatable("lockout.review.hint").withColor(Style.MUTED)).setTextColor(Style.WARM).setTextShadow(false)
				.setCursorColor(ReviewClient.SECOND).setShowBackground(false).setShowDecorations(false).build(font, w, h, Component.translatable("lockout.review.your_note"));
		box.setCharacterLimit(Notebook.LONGEST);
		box.setValue(text, true);
		box.setValueListener(s -> {
			if (s.equals(text)) return;
			text = s;
			typed = age;
		});
		addRenderableWidget(box);
		if (focus) setFocused(box);
	}

	private void noField() {
		if (box == null) return;
		removeWidget(box);
		box = null;
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected void draw() {
		float w = Math.min(560, width - 12), x = Math.round((width - w) / 2), top = Math.max(6, Math.round((height - 330) / 2F)), h = height - 2 * top;
		d.plate(x, top, w, h, 1);
		ReviewClient.gradient(d, x + 1, top, w - 2, 2, 1);
		head(x + 8, top + 8, w - 16);
		float y = top + 30, end = top + h - 8;
		switch (tab) {
			case "event" -> event(x + 8, y, w - 16, end);
			case "notes" -> notes(x + 8, y, w - 16, end);
			default -> items(x + 8, y, w - 16, end);
		}
	}

	private void head(float x, float y, float w) {
		float tx = x;
		List<String> tabs = live() ? TABS : List.of("notes");
		for (String id : tabs) {
			Component label = Component.translatable("lockout.review.tab." + id);
			boolean on = id.equals(tab);
			float tw = Math.min(font.width(label) + 16, (w - 60) / tabs.size());
			float over = widget("tab_" + id, tx, y, tw, 16, b -> {
				UiSounds.click();
				tab(id);
			});
			d.rect(tx, y, tw, 16, on ? Style.mix(Style.CARD, ReviewClient.ACCENT, 0.3F) : Style.mix(Style.CARD, Style.CARD_HOVER, over));
			if (on) ReviewClient.gradient(d, tx, y + 14.5F, tw, 1.5F, 1);
			d.fittedCentered(label, tx + tw / 2, y + 4, 0.95F, tw - 8, on ? 0xFFFFFFFF : Style.mix(Style.MUTED, Style.WARM, over));
			tx += tw + 3;
		}
		float cx = x + w - 16;
		float over = widget("close", cx, y, 16, 16, b -> {
			UiSounds.click();
			onClose();
		}, Component.translatable("gui.back"));
		d.rect(cx, y, 16, 16, Style.mix(Style.CARD, 0xFF6A2B2B, over));
		d.centered(Component.literal("×"), cx + 8.5F, y + 3.5F, 1.2F, Style.mix(Style.MUTED, 0xFFFFFFFF, over));
		Component progress = Component.translatable("lockout.review.hud", ReviewClient.looked(), Catalog.ALL.size());
		float room = cx - 8 - tx - 6;
		if (room > 40) d.right(progress, cx - 8, y + 4.5F, d.fit(progress, 0.85F, room), Style.MUTED);
	}

	// ------------------------------------------------------------------ one event

	private void event(float x, float y, float w, float end) {
		CompoundTag s = ReviewClient.state();
		EventDef def = Catalog.ALL.get(about);
		boolean host = ClientMatch.host, here = about.equals(current);
		float foot = end - 34;
		if (def == null) {
			noField();
			boolean done = s.getBooleanOr("done", false);
			d.fittedCentered(Component.translatable(done ? "lockout.review.done" : "lockout.review.soon"), x + w / 2, (y + foot) / 2 - 12, 1.3F, w - 20, 0xFFFFFFFF);
			if (done) d.wrapped(s.getIntOr("lonely", 0) > 0 ? Component.translatable("lockout.review.lonely", s.getIntOr("lonely", 0)) : Component.translatable("lockout.review.done.desc"), x + w / 2, (y + foot) / 2 + 8, 0.85F, w - 40, Style.MUTED, true);
			buttons(x, foot - 20, w, s, false);
			main(x, foot, w, end - foot, host, done);
			return;
		}
		int color = EventsHud.color(def.category());
		Component desc = Component.translatable("event.lockout." + about + ".desc");
		float card = 21 + font.split(desc, (int) ((w - 42) / 0.8F)).size() * 8;
		d.rect(x, y, w, card, Style.CARD);
		d.rect(x, y, 2, card, color);
		d.item(def.icon(), x + 18, y + card / 2, 22);
		Component state = status(s, def, here);
		float sw = Math.min(font.width(state) * 0.75F, w * 0.4F);
		d.right(state, x + w - 6, y + 6, d.fit(state, 0.75F, w * 0.4F), here ? Style.GOLD : Style.MUTED);
		d.fitted(EventsHud.name(about), x + 35, y + 5, 1.1F, w - 50 - sw, color);
		d.wrapped(desc, x + 35, y + 17, 0.8F, w - 42, Style.WARM, false);
		y += card + 5;

		var others = new LinkedHashMap<>(ReviewClient.book().of(about));
		if (minecraft.player != null) others.remove(minecraft.player.getUUID().toString());
		float side = others.isEmpty() ? 0 : Math.max(110, w * 0.36F), field = w - (side == 0 ? 0 : side + 5), bottom = foot - 24;
		d.rect(x, y, field, bottom - y, Style.INK);
		boolean focus = box != null && getFocused() == box;
		d.frame(x, y, field, bottom - y, focus ? ReviewClient.ACCENT : Style.LINE);
		d.fitted(Component.translatable("lockout.review.your_note"), x + 6, y + 5, 0.75F, field * 0.5F, focus ? ReviewClient.ACCENT : Style.MUTED);
		Component saved = Component.translatable(typed >= 0 ? "lockout.review.saving" : text.isBlank() ? "lockout.review.auto" : "lockout.review.saved");
		d.right(saved, x + field - 6, y + 5, d.fit(saved, 0.7F, field * 0.45F), typed < 0 && !text.isBlank() ? Style.GOOD : Style.MUTED);
		field((int) x + 2, (int) y + 12, (int) field - 6, (int) (bottom - y) - 14);
		if (side > 0) others(others, x + w - side, y, side, bottom);
		else sideX = Float.MAX_VALUE;

		buttons(x, foot - 20, w, s, !here);
		main(x, foot, w, end - foot, host, false);
	}

	private Component status(CompoundTag s, EventDef def, boolean here) {
		if (!here) return Component.translatable("lockout.review.state.other");
		if (s.getBooleanOr("gave_up", false)) return Component.translatable("lockout.review.state.gave_up");
		if (s.getBooleanOr("over", false)) return Component.translatable("lockout.review.state.over");
		return def.seconds() > 0 ? Component.translatable("lockout.review.state.runs", Style.time(def.seconds() * 20)) : Component.translatable("lockout.review.state.short");
	}

	private void others(Map<String, Notebook.Note> notes, float x, float y, float w, float bottom) {
		sideX = x;
		d.rect(x, y, w, bottom - y, Style.CARD);
		d.fitted(Component.translatable("lockout.review.others"), x + 6, y + 5, 0.75F, w - 12, Style.MUTED);
		float from = y + 14, view = bottom - from - 2;
		sideScroll = Math.clamp(sideScroll, 0, Math.max(0, sideHigh - view));
		d.g.enableScissor((int) x, (int) from, (int) (x + w), (int) (bottom - 1));
		sideHigh = players(notes, x + 6, from + 2 - sideScroll, w - 12) + 4;
		d.g.disableScissor();
		bar(x + w - 2, from, view, sideHigh, sideScroll);
	}

	/** Name, colon, points, and the next one below. */
	private float players(Map<String, Notebook.Note> notes, float x, float y, float w) {
		float at = y;
		for (var entry : notes.entrySet()) {
			d.face(entry.getKey(), x, at, 8);
			d.fitted(Component.literal(entry.getValue().player() + ":"), x + 11, at + 0.5F, 0.85F, w - 12, 0xFFFFFFFF);
			at += 11;
			at += ReviewClient.points(d, Notebook.points(entry.getValue().text()), x + 3, at, w - 3, 0.8F, Style.WARM) + 4;
		}
		return at - y;
	}

	private record Knob(String id, int color, boolean works, Runnable action) {
	}

	private void buttons(float x, float y, float w, CompoundTag s, boolean elsewhere) {
		List<Knob> list = new ArrayList<>();
		if (elsewhere && !current.isEmpty()) list.add(new Knob("to_current", ReviewClient.ACCENT, true, () -> turn(current)));
		if (elsewhere && ClientMatch.host) list.add(new Knob("play", Style.GOOD, true, () -> {
			flush();
			ReviewClient.send("review_play", about, 0);
			onClose();
		}));
		if (ClientMatch.host) {
			boolean paused = s.getBooleanOr("paused", false);
			list.add(new Knob(paused ? "resume" : "pause", paused ? Style.GOOD : Style.GOLD, true, () -> ReviewClient.send("review_pause", "", 0)));
			if (!elsewhere) {
				list.add(new Knob("again", Style.WARM, !current.isEmpty(), () -> {
					flush();
					ReviewClient.send("review_again", "", 0);
					onClose();
				}));
				list.add(new Knob("back", Style.WARM, s.getBooleanOr("back", false), () -> {
					flush();
					ReviewClient.send("review_back", "", 0);
					onClose();
				}));
				list.add(new Knob("move", Style.WARM, !s.getBooleanOr("moving", false), () -> {
					ReviewClient.send("review_move", "", 0);
					onClose();
				}));
			}
			list.add(new Knob(sure ? "exit_sure" : "exit", Style.BAD, true, () -> {
				if (sure) {
					flush();
					ReviewClient.send("review_exit", "", 0);
					onClose();
				}
				sure = !sure;
			}));
		}
		if (list.isEmpty()) return;
		float bw = (w - (list.size() - 1) * 4) / list.size();
		for (int i = 0; i < list.size(); i++) {
			Knob k = list.get(i);
			float bx = x + i * (bw + 4);
			Component label = Component.translatable("lockout.review." + k.id);
			if (k.works) button(k.id, label, bx, y, bw, 15, k.color, k.action, Component.translatable("lockout.review." + k.id + ".desc"));
			else {
				d.rect(bx, y, bw, 15, Style.alpha(Style.CARD, 0.5F));
				d.fittedCentered(label, bx + bw / 2, y + 3, 1, bw - 8, Style.alpha(Style.MUTED, 0.5F));
			}
		}
	}

	private void main(float x, float y, float w, float h, boolean host, boolean done) {
		if (!host || done) {
			d.rect(x, y, w, h, Style.CARD);
			d.fittedCentered(Component.translatable(host ? "lockout.review.done.back" : "lockout.review.host_only"), x + w / 2, y + h / 2 - 4, 0.9F, w - 12, Style.MUTED);
			return;
		}
		float over = widget("next", x, y, w, h, b -> next());
		ReviewClient.big(d, Component.translatable("lockout.review.next"), Component.translatable("lockout.review.next.desc", EventKeys.name(Keys.REVIEW_NEXT)), x, y, w, h, over);
	}

	// ------------------------------------------------------------------ all notes

	private void notes(float x, float y, float w, float end) {
		Notebook book = ReviewClient.book();
		if (filter.isEmpty()) filter = book.written() > 0 ? "written" : "all";
		float fx = x, field = Math.min(110, w * 0.3F), each = Math.min(92, (w - field - 6) / 3);
		for (String id : FILTERS) {
			int count = id.equals("written") ? book.written() : id.equals("open") ? Catalog.ALL.size() - ReviewClient.looked() : Catalog.ALL.size();
			boolean on = id.equals(filter);
			float over = widget("filter_" + id, fx, y, each - 3, 14, b -> {
				UiSounds.click();
				filter = id;
				scroll = 0;
			});
			d.rect(fx, y, each - 3, 14, on ? Style.mix(Style.CARD, ReviewClient.ACCENT, 0.3F) : Style.mix(Style.CARD, Style.CARD_HOVER, over));
			d.fittedCentered(Component.translatable("lockout.review.filter." + id).append(" " + count), fx + (each - 3) / 2, y + 3.5F, 0.85F, each - 9, on ? 0xFFFFFFFF : Style.mix(Style.MUTED, Style.WARM, over));
			fx += each;
		}
		if (search != null) {
			search.setPosition((int) (x + w - field), (int) y);
			search.setWidth((int) field);
		}
		String find = wanted.strip().toLowerCase(Locale.ROOT);
		List<EventDef> events = Catalog.ALL.values().stream().filter(e -> switch (filter) {
			case "written" -> !book.of(e.id()).isEmpty();
			case "open" -> !book.seen(e.id());
			default -> true;
		}).filter(e -> name(e).toLowerCase(Locale.ROOT).contains(find)).sorted(Comparator.comparing(ReviewScreen::name, java.text.Collator.getInstance(Locale.GERMAN))).toList();
		float from = y + 19, view = end - from;
		slide(view);
		if (events.isEmpty()) d.fittedCentered(Component.translatable(filter.equals("written") && find.isEmpty() ? "lockout.review.no_notes" : "lockout.codex.nothing"), x + w / 2, from + view / 2 - 4, 0.9F, w - 20, Style.MUTED);
		boolean inside = d.g.mouseY() >= from && d.g.mouseY() < end;
		d.g.enableScissor((int) x, (int) from, (int) (x + w), (int) end);
		float at = from - shownScroll;
		for (EventDef e : events) {
			Map<String, Notebook.Note> list = book.of(e.id());
			float rh = 17 + (list.isEmpty() ? 0 : tall(list, w - 36) + 2);
			if (at < end && at + rh > from) {
				float over = inside && live() ? widget("note_" + e.id(), x, at, w - 5, rh, b -> {
					UiSounds.click();
					turn(e.id());
					tab("event");
				}) : 0;
				d.rect(x, at, w - 5, rh, Style.mix(Style.CARD, Style.CARD_HOVER, over));
				d.rect(x, at, 2, rh, EventsHud.color(e.category()));
				d.item(e.icon(), x + 13, at + 8.5F, 13);
				boolean seen = book.seen(e.id());
				Component mark = Component.translatable(e.id().equals(ReviewClient.current()) ? "lockout.review.mark.now" : seen ? "lockout.review.mark.seen" : "lockout.review.mark.open");
				float mw = font.width(mark) * 0.7F;
				d.right(mark, x + w - 11, at + 6, 0.7F, e.id().equals(ReviewClient.current()) ? Style.GOLD : seen ? Style.GOOD : Style.MUTED);
				d.fitted(EventsHud.name(e.id()), x + 24, at + 5, 0.95F, w - 44 - mw, list.isEmpty() ? Style.WARM : 0xFFFFFFFF);
				if (!list.isEmpty()) players(list, x + 24, at + 17, w - 36);
			}
			at += rh + 2;
		}
		d.g.disableScissor();
		high = at + shownScroll - from;
		bar(x + w - 2, from, view, high, shownScroll);
	}

	/** How much room {@link #players} takes. */
	private float tall(Map<String, Notebook.Note> notes, float w) {
		float sum = 0;
		for (Notebook.Note n : notes.values()) {
			sum += 15;
			for (String p : Notebook.points(n.text())) sum += font.split(Component.literal(p), Math.max(20, (int) ((w - 10) / 0.8F))).size() * 8 + 1.5F;
		}
		return sum;
	}

	private static String name(EventDef event) {
		return EventsHud.name(event.id()).getString();
	}

	// ------------------------------------------------------------------ items

	private void items(float x, float y, float w, float end) {
		float view = end - y;
		slide(view);
		boolean inside = d.g.mouseY() >= y && d.g.mouseY() < end;
		int columns = Math.max(2, (int) ((w - 6) / 104));
		float cw = (w - 6 - (columns - 1) * 3) / columns, at = y - shownScroll;
		d.g.enableScissor((int) x, (int) y, (int) (x + w), (int) end);
		Map<String, List<ReviewItems.Offer>> groups = new LinkedHashMap<>();
		for (ReviewItems.Offer o : ReviewItems.ALL) groups.computeIfAbsent(o.group(), k -> new ArrayList<>()).add(o);
		for (var group : groups.entrySet()) {
			Component title = Component.translatable("lockout.review.items." + group.getKey());
			d.text(title, x + 1, at + 2, 0.95F, Style.GOLD);
			float after = x + 7 + font.width(title) * 0.95F;
			d.rect(after, at + 6, x + w - 6 - after, 1, Style.LINE);
			at += 14;
			for (int i = 0; i < group.getValue().size(); i++) {
				ReviewItems.Offer o = group.getValue().get(i);
				float ix = x + i % columns * (cw + 3), iy = at + i / columns * 25F;
				if (iy > end || iy < y - 25) continue;
				tile(o, ix, iy, cw, inside);
			}
			at += (group.getValue().size() + columns - 1) / columns * 25F + 5;
		}
		d.g.disableScissor();
		high = at + shownScroll - y;
		bar(x + w - 2, y, view, high, shownScroll);
	}

	private void tile(ReviewItems.Offer o, float x, float y, float w, boolean inside) {
		boolean event = !o.event().isEmpty(), works = !event || ClientMatch.host;
		ItemStack stack = STACKS.computeIfAbsent(o.id(), k -> o.stack().get());
		String key = "lockout.review.item." + o.id();
		Component name = Language.getInstance().has(key) ? Component.translatable(key) : stack.getHoverName().copy();
		Component below = Component.translatable(event ? works ? "lockout.review.item_event" : "lockout.error.host_only" : "lockout.review.item_take");
		float over = !inside || !works ? 0 : widget("item_" + o.id(), x, y, w, 22, b -> {
			UiSounds.play(Sounds.CHANGE, 1.1F, 0.5F);
			given = o.id();
			givenAt = age;
			flush();
			ReviewClient.send("review_item", o.id(), 0);
			if (event) onClose();
		}, name.copy().withColor(event ? Style.GOLD : 0xFFFFFFFF), event ? Component.translatable("lockout.review.item_event.desc", EventsHud.name(o.event())).withColor(Style.MUTED) : below.copy().withColor(Style.MUTED));
		float lit = o.id().equals(given) ? 1 - Math.clamp((age - givenAt) / 0.9F, 0, 1) : 0;
		d.rect(x, y, w, 22, Style.mix(Style.mix(Style.CARD, Style.CARD_HOVER, over), ReviewClient.ACCENT, 0.7F * lit));
		d.frame(x, y, w, 22, Style.mix(Style.LINE, event ? Style.GOLD : ReviewClient.ACCENT, Math.max(over, lit)));
		d.item(stack, x + 12, y + 11 - 5 * lit * (1 - lit) * 4 / 4, 15 + 3 * over);
		boolean fresh = lit > 0.05F && !event;
		d.fitted(fresh ? Component.translatable("lockout.review.item_given") : name, x + 24, y + (event ? 4 : 7.5F), 0.85F, w - 28, works ? fresh ? 0xFFFFFFFF : Style.WARM : Style.MUTED);
		if (event) d.fitted(below, x + 24, y + 13, 0.65F, w - 28, Style.mix(Style.GOLD, Style.MUTED, 0.4F));
	}

	// ------------------------------------------------------------------ scrolling and keys

	private void slide(float view) {
		scroll = Math.clamp(scroll, 0, Math.max(0, high - view));
		shownScroll += (scroll - shownScroll) * Math.min(1, frame * 18);
		if (Math.abs(scroll - shownScroll) < 0.3F) shownScroll = scroll;
	}

	private void bar(float x, float y, float view, float high, float at) {
		if (high <= view) return;
		d.rect(x, y, 2, view, 0x60000000);
		d.rect(x, y + at / high * view, 2, view * view / high, ReviewClient.ACCENT);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (tab.equals("event")) {
			if (mx < sideX) return super.mouseScrolled(mx, my, dx, dy);
			sideScroll -= (float) dy * 14;
		} else scroll -= (float) dy * 34;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Enter alone makes a new line.
		if ((event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) && event.hasControlDownWithQuirk() && tab.equals("event")) {
			next();
			return true;
		}
		return super.keyPressed(event);
	}
}
