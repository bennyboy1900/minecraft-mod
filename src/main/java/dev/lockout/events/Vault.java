package dev.lockout.events;

import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Things that are put aside while an event uses the hotbars. They are saved with the round and never get lost. */
final class Vault {
	private static final UUID NOBODY = new UUID(0, 0);
	private final Match match;
	private final Map<UUID, List<ItemStack>> stored = new HashMap<>();
	/** The round was loaded: what still lies in a hotbar is a copy of something that is in here. */
	private boolean loaded;

	Vault(Match match) {
		this.match = match;
	}

	static String mark(UUID owner, int slot) {
		return owner + "/" + slot;
	}

	static UUID owner(ItemStack stack) {
		String mark = stack.get(Marks.OWNED);
		try {
			return mark == null ? NOBODY : UUID.fromString(mark.substring(0, mark.indexOf('/')));
		} catch (RuntimeException e) {
			return NOBODY;
		}
	}

	private static int slot(ItemStack stack) {
		String mark = stack.getOrDefault(Marks.OWNED, "/-1");
		try {
			return Integer.parseInt(mark.substring(mark.indexOf('/') + 1));
		} catch (RuntimeException e) {
			return -1;
		}
	}

	void put(ItemStack stack) {
		if (!stack.isEmpty()) stored.computeIfAbsent(owner(stack), k -> new ArrayList<>()).add(stack.copy());
	}

	/** Takes everything marked out of the pockets, the cursor and the open window. */
	static List<ItemStack> sweep(ServerPlayer p) {
		List<ItemStack> found = new ArrayList<>();
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).has(Marks.OWNED)) {
			found.add(inv.getItem(i).copy());
			inv.setItem(i, ItemStack.EMPTY);
		}
		for (var menu : p.containerMenu == p.inventoryMenu ? List.of(p.inventoryMenu) : List.of(p.inventoryMenu, p.containerMenu)) {
			if (menu.getCarried().has(Marks.OWNED)) {
				found.add(menu.getCarried().copy());
				menu.setCarried(ItemStack.EMPTY);
			}
			for (Slot slot : menu.slots) if (slot.getItem().has(Marks.OWNED)) {
				found.add(slot.getItem().copy());
				slot.set(ItemStack.EMPTY);
			}
		}
		return found;
	}

	/** Back into the slot where it was, or wherever there is room. */
	void give(ServerPlayer p) {
		List<ItemStack> list = stored.remove(p.getUUID());
		if (list == null) return;
		Inventory inv = p.getInventory();
		List<ItemStack> rest = new ArrayList<>();
		for (ItemStack stack : list) {
			int slot = slot(stack);
			stack.remove(Marks.OWNED);
			if (slot >= 0 && slot < 36 && inv.getItem(slot).isEmpty()) inv.setItem(slot, stack);
			else rest.add(stack);
		}
		for (ItemStack stack : rest) if (!inv.add(stack)) Run.drop(p.level(), p.position(), stack);
		p.containerMenu.broadcastChanges();
	}

	/** Outside of the event: whoever was dead or away gets everything now. */
	void tick() {
		for (ServerPlayer p : match.playing()) {
			if (!p.isAlive()) continue;
			if (loaded) for (int i = 0; i < SharedBar.SIZE; i++) if (p.getInventory().getItem(i).has(Marks.OWNED)) p.getInventory().setItem(i, ItemStack.EMPTY);
			for (ItemStack stack : sweep(p)) put(owner(stack).equals(NOBODY) ? own(stack, p) : stack);
			give(p);
		}
	}

	private static ItemStack own(ItemStack stack, ServerPlayer p) {
		stack.set(Marks.OWNED, mark(p.getUUID(), -1));
		return stack;
	}

	CompoundTag save(List<ItemStack> held) {
		CompoundTag tag = new CompoundTag();
		ListTag list = new ListTag();
		var ops = match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		List<ItemStack> all = new ArrayList<>(held);
		stored.values().forEach(all::addAll);
		for (ItemStack stack : all) ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(list::add);
		tag.put("items", list);
		tag.putBoolean("open", !held.isEmpty() || loaded && !stored.isEmpty());
		return tag;
	}

	void load(CompoundTag tag) {
		stored.clear();
		var ops = match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		for (var entry : tag.getListOrEmpty("items")) ItemStack.CODEC.parse(ops, entry).result().ifPresent(this::put);
		loaded = tag.getBooleanOr("open", false);
	}
}
