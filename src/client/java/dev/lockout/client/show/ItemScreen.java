package dev.lockout.client.show;

import dev.lockout.client.ui.Table;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

/** Anything there is, to throw down to them. What is worth most in a fight comes first. */
public final class ItemScreen extends Table {
	private static final List<String> BEST = List.of("diamond_sword", "netherite_sword", "mace", "wind_charge", "bow", "arrow", "ender_pearl", "golden_apple", "enchanted_golden_apple", "totem_of_undying", "shield",
			"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots", "netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots", "diamond_pickaxe",
			"tnt", "lava_bucket", "water_bucket", "cobweb", "cooked_beef", "iron_ingot", "diamond", "obsidian", "cobblestone", "iron_sword", "iron_axe", "trident", "elytra", "firework_rocket", "blaze_rod", "ender_eye");
	private static final float SLOT = 25.5F;
	private static final int COLUMNS = 16;
	private List<Item> found = List.of();

	ItemScreen() {
		super(ShowView.t("tool.drop"), "chest");
		searched();
	}

	@Override
	protected void searched() {
		String text = query.strip().toLowerCase(Locale.ROOT);
		if (text.isEmpty()) {
			List<Item> best = BEST.stream().map(id -> BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id))).toList();
			found = java.util.stream.Stream.concat(best.stream(), BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && !best.contains(i))).toList();
		} else found = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && (new ItemStack(i).getHoverName().getString().toLowerCase(Locale.ROOT).contains(text) || BuiltInRegistries.ITEM.getKey(i).getPath().contains(text))).toList();
	}

	@Override
	protected void table() {
		search(LEFT, TOP, 130);
		d.wrapped(ShowView.t("drop_how"), LEFT + 138, TOP, 0.85F, W - 2 * LEFT - 138, GREY, false);
		float y = TOP + 23, h = H - y - 10, x = LEFT + 3;
		board(LEFT, y, W - 2 * LEFT, h);
		if (found.isEmpty()) d.centered(Component.translatable("lockout.codex.nothing"), W / 2, y + h / 2 - 4, 1, GREY);
		int lines = (found.size() + COLUMNS - 1) / COLUMNS;
		float from = view(x, y + 4, W - 2 * LEFT - 5, h - 8, lines * SLOT);
		boolean inside = over(x, y + 4, COLUMNS * SLOT, h - 8);
		for (int i = (int) (from / SLOT) * COLUMNS; i < found.size(); i++) {
			float sx = x + i % COLUMNS * SLOT, sy = y + 4 + i / COLUMNS * SLOT - from;
			if (sy > y + h - 4) break;
			ItemStack stack = new ItemStack(found.get(i));
			String id = BuiltInRegistries.ITEM.getKey(found.get(i)).getPath();
			boolean on = id.equals(ShowView.chosen[1]);
			float o = !inside ? 0 : widget("item" + i, sx, sy, SLOT, SLOT, b -> {
				ShowView.chosen[1] = id;
				UiSounds.click();
				onClose();
			}, stack.getHoverName());
			hole(sx + 0.5F, sy + 0.5F, SLOT - 1, SLOT - 1, o, on ? GREEN : 0);
			thing(stack, sx + SLOT / 2, sy + SLOT / 2, 16 + 3 * o);
		}
		d.g.disableScissor();
	}

	@Override
	public void tick() {
		if (!ShowView.watching()) onClose();
	}
}
