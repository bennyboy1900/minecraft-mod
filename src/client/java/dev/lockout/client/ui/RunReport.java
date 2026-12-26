package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventsHud;
import dev.lockout.core.Titles;
import dev.lockout.events.Catalog;
import dev.lockout.events.EventDef;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The end of a Random Events run: an overview, the titles with everybody's numbers, and who died of what. */
final class RunReport {
	private static final int VALUE = 0xFFC9CBD1;
	private static final int ZEBRA = 0x12FFFFFF;
	private static final int TRACK = 0xFF1B1D22;
	private static final String[] TABS = {"overview", "titles", "deaths"};
	private static final List<String> COLUMNS = List.of("passed", "mined", "kills", "distance", "deaths");
	private static final List<String> ICONS = List.of("nether_star", "iron_pickaxe", "iron_sword", "leather_boots", "skeleton_skull");
	private static final float ROW = 24;

	private final ResultScreen screen;
	private Draw d;
	private String tab = "overview";
	/** Whose deaths are shown, empty for everybody. */
	private String only = "";
	private float scroll;
	private float shown;
	private float since;
	private float top;
	private float end;

	RunReport(ResultScreen screen) {
		this.screen = screen;
	}

	private static List<CompoundTag> list(String name) {
		return ReportView.list(name);
	}

	/** The name of the event, or nothing if there was none or this version does not know it. */
	private static EventDef event(CompoundTag death) {
		return Catalog.ALL.get(death.getStringOr("event", ""));
	}

	/** Deaths per event, most first. */
	private static List<Map.Entry<EventDef, Integer>> deadliest() {
		Map<EventDef, Integer> count = new LinkedHashMap<>();
		for (CompoundTag death : list("deaths")) if (event(death) != null) count.merge(event(death), 1, Integer::sum);
		return count.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).toList();
	}

	private static Component word(String key, Object... args) {
		return Component.translatable("lockout.run." + key, args);
	}

	private static Component number(int value) {
		return Component.literal(value >= 100000 ? value / 1000 + "k" : String.format(Locale.ROOT, "%,d", value).replace(',', '\u2009'));
	}

	private static int value(CompoundTag player, String stat) {
		return player.getIntOr(stat, 0) / (stat.equals("distance") ? 100 : 1);
	}

	void scrolled(double by) {
		scroll -= (float) by * 22;
	}

	void draw(Draw draw, float x, float w, float bottom, float frame) {
		d = draw;
		since += frame;
		for (int i = 0; i < TABS.length; i++) {
			String id = TABS[i];
			float tw = w / TABS.length, tx = x + i * tw;
			boolean here = id.equals(tab);
			float over = screen.widget("tab_" + id, tx, 28, tw, 17, b -> {
				UiSounds.click();
				tab = id;
				scroll = shown = since = 0;
			});
			int count = id.equals("titles") ? list("awards").size() : id.equals("deaths") ? list("deaths").size() : 0;
			MutableComponent label = word(id).copy();
			if (count > 0) label.append(Component.literal("  " + count).withColor(Style.MUTED));
			d.fittedCentered(label, tx + tw / 2, 32, 1, tw - 8, here ? Style.GOLD : Style.mix(Style.MUTED, Style.WARM, over));
			d.rect(tx, 44, tw, 1, Style.LINE);
			if (here) d.rect(tx, 43, tw, 2, Style.GOLD);
			else if (over > 0) d.rect(tx + tw / 2 * (1 - over), 44, tw * over, 1, Style.WARM);
		}
		top = 50;
		end = bottom;
		if (tab.equals("deaths")) {
			deaths(x, w, frame);
			return;
		}
		clip(x, w);
		float high = tab.equals("titles") ? titles(x, top - shown, w - 5) : overview(x, top - shown, w - 5);
		d.g.disableScissor();
		slide(x + w - 2, high, frame);
	}

	private void clip(float x, float w) {
		d.g.enableScissor((int) x, (int) top, (int) Math.ceil(x + w), (int) end);
	}

	private void slide(float x, float high, float frame) {
		float view = end - top;
		scroll = Math.clamp(scroll, 0, Math.max(0, high - view));
		shown = ClientOptions.get().reducedMotion || Math.abs(scroll - shown) < 0.5F ? scroll : shown + (scroll - shown) * Math.min(1, frame * 18);
		if (high <= view) return;
		d.rect(x, top, 2, view, 0x60000000);
		d.rect(x, top + shown / high * view, 2, view * view / high, Style.MUTED);
	}

	/** Explains something under the mouse, but not what has been scrolled away. */
	private void tip(String id, float x, float y, float w, float h, Component... lines) {
		float from = Math.max(y, top), to = Math.min(y + h, end);
		if (to > from) screen.widget(id, x, from, w, to - from, null, lines);
	}

	/** From 0 to 1, one entry after the other. */
	private float enter(int i) {
		return ClientOptions.get().reducedMotion ? 1 : Style.easeOut((since - Math.min(i, 12) * 0.05F) * 4);
	}

	private void panel(float x, float y, float w, float h) {
		d.round(x, y, w, h, 2, Style.PANEL);
	}

	// ---- overview

	private float overview(float x, float from, float w) {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		float small = (w - 12) * 0.21F, wide = w - 3 * (small + 4), y = from;
		tile(x, y, small, "clock", Component.literal(Style.time(ClientMatch.running)), word("time"));
		tile(x + small + 4, y, small, "firework_rocket", number(events.getIntOr("happened", 0)), word("events"));
		tile(x + 2 * (small + 4), y, small, "skeleton_skull", number(list("deaths").size()), word("deaths_all"));
		var worst = deadliest();
		float wx = x + 3 * (small + 4);
		panel(wx, y, wide, 34);
		if (worst.isEmpty()) {
			d.item("totem_of_undying", wx + 17, y + 17, 18);
			d.fitted(word("deadliest"), wx + 32, y + 7, 0.75F, wide - 38, Style.MUTED);
			d.fitted(word("deadliest.none"), wx + 32, y + 18, 0.9F, wide - 38, Style.GOOD);
		} else {
			EventDef event = worst.getFirst().getKey();
			d.rect(wx, y + 2, 2, 30, Style.BAD);
			d.item(event.icon(), wx + 17, y + 17, 18);
			d.fitted(word("deadliest"), wx + 32, y + 5, 0.75F, wide - 38, Style.BAD);
			d.fitted(EventsHud.name(event.id()), wx + 32, y + 13, 1, wide - 38, Style.WARM);
			d.fitted(word("deadliest.count", worst.getFirst().getValue()), wx + 32, y + 24, 0.7F, wide - 38, Style.MUTED);
		}
		y += 39;

		List<CompoundTag> players = list("players");
		panel(x, y, w, 20 + players.size() * ROW + 3);
		float names = Math.min(150, w * 0.3F), cw = (w - names - 6) / COLUMNS.size();
		for (int i = 0; i < COLUMNS.size(); i++) {
			String key = COLUMNS.get(i).equals("deaths") ? "deaths_stat" : COLUMNS.get(i);
			float cx = x + names + cw * i;
			float label = Math.min(cw - 18, d.font.width(word(key)) * 0.75F);
			d.item(ICONS.get(i), cx + cw / 2 - label / 2 - 2, y + 10, 10);
			d.fitted(word(key), cx + cw / 2 - label / 2 + 5, y + 7, 0.75F, cw - 18, Style.MUTED);
			tip("column_" + key, cx, y, cw, 19, word(key + ".desc"));
		}
		d.rect(x + 6, y + 18, w - 12, 1, Style.LINE);
		y += 20;
		for (int i = 0; i < players.size(); i++) {
			CompoundTag player = players.get(i);
			float in = enter(i), px = x + (1 - in) * 12;
			if (i % 2 == 1) d.rect(x + 3, y, w - 6, ROW, ZEBRA);
			person(player, px + 8, y + 4, 16);
			List<CompoundTag> won = list("awards").stream().filter(a -> a.getStringOr("name", "").equals(player.getStringOr("name", "?"))).toList();
			d.fitted(name(player), px + 30, y + (won.isEmpty() ? 8 : 4), 1, names - 34, Style.alpha(Style.WARM, in));
			if (!won.isEmpty()) {
				MutableComponent title = Component.translatable("lockout.award." + won.getFirst().getStringOr("id", ""));
				if (won.size() > 1) title.append(Component.literal(" +" + (won.size() - 1)).withColor(Style.MUTED));
				d.fitted(title, px + 30, y + 14, 0.75F, names - 34, Style.alpha(Style.GOLD, in));
				tip("won_" + i, x, y, names, ROW, won.stream().map(a -> (Component) Component.translatable("lockout.award." + a.getStringOr("id", "")).withColor(Style.GOLD)).toArray(Component[]::new));
			}
			for (int k = 0; k < COLUMNS.size(); k++) {
				String stat = COLUMNS.get(k);
				int value = value(player, stat);
				int most = players.stream().mapToInt(p -> value(p, stat)).max().orElse(0);
				boolean best = players.size() > 1 && value == most && value > 0;
				int color = !best ? value == 0 ? Style.MUTED : VALUE : stat.equals("deaths") ? Style.BAD : Style.GOLD;
				d.fittedCentered(number(Math.round(value * in)), x + names + cw * (k + 0.5F), y + 8, 1, cw - 4, color);
			}
			y += ROW;
		}
		return y + 3 - from;
	}

	private void tile(float x, float y, float w, String icon, Component value, Component label) {
		panel(x, y, w, 34);
		d.item(icon, x + 14, y + 17, 16);
		d.fitted(value, x + 26, y + 8, 1.15F, w - 30, Style.WARM);
		d.fitted(label, x + 26, y + 21, 0.75F, w - 30, Style.MUTED);
	}

	private static Component name(CompoundTag player) {
		return Component.literal(player.getStringOr("name", "?"));
	}

	private void person(CompoundTag player, float x, float y, int size) {
		d.face(player.getStringOr("id", ""), x, y, size);
	}

	// ---- titles

	/** One card per title: who has it, and how close the others were. */
	private float titles(float x, float from, float w) {
		List<CompoundTag> awards = list("awards"), players = list("players");
		if (awards.isEmpty()) {
			d.item("name_tag", x + w / 2, from + 28, 24);
			d.fittedCentered(word("no_titles"), x + w / 2, from + 48, 1, w - 20, Style.MUTED);
			return 60;
		}
		int lines = players.size() < 2 ? 0 : players.size() == 4 ? 4 : Math.min(3, players.size());
		float cw = (w - 5) / 2, ch = 34 + (lines == 0 ? 0 : lines * 11 + 6);
		for (int i = 0; i < awards.size(); i++) {
			CompoundTag award = awards.get(i);
			String id = award.getStringOr("id", "");
			Titles.Title title = Titles.of(id);
			if (title == null) continue;
			float in = enter(i), cx = x + (i % 2) * (cw + 5), cy = from + (i / 2) * (ch + 5) + (1 - in) * 8;
			if (cy > end || cy + ch < top) continue;
			panel(cx, cy, cw, ch);
			d.rect(cx + 2, cy, cw - 4, 1, Style.alpha(Style.GOLD, in));
			d.round(cx + 6, cy + 6, 22, 22, 2, Style.CARD);
			d.item(title.icon(), cx + 17, cy + 17, 16);
			d.fitted(Component.translatable("lockout.award." + id), cx + 34, cy + 7, 1.05F, cw - 40, Style.alpha(Style.GOLD, in));
			Component why = Component.translatable("lockout.award." + id + ".desc", number(award.getIntOr("value", 0)));
			d.fitted(why, cx + 34, cy + 20, 0.75F, cw - 40, Style.MUTED);
			if (lines == 0) continue;
			List<CompoundTag> order = new ArrayList<>(players);
			// The winner stays on top, also if somebody has the same number.
			Comparator<CompoundTag> by = Comparator.comparingInt(p -> p.getIntOr(title.stat(), 0));
			order.sort((title.fewest() ? by : by.reversed()).thenComparing(p -> !name(p).getString().equals(award.getStringOr("name", ""))));
			int most = Math.max(1, players.stream().mapToInt(p -> p.getIntOr(title.stat(), 0)).max().orElse(1));
			float names = Math.min(74, cw * 0.38F), bar = cw - names - 56;
			for (int k = 0; k < lines; k++) {
				CompoundTag player = order.get(k);
				int value = player.getIntOr(title.stat(), 0);
				float ly = cy + 34 + k * 11;
				person(player, cx + 7, ly, 8);
				d.fitted(name(player), cx + 19, ly + 1, 0.8F, names - 4, k == 0 ? Style.WARM : VALUE);
				d.rect(cx + 19 + names, ly + 3, bar, 3, TRACK);
				d.rect(cx + 19 + names, ly + 3, bar * value / most * in, 3, k == 0 ? Style.GOLD : Style.MUTED);
				d.right(number(value / title.divisor()), cx + cw - 7, ly + 1, 0.8F, k == 0 ? Style.GOLD : VALUE);
			}
			List<Component> all = new ArrayList<>();
			all.add(Component.translatable("lockout.award." + id).withColor(Style.GOLD));
			for (CompoundTag player : order) all.add(Component.empty().append(name(player)).append("  ").append(number(player.getIntOr(title.stat(), 0) / title.divisor()).copy().withColor(Style.MUTED)));
			if (players.size() > lines) tip("title_" + id, cx, cy, cw, ch, all.toArray(Component[]::new));
		}
		return (awards.size() + 1) / 2 * (ch + 5) - 5;
	}

	// ---- deaths

	private void deaths(float x, float w, float frame) {
		List<CompoundTag> deaths = list("deaths"), players = list("players");
		if (deaths.isEmpty()) {
			panel(x, top, w, end - top);
			d.item("totem_of_undying", x + w / 2, top + (end - top) / 2 - 12, 26);
			d.fittedCentered(word("nobody"), x + w / 2, top + (end - top) / 2 + 8, 1, w - 20, Style.GOOD);
			return;
		}
		float left = w * 0.36F, lx = x + left + 5, lw = w - left - 5;
		panel(x, top, left, end - top);
		d.fitted(word("ranking"), x + 8, top + 7, 0.85F, left - 16, Style.BAD);
		var worst = deadliest();
		float y = top + 21;
		if (worst.isEmpty()) d.wrapped(word("deadliest.none"), x + 8, y, 0.8F, left - 16, Style.MUTED, false);
		int most = worst.isEmpty() ? 1 : worst.getFirst().getValue();
		for (int i = 0; i < worst.size() && y + 19 <= end; i++, y += 21) {
			EventDef event = worst.get(i).getKey();
			float in = enter(i);
			d.item(event.icon(), x + 16, y + 8, 14);
			d.fitted(EventsHud.name(event.id()), x + 28, y + 1, 0.85F, left - 48, Style.WARM);
			d.right(number(worst.get(i).getValue()), x + left - 8, y + 1, 0.85F, i == 0 ? Style.BAD : VALUE);
			d.rect(x + 28, y + 12, left - 36, 3, TRACK);
			d.rect(x + 28, y + 12, (left - 36) * worst.get(i).getValue() / most * in, 3, i == 0 ? Style.BAD : Style.MUTED);
		}

		// Everybody's own deaths are one click away.
		float list = top;
		if (players.size() > 1) {
			float bw = Math.min(62, lw / (players.size() + 1));
			chip("", word("all"), lx, bw);
			for (int i = 0; i < players.size(); i++) chip(players.get(i).getStringOr("id", ""), name(players.get(i)), lx + (i + 1) * bw, bw);
			list = top + 20;
		}
		top = list;
		panel(lx, top, lw, end - top);
		List<CompoundTag> some = deaths.stream().filter(t -> only.isEmpty() || t.getStringOr("id", "").equals(only)).toList();
		clip(lx, lw);
		for (int i = 0; i < some.size(); i++) {
			CompoundTag death = some.get(i);
			float ry = top + 3 + i * 23 - shown;
			if (ry > end || ry + 23 < top) continue;
			float in = enter(i), rx = lx + (1 - in) * 10;
			if (i % 2 == 1) d.rect(lx + 3, ry, lw - 9, 23, ZEBRA);
			person(death, rx + 8, ry + 4, 14);
			d.fitted(message(death), rx + 28, ry + 4, 0.9F, lw - 42, Style.alpha(Style.WARM, in));
			String time = Style.time(death.getIntOr("time", 0));
			EventDef event = event(death);
			d.fitted(event == null ? word("no_event", time) : word("during", time, EventsHud.name(event.id()).withColor(VALUE)), rx + 28, ry + 14, 0.75F, lw - 42, Style.MUTED);
		}
		if (some.isEmpty()) d.fittedCentered(word("nobody"), lx + lw / 2, top + (end - top) / 2 - 4, 0.9F, lw - 20, Style.GOOD);
		d.g.disableScissor();
		slide(lx + lw - 4, some.size() * 23 + 6, frame);
	}

	private void chip(String id, Component label, float x, float w) {
		boolean here = only.equals(id);
		// With many players only the heads fit.
		boolean slim = w < 40;
		float over = screen.widget("chip_" + id, x, top, w - 3, 16, b -> {
			UiSounds.click();
			only = id;
			scroll = shown = since = 0;
		}, slim && !id.isEmpty() ? new Component[] {label} : new Component[0]);
		d.round(x, top, w - 3, 16, 2, Style.mix(here ? Style.CARD_HOVER : Style.PANEL, Style.CARD_HOVER, over));
		if (here) d.rect(x + 2, top + 15, w - 7, 1, Style.GOLD);
		if (id.isEmpty()) {
			d.fittedCentered(label, x + (w - 3) / 2, top + 5, 0.8F, w - 9, here ? Style.GOLD : Style.WARM);
			return;
		}
		d.face(id, slim ? x + (w - 3) / 2 - 5 : x + 4, top + 3, 10);
		if (!slim) d.fitted(label, x + 17, top + 5, 0.8F, w - 24, here ? Style.GOLD : Style.WARM);
	}

	/** The words of the game itself, in the language of whoever looks at it. */
	private static Component message(CompoundTag death) {
		Tag tag = death.get("message");
		var level = Minecraft.getInstance().level;
		if (tag != null && level != null) {
			var read = ComponentSerialization.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), tag).result();
			if (read.isPresent()) return read.get();
		}
		String id = death.getStringOr("id", "");
		return word("unknown", list("players").stream().filter(p -> p.getStringOr("id", "").equals(id)).findFirst().map(RunReport::name).orElse(Component.literal("?")));
	}
}
