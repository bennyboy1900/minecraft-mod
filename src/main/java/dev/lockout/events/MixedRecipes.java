package dev.lockout.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Every recipe makes what another one should make. Who makes what stays the same until the end, so it can be found out. */
final class MixedRecipes extends Run {
	/** More than this in one go is too strong: netherite, beacons, diamond armour, blocks of diamond. An iron ingot is 2. */
	private static final double MOST = 45;
	private final Map<Item, ItemStack> swapped = new HashMap<>();
	private final Map<UUID, Set<Item>> found = new HashMap<>();

	@Override
	protected void start() {
		ServerLevel level = match.server.overworld();
		Values values = Values.of(level);
		var context = SlotDisplayContext.fromLevel(level);
		// Sorted by name, so that the order only depends on the dice.
		Map<String, ItemStack> results = new TreeMap<>();
		for (RecipeHolder<?> holder : level.getServer().getRecipeManager().getRecipes()) {
			if (!(holder.value() instanceof CraftingRecipe recipe) || recipe.isSpecial() || recipe.display().isEmpty()) continue;
			ItemStack result = recipe.display().getFirst().result().resolveForFirstStack(context);
			if (result.isEmpty() || !result.getComponentsPatch().isEmpty() || values.of(result) > MOST) continue;
			results.merge(BuiltInRegistries.ITEM.getKey(result.getItem()).toString(), result.copy(), (a, b) -> a.getCount() <= b.getCount() ? a : b);
		}
		// Too strong in any amount stays out as well.
		List<ItemStack> list = new ArrayList<>(results.values().stream().filter(s -> !s.is(net.minecraft.world.item.Items.NETHERITE_INGOT)).toList());
		Collections.shuffle(list, new Random(random.nextLong()));
		for (int i = 0; i < list.size(); i++) swapped.put(list.get(i).getItem(), list.get((i + 1) % list.size()));
		each(MixedRecipes::again);
		each(p -> sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.2F));
	}

	/** Looks at the open grid once more, what lies in the result slot may be from before. */
	private static void again(ServerPlayer p) {
		if (p.containerMenu instanceof CraftingMenu menu) menu.slotsChanged(menu.getSlot(1).container);
		InventoryMenu own = p.inventoryMenu;
		own.slotsChanged(own.getSlot(1).container);
	}

	@Override
	protected ItemStack crafted(ServerPlayer player, CraftingRecipe recipe, ItemStack result) {
		ItemStack other = recipe.isSpecial() || time > length ? null : swapped.get(result.getItem());
		if (other == null) return result;
		if (found.computeIfAbsent(player.getUUID(), k -> new HashSet<>()).add(result.getItem())) {
			CompoundTag tag = new CompoundTag();
			tag.putString("from", BuiltInRegistries.ITEM.getKey(result.getItem()).toString());
			tag.putString("to", BuiltInRegistries.ITEM.getKey(other.getItem()).toString());
			show(player, "recipe_found", tag);
			sound(player, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 1.5F);
		}
		return other.copy();
	}

	@Override
	protected void stop() {
		swapped.clear();
		each(MixedRecipes::again);
	}
}
