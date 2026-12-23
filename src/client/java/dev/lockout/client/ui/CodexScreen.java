package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.pillars.PillarsHud;
import dev.lockout.pillars.Happenings;
import dev.lockout.pillars.Quests;
import dev.lockout.pillars.Skills;
import dev.lockout.pillars.Toy;
import dev.lockout.client.events.EventsHud;
import dev.lockout.client.hud.ForceHud;
import dev.lockout.client.hud.MarketHud;
import dev.lockout.core.HandicapDef;
import dev.lockout.core.MarketDef;
import dev.lockout.core.ObjectiveDef;
import dev.lockout.core.RewardDef;
import dev.lockout.core.Settings;
import dev.lockout.events.Catalog;
import dev.lockout.events.EventDef;
import dev.lockout.game.ObjectiveText;
import dev.lockout.swap.SwapMode;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** Reference book of the lobby: every quest, reward, handicap, event and offer, sorted by mode. */
public final class CodexScreen extends BaseScreen {
	private static final String[] MODES = {"lockout", "events", "swap", "market", "force", "pillars"};
	private static final Map<String, String> ICONS = Map.of("lockout", "gold_block", "events", "nether_star", "swap", "ender_pearl", "market", "emerald", "force", "target", "pillars", "lockout:lucky_block");
	private static final Map<String, List<String>> PAGES = Map.of(
			"lockout", List.of("quests", "rewards", "handicaps"),
			"events", List.of("events"),
			"swap", List.of("abilities"),
			"market", List.of("shop", "economy"),
			"force", List.of("force"),
			"pillars", List.of("pillar_items", "pillar_skills", "pillar_events"));
	private static final float ROW = 20;

	/** One thing to look up. Text that needs work is only made once the entry is opened. */
	private record Entry(String id, ItemStack icon, String group, Component name, int color, Supplier<List<Line>> lines, List<ItemStack> items, int stars) {
	}

	private record Line(Component text, int color) {
	}

	private record Group(String id, String icon, Component name, int color) {
	}

	private record Page(List<Group> groups, List<Entry> entries) {
	}

	private static String mode;
	private static final Map<String, String> PAGE = new HashMap<>();
	private static final Map<String, String> GROUP = new HashMap<>();
	private final Map<String, Page> built = new HashMap<>();
	private EditBox search;
	private String wanted = "";
	private String chosen = "";
	private float scroll;
	private float shownScroll;
	private float listTop;
	private float bottom;

	public CodexScreen() {
		super(Component.translatable("lockout.codex.title"));
		String now = ClientMatch.isLockout() ? "lockout" : ClientMatch.settings.get("mode");
		mode = PAGES.containsKey(now) ? now : "lockout";
	}

	public static boolean allowed() {
		return ClientMatch.host || ClientMatch.codexOpen;
	}

	@Override
	public void tick() {
		super.tick();
		if (!allowed()) onClose();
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

	@Override
	protected void draw() {
		float w = Math.min(520, width - 16);
		float x = (width - w) / 2;
		float top = 12;
		bottom = height - 12;
		float rail = Math.min(96, w * 0.21F);
		float side = Math.min(160, w * 0.33F);
		d.rect(x, top, w, bottom - top, Style.INK);
		d.rect(x, top, w, 1.5F, Style.GOLD);
		rail(x, top, rail);

		float cx = x + rail + 8;
		float cw = w - rail - 16;
		List<String> pages = PAGES.get(mode);
		String page = PAGE.getOrDefault(mode, pages.getFirst());
		float field = Math.min(100, side * 0.75F);
		float tx = cx - 6;
		float full = 0;
		for (String id : pages) full += font.width(Component.translatable("lockout.codex." + id)) + 14;
		float fit = Math.min(1, (cw - field - 2) / full);
		for (String id : pages) {
			Component label = Component.translatable("lockout.codex." + id);
			float tw = (font.width(label) + 14) * fit;
			boolean on = id.equals(page);
			float over = widget("page_" + id, tx, top + 8, tw, 17, b -> {
				UiSounds.click();
				PAGE.put(mode, id);
				scroll = 0;
			});
			d.text(label, tx + 7 * fit, top + 12 + (1 - fit) * 4, fit, on ? Style.GOLD : Style.mix(Style.MUTED, Style.WARM, over));
			d.rect(tx + 7 * fit, top + 23, (tw - 14 * fit) * (on ? 1 : over), 1.2F, on ? Style.GOLD : Style.MUTED);
			tx += tw;
		}
		search.setPosition((int) (x + w - 8 - field), (int) top + 8);
		search.setWidth((int) field);

		Page content = built.computeIfAbsent(page, CodexScreen::build);
		String group = GROUP.getOrDefault(page, "");
		listTop = top + 32;
		if (content.groups.size() > 1) {
			chips(page, content, group, cx, listTop, cw);
			listTop += 21;
		}
		String text = wanted.strip().toLowerCase(Locale.ROOT);
		List<Entry> entries = content.entries.stream().filter(e -> text.isEmpty() ? group.isEmpty() || e.group.equals(group) : e.name.getString().toLowerCase(Locale.ROOT).contains(text)).toList();
		list(entries, content, cx, cw - side - 8);
		Entry open = entries.stream().filter(e -> e.id.equals(chosen)).findFirst().orElse(entries.isEmpty() ? null : entries.getFirst());
		float dx = cx + cw - side;
		d.rect(dx, listTop, side, bottom - 8 - listTop, Style.CARD);
		if (open != null) detail(open, content, dx, listTop, side);
	}

	private void rail(float x, float top, float w) {
		d.rect(x, top + 1.5F, w, bottom - top - 1.5F, Style.PANEL);
		d.fittedCentered(title, x + w / 2, top + 11, 1.1F, w - 12, Style.GOLD);
		float y = top + 32;
		float h = Math.min(26, (bottom - y - 8) / MODES.length - 3);
		for (String id : MODES) {
			boolean on = id.equals(mode);
			float over = widget("mode_" + id, x + 4, y, w - 8, h, b -> {
				UiSounds.click();
				mode = id;
				scroll = 0;
				chosen = "";
			});
			d.rect(x + 4, y, w - 8, h, Style.mix(on ? 0xFF3B3219 : Style.INK, Style.CARD_HOVER, on ? 0 : over));
			d.rect(x + 4, y, 2, h, on ? Style.GOLD : Style.alpha(Style.MUTED, over));
			d.item(ICONS.get(id), x + 17, y + h / 2, 14 + 2 * over);
			Component name = id.equals("lockout") ? Component.literal("LOCKOUT") : Component.translatable("lockout.mode." + id);
			d.fitted(name, x + 28, y + h / 2 - 4, 0.95F, w - 36, on ? Style.GOLD : Style.WARM);
			y += h + 3;
		}
	}

	private void chips(String page, Page content, String group, float x, float y, float w) {
		int count = content.groups.size() + 1;
		float cw = Math.min(26, w / count);
		for (int i = 0; i < count; i++) {
			Group g = i == 0 ? null : content.groups.get(i - 1);
			String id = g == null ? "" : g.id;
			boolean on = id.equals(group) && wanted.isBlank();
			long size = g == null ? content.entries.size() : content.entries.stream().filter(e -> e.group.equals(id)).count();
			Component name = g == null ? Component.translatable("lockout.codex.all") : g.name;
			float over = widget("group_" + page + id, x + i * cw, y, cw - 2, 17, b -> {
				UiSounds.click();
				GROUP.put(page, id);
				search.setValue("");
				scroll = 0;
			}, name.copy().withColor(g == null ? Style.GOLD : g.color), Component.translatable("lockout.codex.count", size).withColor(Style.MUTED));
			d.card(x + i * cw, y, cw - 2, 17, on ? 1 : over, g == null ? Style.GOLD : g.color, 1);
			if (on) d.rect(x + i * cw, y + 15.5F, cw - 2, 1.5F, g == null ? Style.GOLD : g.color);
			if (g == null) d.fittedCentered(name, x + cw / 2 - 1, y + 4.5F, 0.8F, cw - 6, on ? Style.GOLD : Style.WARM);
			else d.item(g.icon, x + i * cw + cw / 2 - 1, y + 8.5F, 12 + 2 * over);
		}
	}

	private void list(List<Entry> entries, Page content, float x, float w) {
		float end = bottom - 8;
		float view = end - listTop;
		int columns = Math.max(1, (int) (w / 125));
		float cw = (w - 5) / columns;
		float high = (entries.size() + columns - 1) / columns * ROW;
		scroll = Math.clamp(scroll, 0, Math.max(0, high - view));
		shownScroll += (scroll - shownScroll) * 0.35F;
		if (Math.abs(scroll - shownScroll) < 0.3F) shownScroll = scroll;
		if (entries.isEmpty()) d.fittedCentered(Component.translatable("lockout.codex.nothing"), x + w / 2, listTop + view / 2 - 4, 0.9F, w - 10, Style.MUTED);
		d.g.enableScissor((int) x, (int) listTop, (int) (x + w), (int) end);
		boolean inside = d.g.mouseY() >= listTop && d.g.mouseY() < end;
		for (int i = 0; i < entries.size(); i++) {
			Entry entry = entries.get(i);
			float ex = x + i % columns * cw;
			float ey = listTop + i / columns * ROW - shownScroll;
			if (ey > end || ey < listTop - ROW) continue;
			boolean on = entry.id.equals(chosen) || chosen.isEmpty() && i == 0;
			float over = !inside ? 0 : widget("entry_" + entry.id, ex, ey, cw - 2, ROW - 2, b -> {
				UiSounds.click();
				chosen = entry.id;
			});
			d.rect(ex, ey, cw - 2, ROW - 2, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, over));
			d.rect(ex, ey, 1.5F, ROW - 2, entry.color);
			picture(entry, ex + 12, ey + ROW / 2 - 1, 13 + 2 * over);
			d.fitted(entry.name, ex + 23, ey + 5.5F, 0.85F, cw - 29, on ? Style.GOLD : Style.WARM);
		}
		d.g.disableScissor();
		if (high > view) {
			d.rect(x + w - 2, listTop, 2, view, 0x60000000);
			d.rect(x + w - 2, listTop + shownScroll / high * view, 2, view * view / high, Style.MUTED);
		}
	}

	/** Abilities of Lucky Pillars have a drawing instead of an item. */
	private void picture(Entry entry, float x, float y, float size) {
		if (entry.icon.isEmpty()) PillarsHud.icon(d, entry.id, x, y, size, -1);
		else d.item(entry.icon, x, y, size);
	}

	private void detail(Entry entry, Page content, float x, float y, float w) {
		d.rect(x, y, w, 1.5F, entry.color);
		picture(entry, x + w / 2, y + 26, 32);
		float ty = y + 48;
		ty += d.wrapped(entry.name, x + w / 2, ty, 1, w - 14, Style.WARM, true) + 2;
		Component group = content.groups.stream().filter(g -> g.id.equals(entry.group)).findFirst().map(Group::name).orElse(null);
		if (group != null) {
			d.fittedCentered(group, x + w / 2, ty, 0.8F, w - 14, entry.color);
			ty += 11;
		}
		if (entry.stars > 0) {
			d.centered(Component.literal("★".repeat(Math.min(5, entry.stars))), x + w / 2, ty, 0.8F, 0xFFE0A93A);
			ty += 11;
		}
		ty += 4;
		for (Line line : entry.lines.get()) ty += d.wrapped(line.text, x + 8, ty, 0.8F, w - 16, line.color, false) + 4;
		for (int i = 0; i < entry.items.size(); i++) {
			ItemStack stack = entry.items.get(i);
			int columns = Math.max(1, (int) ((w - 12) / 20));
			float ix = x + 16 + i % columns * 20;
			float iy = ty + 9 + i / columns * 20;
			if (iy > bottom - 16) break;
			widget("item_" + i, ix - 9, iy - 9, 18, 18, b -> {
			}, stack.getHoverName());
			d.rect(ix - 9, iy - 9, 18, 18, Style.INK);
			d.item(stack, ix, iy, 14);
			if (stack.getCount() > 1) d.right(Component.literal(Integer.toString(stack.getCount())), ix + 8, iy + 2, 0.7F, 0xFFFFFFFF);
		}
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * ROW * 1.5F;
		return true;
	}

	// ------------------------------------------------------------------ content

	private static Line plain(String key, Object... args) {
		return new Line(Component.translatable(key, args), 0xFFD2CFC6);
	}

	private static Line small(String key, Object... args) {
		return new Line(Component.translatable(key, args), Style.MUTED);
	}

	private static Page build(String page) {
		var data = Lockout.data();
		return switch (page) {
			case "rewards" -> rewards(data.rewards.values().stream().filter(r -> !r.pool().equals("swap")).toList(), false);
			case "abilities" -> rewards(data.rewards.values().stream().filter(r -> r.pool().equals("swap") || SwapMode.SHARED.contains(r.id())).toList(), true);
			case "handicaps" -> new Page(List.of(), data.handicaps.values().stream().map(CodexScreen::handicap).toList());
			case "events" -> events();
			case "shop" -> shop(data.shop.values());
			case "economy" -> new Page(List.of(), data.economy.values().stream().map(CodexScreen::economy).toList());
			case "force" -> force(data.force.values());
			case "pillar_items" -> pillarItems();
			case "pillar_skills" -> new Page(List.of(), Skills.ALL.stream().map(s -> new Entry(s.id(), ItemStack.EMPTY, "", Component.translatable("lockout.skill." + s.id()), Style.GOLD, () -> List.of(
					plain("lockout.skill." + s.id() + ".desc"), small("lockout.pillars.cooldown", s.cooldown())), List.of(), 0)).toList());
			case "pillar_events" -> pillarEvents();
			default -> quests(data.objectives.values());
		};
	}

	private static Page quests(Collection<ObjectiveDef> all) {
		List<Group> groups = Settings.group("objectives").stream()
				.map(def -> new Group(def.id().substring(4), def.icon(), Component.translatable("lockout.setting." + def.id()), Style.GOLD)).toList();
		List<Entry> entries = new ArrayList<>();
		for (Group group : groups) {
			all.stream().filter(o -> o.category().equals(group.id)).sorted(Comparator.comparingInt(ObjectiveDef::difficulty))
					.forEach(o -> entries.add(quest(o, Style.GOLD, "lockout.setting.cat_" + o.category() + ".desc")));
		}
		return new Page(groups, entries);
	}

	private static Page force(Collection<ObjectiveDef> all) {
		Map<String, String> icons = new LinkedHashMap<>();
		all.forEach(o -> icons.putIfAbsent(o.category(), o.icon()));
		List<Group> groups = icons.entrySet().stream().map(e -> new Group(e.getKey(), e.getValue(), Component.translatable("lockout.force.kind." + e.getKey()), ForceHud.color(e.getKey()))).toList();
		return new Page(groups, all.stream().map(o -> quest(o, ForceHud.color(o.category()), null)).toList());
	}

	private static Entry quest(ObjectiveDef task, int color, String about) {
		return new Entry(task.id(), Panel.stack(task.icon()), task.category(), ObjectiveText.title(task), color, () -> {
			List<Line> lines = new ArrayList<>();
			Component detail = ObjectiveText.detail(task);
			if (detail != null) lines.add(new Line(detail, 0xFFD2CFC6));
			else if (about != null) lines.add(plain(about));
			lines.add(small("lockout.codex.minutes", Texts.number(Math.max(1, Math.round(task.minutes())))));
			if (!task.requires().isEmpty()) {
				var text = Component.translatable("lockout.board.requires");
				for (String need : task.requires()) text.append(" ").append(Component.translatable("lockout.setting." + need));
				lines.add(new Line(text, Style.MUTED));
			}
			return lines;
		}, List.of(), task.difficulty());
	}

	private static Page rewards(List<RewardDef> all, boolean swap) {
		Map<String, String> icons = new LinkedHashMap<>();
		if (!swap) for (String kind : List.of("ability", "kit", "item", "strategic")) all.stream().filter(r -> r.kind().equals(kind)).findFirst().ifPresent(r -> icons.put(kind, r.icon()));
		List<Group> groups = icons.entrySet().stream().map(e -> new Group(e.getKey(), e.getValue(), Component.translatable("lockout.kind." + e.getKey()), Style.GOLD)).toList();
		List<String> order = List.copyOf(icons.keySet());
		return new Page(groups, all.stream().sorted(Comparator.comparingInt((RewardDef r) -> order.indexOf(r.kind())).thenComparingInt(RewardDef::rarityLevel)).map(r -> new Entry(r.id(), Panel.stack(r.icon()), r.kind(),
				Texts.reward(r.id()), Texts.rarityColor(r.rarity()), () -> {
			List<Line> lines = new ArrayList<>();
			lines.add(new Line(Component.translatable("lockout.rarity." + r.rarity()), Texts.rarityColor(r.rarity())));
			lines.add(plain("reward.lockout." + r.id() + ".desc"));
			if (r.isAbility() || r.active()) {
				String kind = !r.active() ? "passive" : r.uses() > 0 ? "uses" : r.cooldown() > 1 ? "cooldown" : "active";
				lines.add(small("lockout.swap.kind." + kind, r.uses() > 0 ? r.uses() : r.cooldown()));
			}
			return lines;
		}, contents(r), 0)).toList());
	}

	private static Page pillarItems() {
		List<Group> groups = new ArrayList<>();
		for (Toy.Tier tier : Toy.Tier.values()) groups.add(new Group(tier.name(), List.of("copper_ingot", "diamond", "nether_star").get(tier.ordinal()), Component.translatable("lockout.pillars.tier." + tier.ordinal()), PillarsHud.color(tier)));
		return new Page(groups, Toy.ALL.stream().sorted(Comparator.comparing(Toy::tier)).map(t -> new Entry(t.id(), t.stack(), t.tier().name(), Component.translatable("item.lockout." + t.id()), PillarsHud.color(t.tier()), () -> {
			List<Line> lines = new ArrayList<>();
			lines.add(plain("item.lockout." + t.id() + ".hint"));
			if (t.charges() > 1) lines.add(small("lockout.pillars.uses", t.charges()));
			return lines;
		}, List.of(), 0)).toList());
	}

	private static Page pillarEvents() {
		List<Entry> entries = new ArrayList<>();
		for (var e : Happenings.ALL) entries.add(new Entry(e.id(), Panel.stack(e.icon()), "event", Component.translatable("lockout.pillars.event." + e.id()), PillarsHud.EVENT, () -> List.of(plain("lockout.pillars.event." + e.id() + ".desc")), List.of(), 0));
		for (String q : Quests.KINDS) entries.add(new Entry(q, Panel.stack(PillarsHud.questIcon(q)), "quest", Component.translatable("lockout.pillars.quest." + q), PillarsHud.QUEST,
				() -> List.of(plain("lockout.pillars.quest." + q + ".desc", Component.translatable("lockout.pillars.something"))), List.of(), 0));
		return new Page(List.of(new Group("event", "firework_rocket", Component.translatable("lockout.setting.pl_events"), PillarsHud.EVENT), new Group("quest", "vault", Component.translatable("lockout.setting.pl_quests"), PillarsHud.QUEST)), entries);
	}

	private static List<ItemStack> contents(RewardDef reward) {
		return reward.items().stream().map(i -> Panel.stack(i.get("id").getAsString()).copyWithCount(i.has("count") ? i.get("count").getAsInt() : 1)).toList();
	}

	private static Entry handicap(HandicapDef def) {
		return new Entry(def.id(), Panel.stack(def.icon()), "", Texts.handicap(def.id()), Style.BAD, () -> List.of(
				plain("handicap.lockout." + def.id() + ".desc"),
				small("lockout.codex.bid", Texts.amount(def.id(), def.steps().getFirst()), Texts.amount(def.id(), def.steps().getLast())),
				small("lockout.codex.cap", Texts.amount(def.id(), def.cap()))), List.of(), 0);
	}

	private static Page events() {
		Map<String, String> icons = new LinkedHashMap<>();
		Catalog.ALL.values().forEach(e -> icons.putIfAbsent(e.category(), e.icon()));
		List<Group> groups = icons.entrySet().stream().map(e -> new Group(e.getKey(), e.getValue(), Component.translatable("lockout.codex.event." + e.getKey()), EventsHud.color(e.getKey()))).toList();
		return new Page(groups, Catalog.ALL.values().stream().map(CodexScreen::event).toList());
	}

	private static Entry event(EventDef def) {
		return new Entry(def.id(), Panel.stack(def.icon()), def.category(), EventsHud.name(def.id()), EventsHud.color(def.category()), () -> {
			List<Line> lines = new ArrayList<>();
			lines.add(plain("event.lockout." + def.id() + ".desc"));
			if (def.seconds() > 0) lines.add(small("lockout.codex.lasts", Style.time(def.seconds() * 20)));
			return lines;
		}, List.of(), 0);
	}

	private static Page shop(Collection<MarketDef.Offer> all) {
		Map<String, String> icons = new LinkedHashMap<>();
		for (String kind : List.of("special", "service", "goods", "book")) all.stream().filter(o -> o.kind().equals(kind)).findFirst().ifPresent(o -> icons.put(kind, o.icon()));
		List<Group> groups = icons.entrySet().stream().map(e -> new Group(e.getKey(), e.getValue(), Component.translatable("lockout.market.kind." + e.getKey()), Style.GOLD)).toList();
		return new Page(groups, all.stream().map(o -> new Entry(o.id(), Panel.stack(o.icon()), o.kind(), MarketScreen.name(o), Style.GOLD, () -> {
			List<Line> lines = new ArrayList<>();
			if (o.kind().equals("special") || o.kind().equals("service")) lines.add(plain("shop.lockout." + o.id() + ".desc"));
			lines.add(new Line(Component.translatable("lockout.codex.price", MarketHud.coins(o.price())), Style.GOLD));
			if (o.count() > 1) lines.add(small("lockout.codex.amount", o.count()));
			return lines;
		}, List.of(), 0)).toList());
	}

	private static Entry economy(MarketDef.Economy def) {
		return new Entry(def.id(), Panel.stack(def.icon()), "", MarketHud.eventName(def.id()), 0xFF5CD07A, () -> List.of(
				plain("economy.lockout." + def.id() + ".desc"),
				small("lockout.codex.lasts", Style.time(def.seconds() * 20))), List.of(), 0);
	}
}
