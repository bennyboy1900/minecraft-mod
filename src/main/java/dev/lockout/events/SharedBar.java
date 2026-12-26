package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Nine slots for everybody. What one has in the hand is gone for the others. The slots live here, the hotbars of the players
 * are only pictures of them. Every change is passed on at once, so that nothing can be taken twice. Every stack knows whose it
 * is and where it was, and goes back there in the end.
 */
final class SharedBar extends Run {
	static final int SIZE = 9;
	private final ItemStack[] bar = new ItemStack[SIZE];
	private final UUID[] holder = new UUID[SIZE];
	/** What each player was shown last. A difference to that is something the player has done. */
	private final Map<UUID, ItemStack[]> shown = new HashMap<>();
	/** What the pockets looked like at the start, so that things find their way back into the same slot. */
	private final Map<UUID, ItemStack[]> pockets = new HashMap<>();
	private int[] told = {};

	SharedBar() {
		Arrays.fill(bar, ItemStack.EMPTY);
	}

	// ------------------------------------------------------------------ beginning

	@Override
	protected void start() {
		List<ServerPlayer> all = new ArrayList<>(players());
		if (all.size() < 2) {
			endNow();
			return;
		}
		Collections.shuffle(all, new Random(random.nextLong()));
		Map<UUID, ItemStack[]> bags = new HashMap<>();
		for (ServerPlayer p : all) bags.put(p.getUUID(), enter(p));
		// Everybody brings something along, and it stays where at least one hand is used to it.
		for (int i = 0; i < SIZE; i++) for (int k = 0; k < all.size() && bar[i].isEmpty(); k++) {
			ItemStack[] bag = bags.get(all.get((i + k) % all.size()).getUUID());
			bar[i] = bag[i];
			bag[i] = ItemStack.EMPTY;
		}
		for (ServerPlayer p : all) for (ItemStack rest : bags.get(p.getUUID())) spare(rest);
		each(p -> sound(p, SoundEvents.BUNDLE_DROP_CONTENTS, 1, 0.8F));
		refresh();
	}

	/** Takes the hotbar of a player away. */
	private ItemStack[] enter(ServerPlayer p) {
		Inventory inv = p.getInventory();
		p.stopUsingItem();
		p.closeContainer();
		ItemStack[] before = new ItemStack[36], bag = new ItemStack[SIZE], empty = new ItemStack[SIZE];
		Arrays.fill(empty, ItemStack.EMPTY);
		for (int i = 0; i < 36; i++) before[i] = inv.getItem(i).copy();
		for (int i = 0; i < SIZE; i++) {
			ItemStack stack = inv.getItem(i).copy();
			if (!stack.isEmpty()) stack.set(Marks.OWNED, Vault.mark(p.getUUID(), i));
			bag[i] = stack;
			inv.setItem(i, ItemStack.EMPTY);
		}
		pockets.put(p.getUUID(), before);
		shown.put(p.getUUID(), empty);
		return bag;
	}

	/** Puts something into a free slot, or away until the end. */
	private void spare(ItemStack stack) {
		if (stack.isEmpty()) return;
		for (int i = 0; i < SIZE; i++) if (bar[i].isEmpty()) {
			bar[i] = stack;
			return;
		}
		mode.vault().put(stack);
	}

	@Override
	protected void join(ServerPlayer p) {
		if (shown.containsKey(p.getUUID()) || length <= time) return;
		for (ItemStack stack : enter(p)) spare(stack);
		refresh();
	}

	// ------------------------------------------------------------------ keeping it the same for all

	@Override
	protected void tick() {
		each(p -> sync(p, false));
		refresh();
		if (every(20)) tell(true);
	}

	/** Right after a click, a different slot or a swap of the hands. */
	@Override
	protected void inventory(ServerPlayer p) {
		if (!p.isAlive()) return;
		sync(p, true);
		refresh();
	}

	private boolean blocked(UUID p, int i) {
		return holder[i] != null && !holder[i].equals(p);
	}

	/** @param moved whether the player has moved things around, in contrast to using them up */
	private void sync(ServerPlayer p, boolean moved) {
		ItemStack[] last = shown.get(p.getUUID());
		if (last == null) return;
		Inventory inv = p.getInventory();
		for (int i = 0; i < SIZE; i++) {
			ItemStack now = inv.getItem(i);
			if (ItemStack.matches(now, last[i])) continue;
			ItemStack next = now.copy();
			if (blocked(p.getUUID(), i)) {
				// Somebody has the thing of this slot in the hand, so there is no room.
				inv.setItem(i, ItemStack.EMPTY);
				last[i] = ItemStack.EMPTY;
				if (!next.isEmpty()) stash(p, next);
				continue;
			}
			if (!next.isEmpty() && !next.has(Marks.OWNED)) {
				// An empty bucket belongs to whoever owned the full one.
				String before = moved ? null : bar[i].get(Marks.OWNED);
				next.set(Marks.OWNED, before != null ? before : Vault.mark(p.getUUID(), home(p, next)));
			}
			bar[i] = next;
			last[i] = next.copy();
		}
	}

	/** Where such a thing was at the start, or -1. */
	private int home(ServerPlayer p, ItemStack stack) {
		ItemStack[] before = pockets.get(p.getUUID());
		for (int i = SIZE; before != null && i < before.length; i++) if (ItemStack.isSameItemSameComponents(before[i], stack) && p.getInventory().getItem(i).isEmpty()) return i;
		return -1;
	}

	private void stash(ServerPlayer p, ItemStack stack) {
		if (!p.getInventory().add(stack)) drop(p.level(), p.position(), stack);
	}

	private void refresh() {
		List<ServerPlayer> all = players().stream().filter(p -> shown.containsKey(p.getUUID())).toList();
		for (int i = 0; i < SIZE; i++) {
			UUID who = holder[i];
			int slot = i;
			if (who != null && (bar[i].isEmpty() || all.stream().noneMatch(p -> p.getUUID().equals(who) && p.getInventory().getSelectedSlot() == slot))) holder[i] = null;
		}
		for (ServerPlayer p : all) {
			int i = p.getInventory().getSelectedSlot();
			if (i < 0 || i >= SIZE || holder[i] != null || bar[i].isEmpty()) continue;
			holder[i] = p.getUUID();
		}
		for (ServerPlayer p : all) {
			ItemStack[] last = shown.get(p.getUUID());
			for (int i = 0; i < SIZE; i++) {
				ItemStack want = blocked(p.getUUID(), i) ? ItemStack.EMPTY : bar[i];
				if (!ItemStack.matches(p.getInventory().getItem(i), want)) p.getInventory().setItem(i, want.copy());
				last[i] = want.copy();
			}
		}
		tell(false);
	}

	/** Who holds what, for the faces above the slots. */
	private void tell(boolean again) {
		int[] now = new int[SIZE];
		for (int i = 0; i < SIZE; i++) {
			UUID who = holder[i];
			now[i] = who == null ? -1 : players().stream().filter(p -> p.getUUID().equals(who)).mapToInt(ServerPlayer::getId).findFirst().orElse(-1);
		}
		if (!again && Arrays.equals(now, told)) return;
		told = now;
		CompoundTag tag = new CompoundTag();
		tag.putIntArray("holders", now);
		showAll("bar_held", tag);
	}

	@Override
	protected boolean holdsItems() {
		return true;
	}

	/** Whatever is picked up goes into the own pockets. */
	@Override
	protected boolean reserves(ServerPlayer player, int slot) {
		return slot < SIZE && shown.containsKey(player.getUUID());
	}

	// ------------------------------------------------------------------ endings

	/** Every stack that is only borrowed, out of all pockets of a player. */
	private List<ItemStack> empty(ServerPlayer p) {
		sync(p, false);
		Inventory inv = p.getInventory();
		p.stopUsingItem();
		for (int i = 0; i < SIZE; i++) inv.setItem(i, ItemStack.EMPTY);
		ItemStack[] last = shown.get(p.getUUID());
		if (last != null) Arrays.fill(last, ItemStack.EMPTY);
		for (int i = 0; i < SIZE; i++) if (p.getUUID().equals(holder[i])) holder[i] = null;
		return Vault.sweep(p);
	}

	/** Nothing of the others falls out of somebody who dies. */
	@Override
	protected void dying(ServerPlayer p, DamageSource source) {
		if (!shown.containsKey(p.getUUID())) return;
		boolean saved = p.getMainHandItem().has(DataComponents.DEATH_PROTECTION) || p.getOffhandItem().has(DataComponents.DEATH_PROTECTION);
		if (saved && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
		empty(p).forEach(this::spare);
		refresh();
	}

	@Override
	protected void leave(ServerPlayer p) {
		if (!shown.containsKey(p.getUUID())) return;
		for (ItemStack stack : empty(p)) spare(stack);
		shown.remove(p.getUUID());
		for (int i = 0; i < SIZE; i++) if (Vault.owner(bar[i]).equals(p.getUUID())) {
			mode.vault().put(bar[i]);
			bar[i] = ItemStack.EMPTY;
			holder[i] = null;
		}
		for (ServerPlayer o : players()) {
			if (o == p) continue;
			sync(o, false);
			for (int i = SIZE; i < 41; i++) if (Vault.owner(o.getInventory().getItem(i)).equals(p.getUUID())) {
				mode.vault().put(o.getInventory().getItem(i));
				o.getInventory().setItem(i, ItemStack.EMPTY);
			}
		}
		if (p.isAlive()) mode.vault().give(p);
		refresh();
	}

	/** What would be lost if the world was closed now. */
	List<ItemStack> held() {
		return Arrays.stream(bar).filter(s -> !s.isEmpty()).toList();
	}

	@Override
	protected void stop() {
		Set<UUID> all = new HashSet<>(shown.keySet());
		List<ServerPlayer> here = match.online().stream().filter(p -> all.contains(p.getUUID())).toList();
		for (ServerPlayer p : here) if (p.isAlive()) empty(p).forEach(mode.vault()::put);
		for (int i = 0; i < SIZE; i++) {
			mode.vault().put(bar[i]);
			bar[i] = ItemStack.EMPTY;
			holder[i] = null;
		}
		shown.clear();
		for (ServerPlayer p : here) {
			if (!p.isAlive()) continue;
			mode.vault().give(p);
			sound(p, SoundEvents.BUNDLE_INSERT, 1, 1.2F);
		}
	}
}
