package dev.lockout.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Prices in things everybody carries around anyway. */
final class Pockets {
	/** How many of each are worth the same as a loaf of bread. */
	private static final List<String> COINS = List.of("cobblestone 10", "cobbled_deepslate 10", "dirt 12", "oak_log 3", "spruce_log 3", "birch_log 3", "jungle_log 3", "acacia_log 3", "dark_oak_log 3", "cherry_log 3",
			"mangrove_log 3", "pale_oak_log 3", "oak_planks 10", "spruce_planks 10", "birch_planks 10", "stick 10", "coal 3", "charcoal 3", "raw_iron 2", "iron_ingot 1", "raw_copper 5", "copper_ingot 4", "bread 1", "apple 1",
			"wheat 4", "wheat_seeds 10", "rotten_flesh 4", "bone 3", "string 3", "gunpowder 2", "arrow 6", "sand 10", "gravel 10", "torch 6", "leather 2", "feather 4", "beef 1", "cooked_beef 1", "porkchop 1",
			"cooked_porkchop 1", "chicken 1", "cooked_chicken 1", "mutton 1", "white_wool 2", "andesite 10", "diorite 10", "granite 10", "flint 3", "netherrack 16", "redstone 5", "lapis_lazuli 4", "gold_ingot 1", "egg 3");
	private static final List<String> USUAL = List.of("cobblestone", "dirt", "oak_log", "stick", "coal", "iron_ingot", "bread");

	private Pockets() {
	}

	private static ItemStack coin(String line, double worth) {
		String[] parts = line.split(" ");
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(parts[0]));
		return new ItemStack(item, Math.clamp(Math.round(Integer.parseInt(parts[1]) * worth), 1, item.getDefaultMaxStackSize()));
	}

	/**
	 * Something the player could pay right now, if there is anything. Whoever has less than it takes pays with all of it.
	 *
	 * @param taken what others ask for already, so that not everything costs the same
	 */
	static ItemStack price(ServerPlayer player, double worth, Collection<Item> taken, RandomSource random) {
		List<ItemStack> enough = new ArrayList<>(), some = new ArrayList<>();
		for (String line : COINS) {
			ItemStack coin = coin(line, worth);
			int has = player.getInventory().countItem(coin.getItem());
			if (has >= coin.getCount() && !taken.contains(coin.getItem())) enough.add(coin);
			else if (has > 0 && has * 3 >= coin.getCount() && !taken.contains(coin.getItem())) some.add(coin.copyWithCount(Math.min(has, coin.getCount())));
		}
		if (!enough.isEmpty()) return enough.get(random.nextInt(enough.size()));
		if (!some.isEmpty()) return some.get(random.nextInt(some.size()));
		List<String> usual = COINS.stream().filter(c -> USUAL.contains(c.split(" ")[0])).toList();
		return coin(usual.get(random.nextInt(usual.size())), worth);
	}

	static ItemStack price(ServerPlayer player, double worth, RandomSource random) {
		return price(player, worth, Set.of(), random);
	}


	/** @return false if the player does not have it */
	static boolean pay(ServerPlayer player, ItemStack price) {
		Inventory inv = player.getInventory();
		if (inv.countItem(price.getItem()) < price.getCount()) return false;
		int left = price.getCount();
		for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
			ItemStack stack = inv.getItem(i);
			if (!stack.is(price.getItem())) continue;
			int part = Math.min(left, stack.getCount());
			stack.shrink(part);
			left -= part;
		}
		inv.setChanged();
		return true;
	}
}
