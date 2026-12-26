package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Something an event lends to everybody. It always finds room: with full pockets the least valuable thing waits inside of it
 * until the event is over, so nothing can get lost, however the event ends.
 */
final class Loan {
	private record Moved(ItemStack stack, int slot) {
	}

	private final Item item;
	private final Map<UUID, Moved> moved = new HashMap<>();

	Loan(Item item) {
		this.item = item;
	}

	int find(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) return i;
		return -1;
	}

	/**
	 * Lies in the hotbar afterwards, in the hand. If possible an empty slot is taken, otherwise the one with the least valuable thing.
	 *
	 * @return false if there was no way, or if the player already has it
	 */
	boolean hotbar(Run run, ServerPlayer p) {
		Inventory inv = p.getInventory();
		int slot = inv.getItem(inv.getSelectedSlot()).isEmpty() ? inv.getSelectedSlot() : -1;
		for (int i = 0; i < Inventory.SELECTION_SIZE && slot < 0; i++) if (inv.getItem(i).isEmpty()) slot = i;
		if (slot < 0) slot = cheapest(p, Inventory.SELECTION_SIZE);
		if (slot < 0 || !give(run, p, slot)) return false;
		inv.setSelectedSlot(slot);
		p.connection.send(new ClientboundSetHeldSlotPacket(slot));
		return true;
	}

	boolean give(Run run, ServerPlayer p, int slot) {
		Inventory inv = p.getInventory();
		if (find(p) >= 0 || p.containerMenu.getCarried().is(item) || Marks.fixed(inv.getItem(slot))) return false;
		ItemStack lent = new ItemStack(item);
		lent.set(Marks.BORROWED, true);
		ItemStack before = inv.getItem(slot);
		if (!before.isEmpty()) {
			int free = inv.getFreeSlot();
			if (free < 0) {
				free = cheapest(p, Inventory.INVENTORY_SIZE);
				if (free < 0) return false;
				ItemStack aside = inv.getItem(free);
				lent.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(aside.copy())));
				run.say(p, "aside", aside.getHoverName());
			}
			if (free != slot) {
				inv.setItem(free, before);
				moved.put(p.getUUID(), new Moved(before.copy(), free));
			}
		}
		inv.setItem(slot, lent);
		return true;
	}

	/** Bags with something in them never count as cheap. */
	private static int cheapest(ServerPlayer p, int slots) {
		Values values = Values.of(p.level());
		int best = -1;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < slots; i++) {
			ItemStack stack = p.getInventory().getItem(i);
			if (Marks.fixed(stack)) continue;
			double value = values.of(stack) + (Values.takes(stack) ? 0 : 1e6);
			if (value < least) {
				least = value;
				best = i;
			}
		}
		return best;
	}

	/** What waits in it, or nothing. */
	static ItemStack inside(ItemStack lent) {
		return lent.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne();
	}

	/** Everything goes back to where it was, unless somebody has tidied up in the meantime. */
	void back(ServerPlayer p) {
		Inventory inv = p.getInventory();
		Moved away = moved.remove(p.getUUID());
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (!inv.getItem(i).is(item)) continue;
			ItemStack back = inside(inv.getItem(i));
			if (away != null && ItemStack.isSameItem(inv.getItem(away.slot), away.stack)) {
				inv.setItem(i, inv.getItem(away.slot));
				inv.setItem(away.slot, back);
			} else inv.setItem(i, back);
		}
		if (p.containerMenu.getCarried().is(item)) p.containerMenu.setCarried(inside(p.containerMenu.getCarried()));
	}
}
