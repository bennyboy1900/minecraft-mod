package dev.lockout.client.ui;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.NanoView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What shall the bots look for? First everything they already know a place for, and whatever else is typed in. */
public final class NanoFindScreen extends BaseScreen {
	private static final int CYAN = 0xFF35E6FF;
	private static final float CELL = 24;
	private static Map<String, String> names;
	private static String language = "";
	private final Map<String, ItemStack> stacks = new HashMap<>();
	private EditBox search;
	private String text = "";
	private float scroll;
	private float shown;
	private int ticks;

	public NanoFindScreen() {
		super(Component.translatable("event.lockout.nanobots.find"));
		String now = net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
		if (names != null && language.equals(now)) return;
		language = now;
		names = new java.util.LinkedHashMap<>();
		for (Item item : BuiltInRegistries.ITEM) if (item != Items.AIR) names.put(BuiltInRegistries.ITEM.getKey(item).toString(), new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT));
	}

	@Override
	protected void init() {
		search = new EditBox(font, 0, 0, 100, 16, Component.translatable("event.lockout.nanobots.search"));
		search.setHint(Component.translatable("event.lockout.nanobots.search").withColor(0xFF7C858F));
		search.setMaxLength(32);
		search.setValue(text);
		search.setResponder(t -> {
			text = t;
			scroll = 0;
		});
		addRenderableWidget(search);
		setInitialFocus(search);
		ClientMatch.send("event", "nano_look", 0);
	}

	@Override
	public void tick() {
		super.tick();
		if (++ticks % 20 == 0) ClientMatch.send("event", "nano_look", 0);
		if (!NanoView.ready()) onClose();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0x90080A0D, Style.easeOut(age * 6)));
	}

	private ItemStack stack(String id) {
		return stacks.computeIfAbsent(id, i -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(i))));
	}

	private List<String> list() {
		String wanted = text.strip().toLowerCase(Locale.ROOT);
		List<String> all = new ArrayList<>();
		for (String id : NanoView.near().keySet()) if (names.getOrDefault(id, "").contains(wanted)) all.add(id);
		if (!wanted.isEmpty()) names.forEach((id, name) -> {
			if (all.size() < 400 && name.contains(wanted) && !NanoView.near().containsKey(id)) all.add(id);
		});
		return all;
	}

	@Override
	protected void draw() {
		float w = Math.min(300, width - 20), h = Math.min(232, height - 24), x = Math.round((width - w) / 2), y = Math.round((height - h) / 2);
		NanoView.panel(d, x, y, w, h, 0xFFAEB4BD);
		NanoView.icon(d, "find", x + 17, y + 15, 15, 0xFFFFFFFF);
		d.fitted(title, x + 29, y + 11, 1, w * 0.45F, 0xFFFFFFFF);
		search.setPosition((int) (x + w - 118), (int) y + 7);
		search.setWidth(108);
		List<String> all = list();
		int columns = (int) ((w - 20) / CELL);
		float left = x + (w - columns * CELL) / 2, top = y + 30, view = h - 50, high = (all.size() + columns - 1) / columns * CELL;
		scroll = Math.clamp(scroll, 0, Math.max(0, high - view));
		shown += (scroll - shown) * 0.35F;
		boolean inside = d.g.mouseY() >= top && d.g.mouseY() < top + view;
		if (all.isEmpty()) d.fittedCentered(Component.translatable("event.lockout.nanobots." + (text.isBlank() ? "scanning" : "unknown")), x + w / 2, top + view / 2 - 4, 0.9F, w - 24, 0xFF9AA3AE);
		String over = null;
		d.g.enableScissor((int) x, (int) top, (int) (x + w), (int) (top + view));
		for (int i = 0; i < all.size(); i++) {
			float ex = left + i % columns * CELL, ey = top + i / columns * CELL - shown;
			if (ey > top + view || ey < top - CELL) continue;
			String id = all.get(i);
			Integer far = NanoView.near().get(id);
			float o = !inside ? 0 : widget(id, ex, ey, CELL - 2, CELL - 2, b -> choose(id));
			if (inside && hot(id)) over = id;
			d.rect(ex, ey, CELL - 2, CELL - 2, Style.mix(far != null ? 0xFF1D242B : 0xFF15181C, 0xFF1C5F6C, o));
			if (far != null) d.rect(ex, ey + CELL - 3, CELL - 2, 1, Style.alpha(CYAN, 0.35F + 0.65F * o));
			d.item(stack(id), ex + CELL / 2 - 1, ey + CELL / 2 - 2, 15 + 2 * o);
			if (far != null) {
				d.g.nextStratum();
				d.right(Component.literal(far + "m"), ex + CELL - 3, ey + CELL - 9, 0.5F, 0xFFD9F9FF);
			}
		}
		d.g.disableScissor();
		if (high > view) {
			d.rect(x + w - 6, top, 2, view, 0x60000000);
			d.rect(x + w - 6, top + shown / high * view, 2, view * view / high, 0xFF59616C);
		}
		Component foot = over == null ? Component.translatable("event.lockout.nanobots.tip.search") : stack(over).getHoverName().copy().append("  ").append(NanoView.near().containsKey(over)
				? Component.translatable("event.lockout.nanobots.meters", NanoView.near().get(over)).withColor(CYAN) : Component.translatable("event.lockout.nanobots.not_seen").withColor(0xFFFFB45E));
		d.fittedCentered(foot, x + w / 2, y + h - 14, 0.85F, w - 20, 0xFFDCE2E8);
	}

	private void choose(String id) {
		UiSounds.play(Sounds.nano("pick"), 1, 0.9F);
		NanoView.find(id);
		if (NanoScreen.advance()) minecraft.gui.setScreen(new NanoScreen());
		else onClose();
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * CELL;
		return true;
	}
}
