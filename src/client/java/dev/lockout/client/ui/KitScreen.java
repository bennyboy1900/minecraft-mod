package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.core.Settings;
import net.minecraft.client.Minecraft;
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
public final class KitScreen extends Table {
	private static final List<String> BEST = List.of("mace", "wind_charge", "netherite_sword", "diamond_sword", "diamond_axe", "bow", "arrow", "ender_pearl", "golden_apple", "enchanted_golden_apple", "totem_of_undying", "shield", "tnt", "flint_and_steel", "lava_bucket", "water_bucket", "cobweb",
			"pointed_dripstone", "stone_pressure_plate", "cooked_beef", "cobblestone", "obsidian", "oak_log", "diamond_pickaxe", "iron_ingot", "diamond", "lapis_lazuli", "netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots", "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots");
	private static final float SLOT = 25.5F;
	private static final int COLUMNS = 16;
	private final char side;
	private final Screen parent;
	private List<Item> found = List.of();

	public KitScreen(char side, Screen parent) {
		super(Component.translatable("lockout.kit", Component.translatable("lockout.show.team." + (side == 'r' ? 0 : 1)).withColor(side == 'r' ? 0xFF6A5C : 0x6AB4FF)), "bundle");
		this.side = side;
		this.parent = parent;
		searched();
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

	@Override
	protected void searched() {
		String text = query.strip().toLowerCase(Locale.ROOT);
		Stream<Item> all = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("minecraft"));
		if (text.isEmpty()) {
			List<Item> best = BEST.stream().map(KitScreen::item).toList();
			found = Stream.concat(best.stream(), all.filter(i -> !best.contains(i))).toList();
		} else found = all.filter(i -> new ItemStack(i).getHoverName().getString().toLowerCase(Locale.ROOT).contains(text) || BuiltInRegistries.ITEM.getKey(i).getPath().contains(text)).toList();
	}

	private void put(String id, int by) {
		if (!ClientMatch.host) return;
		UiSounds.click();
		Item what = item(id);
		int step = Minecraft.getInstance().hasShiftDown() ? new ItemStack(what).getMaxStackSize() : 1;
		ClientMatch.send("bag", side + ":" + id, bag(side).getOrDefault(id, 0) + by * step);
	}

	@Override
	protected void table() {
		Map<String, Integer> bag = bag(side);
		int color = side == 'r' ? 0xFFFF6A5C : 0xFF6AB4FF, lines = Math.max(1, (Settings.BAG + COLUMNS - 1) / COLUMNS), i = 0;
		float x = LEFT + 3, own = lines * SLOT;
		board(LEFT, TOP, W - 2 * LEFT, own + 8);
		d.rect(LEFT + 3, TOP + own + 6, W - 2 * LEFT - 6, 2, color);
		for (var e : bag.entrySet()) {
			slot("own" + e.getKey(), e.getKey(), x + i % COLUMNS * SLOT, TOP + 3 + i / COLUMNS * SLOT, e.getValue(), true, true);
			i++;
		}
		for (; i < Settings.BAG; i++) hole(x + i % COLUMNS * SLOT + 0.5F, TOP + 3 + i / COLUMNS * SLOT + 0.5F, SLOT - 1, SLOT - 1, 0, 0);
		if (bag.isEmpty()) d.centered(Component.translatable("lockout.kit.empty"), W / 2, TOP + own / 2 - 1, 1, GREY);
		float y = TOP + own + 13;
		search(LEFT, y, 130);
		boolean empties = ClientMatch.host && !bag.isEmpty();
		d.wrapped(Component.translatable("lockout.kit.how"), LEFT + 138, y, 0.8F, W - 2 * LEFT - 138 - (empties ? 76 : 0), GREY, false);
		if (empties) pill("empty", Component.translatable("lockout.kit.clear"), W - LEFT - 70, y, 70, 17, true, RED, () -> ClientMatch.send("bag", side + ":*", 0));
		y += 22;
		float h = H - y - 10;
		board(LEFT, y, W - 2 * LEFT, h);
		if (found.isEmpty()) d.centered(Component.translatable("lockout.codex.nothing"), W / 2, y + h / 2 - 4, 1, GREY);
		int rows = (found.size() + COLUMNS - 1) / COLUMNS;
		float from = view(x, y + 4, W - 2 * LEFT - 5, h - 8, rows * SLOT);
		boolean inside = over(x, y + 4, COLUMNS * SLOT, h - 8);
		for (int k = (int) (from / SLOT) * COLUMNS; k < found.size(); k++) {
			float sy = y + 4 + k / COLUMNS * SLOT - from;
			if (sy > y + h - 4) break;
			String id = BuiltInRegistries.ITEM.getKey(found.get(k)).getPath();
			slot("all" + id, id, x + k % COLUMNS * SLOT, sy, bag.getOrDefault(id, 0), false, inside);
		}
		d.g.disableScissor();
	}

	private void slot(String key, String id, float x, float y, int count, boolean own, boolean inside) {
		ItemStack stack = new ItemStack(item(id), Math.max(1, count));
		float o = !inside ? 0 : widget(key, x, y, SLOT, SLOT, b -> put(id, b > 0 ? 1 : -1), stack.getHoverName());
		hole(x + 0.5F, y + 0.5F, SLOT - 1, SLOT - 1, o, count > 0 && !own ? GREEN : 0);
		thing(stack, x + SLOT / 2, y + SLOT / 2, 16 + 3 * o);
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
