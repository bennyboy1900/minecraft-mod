package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventsHud;
import dev.lockout.events.Ages;
import dev.lockout.events.Catalog;
import dev.lockout.events.EventDef;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lines up random events in secret: all events on the left, what comes next on the right. */
public final class QueueScreen extends BaseScreen {
	private static final List<String> SORTS = List.of("newest", "kind", "name");
	private static final float ROW = 20;
	private static final float FOOT = 34;

	private static String sort = "newest";
	private static String kind = "";
	private List<String> queue = List.of();
	private List<String> waiting = List.of();
	private final Map<String, String> kinds = new LinkedHashMap<>();
	private EditBox search;
	private String wanted = "";
	private EventDef pointed;
	private float scroll;
	private float shownScroll;
	private float queueScroll;
	private float queueLeft;
	private int ticks;

	private QueueScreen() {
		super(Component.translatable("lockout.queue.title"));
		Catalog.ALL.values().forEach(e -> kinds.putIfAbsent(e.category(), e.icon()));
	}

	public static void accept(CompoundTag tag) {
		Minecraft client = Minecraft.getInstance();
		QueueScreen screen = client.gui.screen() instanceof QueueScreen now ? now : null;
		if (screen == null) {
			// An answer that comes after closing must not open the menu again.
			if (!tag.getBooleanOr("open", false)) return;
			screen = new QueueScreen();
			client.gui.setScreen(screen);
		}
		screen.queue = known(tag.getListOrEmpty("ids"));
		screen.waiting = known(tag.getListOrEmpty("waiting"));
	}

	private static List<String> known(ListTag list) {
		return list.stream().map(Tag::asString).flatMap(java.util.Optional::stream).filter(Catalog.ALL::containsKey).toList();
	}

	@Override
	public void tick() {
		super.tick();
		if (!ClientMatch.host) onClose();
		else if (++ticks % 10 == 0) ClientMatch.send("queue_look", "", 0);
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
		float w = Math.min(540, width - 16);
		float x = (width - w) / 2;
		float top = 12;
		float bottom = height - 12;
		float side = Math.min(170, w * 0.35F);
		float left = w - side - 24;
		pointed = null;
		d.rect(x, top, w, bottom - top, Style.INK);
		d.rect(x, top, w, 1.5F, Style.GOLD);

		float field = Math.min(110, left * 0.36F);
		d.fitted(title, x + 8, top + 11, 1.1F, left - field - 8, Style.GOLD);
		search.setPosition((int) (x + 8 + left - field), (int) top + 8);
		search.setWidth((int) field);
		sorts(x + 8, top + 31, left);
		kinds(x + 8, top + 48, left);
		float listTop = top + 70;
		float listEnd = bottom - 8 - FOOT;
		list(x + 8, listTop, left, listEnd);

		queueLeft = x + w - side - 8;
		queue(queueLeft, top + 8, side, listEnd);
		foot(x + 8, listEnd + 5, w - 16, FOOT - 5);
	}

	private void sorts(float x, float y, float w) {
		float full = 0;
		for (String id : SORTS) full += font.width(Component.translatable("lockout.queue.sort." + id)) + 14;
		float fit = Math.min(1, w / full);
		for (String id : SORTS) {
			Component label = Component.translatable("lockout.queue.sort." + id);
			float tw = (font.width(label) + 14) * fit;
			boolean on = id.equals(sort);
			float over = widget("sort_" + id, x, y, tw - 3, 14, b -> {
				UiSounds.click();
				sort = id;
				scroll = 0;
			});
			d.rect(x, y, tw - 3, 14, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, over));
			d.fittedCentered(label, x + (tw - 3) / 2, y + 3.5F, 0.9F, tw - 8, on ? Style.GOLD : Style.mix(Style.MUTED, Style.WARM, over));
			x += tw;
		}
	}

	private void kinds(float x, float y, float w) {
		List<String> all = new ArrayList<>(List.of(""));
		all.addAll(kinds.keySet());
		float cw = Math.min(26, w / all.size());
		for (String id : all) {
			boolean on = id.equals(kind);
			int color = id.isEmpty() ? Style.GOLD : EventsHud.color(id);
			Component name = Component.translatable(id.isEmpty() ? "lockout.codex.all" : "lockout.codex.event." + id);
			float over = widget("kind_" + id, x, y, cw - 2, 17, b -> {
				UiSounds.click();
				kind = id;
				scroll = 0;
			}, name.copy().withColor(color));
			d.card(x, y, cw - 2, 17, on ? 1 : over, color, 1);
			if (on) d.rect(x, y + 15.5F, cw - 2, 1.5F, color);
			if (id.isEmpty()) d.fittedCentered(name, x + cw / 2 - 1, y + 4.5F, 0.8F, cw - 6, on ? Style.GOLD : Style.WARM);
			else d.item(kinds.get(id), x + cw / 2 - 1, y + 8.5F, 12 + 2 * over);
			x += cw;
		}
	}

	private List<EventDef> shown() {
		String text = wanted.strip().toLowerCase(Locale.ROOT);
		var events = Catalog.ALL.values().stream().filter(e -> (kind.isEmpty() || e.category().equals(kind)) && name(e).toLowerCase(Locale.ROOT).contains(text));
		return switch (sort) {
			case "newest" -> events.sorted(Ages.newest()).toList();
			case "name" -> events.sorted(Comparator.comparing(QueueScreen::name, java.text.Collator.getInstance(Locale.GERMAN))).toList();
			default -> events.sorted(Comparator.comparingInt(e -> List.copyOf(kinds.keySet()).indexOf(e.category()))).toList();
		};
	}

	private static String name(EventDef event) {
		return EventsHud.name(event.id()).getString();
	}

	private void list(float x, float y, float w, float end) {
		List<EventDef> events = shown();
		float view = end - y;
		int columns = Math.max(1, (int) (w / 130));
		float cw = (w - 5) / columns;
		float high = (events.size() + columns - 1) / columns * ROW;
		scroll = Math.clamp(scroll, 0, Math.max(0, high - view));
		shownScroll += (scroll - shownScroll) * 0.35F;
		if (Math.abs(scroll - shownScroll) < 0.3F) shownScroll = scroll;
		if (events.isEmpty()) d.fittedCentered(Component.translatable("lockout.codex.nothing"), x + w / 2, y + view / 2 - 4, 0.9F, w - 10, Style.MUTED);
		boolean inside = d.g.mouseY() >= y && d.g.mouseY() < end;
		d.g.enableScissor((int) x, (int) y, (int) (x + w), (int) end);
		for (int i = 0; i < events.size(); i++) {
			EventDef event = events.get(i);
			float ex = x + i % columns * cw;
			float ey = y + i / columns * ROW - shownScroll;
			if (ey > end || ey < y - ROW) continue;
			int place = queue.indexOf(event.id()) + 1;
			float over = !inside ? 0 : widget("event_" + event.id(), ex, ey, cw - 2, ROW - 2, b -> toggle(event.id()));
			if (inside && hovering(ex, ey, cw - 2, ROW - 2)) pointed = event;
			d.rect(ex, ey, cw - 2, ROW - 2, place > 0 ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, over));
			d.rect(ex, ey, 1.5F, ROW - 2, EventsHud.color(event.category()));
			d.item(event.icon(), ex + 12, ey + ROW / 2 - 1, 13 + 2 * over);
			float room = cw - 29;
			if (place > 0) {
				d.rect(ex + cw - 17, ey + 3, 12, 12, Style.GOLD);
				d.fittedCentered(Component.literal(Integer.toString(place)), ex + cw - 11, ey + 5.5F, 0.85F, 11, Style.INK);
				room -= 14;
			} else if (Ages.fresh(event)) {
				Component tag = Component.translatable("lockout.queue.new");
				float tw = font.width(tag) * 0.65F;
				d.text(tag, ex + cw - 6 - tw, ey + 6.5F, 0.65F, Style.GOOD);
				room -= tw + 4;
			}
			d.fitted(EventsHud.name(event.id()), ex + 23, ey + 5.5F, 0.85F, room, place > 0 ? Style.GOLD : Style.WARM);
		}
		d.g.disableScissor();
		bar(x + w - 2, y, view, high, shownScroll);
	}

	private void bar(float x, float y, float view, float high, float at) {
		if (high <= view) return;
		d.rect(x, y, 2, view, 0x60000000);
		d.rect(x, y + at / high * view, 2, view * view / high, Style.MUTED);
	}

	private void queue(float x, float y, float w, float end) {
		d.rect(x, y, w, end - y, Style.PANEL);
		d.rect(x, y, w, 1.5F, Style.GOLD);
		boolean running = ClientMatch.isEvents() && ClientMatch.state.isPlaying();
		Component when = running ? Component.literal(Style.time(ClientMatch.raw.getCompoundOrEmpty("events").getIntOr("next", 0) - ClientMatch.running)) : Component.translatable("lockout.queue.next_round");
		float room = running ? w - 50 : w - 16;
		d.fitted(Component.translatable("lockout.queue.up_next"), x + 8, y + 8, 1, room, Style.WARM);
		if (running) d.right(when, x + w - 8, y + 8, 1, Style.GOLD);
		else d.fitted(when, x + 8, y + 19, 0.75F, room, Style.MUTED);
		float listTop = y + (running ? 24 : 32);
		float listEnd = end - 24;
		if (queue.isEmpty()) {
			d.wrapped(Component.translatable("lockout.queue.empty"), x + w / 2, listTop + 14, 0.85F, w - 24, Style.MUTED, true);
			return;
		}
		float view = listEnd - listTop;
		float high = queue.size() * ROW + 12;
		queueScroll = Math.clamp(queueScroll, 0, Math.max(0, high - view));
		boolean inside = d.g.mouseY() >= listTop && d.g.mouseY() < listEnd;
		d.g.enableScissor((int) x, (int) listTop, (int) (x + w), (int) listEnd);
		for (int i = 0; i < queue.size(); i++) {
			EventDef event = Catalog.ALL.get(queue.get(i));
			float ey = listTop + i * ROW - queueScroll;
			if (ey > listEnd || ey < listTop - ROW) continue;
			boolean late = waiting.contains(event.id());
			Component hint = late ? Component.translatable("lockout.queue.waiting").withColor(Style.BAD) : Component.translatable("lockout.queue.remove").withColor(Style.MUTED);
			float over = !inside ? 0 : widget("queued_" + event.id(), x + 6, ey, w - 12, ROW - 2, b -> toggle(event.id()), hint);
			if (inside && hovering(x + 6, ey, w - 12, ROW - 2)) pointed = event;
			d.rect(x + 6, ey, w - 12, ROW - 2, Style.mix(Style.CARD, Style.CARD_HOVER, over));
			d.rect(x + 6, ey, 1.5F, ROW - 2, EventsHud.color(event.category()));
			d.fittedCentered(Component.literal(Integer.toString(i + 1)), x + 15, ey + 5.5F, 0.85F, 12, Style.GOLD);
			d.item(event.icon(), x + 29, ey + ROW / 2 - 1, 13);
			d.fitted(EventsHud.name(event.id()), x + 39, ey + 5.5F, 0.85F, w - 66, late ? Style.MUTED : Style.WARM);
			if (i == 0) continue;
			float up = !inside ? 0 : widget("up_" + event.id(), x + w - 24, ey, 18, ROW - 2, b -> {
				UiSounds.click();
				ClientMatch.send("queue_up", event.id(), 0);
			}, Component.translatable("lockout.queue.up"));
			int color = Style.mix(Style.MUTED, Style.GOLD, up);
			for (int step = 0; step < 4; step++) d.rect(x + w - 16 - step, ey + 7 + step, 2 + step * 2, 1, color);
		}
		d.fittedCentered(Component.translatable("lockout.queue.random"), x + w / 2, listTop + queue.size() * ROW - queueScroll + 2, 0.7F, w - 16, Style.MUTED);
		d.g.disableScissor();
		bar(x + w - 3, listTop, view, high, queueScroll);
		button("clear", Component.translatable("lockout.queue.clear"), x + 6, end - 20, w - 12, 15, Style.BAD, () -> ClientMatch.send("queue_clear", "", 0));
	}

	/** What the event under the mouse does, so that nothing covers the list. */
	private void foot(float x, float y, float w, float h) {
		d.rect(x, y, w, h, Style.CARD);
		if (pointed == null) {
			d.fittedCentered(Component.translatable("lockout.queue.secret"), x + w / 2, y + h / 2 - 3.5F, 0.85F, w - 16, Style.MUTED);
			return;
		}
		int color = EventsHud.color(pointed.category());
		d.rect(x, y, 2, h, color);
		d.item(pointed.icon(), x + 16, y + h / 2, 18);
		var about = Component.empty();
		if (pointed.deadly()) about.append(Component.translatable("lockout.queue.deadly").withColor(Style.BAD)).append("   ");
		if (pointed.seconds() > 0) about.append(Component.translatable("lockout.codex.lasts", Style.time(pointed.seconds() * 20)));
		float aside = font.width(about) * 0.75F;
		d.right(about, x + w - 8, y + 5, 0.75F, Style.MUTED);
		d.fitted(EventsHud.name(pointed.id()), x + 30, y + 4, 0.9F, w - 46 - aside, color);
		d.fitted(Component.translatable("event.lockout." + pointed.id() + ".desc"), x + 30, y + 16, 0.85F, w - 40, Style.WARM);
	}

	private boolean hovering(float x, float y, float w, float h) {
		return d.g.mouseX() >= x && d.g.mouseX() < x + w && d.g.mouseY() >= y && d.g.mouseY() < y + h;
	}

	private void toggle(String id) {
		UiSounds.click();
		ClientMatch.send("queue_toggle", id, 0);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (mx >= queueLeft) queueScroll -= (float) dy * ROW;
		else scroll -= (float) dy * ROW * 1.5F;
		return true;
	}
}
