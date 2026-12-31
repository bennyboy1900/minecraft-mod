package dev.lockout.manhunt;

import dev.lockout.core.Settings;
import dev.lockout.events.Human;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What an army in the battle starts with, worked out from the settings. The menu asks the same questions, so that it shows what will be there. */
public final class Outfit {
	private Outfit() {
	}

	private static net.minecraft.world.item.Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	/** Everything one of them has in his pockets at the beginning, without enchantments. */
	static List<ItemStack> of(Settings set, Map<String, Integer> bag, int team) {
		String side = team == 0 ? "bt_r_" : "bt_b_";
		net.minecraft.world.item.Item fond = set.get(side + "weapon").equals("standard") ? null : item(set.get(side + "weapon"));
		List<ItemStack> list = kit(set.get(side + "gear"));
		if (fond != null) {
			list.removeIf(s -> s.is(net.minecraft.tags.ItemTags.SWORDS) || s.is(Items.MACE));
			list.add(new ItemStack(fond));
		}
		String armor = set.get(side + "armor"), off = set.get(side + "off");
		if (!armor.equals("standard")) {
			list.removeIf(s -> Agent.ARMOR.stream().anyMatch(slot -> Pack.armor(s, slot) > 0));
			if (!armor.equals("none")) for (String part : List.of("helmet", "chestplate", "leggings", "boots")) list.add(new ItemStack(item(armor + "_" + part)));
		}
		if (!off.equals("standard")) {
			list.removeIf(s -> s.is(Items.SHIELD) || off.equals("none") && s.is(Items.TOTEM_OF_UNDYING));
			if (off.equals("shield")) list.add(new ItemStack(Items.SHIELD));
			if (off.equals("totem")) list.add(new ItemStack(Items.TOTEM_OF_UNDYING));
		}
		int wind = set.getInt(side + "wind");
		// A mace without a way up is only a heavy stick.
		if (wind == 0 && fond == Items.MACE) wind = 16;
		add(list, Items.WIND_CHARGE, wind);
		add(list, Items.GOLDEN_APPLE, set.getInt(side + "gapple"));
		add(list, Items.ENCHANTED_GOLDEN_APPLE, set.getInt(side + "napple"));
		add(list, Items.TOTEM_OF_UNDYING, set.getInt(side + "totem"));
		add(list, Items.ENDER_PEARL, set.getInt(side + "pearl"));
		add(list, Items.TNT, set.getInt(side + "tnt"));
		if (set.getInt(side + "tnt") > 0) add(list, Items.FLINT_AND_STEEL, 1);
		add(list, Items.COOKED_BEEF, set.getInt(side + "food"));
		add(list, Items.COBBLESTONE, set.getInt(side + "blocks"));
		add(list, Items.LAVA_BUCKET, set.getInt(side + "lava"));
		if (set.getInt(side + "arrows") > 0) {
			if (list.stream().noneMatch(s -> s.is(Items.BOW))) add(list, Items.BOW, 1);
			add(list, Items.ARROW, set.getInt(side + "arrows"));
		}
		bag.forEach((what, n) -> {
			if (what.charAt(0) == (team == 0 ? 'r' : 'b')) add(list, item(what.substring(2)), n);
		});
		return list;
	}

	/** Helmet, chestplate, leggings, boots, the other hand and the weapon, the way he will put them on. */
	public static List<ItemStack> worn(Settings set, Map<String, Integer> bag, int team, String kind) {
		String side = team == 0 ? "bt_r_" : "bt_b_";
		Pack pack = new Pack();
		for (ItemStack s : of(set, bag, team)) pack.add(s);
		for (ItemStack s : Role.of(kind).bag()) pack.add(s);
		ItemStack[] sorted = new ItemStack[6];
		java.util.Arrays.fill(sorted, ItemStack.EMPTY);
		List<EquipmentSlot> places = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
		for (int i = 0; i < 4; i++) {
			EquipmentSlot slot = places.get(i);
			sorted[i] = pack.best(s -> Pack.armor(s, slot));
		}
		ItemStack off = pack.first(s -> s.is(Items.TOTEM_OF_UNDYING));
		sorted[4] = off.isEmpty() ? pack.first(s -> s.is(Items.SHIELD)) : off;
		String weapon = set.get(side + "weapon");
		ItemStack hand = weapon.equals("standard") ? ItemStack.EMPTY : pack.first(s -> s.is(item(weapon)));
		if (hand.isEmpty() && Role.of(kind) == Role.SNIPER) hand = pack.first(s -> s.is(Items.BOW));
		if (hand.isEmpty() && Role.of(kind) == Role.WRECKER) hand = pack.first(s -> s.is(Items.MACE));
		if (hand.isEmpty()) hand = pack.best(s -> s.is(net.minecraft.tags.ItemTags.SWORDS) ? Human.damage(s) + 1.5 : s.is(net.minecraft.tags.ItemTags.AXES) ? Human.damage(s) * 0.6 : 0);
		sorted[5] = hand;
		boolean shines = !set.get(side + "spells").equals("none");
		List<ItemStack> list = new ArrayList<>();
		for (ItemStack s : sorted) {
			ItemStack one = s.copyWithCount(Math.min(1, s.getCount()));
			if (shines && one.isDamageableItem()) one.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			list.add(one);
		}
		return list;
	}

	private static void add(List<ItemStack> list, net.minecraft.world.item.Item what, int n) {
		int most = new ItemStack(what).getMaxStackSize();
		for (; n > 0; n -= most) list.add(new ItemStack(what, Math.min(n, most)));
	}
	/** What everybody has with him from the start. */
	static List<ItemStack> kit(String gear) {
		List<ItemStack> list = new ArrayList<>();
		switch (gear) {
			case "stone" -> list.addAll(List.of(new ItemStack(Items.STONE_SWORD), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.COBBLESTONE, 32), new ItemStack(Items.BREAD, 4), new ItemStack(Items.OAK_LOG, 4)));
			case "iron" -> list.addAll(List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_BOOTS),
					new ItemStack(Items.SHIELD), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 8), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.OAK_LOG, 4)));
			case "diamond" -> list.addAll(List.of(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.DIAMOND_AXE), new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_BOOTS),
					new ItemStack(Items.SHIELD), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 12), new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.ENDER_PEARL, 2), new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 32)));
			case "op" -> list.addAll(List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.NETHERITE_AXE), new ItemStack(Items.NETHERITE_CHESTPLATE), new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_BOOTS),
					new ItemStack(Items.MACE), new ItemStack(Items.WIND_CHARGE, 32), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.SHIELD), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 16), new ItemStack(Items.GOLDEN_APPLE, 8), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.ENDER_PEARL, 8), new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 64)));
			default -> {
			}
		}
		return list;
	}
}
