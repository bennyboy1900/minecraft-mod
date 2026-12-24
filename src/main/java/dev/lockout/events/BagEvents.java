package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Events that mess with what is in the pockets. */
final class BagEvents {
	private BagEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("mechanics");
		g.add("shaken_bag", "bundle", "mixed", 2, 3, 1.1, "inventory hotbar", s -> s.players().stream().anyMatch(p -> filled(p) > 3), Shaken::new);
		g.add("pocket_hole", "shears", "bad", 3, 60, 1.1, "inventory", s -> s.players().stream().anyMatch(p -> filled(p) > 3), Hole::new);
		g.add("number_swap", "name_tag", "mixed", 3, 4, 1.1, "inventory", s -> s.players().stream().anyMatch(p -> filled(p) > 2), Numbers::new);
		g.add("next_item", "conduit", "mixed", 3, 7, 1, "inventory hotbar", s -> s.players().stream().anyMatch(p -> filled(p) > 2), Next::new);
		return g.list;
	}

	private static int filled(ServerPlayer p) {
		return slots(p, true).stream().mapToInt(i -> p.getInventory().getItem(i).isEmpty() ? 0 : 1).sum();
	}

	/** Every slot whose content really belongs to the player. */
	private static List<Integer> slots(ServerPlayer p, boolean worn) {
		Inventory inv = p.getInventory();
		List<Integer> list = new ArrayList<>();
		// Behind armour and off hand there are slots for horses, which nobody sees.
		for (int i = 0; i < Math.min(41, inv.getContainerSize()); i++) {
			ItemStack stack = inv.getItem(i);
			if (Marks.locked(stack) || Marks.borrowed(stack) || !worn && i >= 36 && i < 40) continue;
			list.add(i);
		}
		return list;
	}

	private static void sync(ServerPlayer p) {
		p.getInventory().setChanged();
		p.inventoryMenu.broadcastChanges();
	}

	// ------------------------------------------------------------------ shaken

	/** Ten times in a row, faster and faster, everything lands somewhere else. The helmet too. */
	private static final class Shaken extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			if (time % 5 != 0 || time > 50) return;
			mix(p);
			show(p, "bag_shake", new CompoundTag());
			sound(p, SoundEvents.ARMOR_EQUIP_CHAIN, 0.8F, 0.7F + time * 0.018F);
			sound(p, SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + random.nextFloat() * 0.5F);
			if (time == 50) {
				sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 0.8F);
				particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 20, 0.4, 0.05);
			}
		}

		private void mix(ServerPlayer p) {
			Inventory inv = p.getInventory();
			List<Integer> slots = slots(p, true);
			List<ItemStack> items = new ArrayList<>();
			for (int i : slots) items.add(inv.getItem(i).copy());
			for (int i = items.size() - 1; i > 0; i--) java.util.Collections.swap(items, i, random.nextInt(i + 1));
			// Four places are not enough for a good joke if they stay empty.
			for (int k = 0; k < slots.size(); k++) if (slots.get(k) >= 36 && slots.get(k) < 40 && items.get(k).isEmpty()) {
				for (int tries = 0; tries < 12; tries++) {
					int other = random.nextInt(items.size());
					if (slots.get(other) < 36 && !items.get(other).isEmpty()) {
						java.util.Collections.swap(items, k, other);
						break;
					}
				}
			}
			for (int k = 0; k < slots.size(); k++) inv.setItem(slots.get(k), items.get(k));
			sync(p);
		}
	}

	// ------------------------------------------------------------------ hole

	/** Every four seconds something slips out behind the back. */
	private static final class Hole extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			if (time % 80 != 79) return;
			Inventory inv = p.getInventory();
			List<Integer> full = slots(p, true).stream().filter(i -> !inv.getItem(i).isEmpty()).toList();
			if (full.isEmpty()) return;
			int slot = choose(full);
			ItemStack stack = inv.getItem(slot);
			ItemStack lost = stack.split(stack.getCount() <= 8 ? stack.getCount() : Math.max(8, random.nextInt(stack.getCount()) + 1));
			inv.setItem(slot, stack);
			Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-1);
			Vec3 at = p.position().add(back.scale(0.45)).add(0, 0.8, 0);
			ItemEntity item = new ItemEntity(p.level(), at.x, at.y, at.z, lost, back.x * 0.1, 0.12, back.z * 0.1);
			// Long enough to walk on without noticing.
			item.setPickUpDelay(50);
			p.level().addFreshEntity(item);
			// A quiet rustle is the only hint.
			sound(p, SoundEvents.BUNDLE_REMOVE_ONE, 0.5F, 0.7F);
			sync(p);
		}
	}

	// ------------------------------------------------------------------ numbers

	/** Only the numbers change places. 64 swords are possible, and they stay 64 swords. */
	private static final class Numbers extends Run {
		private final Map<UUID, List<Integer>> deck = new HashMap<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (time > 60) return;
			if (time < 60) {
				// The numbers on the screen spin before they stop.
				if (time % 3 == 0) sound(p, SoundEvents.UI_BUTTON_CLICK, 0.35F, 1 + time * 0.015F);
				return;
			}
			Inventory inv = p.getInventory();
			List<Integer> slots = slots(p, false).stream().filter(i -> !inv.getItem(i).isEmpty()).toList();
			List<Integer> counts = new ArrayList<>(slots.stream().map(i -> inv.getItem(i).getCount()).toList());
			// Everybody moves on to the next bigger or smaller number, so nobody keeps their own unless all are equal.
			List<Integer> order = new ArrayList<>(slots);
			for (int i = order.size() - 1; i > 0; i--) java.util.Collections.swap(order, i, random.nextInt(i + 1));
			for (int k = 0; k < order.size(); k++) {
				ItemStack stack = inv.getItem(order.get(k)).copy();
				int count = counts.get(slots.indexOf(order.get((k + 1) % order.size())));
				inv.setItem(order.get(k), pile(stack, count));
			}
			sync(p);
			sound(p, SoundEvents.PLAYER_LEVELUP, 0.8F, 1.6F);
			sound(p, SoundEvents.UI_BUTTON_CLICK, 1, 0.6F);
			particles(p.level(), ParticleTypes.ENCHANT, p.position().add(0, 1.2, 0), 50, 0.5, 0.5);
		}
	}

	/** Lets anything stack. The game does not know worn tools in piles, so tools in a pile never wear out. */
	static ItemStack pile(ItemStack stack, int count) {
		if (count > stack.getMaxStackSize()) {
			stack.remove(DataComponents.DAMAGE);
			stack.remove(DataComponents.MAX_DAMAGE);
			stack.set(DataComponents.MAX_STACK_SIZE, 64);
		}
		stack.setCount(count);
		return stack;
	}

	// ------------------------------------------------------------------ next

	/** One slot after the other becomes its neighbour in the long list of all things. */
	private static final class Next extends Run {
		@Override
		protected void tick(ServerPlayer p) {
			int step = time / 3;
			if (time % 3 != 0 || step >= 41) return;
			Inventory inv = p.getInventory();
			ItemStack stack = inv.getItem(step);
			if (stack.isEmpty() || Marks.locked(stack) || Marks.borrowed(stack)) return;
			List<Item> all = Surprise.everything(match.server);
			int index = all.indexOf(stack.getItem());
			if (index < 0) return;
			ItemStack next = new ItemStack(all.get((index + 1) % all.size()));
			next.setCount(Math.min(next.getMaxStackSize(), stack.getCount()));
			inv.setItem(step, next);
			sync(p);
			sound(p, SoundEvents.UI_BUTTON_CLICK, 0.5F, 0.9F + step * 0.02F);
			CompoundTag tag = new CompoundTag();
			tag.putInt("slot", step);
			show(p, "bag_next", tag);
		}
	}
}
