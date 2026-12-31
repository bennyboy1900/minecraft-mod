package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.pillars.BanScreen;
import dev.lockout.core.GameState;
import dev.lockout.core.Settings;
import dev.lockout.game.SettingText;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** /settings: everything that can be set, mode by mode, in the lobby and in the middle of a round. */
public final class SettingsScreen extends BaseScreen {
	/** One heading with its rows. */
	private record Section(String id, Component title, String icon, List<Settings.Def> defs) {
	}

	private static final float ROW = 19;
	private static final float HEAD = 17;
	private static final float FOOT = 32;
	/** Marks an icon that is the picture of a mode and not an item. */
	private static final String PICTURE = "mode:";
	private static final int LATER = 0xFFFFA94D;
	private static final float STRIP = 24;

	private final Map<String, String> before = new HashMap<>();
	private final Map<String, Float> flash = new HashMap<>();
	/** Mode whose settings are shown, not necessarily the one that is played. Null while all modes are to choose from. */
	private String shown;
	private String pointedCard;
	/** Whether the little corner with the extras is open. */
	private boolean extras;
	private EditBox search;
	private String wanted = "";
	private float scroll;
	private float shownScroll;
	/** Section that was clicked on the left. It stays marked until somebody scrolls. */
	private String picked = "";
	private Settings.Def pointed;
	private String pulled;
	private int pulledTo;
	private boolean sure;

	public SettingsScreen() {
		super(Component.translatable("lockout.settings"));
		extras = Modes.extra(ClientMatch.settings.get("mode"));
		// In the lobby the first question is what to play, during a round that is settled.
		show(running() ? ClientMatch.settings.get("mode") : null);
	}

	/** What opens for whoever wants to change something. */
	public static void open(net.minecraft.client.Minecraft client) {
		SettingsScreen screen = new SettingsScreen();
		client.gui.setScreen(screen);
		if (running() && ClientMatch.is("battle")) screen.battle();
	}

	@Override
	protected void init() {
		search = new EditBox(font, 0, 0, 90, 16, Component.translatable("lockout.codex.search"));
		search.setHint(Component.translatable("lockout.codex.search").withColor(Style.MUTED));
		search.setMaxLength(32);
		search.setValue(wanted);
		search.setResponder(text -> {
			wanted = text;
			scroll = 0;
			shownScroll = 0;
			picked = "";
		});
		addRenderableWidget(search);
	}

	private void show(String mode) {
		shown = mode;
		if (mode != null) Modes.looked(mode);
		scroll = 0;
		shownScroll = 0;
		picked = "";
		sure = false;
	}

	private void enter(String card) {
		UiSounds.click();
		if (card.equals("battle")) {
			battle();
			return;
		}
		show(Modes.mode(card));
		Modes.open(shown);
		search.setValue("");
	}

	/** Two armies deserve a stage of their own. */
	private void battle() {
		Modes.open("battle");
		extras = true;
		show(null);
		if (search != null) search.setValue("");
		minecraft.gui.setScreen(new dev.lockout.client.show.BattleScreen(this));
	}

	private void icon(String id, float x, float y, float size) {
		int s = Math.round(size);
		d.g.blit(GuiPipeline.TEXTURED, Modes.icon(id), Math.round(x - size / 2), Math.round(y - size / 2), 0, 0, s, s, s, s);
	}

	private static boolean running() {
		return ClientMatch.state != GameState.LOBBY;
	}

	/** Whether a change would reach the round that is on right now. */
	private static boolean instant(Settings.Def def) {
		return ClientMatch.state.takesChanges() && Settings.live(def.id()) && Settings.ids(ClientMatch.settings.get("mode")).contains(def.id());
	}

	private static boolean waiting(Settings.Def def) {
		return running() && (!ClientMatch.planned.get(def.id()).equals(ClientMatch.settings.get(def.id())) || def.id().equals("seed") && !ClientMatch.plannedSeed.equals(ClientMatch.seed));
	}

	// ------------------------------------------------------------------ what there is

	private static List<Section> sections(String mode) {
		List<Section> list = new ArrayList<>();
		Settings.sections(mode).forEach((id, defs) -> {
			List<Settings.Def> used = defs.stream().filter(d -> ClientMatch.planned.relevant(d.id())).toList();
			if (!used.isEmpty()) list.add(new Section(id, Modes.heading(mode, id), Modes.sectionIcon(mode, id), used));
		});
		return list;
	}

	/** Searching goes through all modes. What several modes share turns up only once. */
	private static List<Section> found(String text) {
		List<Section> list = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (String mode : Settings.def("mode").options()) {
			List<Settings.Def> hits = Settings.sections(mode).values().stream().flatMap(List::stream)
					.filter(d -> (name(d).getString() + " " + about(d).getString()).toLowerCase(Locale.ROOT).contains(text)).filter(d -> seen.add(d.id())).toList();
			if (!hits.isEmpty()) list.add(new Section("found_" + mode, Modes.name(mode), PICTURE + mode, hits));
		}
		return list;
	}

	private static Component name(Settings.Def def) {
		return SettingText.name(def);
	}

	private static Component about(Settings.Def def) {
		return SettingText.about(def);
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected void draw() {
		pointed = null;
		float w = Math.min(600, width - 16), x = (width - w) / 2, top = 8, bottom = height - 8;
		float rail = Math.min(118, w * 0.25F);
		d.rect(x, top, w, bottom - top, Style.INK);
		d.rect(x, top, w, 1.5F, Style.GOLD);
		pointedCard = null;
		String text = wanted.strip().toLowerCase(Locale.ROOT);
		boolean searching = !text.isEmpty(), overview = shown == null && !searching;
		d.fitted(searching || overview ? title : Modes.name(Modes.card(shown)), x + 8, top + 9, 1.3F, rail + STRIP - 8, Style.GOLD);
		search.setWidth(100);
		search.setPosition((int) (x + w - 108), (int) top + 6);
		state(x + rail + STRIP + 8, top + 7, w - rail - STRIP - 126);

		float listTop = top + 29, listEnd = bottom - FOOT - 6;
		if (overview) overview(x + 8, listTop, w - 16, listEnd - listTop);
		else {
			List<Section> sections = searching ? found(text) : sections(shown);
			strip(x + 8, listTop, STRIP - 3, listEnd);
			float cx = x + 8 + STRIP, cw = w - 16 - STRIP;
			if (!searching) {
				rail(sections, cx, listTop, rail - 8, listEnd);
				cx += rail;
				cw -= rail;
				listTop = played(cx, listTop, cw);
				if (shown.equals("events") && !running()) {
					listEnd -= 19;
					review(cx, listEnd + 4, cw - 6);
				}
			}
			list(sections, cx, listTop, cw, listEnd);
		}
		foot(x + 8, bottom - FOOT - 1, w - 16, FOOT - 5);
	}

	/** The way to all events one after the other. */
	private void review(float x, float y, float w) {
		button("review", Component.translatable("lockout.review.open"), x, y, w, 15, Style.LINE, () -> ClientMatch.send("review_ask", "", 0),
				Component.translatable(ClientMatch.host ? "lockout.review.open.desc" : "lockout.error.host_only"));
	}

	/** Nothing to shout about: a few things to play around with, for whoever finds them. */
	private void corner(float x, float y) {
		boolean played = Modes.extra(ClientMatch.settings.get("mode")) || Modes.extra(ClientMatch.planned.get("mode"));
		float o = widget("extras", x, y, 56, 12, b -> {
			UiSounds.click();
			extras = !extras;
		}, Component.translatable(extras ? "lockout.settings.all" : "lockout.extras.desc"));
		Component label = Component.translatable(extras ? "lockout.extras.back" : "lockout.extras");
		d.item(extras ? "arrow" : "slime_ball", x + 5, y + 6, 8 + 2 * o);
		d.fitted(label, x + 12, y + 2.5F, 0.75F, 44, played && !extras ? Style.GOOD : Style.mix(Style.MUTED, Style.WARM, o));
	}

	/** All modes, big enough to choose from. */
	private void overview(float x, float y, float w, float h) {
		List<String> cards = extras ? Settings.EXTRAS : Modes.cards();
		if (extras) {
			// Two cards do not have to fill the whole screen.
			float part = Math.min(w, h * 2.2F);
			x += (w - part) / 2;
			w = part;
			h *= 0.8F;
		}
		for (int i = 0; i < cards.size(); i++) {
			String card = cards.get(i);
			Modes.Spot s = Modes.spot(i, cards.size(), x, y, w, h, 5);
			int mark = mark(card), color = Modes.color(card);
			float over = widget("card_" + card, s.x(), s.y(), s.w(), s.h(), b -> enter(card));
			if (over > 0.1F && over(s.x(), s.y(), s.w(), s.h())) pointedCard = card;
			d.rect(s.x(), s.y(), s.w(), s.h(), Style.mix(Style.CARD, Style.mix(Style.CARD_HOVER, color, 0.18F), Math.max(over, mark != 0 ? 0.6F : 0)));
			d.frame(s.x(), s.y(), s.w(), s.h(), mark != 0 ? mark : Style.mix(Style.LINE, color, over));
			d.rect(s.x() + 1, s.y() + s.h() - 3, s.w() - 2, 2, Style.alpha(color, 0.5F + 0.5F * over));
			// Sharp at 16, 32, 48 and 64 pixels, whatever still fits above the name.
			float room = s.h() - 19;
			int size = Math.max(16, Math.min(64, (int) (room - 4) / 16 * 16));
			icon(card, s.x() + s.w() / 2, s.y() + 2 + room / 2 - 2 * over, size);
			d.fittedCentered(Modes.name(card), s.x() + s.w() / 2, s.y() + s.h() - 15, 1, s.w() - 8, mark != 0 ? mark : Style.mix(Style.WARM, 0xFFFFFFFF, over));
		}
	}

	private boolean over(float x, float y, float w, float h) {
		return d.g.mouseX() >= x && d.g.mouseX() < x + w && d.g.mouseY() >= y && d.g.mouseY() < y + h;
	}

	/** Colour for the mode that is played or comes next, 0 for the others. */
	private static int mark(String card) {
		if (card.equals(Modes.card(ClientMatch.settings.get("mode")))) return Style.GOOD;
		return card.equals(Modes.card(ClientMatch.planned.get("mode"))) ? LATER : 0;
	}

	/** Every mode as a small picture, with the way back to all of them on top. */
	private void strip(float x, float y, float w, float bottom) {
		List<String> cards = Modes.extra(shown) ? Settings.EXTRAS : Modes.cards();
		float pitch = Math.min(23, (bottom - y) / (cards.size() + 1)), h = pitch - 2;
		float o = widget("overview", x, y, w, h, b -> {
			UiSounds.click();
			extras = Modes.extra(shown);
			show(null);
			search.setValue("");
		}, Component.translatable("lockout.settings.all"));
		d.card(x, y, w, h, o, Style.GOLD, 1);
		int dot = Math.max(2, Math.round(h * 0.2F));
		float mx = Math.round(x + w / 2), my = Math.round(y + h / 2);
		for (int i = 0; i < 4; i++) d.rect(mx + (i % 2 == 0 ? -dot - 1 : 1), my + (i < 2 ? -dot - 1 : 1), dot, dot, Style.mix(Style.WARM, Style.GOLD, o));
		for (int i = 0; i < cards.size(); i++) {
			String card = cards.get(i);
			float cy = y + (i + 1) * pitch;
			boolean on = shown != null && wanted.isBlank() && card.equals(Modes.card(shown));
			float over = widget("strip_" + card, x, cy, w, h, b -> enter(card), Modes.name(card));
			d.rect(x, cy, w, h, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, over));
			d.frame(x, cy, w, h, on ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, over * 0.6F));
			icon(card, x + w / 2, cy + h / 2, h >= 18 ? 16 : h - 2);
			if (mark(card) != 0) d.rect(x - 3, cy, 2, h, mark(card));
		}
	}

	/** Lobby or round, and what the colours of the dots mean. */
	private void state(float x, float y, float w) {
		if (!running()) {
			d.fitted(Component.translatable("lockout.settings.lobby"), x, y + 4, 0.8F, w, Style.MUTED);
			return;
		}
		d.fitted(Component.translatable("lockout.settings.running"), x, y, 0.8F, w, Style.WARM);
		Component now = Component.translatable("lockout.settings.now"), later = Component.translatable("lockout.settings.later");
		float size = Math.min(0.75F, (w - 20) / (font.width(now) + font.width(later) + 10));
		d.rect(x, y + 11, 3, 3, Style.GOOD);
		d.text(now, x + 6, y + 9.5F, size, Style.MUTED);
		float next = x + 14 + font.width(now) * size;
		d.rect(next, y + 11, 3, 3, LATER);
		d.text(later, next + 6, y + 9.5F, size, Style.MUTED);
	}

	private void rail(List<Section> sections, float x, float y, float w, float bottom) {
		String at = picked;
		if (at.isEmpty()) {
			float sy = 0;
			for (Section s : sections) {
				if (sy <= shownScroll + 20) at = s.id;
				sy += high(s);
			}
		}
		float h = Math.min(18, (bottom - y - 40) / sections.size());
		float sy = 0;
		for (Section s : sections) {
			boolean on = s.id.equals(at);
			float target = sy;
			float over = widget("section_" + s.id, x, y, w, h - 2, b -> {
				UiSounds.click();
				scroll = target;
				picked = s.id;
			});
			d.rect(x, y, w, h - 2, on ? 0xFF3B3219 : Style.mix(Style.PANEL, Style.CARD_HOVER, over));
			if (on) d.rect(x, y, 2, h - 2, Style.GOLD);
			d.item(s.icon, x + 11, y + h / 2 - 1, 10 + 2 * over);
			d.fitted(s.title, x + 20, y + h / 2 - 5, 0.85F, w - 24, on ? Style.GOLD : Style.WARM);
			y += h;
			sy += high(s);
		}
		if (ClientMatch.host) small("defaults", Component.translatable(sure ? "lockout.settings.defaults_sure" : "lockout.settings.defaults"), x, bottom - 33, w, Style.BAD, () -> {
			if (sure) ClientMatch.send("defaults", shown, 0);
			sure = !sure;
		});
		small("personal", Component.translatable("lockout.options"), x, bottom - 15, w, Style.WARM, () -> minecraft.gui.setScreen(new OptionsScreen(this)));
	}

	private void small(String id, Component label, float x, float y, float w, int accent, Runnable action) {
		button(id, label, x, y, w, 15, accent, action);
	}

	/** Which mode this is and whether it is the one that gets played. @return where the list may begin */
	private float played(float x, float y, float w) {
		String chosen = ClientMatch.planned.get("mode");
		boolean ways = Modes.lockout(shown);
		float bw = Math.min(120, w * 0.36F), left = w - bw - 6;
		d.rect(x, y, w, 17, Style.PANEL);
		if (ways) {
			List<String> both = List.of("auction", "classic");
			for (int i = 0; i < 2; i++) {
				String mode = both.get(i);
				boolean on = shown.equals(mode);
				float tw = left / 2 - 2, tx = x + 2 + i * (tw + 2);
				float over = widget("way_" + mode, tx, y + 2, tw, 13, b -> {
					UiSounds.click();
					show(mode);
					Modes.open(mode);
				});
				d.rect(tx, y + 2, tw, 13, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, over));
				icon(mode, tx + 8, y + 8.5F, 11);
				d.fittedCentered(Modes.name(mode), tx + tw / 2 + 6, y + 5, 0.85F, tw - 20, on ? Style.GOLD : Style.WARM);
			}
		} else {
			d.fitted(Component.translatable("lockout.mode." + shown + ".short"), x + 6, y + 5, 0.85F, left - 8, Style.MUTED);
		}
		float bx = x + w - bw - 2;
		boolean now = running() && ClientMatch.settings.get("mode").equals(shown);
		if (chosen.equals(shown)) {
			d.fittedCentered(Component.translatable(!running() ? "lockout.settings.chosen" : now ? "lockout.settings.playing" : "lockout.settings.next"), bx + bw / 2, y + 5, 0.85F, bw - 4, running() && !now ? LATER : Style.GOOD);
		} else if (ClientMatch.host) {
			button("play", Component.translatable(running() ? "lockout.settings.play_next" : "lockout.settings.play"), bx, y + 1, bw, 15, Style.GOLD, () -> set(Settings.def("mode"), shown));
		} else if (now) {
			d.fittedCentered(Component.translatable("lockout.settings.playing"), bx + bw / 2, y + 5, 0.85F, bw - 4, Style.GOOD);
		}
		return y + 21;
	}

	private static int columns(float w) {
		return w > 300 ? 2 : 1;
	}

	private float listWidth;

	private float high(Section s) {
		return HEAD + rows(s) * ROW + 6;
	}

	private int rows(Section s) {
		int columns = s.id.equals("presets") ? 3 : columns(listWidth);
		int count = s.defs.size();
		if (s.id.equals("presets")) count = s.defs.getFirst().options().size();
		return (count + columns - 1) / columns;
	}

	private void list(List<Section> sections, float x, float y, float w, float bottom) {
		listWidth = w - 6;
		float all = 0, view = bottom - y;
		for (Section s : sections) all += high(s);
		scroll = Math.clamp(scroll, 0, Math.max(0, all - view));
		shownScroll += (scroll - shownScroll) * 0.35F;
		if (Math.abs(scroll - shownScroll) < 0.5F) shownScroll = scroll;
		if (sections.isEmpty()) d.centered(Component.translatable("lockout.codex.nothing"), x + w / 2, y + 30, 0.9F, Style.MUTED);
		boolean inside = d.g.mouseY() >= y && d.g.mouseY() < bottom;
		d.g.enableScissor((int) x, (int) y, (int) (x + w), (int) bottom);
		float sy = y - shownScroll;
		for (Section s : sections) {
			float h = high(s);
			if (sy < bottom && sy + h > y) section(s, x, sy, listWidth, y, bottom, inside);
			sy += h;
		}
		d.g.disableScissor();
		pull();
		if (all > view) {
			d.rect(x + w - 2, y, 2, view, Style.CARD);
			d.rect(x + w - 2, y + shownScroll / all * view, 2, view * view / all, Style.MUTED);
		}
	}

	private void section(Section s, float x, float y, float w, float from, float to, boolean inside) {
		if (s.icon.startsWith(PICTURE)) icon(s.icon.substring(PICTURE.length()), x + 7, y + 7, 14);
		else d.item(s.icon, x + 7, y + 7, 11);
		d.text(s.title, x + 16, y + 3, 0.95F, Style.GOLD);
		float after = x + 22 + font.width(s.title) * 0.95F;
		if (s.id.equals("pillars_items") && (!running() || ClientMatch.is("pillars"))) {
			int banned = ClientMatch.raw.getListOrEmpty("banned").size();
			Component label = Component.translatable("lockout.group.pillars_bans").append(banned > 0 ? " (" + banned + ")" : "");
			if (inside) button("bans", label, x + w - 90, y, 90, 14, Style.BAD, () -> minecraft.gui.setScreen(new BanScreen(this)), Component.translatable("lockout.group.pillars_bans.desc"));
			else d.fittedCentered(label, x + w - 45, y + 3, 1, 80, Style.WARM);
			d.rect(after, y + 7, x + w - 96 - after, 1, Style.LINE);
		} else if (s.id.endsWith("_kit")) {
			char side = s.id.contains("red") ? 'r' : 'b';
			int things = KitScreen.bag(side).size();
			Component label = Component.translatable("lockout.kit.open").append(things > 0 ? " (" + things + ")" : "");
			if (inside) button("kit" + side, label, x + w - 104, y, 104, 14, Style.GOLD, () -> minecraft.gui.setScreen(new KitScreen(side, this)), Component.translatable("lockout.kit.open.desc"));
			else d.fittedCentered(label, x + w - 52, y + 3, 1, 94, Style.WARM);
			d.rect(after, y + 7, x + w - 110 - after, 1, Style.LINE);
		} else if (s.id.equals("objectives") && ClientMatch.host) {
			if (inside) button("even", Component.translatable("lockout.settings.even"), x + w - 90, y, 90, 14, Style.GOLD, () -> ClientMatch.send("share_even", 0));
			d.rect(after, y + 7, x + w - 96 - after, 1, Style.LINE);
		} else {
			d.rect(after, y + 7, x + w - after, 1, Style.LINE);
		}
		y += HEAD;
		if (s.id.equals("presets")) {
			presets(s.defs.getFirst(), x, y, w, inside);
			return;
		}
		int columns = columns(w), perColumn = rows(s);
		float cw = (w - (columns - 1) * 5) / columns;
		for (int i = 0; i < s.defs.size(); i++) {
			float ry = y + i % perColumn * ROW;
			if (ry > to || ry + ROW < from) continue;
			row(s.defs.get(i), x + i / perColumn * (cw + 5), ry, cw, inside);
		}
	}

	private void presets(Settings.Def def, float x, float y, float w, boolean inside) {
		float cw = (w - 8) / 3;
		for (int i = 0; i < def.options().size(); i++) {
			String option = def.options().get(i);
			boolean on = ClientMatch.planned.get(def.id()).equals(option);
			float bx = x + i % 3 * (cw + 4), by = y + i / 3 * ROW;
			Component label = SettingText.value(def, option, "");
			float over = !inside ? 0 : widget("preset_" + option, bx, by, cw, ROW - 3, b -> set(def, option), label.copy().withColor(Style.GOLD), Component.translatable("lockout.option." + def.id() + "." + option + ".desc"));
			if (over > 0.1F) pointed = def;
			d.rect(bx, by, cw, ROW - 3, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, over));
			d.frame(bx, by, cw, ROW - 3, on ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, over));
			d.fittedCentered(label, bx + cw / 2, by + 4, 0.9F, cw - 8, on ? Style.GOLD : Style.WARM);
		}
	}

	private void row(Settings.Def def, float x, float y, float w, boolean inside) {
		String value = ClientMatch.planned.get(def.id());
		String old = before.put(def.id(), value);
		if (old != null && !old.equals(value)) flash.put(def.id(), 1F);
		float lit = flash.getOrDefault(def.id(), 0F);
		flash.put(def.id(), Math.max(0, lit - 0.04F));
		float h = ROW - 2, mid = y + h / 2;
		boolean toggle = def.options().equals(List.of("off", "on")), share = def.id().startsWith("cat_");
		boolean over = inside && d.g.mouseX() >= x && d.g.mouseX() < x + w && d.g.mouseY() >= y && d.g.mouseY() < y + h;
		if (over) pointed = def;
		float o = !inside ? 0 : widget("row_" + def.id(), x, y, w, h, b -> {
			if (PickScreen.picks(def) && ClientMatch.host) {
				UiSounds.click();
				minecraft.gui.setScreen(new PickScreen(def, this));
			} else click(def, b);
		});
		d.rect(x, y, w, h, Style.mix(Style.CARD, Style.CARD_HOVER, o));
		d.rect(x, y, w, h, Style.alpha(Style.GOLD, lit * 0.25F));
		if (running()) d.rect(x, y, 2, h, instant(def) ? Style.GOOD : LATER);
		d.item(PickScreen.picks(def) ? PickScreen.icon(def, value) : def.icon(), x + 11, mid, 11 + 2 * o);

		if (share) {
			slider(def, x, y, w, h, o);
			return;
		}
		float right = x + w - 5;
		float room = w * 0.42F;
		if (toggle) {
			boolean on = value.equals("on");
			d.rect(right - 20, mid - 4, 20, 8, on ? Style.mix(0xFF2F6B2A, Style.GOOD, 0.25F + lit * 0.5F) : 0xFF15171B);
			d.frame(right - 20, mid - 4, 20, 8, on ? Style.GOOD : Style.LINE);
			d.rect(on ? right - 9 : right - 18, mid - 2, 7, 4, on ? 0xFFFFFFFF : Style.MUTED);
			room = 26;
		} else {
			Component text = SettingText.value(def, value, ClientMatch.plannedSeed);
			boolean arrows = ClientMatch.host && !def.id().equals("seed");
			float size = d.fit(text, 0.9F, room - 22);
			if (arrows) {
				arrow(def, "‹", x + w - room, y, h, -1, inside);
				arrow(def, "›", x + w - 12, y, h, 1, inside);
			}
			d.centered(text, x + w - room / 2 - 1, mid - 4 * size, size, Style.mix(waiting(def) ? LATER : value.equals("off") ? Style.MUTED : Style.GOLD, 0xFFFFFFFF, lit));
		}
		d.fitted(name(def), x + 20, mid - 4, 0.9F, w - room - 24, waiting(def) ? LATER : Style.WARM);
	}

	private void arrow(Settings.Def def, String sign, float x, float y, float h, int direction, boolean inside) {
		float o = !inside ? 0 : widget("arrow_" + direction + def.id(), x, y, 12, h, b -> click(def, direction));
		if (o > 0) d.rect(x, y, 12, h, Style.alpha(Style.GOLD, 0.18F * o));
		d.centered(Component.literal(sign), x + 6, y + h / 2 - 4.5F, 1.1F, Style.mix(Style.MUTED, Style.GOLD, o));
	}

	/** Where the slider that is held was drawn. */
	private float sliderFrom, sliderLength;

	private void slider(Settings.Def def, float x, float y, float w, float h, float over) {
		boolean held = def.id().equals(pulled);
		int percent = held ? pulledTo : ClientMatch.planned.getInt(def.id());
		float left = x + w * 0.42F, length = w * 0.58F - 34, mid = y + h / 2;
		if (held) {
			sliderFrom = left;
			sliderLength = length;
		}
		d.fitted(name(def), x + 20, mid - 4, 0.85F, w * 0.42F - 25, waiting(def) ? LATER : percent > 0 ? Style.WARM : Style.MUTED);
		d.rect(left, mid - 1, length, 2, Style.LINE);
		d.rect(left, mid - 1, length * percent / 100F, 2, Style.mix(0xFFB08A28, Style.GOLD, held ? 1 : over));
		d.rect(left + length * percent / 100F - 1, mid - 4, 3, 8, percent > 0 ? Style.WARM : Style.MUTED);
		d.right(Component.translatable("lockout.unit.percent", percent), x + w - 4, mid - 3.5F, 0.8F, held ? Style.GOLD : percent > 0 ? Style.WARM : Style.MUTED);
	}

	/** Follows the mouse for as long as its button is held. */
	private void pull() {
		if (pulled == null) return;
		int percent = Math.clamp(Math.round((d.g.mouseX() - sliderFrom) / sliderLength * 20) * 5, 0, 100);
		if (percent == pulledTo) return;
		pulledTo = percent;
		UiSounds.play(dev.lockout.Sounds.CHANGE, 0.8F + percent / 200F, 0.35F);
		ClientMatch.send("share", pulled.substring(4), percent);
	}

	/** Explains the row under the mouse in a place that is always the same. */
	private void foot(float x, float y, float w, float h) {
		d.rect(x, y, w, h, Style.PANEL);
		if (shown == null && wanted.isBlank()) {
			button("personal", Component.translatable("lockout.options"), x + w - 98, y + h / 2 - 7.5F, 92, 15, Style.WARM, () -> minecraft.gui.setScreen(new OptionsScreen(this)));
			corner(x + w - 98 - 60, y + h / 2 - 6);
			w -= 62;
			if (pointedCard == null) d.fitted(Component.translatable("lockout.settings.pick_hint"), x + 6, y + h / 2 - 4, 0.85F, w - 112, Style.MUTED);
			else {
				d.fitted(Modes.name(pointedCard), x + 6, y + 3, 0.95F, w - 112, Style.GOLD);
				d.wrapped(Component.translatable("lockout.mode." + pointedCard + ".desc"), x + 6, y + 13, font.width(Component.translatable("lockout.mode." + pointedCard + ".desc")) * 0.7F > (w - 112) * 1.9F ? 0.6F : 0.7F, w - 112, Style.WARM, false);
			}
			return;
		}
		if (pointed == null) {
			d.fittedCentered(Component.translatable(ClientMatch.host ? "lockout.settings.hint" : "lockout.wall.host_hint"), x + w / 2, y + h / 2 - 4, 0.85F, w - 12, Style.MUTED);
			return;
		}
		boolean cycles = !pointed.id().equals("seed") && !pointed.id().startsWith("cat_");
		Component usual = Component.translatable("lockout.settings.usual", SettingText.value(pointed, pointed.fallback(), ""));
		float side = 0;
		if (cycles) {
			d.right(usual, x + w - 6, y + 5, 0.8F, Style.MUTED);
			side = font.width(usual) * 0.8F;
		}
		if (running()) {
			Component when = Component.translatable(instant(pointed) ? "lockout.settings.now" : "lockout.settings.later");
			d.right(when, x + w - 6, y + 16, 0.8F, instant(pointed) ? Style.GOOD : LATER);
			side = Math.max(side, font.width(when) * 0.8F);
		}
		float room = w - side - 20;
		d.fitted(name(pointed), x + 6, y + 4, 0.95F, room, Style.GOLD);
		d.fitted(about(pointed), x + 6, y + 16, 0.8F, room, Style.WARM);
	}

	// ------------------------------------------------------------------ changing

	private void click(Settings.Def def, int direction) {
		if (!ClientMatch.host) {
			UiSounds.click();
			ClientMatch.send("setting", def.id(), direction);
			return;
		}
		if (def.id().startsWith("cat_")) {
			pulled = def.id();
			pulledTo = ClientMatch.planned.getInt(def.id());
			return;
		}
		UiSounds.click();
		if (def.id().equals("seed")) {
			minecraft.gui.setScreen(new TextInputScreen(name(def), ClientMatch.plannedSeed, 32, text -> ClientMatch.send("seed", text, 0), this));
			return;
		}
		ClientMatch.send("setting", def.id(), direction);
	}

	private void set(Settings.Def def, String option) {
		UiSounds.click();
		ClientMatch.send("option", def.id(), def.options().indexOf(option));
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		pulled = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * ROW * 2;
		picked = "";
		return true;
	}

	@Override
	public void tick() {
		if (!ClientMatch.present) onClose();
	}
}
