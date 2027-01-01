package dev.kilabor.mc;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.List;

/** What somebody has on him, copied so that the screens can look at it in peace.
 * @param worn head, chest, legs, feet
 * @param items what is in his pockets, or null if nobody knows
 * @param food -1 if he is never hungry
 * @param level how good his hands are, or -1
 * @param end whether he is out of the world right now */
public record Bag(String name, List<ItemStack> worn, ItemStack main, ItemStack off, List<ItemStack> items, float health, float full, int food, String doing, int level, boolean end) {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	public static final int SIZE = 36;

	/** Only what everybody can see from the outside. */
	static Bag seen(LivingEntity e, Session.View v) {
		return of(e, v, null, -1, -1);
	}

	public static Bag of(LivingEntity e, Session.View v, List<ItemStack> items, int food, int level) {
		List<ItemStack> worn = new ArrayList<>();
		for (EquipmentSlot s : ARMOR) worn.add(e == null ? ItemStack.EMPTY : e.getItemBySlot(s).copy());
		return new Bag(v.name(), worn, e == null ? ItemStack.EMPTY : e.getMainHandItem().copy(), e == null ? ItemStack.EMPTY : e.getOffhandItem().copy(), items, v.health() * 20, 20, food, v.doing(), level, v.dead());
	}

	static void put(List<ItemStack> to, ItemLike what, int amount) {
		if (what.asItem() == Items.AIR) return;
		int most = Math.max(1, new ItemStack(what).getMaxStackSize());
		for (; amount > 0 && to.size() < SIZE; amount -= most) to.add(new ItemStack(what, Math.min(most, amount)));
	}
}
