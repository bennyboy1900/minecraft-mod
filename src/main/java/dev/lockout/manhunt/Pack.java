package dev.lockout.manhunt;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** The pockets of a hunter: 36 places and not one item that he has not found, made or taken from somebody. */
final class Pack {
	private static final int SIZE = 36;
	final List<ItemStack> items = new ArrayList<>();

	int count(Predicate<ItemStack> what) {
		int n = 0;
		for (ItemStack s : items) if (what.test(s)) n += s.getCount();
		return n;
	}

	int count(Item item) {
		return count(s -> s.is(item));
	}

	/** @return what did not fit */
	ItemStack add(ItemStack stack) {
		ItemStack rest = stack.copy();
		for (ItemStack s : items) {
			if (rest.isEmpty()) return rest;
			if (!ItemStack.isSameItemSameComponents(s, rest)) continue;
			int n = Math.min(rest.getCount(), s.getMaxStackSize() - s.getCount());
			if (n <= 0) continue;
			s.grow(n);
			rest.shrink(n);
		}
		while (!rest.isEmpty() && items.size() < SIZE) items.add(rest.split(Math.min(rest.getCount(), rest.getMaxStackSize())));
		return rest;
	}

	/** Uses up that many. What is missing is simply missing. */
	void take(Predicate<ItemStack> what, int amount) {
		for (int i = items.size() - 1; i >= 0 && amount > 0; i--) {
			ItemStack s = items.get(i);
			if (!what.test(s)) continue;
			int n = Math.min(amount, s.getCount());
			amount -= n;
			s.shrink(n);
			if (s.isEmpty()) items.remove(i);
		}
	}

	ItemStack first(Predicate<ItemStack> what) {
		for (ItemStack s : items) if (what.test(s)) return s;
		return ItemStack.EMPTY;
	}

	ItemStack best(ToDoubleFunction<ItemStack> worth) {
		ItemStack best = ItemStack.EMPTY;
		double most = 0;
		for (ItemStack s : items) {
			double now = worth.applyAsDouble(s);
			if (now <= most) continue;
			most = now;
			best = s;
		}
		return best;
	}

	void remove(ItemStack exact) {
		items.removeIf(s -> s == exact);
	}

	/** Throws away what nobody needs as soon as it gets tight. */
	void tidy(Predicate<ItemStack> junk) {
		if (items.size() < SIZE - 4) return;
		items.removeIf(junk);
	}

	/** Of that he keeps so many heaps, the biggest ones, and only as long as there is room for the rest. */
	void thin(Predicate<ItemStack> what, int heaps) {
		while (items.size() >= SIZE - 4) {
			ItemStack least = null;
			int n = 0;
			for (ItemStack s : items) if (what.test(s)) {
				n++;
				// Tools are made of cobblestone, so that goes last.
				if (least == null || s.getCount() + (s.is(Items.COBBLESTONE) ? 40 : 0) <= least.getCount() + (least.is(Items.COBBLESTONE) ? 40 : 0)) least = s;
			}
			if (n <= heaps) return;
			remove(least);
		}
	}

	static double armor(ItemStack s, EquipmentSlot slot) {
		var fits = s.get(DataComponents.EQUIPPABLE);
		if (s.isEmpty() || fits == null || fits.slot() != slot) return 0;
		double[] sum = {0};
		s.forEachModifier(slot, (attribute, modifier) -> {
			if (attribute.is(Attributes.ARMOR)) sum[0] += modifier.amount();
			if (attribute.is(Attributes.ARMOR_TOUGHNESS)) sum[0] += modifier.amount() * 0.6;
		});
		return sum[0] + s.getEnchantments().size() * 0.2;
	}

	/** What he would eat, and how gladly. */
	static double meal(ItemStack s) {
		var food = s.get(DataComponents.FOOD);
		if (food == null || s.is(Items.ROTTEN_FLESH) || s.is(Items.SPIDER_EYE) || s.is(Items.POISONOUS_POTATO) || s.is(Items.PUFFERFISH) || s.is(Items.SUSPICIOUS_STEW) || s.is(Items.CHORUS_FRUIT)) return 0;
		return food.nutrition() + (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE) ? 20 : 0);
	}

	ListTag save(HolderLookup.Provider access) {
		ListTag list = new ListTag();
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		for (ItemStack s : items) if (!s.isEmpty()) ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(list::add);
		return list;
	}

	void load(ListTag list, HolderLookup.Provider access) {
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		list.forEach(t -> ItemStack.CODEC.parse(ops, t).result().ifPresent(items::add));
	}
}
