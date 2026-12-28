package dev.lockout.client.events;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dementia: slots of the own inventory look empty although something is in them, until somebody clicks on them. Only the picture
 * lies. The items never leave their place, so nothing can get lost.
 */
public final class Forget {
	/** Hotbar and backpack. Armour and the other hand can be seen on the body anyway. */
	private static final int SLOTS = 36, HOTBAR = 9;
	private static final float GOES = 260, COMES = 240;

	private record Lost(Item item, long since) {
	}

	private static final Map<Integer, Lost> LOST = new HashMap<>();
	/** Slots that have just come back to mind. */
	private static final Map<Integer, Long> BACK = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static int wait;

	private Forget() {
	}

	static void clear() {
		LOST.clear();
		BACK.clear();
		wait = 0;
	}

	/** It is over, and everything is there again. */
	static void heal() {
		for (int slot : LOST.keySet()) BACK.put(slot, Util.getMillis());
		LOST.clear();
		BACK.values().removeIf(at -> Util.getMillis() - at > COMES);
		wait = 0;
	}

	/** Between the attacks something slips away now and then as well. */
	static void tick(int level) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return;
		Inventory inventory = p.getInventory();
		// Something else lies there now, and whoever has put it there knows about it.
		LOST.entrySet().removeIf(e -> !inventory.getItem(e.getKey()).is(e.getValue().item));
		BACK.values().removeIf(at -> Util.getMillis() - at > COMES);
		if (++wait < 90 - 20 * level) return;
		wait = 0;
		lose(level);
	}

	/** One more slot is forgotten, but never all of them. */
	static void lose(int level) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer p = client.player;
		if (p == null) return;
		Inventory inventory = p.getInventory();
		List<Integer> bar = new ArrayList<>(), pack = new ArrayList<>();
		int full = 0;
		for (int i = 0; i < SLOTS; i++) {
			if (inventory.getItem(i).isEmpty()) continue;
			full++;
			// What is in use right now is on one's mind.
			boolean busy = i == inventory.getSelectedSlot() && (p.isUsingItem() || client.options.keyAttack.isDown());
			if (!busy && !LOST.containsKey(i) && !BACK.containsKey(i)) (i < HOTBAR ? bar : pack).add(i);
		}
		if (LOST.size() >= Mth.ceil(full * (0.25F + 0.15F * level))) return;
		// The hotbar is what everybody looks at, so it gets half of it.
		List<Integer> from = pack.isEmpty() || !bar.isEmpty() && RANDOM.nextBoolean() ? bar : pack;
		if (from.isEmpty()) return;
		int slot = from.get(RANDOM.nextInt(from.size()));
		LOST.put(slot, new Lost(inventory.getItem(slot).getItem(), Util.getMillis()));
	}

	/** Which slot of the own inventory that is, whatever screen it is shown on, or -1. */
	private static int index(Slot slot) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (LOST.isEmpty() && BACK.isEmpty() || slot == null || p == null || slot.container != p.getInventory()) return -1;
		ItemStack stack = slot.getItem();
		if (stack.isEmpty()) return -1;
		// The creative screen numbers its slots differently, the stack itself is the same one everywhere.
		for (int i = 0; i < SLOTS; i++) if (p.getInventory().getItem(i) == stack) return i;
		return -1;
	}

	public static boolean lost(Slot slot) {
		return lost(index(slot));
	}

	private static boolean lost(int slot) {
		return LOST.containsKey(slot);
	}

	/** Whether nobody knows what the hand is holding. */
	public static boolean hand() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && !LOST.isEmpty() && lost(p.getInventory().getSelectedSlot());
	}

	/** What the hand seems to hold. */
	public static ItemStack hand(ItemStack held) {
		return hand() ? ItemStack.EMPTY : held;
	}

	/** The same for a body that is looked at from outside. Everybody else still sees what they hold. */
	public static ItemStack held(Entity entity, ItemStack stack) {
		return entity == Minecraft.getInstance().player ? hand(stack) : stack;
	}

	/** Clicked on a slot. @return true if it had been forgotten: then the click has only brought it back */
	public static boolean remember(Slot slot) {
		int i = index(slot);
		if (!lost(i)) return false;
		remember(i);
		return true;
	}

	/** Clicked with whatever is in the hand. */
	public static void use() {
		if (hand()) remember(Minecraft.getInstance().player.getInventory().getSelectedSlot());
	}

	private static void remember(int slot) {
		LOST.remove(slot);
		BACK.put(slot, Util.getMillis());
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.ITEM_PICKUP), 1.5F, 0.2F));
	}

	// ------------------------------------------------------------------ pictures

	/** How much of the item is still to be seen: 0 for a slot that looks empty, 1 for a usual one. */
	private static float size(int slot) {
		Lost gone = LOST.get(slot);
		Long back = BACK.get(slot);
		if (gone != null) {
			float t = (Util.getMillis() - gone.since) / GOES;
			return t >= 1 ? 0 : 1 - t * t;
		}
		if (back == null) return 1;
		float t = (Util.getMillis() - back) / COMES;
		return t >= 1 ? 1 : Mth.sin(t * Mth.PI * 0.5F) * (1 + 0.35F * Mth.sin(t * Mth.PI));
	}

	/** What a slot seems to hold. */
	public static ItemStack shown(Slot slot, ItemStack stack) {
		return size(index(slot)) <= 0 ? ItemStack.EMPTY : stack;
	}

	public static ItemStack shown(int slot, ItemStack stack) {
		return size(slot) <= 0 ? ItemStack.EMPTY : stack;
	}

	public static void draw(GuiGraphicsExtractor g, Slot slot, int x, int y, Runnable item) {
		draw(g, index(slot), x, y, item);
	}

	/** Shrinks into the middle of its slot, or pops up there again. */
	public static void draw(GuiGraphicsExtractor g, int slot, int x, int y, Runnable item) {
		float size = size(slot);
		if (size == 1) {
			item.run();
			return;
		}
		if (size <= 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x + 8, y + 8);
		g.pose().scale(size, size);
		g.pose().translate(-x - 8, -y - 8);
		item.run();
		g.pose().popMatrix();
	}
}
