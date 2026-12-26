package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/** Bows that can do something special as long as an event runs. Afterwards they are bows like any other, and stay. */
final class MagicBow {
	private static final int ARROWS = 16;

	private MagicBow() {
	}

	/**
	 * Puts a bow into the hand and arrows into the pockets.
	 *
	 * @param mark  what makes it special
	 * @param title reads like an enchantment. English on purpose, whatever language the game is in.
	 */
	static void lend(ServerPlayer player, DataComponentType<Boolean> mark, String model, int color, String title, String... lines) {
		ItemStack bow = new ItemStack(Items.BOW);
		bow.set(mark, true);
		bow.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		bow.set(DataComponents.ITEM_MODEL, Lockout.id(model));
		List<Component> lore = new ArrayList<>();
		lore.add(Component.literal(title).withStyle(s -> s.withColor(color).withItalic(false)));
		for (String line : lines) lore.add(Component.literal(line).withStyle(s -> s.withColor(0xB9B4C4).withItalic(false)));
		bow.set(DataComponents.LORE, new ItemLore(lore));
		Inventory inv = player.getInventory();
		int slot = inv.getSelectedSlot();
		ItemStack before = inv.getItem(slot);
		inv.setItem(slot, bow);
		if (!before.isEmpty()) Gifts.hand(player, before);
		Gifts.hand(player, new ItemStack(Items.ARROW, ARROWS));
	}

	/** Takes the magic off everything a player carries. True if there was some. */
	static boolean calm(ServerPlayer player, DataComponentType<Boolean> mark) {
		boolean any = false;
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) any |= fade(inv.getItem(i), mark);
		return any | fade(player.containerMenu.getCarried(), mark);
	}

	/** What is left is a bow like any other, with every enchantment and scratch it got in the meantime. */
	static boolean fade(ItemStack bow, DataComponentType<Boolean> mark) {
		if (!bow.has(mark)) return false;
		bow.remove(mark);
		plain(bow, DataComponents.ITEM_MODEL);
		plain(bow, DataComponents.LORE);
		bow.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		return true;
	}

	private static <T> void plain(ItemStack stack, DataComponentType<T> type) {
		stack.set(type, stack.getItem().components().get(type));
	}
}
