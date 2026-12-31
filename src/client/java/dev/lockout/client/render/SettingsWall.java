package dev.lockout.client.render;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.pillars.BanScreen;
import dev.lockout.client.ui.KitScreen;
import dev.lockout.client.ui.Modes;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.PickScreen;
import dev.lockout.client.ui.TextInputScreen;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Settings;
import dev.lockout.game.SettingText;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The big screen in the lobby. First it shows all modes, a click on one opens its settings, and the pictures on the
 * left lead to the others. Pages and tabs come from {@link Settings#sections}, a new mode needs nothing here.
 */
final class SettingsWall {
	private static final Map<String, String> SHOWN = new HashMap<>();
	private static final Map<String, Float> FLASH = new HashMap<>();
	private static final int ON = 0xFF3B3219;
	/** Left edge of everything that belongs to one mode. */
	private static final float PAGE = 36;
	/** Mode whose page is open, or null for the overview. */
	private static String open;
	/** Mode of the last frame, to notice when the host picks another one. */
	private static String last;
	private static String tab = "";
	/** Category whose slider is being pulled. */
	private static String pulled;
	private static int pulledTo;
	private static float time;

	private SettingsWall() {
	}

	static void draw(Panel p, float seconds) {
		time += seconds;
		FLASH.replaceAll((k, v) -> Math.max(0, v - seconds * 2.5F));
		String mode = ClientMatch.settings.get("mode");
		if (last != null && !last.equals(mode)) show(mode);
		if (last == null) Modes.looked(mode);
		last = mode;
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		if (open == null) overview(p, mode);
		else {
			rail(p, mode);
			page(p, open);
		}
		footer(p);
	}

	/** The same page on another wall, for a mode that gathers its players somewhere else. Only this mode can be set there. */
	static void aboard(Panel p, float seconds) {
		time += seconds;
		FLASH.replaceAll((k, v) -> Math.max(0, v - seconds * 2.5F));
		p.rect(0, 0, p.width, p.height, Style.INK, 0);
		page(p, ClientMatch.settings.get("mode"));
	}

	private static void show(String mode) {
		if (!mode.equals(open)) tab = "";
		open = mode;
		Modes.looked(mode);
	}

	private static void enter(String card) {
		UiSounds.click();
		show(Modes.mode(card));
		Modes.open(open);
	}

	private static void icon(Panel p, String id, float x, float y, float size, int layer) {
		p.picture(Modes.icon(id), x - size / 2, y - size / 2, size, size, 0, 0, 1, 1, 0xFFFFFFFF, layer);
	}

	// ------------------------------------------------------------------ all modes

	private static void overview(Panel p, String mode) {
		p.centered(Component.translatable("lockout.settings.pick"), p.width / 2, 6, 1.3F, Style.GOLD, 2);
		List<String> cards = Modes.cards();
		for (int i = 0; i < cards.size(); i++) {
			String card = cards.get(i);
			Modes.Spot s = Modes.spot(i, cards.size(), 6, 21, p.width - 12, 133, 5);
			boolean on = card.equals(Modes.card(mode));
			int color = Modes.color(card);
			float h = p.widget("card_" + card, s.x(), s.y(), s.w(), s.h(), d -> enter(card), Modes.name(card), Component.translatable("lockout.mode." + card + ".desc"));
			p.rect(s.x(), s.y(), s.w(), s.h(), Style.mix(Style.CARD, Style.mix(Style.CARD_HOVER, color, 0.18F), Math.max(h, on ? 0.6F : 0)), 1);
			p.frame(s.x(), s.y(), s.w(), s.h(), on ? 1.6F : 0.8F, on ? Style.GOLD : Style.mix(Style.LINE, color, h), 2);
			p.rect(s.x(), s.y() + s.h() - 2, s.w(), 2, Style.alpha(color, 0.5F + 0.5F * h), 3);
			// Two lines of text stay below the picture.
			float room = s.h() - 24, size = Math.min(40, room);
			icon(p, card, s.x() + s.w() / 2, s.y() + 3 + room / 2 - h + (on ? Mth.sin(time * 2.5F) * 0.8F : 0), size + 3 * h, 4);
			p.fittedCentered(Modes.name(card), s.x() + s.w() / 2, s.y() + s.h() - 20.5F, 1.1F, s.w() - 8, on ? Style.GOLD : Style.WARM, 3);
			p.fittedCentered(Component.translatable("lockout.mode." + card + ".short"), s.x() + s.w() / 2, s.y() + s.h() - 10, 0.65F, s.w() - 8, Style.MUTED, 3);
		}
	}

	/** Every mode as a small picture, with the way back to the overview on top. */
	private static void rail(Panel p, String mode) {
		List<String> cards = Modes.cards();
		float x = 5, w = 25, pitch = Math.min(21, 148F / (cards.size() + 1)), high = pitch - 2;
		p.rect(0, 0, 33, p.height, Style.PANEL, 1);
		float o = p.widget("overview", x, 5, w, high, d -> {
			UiSounds.click();
			open = null;
		}, Component.translatable("lockout.settings.all"));
		p.card(x, 5, w, high, o, Style.GOLD);
		float dot = high * 0.2F;
		for (int i = 0; i < 4; i++) p.rect(x + w / 2 + (i % 2 == 0 ? -dot - 0.8F : 0.8F), 5 + high / 2 + (i < 2 ? -dot - 0.8F : 0.8F), dot, dot, Style.mix(Style.WARM, Style.GOLD, o), 3);
		for (int i = 0; i < cards.size(); i++) {
			String card = cards.get(i);
			float y = 5 + (i + 1) * pitch;
			boolean shown = card.equals(Modes.card(open));
			float h = p.widget("rail_" + card, x, y, w, high, d -> enter(card), Modes.name(card), Component.translatable("lockout.mode." + card + ".short"));
			p.rect(x, y, w, high, shown ? ON : Style.mix(Style.CARD, Style.CARD_HOVER, h), 2);
			if (shown) p.frame(x, y, w, high, 0.8F, Style.GOLD, 3);
			if (card.equals(Modes.card(mode))) p.rect(0, y, 2.5F, high, Style.GOOD, 3);
			icon(p, card, x + w / 2, y + high / 2, high - 3 + 2 * h, 4);
		}
	}

	// ------------------------------------------------------------------ one mode

	private static void page(Panel p, String mode) {
		String card = Modes.card(mode);
		Map<String, List<Settings.Def>> sections = Settings.sections(mode);
		List<Settings.Def> presets = sections.get("presets");
		float w = p.width - PAGE - 6, right = 372;
		icon(p, card, PAGE + 18, 22, 34, 3);
		p.fitted(Modes.name(card), PAGE + 40, 5, 1.6F, 200, Style.GOLD, 2);
		if (card.equals("lockout")) variants(p, PAGE + 40, 23, right - PAGE - 52, mode);
		else p.wrappedFit(Component.translatable("lockout.mode." + card + ".desc"), PAGE + 40, 20, 0.8F, right - PAGE - 54, 21, Style.WARM, 2);
		if (presets != null) presets(p, right, presets.getFirst().id());
		else if (Language.getInstance().has("lockout.wall." + mode + "_hint")) {
			p.wrapped(Component.translatable("lockout.wall." + mode + "_hint"), right, 7, 0.75F, 162, Style.WARM, 2);
			p.wrapped(Component.translatable("lockout.wall." + mode + "_hint2"), right, 25, 0.7F, 162, Style.MUTED, 2);
		}

		// Teams have a wall of their own.
		List<String> tabs = new ArrayList<>(sections.keySet().stream().filter(id -> !id.equals("presets") && !id.equals("teams")).toList());
		if (!tabs.contains(tab)) tab = tabs.getFirst();
		if (mode.equals("pillars")) tabs.add("pillars_bans");
		float tw = Math.min(130, (w - (tabs.size() - 1) * 3) / tabs.size());
		for (int i = 0; i < tabs.size(); i++) tab(p, mode, tabs.get(i), PAGE + i * (tw + 3), tw);
		p.rect(PAGE, 60, w, 0.8F, Style.LINE, 1);

		List<Settings.Def> defs = sections.get(tab).stream().filter(d -> ClientMatch.settings.relevant(d.id())).toList();
		if (tab.equals("objectives")) {
			shares(p, defs, PAGE, 65, w);
			return;
		}
		// The bag of a team takes the place after its settings.
		int bag = tab.equals("battle_red_kit") || tab.equals("battle_blue_kit") ? 1 : 0, all = defs.size() + bag;
		int columns = all > 10 ? 3 : 2, rows = (all + columns - 1) / columns;
		float cw = (w - (columns - 1) * 4) / columns, pitch = Math.min(17.5F, 90F / rows);
		for (int i = 0; i < defs.size(); i++) setting(p, defs.get(i), PAGE + i % columns * (cw + 4), 65 + i / columns * pitch, cw, pitch - 1.5F);
		if (bag > 0) bag(p, tab.equals("battle_red_kit") ? 'r' : 'b', PAGE + defs.size() % columns * (cw + 4), 65 + defs.size() / columns * pitch, cw, pitch - 1.5F);
	}

	private static void bag(Panel p, char side, float x, float y, float w, float high) {
		int things = KitScreen.bag(side).size();
		Component name = Component.translatable("lockout.kit.open");
		float h = p.widget("bag_" + side, x, y, w, high, d -> {
			UiSounds.click();
			if (ClientMatch.host) Minecraft.getInstance().gui.setScreen(new KitScreen(side, null));
		}, name, Component.translatable("lockout.kit.open.desc"));
		p.card(x, y, w, high, Math.max(h, 0.4F), Style.GOLD);
		p.item("bundle", x + 8, y + high / 2, Math.min(11, high * 0.75F) + 2 * h, 3);
		p.fitted(name, x + 17, y + high / 2 - 3.5F, high > 13 ? 0.95F : 0.8F, w * 0.7F - 16, Style.GOLD, 3);
		if (things > 0) p.right(Component.literal(String.valueOf(things)), x + w - 4, y + high / 2 - 3.5F, 0.9F, Style.WARM, 3);
	}

	private static void tab(Panel p, String mode, String id, float x, float w) {
		boolean list = id.equals("pillars_bans"), on = id.equals(tab);
		int banned = list ? ClientMatch.raw.getListOrEmpty("banned").size() : 0;
		Component name = banned > 0 ? Modes.heading(mode, id).copy().append(" (" + banned + ")") : Modes.heading(mode, id);
		boolean described = id.startsWith("pillars_") || id.startsWith("quiz") || id.startsWith("mole_");
		float h = p.widget("tab_" + id, x, 46, w, 14, d -> {
			UiSounds.click();
			if (list) Minecraft.getInstance().gui.setScreen(new BanScreen(null));
			else tab = id;
		}, described ? new Component[]{name, Component.translatable("lockout.group." + id + ".desc")} : new Component[]{name});
		p.rect(x, 46, w, 14, on ? ON : Style.mix(list ? 0xFF33272A : 0xFF2B2718, Style.CARD_HOVER, h), 1);
		p.rect(x, 59, w, 1.2F, on ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 2);
		p.item(list ? "barrier" : Modes.sectionIcon(mode, id), x + 9, 52.7F, 9 + 2 * h, 3);
		p.fitted(name, x + 18, 49.7F, 0.85F, w - 22, on ? Style.GOLD : Style.WARM, 3);
	}

	/** LOCKOUT is played in two ways, with an auction first or straight to the board. */
	private static void variants(Panel p, float x, float y, float w, String mode) {
		String[] ids = {"auction", "classic"};
		float bw = (w - 4) / 2;
		for (int i = 0; i < ids.length; i++) {
			String id = ids[i];
			boolean on = id.equals(mode);
			float bx = x + i * (bw + 4);
			float h = p.widget("variant_" + id, bx, y, bw, 19, d -> {
				UiSounds.click();
				show(id);
				Modes.open(id);
			}, Modes.name(id), Component.translatable("lockout.mode." + id + ".desc"));
			p.rect(bx, y, bw, 19, on ? ON : Style.mix(Style.CARD, Style.CARD_HOVER, h), 1);
			p.frame(bx, y, bw, 19, on ? 1.4F : 0.8F, on ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, h), 2);
			icon(p, id, bx + 11, y + 9.5F, 14 + 2 * h, 3);
			p.fitted(Modes.name(id), bx + 21, y + 3, 0.9F, bw - 25, on ? Style.GOLD : Style.WARM, 3);
			p.fitted(Component.translatable("lockout.mode." + id + ".short"), bx + 21, y + 11.5F, 0.6F, bw - 25, Style.MUTED, 3);
		}
	}

	private static void presets(Panel p, float x, String id) {
		p.text(Component.translatable("lockout.setting." + id), x, 5, 0.75F, Style.MUTED, 2);
		var options = Settings.def(id).options();
		int columns = options.size() > 9 ? 4 : 3;
		float pitch = options.size() > 6 ? 9.7F : 13.5F, high = pitch - 1.5F, step = 165F / columns, wide = step - 3;
		for (int i = 0; i < options.size(); i++) {
			String option = options.get(i);
			boolean active = ClientMatch.settings.get(id).equals(option);
			float bx = x + i % columns * step, by = 13 + i / columns * pitch;
			Component name = Component.translatable("lockout.option." + id + "." + option);
			float h = p.widget("preset_" + option, bx, by, wide, high, d -> choose(id, option), name, Component.translatable("lockout.option." + id + "." + option + ".desc"));
			p.card(bx, by, wide, high, active ? 1 : h, active ? Style.GOLD : Style.WARM);
			p.fittedCentered(name, bx + wide / 2, by + high / 2 - 3, 0.75F, wide - 4, active ? Style.GOLD : Style.WARM, 3);
		}
	}

	/** One slider per kind of task. Pulling one moves the others along, together they always make 100 percent. */
	private static void shares(Panel p, List<Settings.Def> defs, float x, float y, float w) {
		float cw = (w - 4) / 2, high = 13, from = 78, length = cw - from - 32;
		if (pulled != null) {
			int at = defs.indexOf(Settings.def("cat_" + pulled));
			pull(p, x + at % 2 * (cw + 4) + from, length);
		}
		for (int i = 0; i < defs.size(); i++) {
			Settings.Def def = defs.get(i);
			String category = def.id().substring(4);
			float bx = x + i % 2 * (cw + 4), by = y + i / 2 * 14.7F, left = bx + from;
			boolean held = category.equals(pulled);
			int percent = held ? pulledTo : ClientMatch.settings.getInt(def.id());
			float h = p.widget(def.id(), bx, by, cw, high, d -> {
				if (ClientMatch.host) {
					pulled = category;
					pulledTo = ClientMatch.settings.getInt(def.id());
				} else ClientMatch.send("share", category, percent);
			}, SettingText.name(def), SettingText.about(def),
					Component.translatable(ClientMatch.host ? "lockout.wall.slide_hint" : "lockout.wall.host_hint").withColor(Style.MUTED));
			if (held) h = 1;
			p.card(bx, by, cw, high, h, Style.GOLD);
			p.item(def.icon(), bx + 8, by + high / 2, 9.5F + 1.5F * h, 3);
			p.fitted(SettingText.name(def), bx + 17, by + high / 2 - 3.2F, 0.8F, from - 22, percent > 0 ? Style.WARM : Style.MUTED, 3);
			p.rect(left, by + high / 2 - 1, length, 2, Style.LINE, 3);
			p.rect(left, by + high / 2 - 1, length * percent / 100F, 2, Style.mix(0xFFB08A28, Style.GOLD, h), 4);
			p.rect(left + length * percent / 100F - 1.2F, by + high / 2 - 3.5F - h * 0.6F, 2.4F, 7 + h * 1.2F, percent > 0 ? Style.WARM : Style.MUTED, 5);
			p.right(Component.translatable("lockout.unit.percent", percent), bx + cw - 5, by + high / 2 - 3.2F, 0.8F, percent > 0 ? held ? Style.GOLD : Style.WARM : Style.MUTED, 3);
		}
		float by = y + 5 * 14.7F + 1;
		float o = p.widget("shares", x, by, 90, 13, d -> {
			UiSounds.click();
			ClientMatch.send("share_even", 0);
		}, Component.translatable("lockout.settings.even"));
		p.card(x, by, 90, 13, o, Style.GOLD);
		p.fittedCentered(Component.translatable("lockout.settings.even"), x + 45, by + 3.3F, 0.85F, 82, Style.mix(Style.WARM, Style.GOLD, o), 3);
		p.fitted(Component.translatable("lockout.wall.shares"), x + 97, by + 3.8F, 0.7F, w - 100, Style.MUTED, 2);
	}

	static void setting(Panel p, Settings.Def def, float x, float y, float w) {
		setting(p, def, x, y, w, 11.4F);
	}

	private static void setting(Panel p, Settings.Def def, float x, float y, float w, float high) {
		if (w <= 0) return;
		String value = ClientMatch.settings.get(def.id());
		String before = SHOWN.put(def.id(), value);
		if (before != null && !before.equals(value)) FLASH.put(def.id(), 1F);
		float flash = FLASH.getOrDefault(def.id(), 0F);
		float h = p.widget(def.id(), x, y, w, high, d -> click(def, d), SettingText.name(def),
				SettingText.about(def),
				Component.translatable(ClientMatch.host ? "lockout.wall.click_hint" : "lockout.wall.host_hint").withColor(Style.MUTED));
		p.card(x, y, w, high, h, Style.GOLD);
		p.item(PickScreen.picks(def) ? PickScreen.icon(def, value) : def.icon(), x + 8, y + high / 2, Math.min(11, high * 0.75F) + 2 * h, 3);
		Component text = SettingText.value(def, value, ClientMatch.seed);
		boolean off = value.equals("off") && def.options().size() == 2;
		float size = high > 13 ? 0.95F : 0.8F, line = y + high / 2 - 3.9F * size;
		float valueSize = p.fit(text, size, w * 0.36F);
		p.right(text, x + w - 4 - 3 * h, y + high / 2 - 3.9F * valueSize - flash * 1.5F, valueSize, Style.mix(off ? Style.MUTED : Style.WARM, Style.GOLD, flash), 3);
		if (h > 0.05F && ClientMatch.host) {
			p.text(Component.literal(">"), x + w - 6, line, size, Style.alpha(Style.GOLD, h), 3);
		}
		p.fitted(SettingText.name(def), x + 17, line, size, w * 0.6F - 16, Style.mix(0xFFD2CFC6, Style.WARM, h), 3);
	}

	static void click(Settings.Def def, int direction) {
		UiSounds.click();
		if (def.id().equals("seed") && ClientMatch.host) {
			Minecraft.getInstance().gui.setScreen(new TextInputScreen(Component.translatable("lockout.setting.seed"), ClientMatch.seed, 32,
					text -> ClientMatch.send("seed", text, 0)));
			return;
		}
		if (PickScreen.picks(def) && ClientMatch.host) {
			Minecraft.getInstance().gui.setScreen(new PickScreen(def, null));
			return;
		}
		ClientMatch.send("setting", def.id(), direction);
	}

	/** Follows the crosshair for as long as the mouse button is held. */
	private static void pull(Panel p, float left, float length) {
		if (pulled == null) return;
		var options = Minecraft.getInstance().options;
		if (!options.keyUse.isDown() && !options.keyAttack.isDown() || !p.aimed() || !ClientMatch.host) {
			pulled = null;
			return;
		}
		int percent = Math.clamp(Math.round((p.mouseX() - left) / length * 20) * 5, 0, 100);
		if (percent == pulledTo) return;
		pulledTo = percent;
		UiSounds.play(Sounds.CHANGE, 0.8F + percent / 200F, 0.35F);
		ClientMatch.send("share", pulled, percent);
	}

	private static void footer(Panel p) {
		boolean ready = ClientMatch.allReady();
		float pulse = ready ? 0.5F + 0.5F * Mth.sin(time * 5) : 0;
		float h = p.widget("start", 200, 160, 140, 18, d -> {
			UiSounds.click();
			ClientMatch.send("start", 0);
		}, Component.translatable("lockout.wall.start"), Component.translatable(ClientMatch.host ? "lockout.wall.start.desc" : "lockout.wall.host_hint"));
		int base = ClientMatch.host ? Style.mix(0xFF2F6B2A, 0xFF4FAF45, Math.max(h, pulse)) : 0xFF33363D;
		p.rect(200, 160, 140, 18, base, 1);
		p.frame(200, 160, 140, 18, 1.2F, Style.mix(ClientMatch.host ? 0xFF6BD65F : Style.LINE, 0xFFFFFFFF, h), 2);
		p.centered(Component.translatable("lockout.wall.start"), 270, 164.5F, 1.2F, ClientMatch.host ? Style.WARM : Style.MUTED, 3);
		if (ClientMatch.team >= 0) {
			float r = p.widget("ready", 346, 160, 70, 18, d -> ClientMatch.send("ready", 0), Component.translatable("lockout.wall.ready.desc"));
			p.card(346, 160, 70, 18, ClientMatch.ready ? 1 : r, ClientMatch.ready ? Style.GOOD : Style.WARM);
			p.fittedCentered(Component.translatable(ClientMatch.ready ? "lockout.wall.is_ready" : "lockout.wall.ready"), 381, 165, 1, 64,
					ClientMatch.ready ? Style.GOOD : Style.WARM, 3);
		}
		if ("events".equals(open)) {
			float r = p.widget("review", 422, 160, 112, 18, d -> {
				UiSounds.click();
				ClientMatch.send("review_ask", "", 0);
			}, Component.translatable("lockout.review.open"), Component.translatable(ClientMatch.host ? "lockout.review.open.desc" : "lockout.wall.host_hint"));
			p.card(422, 160, 112, 18, r, Style.MUTED);
			p.fittedCentered(Component.translatable("lockout.review.open"), 478, 165, 1, 104, Style.mix(Style.MUTED, Style.WARM, r), 3);
		}
		long players = ClientMatch.teams.stream().mapToLong(t -> t.members().size()).sum();
		long readyCount = ClientMatch.teams.stream().flatMap(t -> t.members().stream()).filter(ClientMatch.Member::ready).count();
		p.text(Component.translatable("lockout.wall.players", players, readyCount), open == null ? 8 : PAGE + 4, 165, 0.9F, Style.MUTED, 2);
	}

	static void choose(String setting, String option) {
		UiSounds.click();
		ClientMatch.send("option", setting, Settings.def(setting).options().indexOf(option));
	}
}
