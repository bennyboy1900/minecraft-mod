package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.core.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Packs the bag every bot of an army starts with. Anything goes in there. */
public final class KitScreen extends BaseScreen {
	private static final List<String> BEST = List.of("mace", "wind_charge", "netherite_sword", "diamond_sword", "diamond_axe", "bow", "arrow", "ender_pearl", "golden_apple", "enchanted_golden_apple", "totem_of_undying", "shield", "tnt", "flint_and_steel", "lava_bucket", "water_bucket", "cobweb",
			"pointed_dripstone", "stone_pressure_plate", "cooked_beef", "cobblestone", "obsidian", "oak_log", "diamond_pickaxe", "iron_ingot", "diamond", "lapis_lazuli", "netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots", "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots");
	private static final float SLOT = 20;
	private final char side;
	private final Screen parent;
	private String wanted = "";
	private float scroll;
	private List<Item> found = List.of();

	public KitScreen(char side, Screen parent) {
		super(Component.translatable("lockout.kit", Component.translatable("lockout.show.team." + (side == 'r' ? 0 : 1)).withColor(side == 'r' ? 0xFF6A5C : 0x6AB4FF)));
		this.side = side;
		this.parent = parent;
		find();
	}

	public static Map<String, Integer> bag(char side) {
		Map<String, Integer> map = new LinkedHashMap<>();
		var tag = ClientMatch.raw.getCompoundOrEmpty("bag");
		tag.keySet().stream().sorted().filter(k -> k.charAt(0) == side).forEach(k -> map.put(k.substring(2), tag.getIntOr(k, 0)));
		return map;
	}

	private static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	private void find() {
		String text = wanted.strip().toLowerCase(Locale.ROOT);
		Stream<Item> all = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("minecraft"));
		if (text.isEmpty()) {
			List<Item> best = BEST.stream().map(KitScreen::item).toList();
			found = Stream.concat(best.stream(), all.filter(i -> !best.contains(i))).toList();
		} else found = all.filter(i -> new ItemStack(i).getHoverName().getString().toLowerCase(Locale.ROOT).contains(text) || BuiltInRegistries.ITEM.getKey(i).getPath().contains(text)).toList();
		scroll = 0;
	}

	@Override
	protected void init() {
		EditBox search = new EditBox(font, width / 2 - 70, 26, 140, 16, Component.translatable("lockout.codex.search"));
		search.setHint(Component.translatable("lockout.codex.search").withColor(Style.MUTED));
		search.setMaxLength(32);
		search.setValue(wanted);
		search.setResponder(x -> {
			wanted = x;
			find();
		});
		addRenderableWidget(search);
	}

	private void put(String id, int by) {
		if (!ClientMatch.host) return;
		UiSounds.click();
		Item what = item(id);
		int step = Minecraft.getInstance().hasShiftDown() ? new ItemStack(what).getMaxStackSize() : 1;
		ClientMatch.send("bag", side + ":" + id, bag(side).getOrDefault(id, 0) + by * step);
	}

	@Override
	protected void draw() {
		d.centered(title, width / 2F, 10, 1.3F, Style.GOLD);
		int columns = Math.clamp((int) ((width - 30) / SLOT), 9, 18);
		Map<String, Integer> bag = bag(side);
		float x = width / 2F - columns * SLOT / 2;
		int lines = Math.max(1, (Settings.BAG + columns - 1) / columns);
		float own = 48;
		int color = side == 'r' ? 0xFFFF6A5C : 0xFF6AB4FF;
		d.rect(x - 4, own - 4, columns * SLOT + 8, lines * SLOT + 8, Style.INK);
		d.rect(x - 4, own - 4, columns * SLOT + 8, 1.5F, color);
		int i = 0;
		for (var e : bag.entrySet()) {
			float sx = x + i % columns * SLOT, sy = own + i / columns * SLOT;
			slot("own" + e.getKey(), e.getKey(), sx, sy, e.getValue(), true);
			i++;
		}
		for (; i < Settings.BAG; i++) d.rect(x + i % columns * SLOT + 1, own + i / columns * SLOT + 1, SLOT - 2, SLOT - 2, Style.PANEL);
		if (bag.isEmpty()) d.centered(Component.translatable("lockout.kit.empty"), width / 2F, own + lines * SLOT / 2 - 4, 0.9F, Style.MUTED);
		float y = own + lines * SLOT + 10, view = Math.max(2, (int) ((height - y - 22) / SLOT)) * SLOT;
		int rows = (found.size() + columns - 1) / columns;
		scroll = Math.clamp(scroll, 0, Math.max(0, rows - view / SLOT));
		int first = (int) scroll;
		d.rect(x - 4, y - 4, columns * SLOT + 8, view + 8, Style.PANEL);
		for (int k = first * columns; k < found.size(); k++) {
			float sx = x + k % columns * SLOT, sy = y + (k / columns - first) * SLOT;
			if (sy + SLOT > y + view + 1) break;
			String id = BuiltInRegistries.ITEM.getKey(found.get(k)).getPath();
			slot("all" + id, id, sx, sy, bag.getOrDefault(id, 0), false);
		}
		if (found.isEmpty()) d.centered(Component.translatable("lockout.codex.nothing"), width / 2F, y + 20, 0.9F, Style.MUTED);
		d.centered(Component.translatable("lockout.kit.how"), width / 2F, height - 13, 0.8F, Style.MUTED);
		if (ClientMatch.host && !bag.isEmpty()) button("empty", Component.translatable("lockout.kit.clear"), x + columns * SLOT - 66, 26, 70, 15, Style.BAD, () -> ClientMatch.send("bag", side + ":*", 0));
	}

	private void slot(String key, String id, float x, float y, int count, boolean own) {
		ItemStack stack = new ItemStack(item(id));
		float o = widget(key, x, y, SLOT, SLOT, b -> put(id, b > 0 ? 1 : -1), stack.getHoverName());
		boolean in = count > 0;
		d.rect(x + 1, y + 1, SLOT - 2, SLOT - 2, Style.mix(in ? 0xFF3B3219 : 0xFF23262D, Style.CARD_HOVER, o));
		if (in && !own) d.frame(x + 1, y + 1, SLOT - 2, SLOT - 2, Style.GOLD);
		d.g.item(stack, (int) x + 2, (int) y + 2);
		if (count > 1) d.g.itemDecorations(font, stack, (int) x + 2, (int) y + 2, Integer.toString(count));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * 2;
		return true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void tick() {
		if (!ClientMatch.present) minecraft.gui.setScreen(null);
	}
}
