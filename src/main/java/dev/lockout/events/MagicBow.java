package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Marks;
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
public final class MagicBow {
	/** Every mark a bow can get from an event. */
	private static final List<DataComponentType<Boolean>> MARKS = List.of(Marks.HOMING, Marks.SWAPPING, Marks.GATLING, Marks.RIDING);
	/** The title and two lines below it. */
	private static final int LINES = 3;
	private static final int ARROWS = 16;

	private MagicBow() {
	}

	/** Under a spell a bow needs no arrows and does not wear out. */
	public static boolean endless(ItemStack bow) {
		return MARKS.stream().anyMatch(bow::has);
	}

	/**
	 * Enchants a bow the player already has. Whoever has none gets a new one, and some arrows for later.
	 *
	 * @param mark  what makes it special, one of the marks above
	 * @param title reads like an enchantment. English on purpose, whatever language the game is in.
	 * @param lines exactly two
	 */
	static void lend(ServerPlayer player, DataComponentType<Boolean> mark, String model, int color, String title, String... lines) {
		Inventory inv = player.getInventory();
		int slot = inv.getSelectedSlot(), own = find(inv);
		ItemStack bow = own < 0 ? new ItemStack(Items.BOW) : inv.getItem(own);
		bow.set(mark, true);
		bow.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		bow.set(DataComponents.ITEM_MODEL, Lockout.id(model));
		List<Component> lore = new ArrayList<>(bow.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
		lore.add(Component.literal(title).withStyle(s -> s.withColor(color).withItalic(false)));
		for (String line : lines) lore.add(Component.literal(line).withStyle(s -> s.withColor(0xB9B4C4).withItalic(false)));
		bow.set(DataComponents.LORE, new ItemLore(lore));
		ItemStack before = inv.getItem(slot);
		if (own < 0) {
			inv.setItem(slot, bow);
			if (!before.isEmpty()) Gifts.hand(player, before);
			Gifts.hand(player, new ItemStack(Items.ARROW, ARROWS));
		} else if (own < Inventory.INVENTORY_SIZE && own != slot && !Marks.fixed(before) && !Marks.homebound(before) && !Marks.homebound(bow)) {
			// Into the hand with it, and what was there takes its place.
			inv.setItem(own, before);
			inv.setItem(slot, bow);
		}
		player.inventoryMenu.broadcastChanges();
	}

	/** The bow in the hand if there is one, otherwise the first in the pockets, or -1. */
	private static int find(Inventory inv) {
		if (usable(inv.getSelectedItem())) return inv.getSelectedSlot();
		for (int i = 0; i < inv.getContainerSize(); i++) if (usable(inv.getItem(i))) return i;
		return -1;
	}

	private static boolean usable(ItemStack stack) {
		return stack.is(Items.BOW) && !Marks.borrowed(stack) && !Marks.locked(stack) && !endless(stack);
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
		List<Component> lore = bow.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
		if (lore.size() > LINES) bow.set(DataComponents.LORE, new ItemLore(lore.subList(0, lore.size() - LINES)));
		else plain(bow, DataComponents.LORE);
		bow.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		return true;
	}

	private static <T> void plain(ItemStack stack, DataComponentType<T> type) {
		stack.set(type, stack.getItem().components().get(type));
	}
}
