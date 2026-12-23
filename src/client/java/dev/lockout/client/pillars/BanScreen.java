package dev.lockout.client.pillars;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.core.Settings;
import dev.lockout.pillars.Happenings;
import dev.lockout.pillars.ItemPool;
import dev.lockout.pillars.Skills;
import dev.lockout.pillars.Toy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Cross out single items, own items, abilities and events of Lucky Pillars. */
public final class BanScreen extends BaseScreen {
	/** @param skill name of the drawing when there is no item to show */
	private record Entry(String id, ItemStack icon, String skill, Component name, Component text) {
	}

	private static final float CELL = 23;
	private static String section = "custom";
	private final Map<String, List<Entry>> sections = new LinkedHashMap<>();
	private Set<String> banned = Set.of();
	private EditBox search;
	private String wanted = "";
	private float scroll;

	public BanScreen() {
		super(Component.translatable("lockout.group.pillars_bans"));
		sections.put("custom", Toy.ALL.stream().map(t -> new Entry("lockout:" + t.id(), t.stack(), "", Component.translatable("item.lockout." + t.id()).withColor(PillarsHud.color(t.tier())), Component.translatable("item.lockout." + t.id() + ".hint"))).toList());
		sections.put("skills", Skills.ALL.stream().map(s -> new Entry("skill:" + s.id(), ItemStack.EMPTY, s.id(), Component.translatable("lockout.skill." + s.id()), Component.translatable("lockout.skill." + s.id() + ".desc"))).toList());
		sections.put("events", Happenings.ALL.stream().map(e -> new Entry("event:" + e.id(), Panel.stack(e.icon()), "", Component.translatable("lockout.pillars.event." + e.id()), Component.translatable("lockout.pillars.event." + e.id() + ".desc"))).toList());
		for (String kind : Settings.PILLAR_KINDS) sections.put(kind, new ArrayList<>());
		for (ItemPool.Entry e : ItemPool.all()) {
			ItemStack stack = new ItemStack(e.item());
			sections.computeIfAbsent(e.kind(), k -> new ArrayList<>()).add(new Entry(e.id(), stack, "", stack.getHoverName(), Component.translatable("lockout.setting.plk_" + e.kind())));
		}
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
		});
		addRenderableWidget(search);
	}

	private static Component name(String section) {
		return switch (section) {
			case "custom" -> Component.translatable("lockout.setting.pl_custom");
			case "skills" -> Component.translatable("lockout.setting.pl_abilities");
			case "events" -> Component.translatable("lockout.setting.pl_events");
			default -> Component.translatable("lockout.setting.plk_" + section);
		};
	}

	@Override
	protected void draw() {
		banned = new HashSet<>(ClientMatch.raw.getListOrEmpty("banned").stream().map(t -> t.asString().orElse("")).toList());
		float w = Math.min(500, width - 16), x = (width - w) / 2, top = 10, bottom = height - 10;
		float rail = Math.min(112, w * 0.27F);
		d.rect(x, top, w, bottom - top, Style.INK);
		d.rect(x, top, rail, bottom - top, Style.PANEL);
		d.rect(x, top, w, 1.5F, Style.GOLD);
		d.fittedCentered(title, x + rail / 2, top + 9, 1.1F, rail - 10, Style.GOLD);
		float y = top + 25, h = Math.min(17, (bottom - y - 6) / sections.size());
		for (var s : sections.entrySet()) {
			String id = s.getKey();
			boolean on = id.equals(section) && wanted.isBlank();
			long off = s.getValue().stream().filter(e -> banned.contains(e.id)).count();
			float over = widget("section_" + id, x + 3, y, rail - 6, h - 1, b -> {
				UiSounds.click();
				section = id;
				search.setValue("");
				scroll = 0;
			});
			d.rect(x + 3, y, rail - 6, h - 1, Style.mix(on ? 0xFF3B3219 : Style.PANEL, Style.CARD_HOVER, on ? 0 : over));
			d.fitted(name(id), x + 8, y + h / 2 - 4, 0.8F, rail - 34, on ? Style.GOLD : Style.WARM);
			if (off > 0) d.right(Component.literal("−" + off), x + rail - 7, y + h / 2 - 4, 0.8F, Style.BAD);
			y += h;
		}
		float cx = x + rail + 8, cw = w - rail - 16;
		search.setPosition((int) (x + w - 98), (int) top + 7);
		d.fitted(Component.translatable(ClientMatch.host ? "lockout.pillars.bans.hint" : "lockout.wall.host_hint"), cx, top + 11, 0.8F, cw - 100, Style.MUTED);
		String text = wanted.strip().toLowerCase(Locale.ROOT);
		List<Entry> shown = text.isEmpty() ? sections.get(section) : sections.values().stream().flatMap(List::stream).filter(e -> e.name.getString().toLowerCase(Locale.ROOT).contains(text)).toList();
		grid(shown, cx, top + 28, cw, bottom - 28);
		if (!ClientMatch.host) return;
		float bw = Math.min(100, cw / 3 - 4);
		if (shown.size() <= 60) {
			button("all_on", Component.translatable("lockout.pillars.bans.on"), cx, bottom - 23, bw, 17, Style.GOOD, () -> all(shown, false));
			button("all_off", Component.translatable("lockout.pillars.bans.off"), cx + bw + 4, bottom - 23, bw, 17, Style.BAD, () -> all(shown, true));
		}
		if (!banned.isEmpty()) button("reset", Component.translatable("lockout.pillars.bans.reset"), cx + cw - bw, bottom - 23, bw, 17, Style.GOLD, () -> ClientMatch.send("ban", "*", 0));
	}

	private void all(List<Entry> shown, boolean ban) {
		for (Entry e : shown) if (banned.contains(e.id) != ban) ClientMatch.send("ban", e.id, ban ? 1 : 0);
	}

	private void grid(List<Entry> shown, float x, float y, float w, float bottom) {
		int columns = Math.max(1, (int) ((w - 4) / CELL));
		float high = (shown.size() + columns - 1) / columns * CELL, view = bottom - y;
		scroll = Math.clamp(scroll, 0, Math.max(0, high - view));
		if (shown.isEmpty()) d.centered(Component.translatable("lockout.codex.nothing"), x + w / 2, y + 30, 0.9F, Style.MUTED);
		d.g.enableScissor((int) x, (int) y, (int) (x + w), (int) bottom);
		boolean inside = d.g.mouseY() >= y && d.g.mouseY() < bottom;
		for (int i = 0; i < shown.size(); i++) {
			Entry e = shown.get(i);
			float ex = x + i % columns * CELL, ey = y + i / columns * CELL - scroll;
			if (ey > bottom || ey < y - CELL) continue;
			boolean off = banned.contains(e.id);
			float over = !inside ? 0 : widget("ban_" + e.id, ex, ey, CELL - 2, CELL - 2, b -> {
				if (!ClientMatch.host) return;
				UiSounds.click();
				ClientMatch.send("ban", e.id, off ? 0 : 1);
			}, e.name, e.text.copy().withColor(Style.MUTED), Component.translatable(off ? "lockout.pillars.bans.is_off" : "lockout.pillars.bans.is_on").withColor(off ? Style.BAD : Style.GOOD));
			d.card(ex, ey, CELL - 2, CELL - 2, over, off ? Style.BAD : Style.GOLD, 1);
			float mx = ex + CELL / 2 - 1, my = ey + CELL / 2 - 1;
			if (e.skill.isEmpty()) d.item(e.icon, mx, my, 15 + 3 * over);
			else PillarsHud.icon(d, e.skill, mx, my, 17 + 3 * over, -1);
			if (off) {
				d.rect(ex + 1, ey + 1, CELL - 4, CELL - 4, 0xA0101114);
				d.centeredShadowed(Component.literal("✕"), mx + 0.5F, my - 5, 1.2F, Style.BAD);
			}
		}
		d.g.disableScissor();
		if (high > view) d.rect(x + w - 2, y + scroll / high * view, 2, view * view / high, Style.MUTED);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * CELL * 1.5F;
		return true;
	}

	@Override
	public void tick() {
		if (ClientMatch.state != GameState.LOBBY) onClose();
	}
}
