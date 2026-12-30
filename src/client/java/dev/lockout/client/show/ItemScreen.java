package dev.lockout.client.show;

import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

/** Anything there is, to throw down to them. What is worth most in a fight comes first. */
public final class ItemScreen extends BaseScreen {
	private static final List<String> BEST = List.of("diamond_sword", "netherite_sword", "mace", "wind_charge", "bow", "arrow", "ender_pearl", "golden_apple", "enchanted_golden_apple", "totem_of_undying", "shield",
			"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots", "netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots", "diamond_pickaxe",
			"tnt", "lava_bucket", "water_bucket", "cobweb", "cooked_beef", "iron_ingot", "diamond", "obsidian", "cobblestone", "iron_sword", "iron_axe", "trident", "elytra", "firework_rocket", "blaze_rod", "ender_eye");
	private static final float SLOT = 20;
	private String wanted = "";
	private float scroll;
	private List<Item> found = List.of();

	ItemScreen() {
		super(ShowView.t("tool.drop"));
		find();
	}

	private void find() {
		String text = wanted.strip().toLowerCase(Locale.ROOT);
		if (text.isEmpty()) {
			List<Item> best = BEST.stream().map(id -> BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id))).toList();
			found = java.util.stream.Stream.concat(best.stream(), BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && !best.contains(i))).toList();
		} else found = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && (new ItemStack(i).getHoverName().getString().toLowerCase(Locale.ROOT).contains(text) || BuiltInRegistries.ITEM.getKey(i).getPath().contains(text))).toList();
		scroll = 0;
	}

	@Override
	protected void init() {
		EditBox search = new EditBox(font, width / 2 - 70, 32, 140, 16, Component.translatable("lockout.codex.search"));
		search.setHint(Component.translatable("lockout.codex.search").withColor(Style.MUTED));
		search.setMaxLength(32);
		search.setValue(wanted);
		search.setResponder(x -> {
			wanted = x;
			find();
		});
		addRenderableWidget(search);
		setInitialFocus(search);
	}

	@Override
	protected void draw() {
		d.centered(title, width / 2F, 14, 1.3F, Style.GOLD);
		int columns = Math.clamp((int) ((width - 30) / SLOT), 6, 18);
		float x = width / 2F - columns * SLOT / 2, y = 56, view = (int) ((height - 80) / SLOT) * SLOT;
		int rows = (found.size() + columns - 1) / columns, first = Math.clamp((int) scroll, 0, Math.max(0, rows - (int) (view / SLOT)));
		scroll = Math.clamp(scroll, 0, Math.max(0, rows - view / SLOT));
		d.rect(x - 4, y - 4, columns * SLOT + 8, view + 8, Style.PANEL);
		for (int i = first * columns; i < found.size(); i++) {
			float sx = x + i % columns * SLOT, sy = y + (i / columns - first) * SLOT;
			if (sy + SLOT > y + view + 1) break;
			Item item = found.get(i);
			ItemStack stack = new ItemStack(item);
			String id = BuiltInRegistries.ITEM.getKey(item).getPath();
			float o = widget("item" + i, sx, sy, SLOT, SLOT, b -> {
				ShowView.chosen[1] = id;
				UiSounds.click();
				onClose();
			}, stack.getHoverName());
			d.rect(sx + 1, sy + 1, SLOT - 2, SLOT - 2, Style.mix(id.equals(ShowView.chosen[1]) ? 0xFF3B3219 : 0xFF23262D, Style.CARD_HOVER, o));
			if (id.equals(ShowView.chosen[1])) d.frame(sx + 1, sy + 1, SLOT - 2, SLOT - 2, Style.GOLD);
			d.g.item(stack, (int) sx + 2, (int) sy + 2);
		}
		if (found.isEmpty()) d.centered(Component.translatable("lockout.codex.nothing"), width / 2F, y + 20, 0.9F, Style.MUTED);
		d.centered(ShowView.t("drop_how"), width / 2F, height - 14, 0.8F, Style.MUTED);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * 2;
		return true;
	}

	@Override
	public void tick() {
		if (!ShowView.watching()) onClose();
	}
}
