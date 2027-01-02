package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** What things weigh. Server and client ask the same question, so the list on the screen is always right. */
public final class Weights {
	/** From this many kilograms on the backpack is one size larger. */
	private static final int[] PACKS = {25, 60, 120, 200, 320, 480, 700, 950, 1200};

	private Weights() {
	}

	/** Size of the backpack, 1 to 10. @param before the size so far. It shrinks a little late, so it does not flicker at a border. */
	public static int pack(int kg, int before) {
		int size = 1;
		for (int i = 0; i < PACKS.length; i++) if (kg >= PACKS[i] * (i + 2 <= before ? 0.93 : 1)) size = i + 2;
		return size;
	}

	public static int total(Player player) {
		double sum = 0;
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) sum += of(inv.getItem(i));
		return (int) Math.round(sum);
	}

	/** Kilograms of a whole stack, with everything in it. */
	public static double of(ItemStack stack) {
		if (stack.isEmpty()) return 0;
		double[] inside = {0};
		var box = stack.get(DataComponents.CONTAINER);
		if (box != null) box.nonEmptyItemCopyStream().forEach(s -> inside[0] += of(s));
		var bag = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bag != null) bag.itemCopies().forEach(s -> inside[0] += of(s));
		return one(stack) * stack.getCount() + inside[0];
	}

	private static double one(ItemStack stack) {
		String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (name.contains("anvil")) return 60;
		if (name.contains("netherite_block")) return 45;
		if (name.contains("obsidian")) return 9;
		if (name.contains("gold_block")) return 24;
		if (name.contains("iron_block") || name.contains("copper") && stack.getItem() instanceof BlockItem) return 14;
		if (name.contains("debris") || name.contains("lodestone")) return 12;
		if (stack.getItem() instanceof BlockItem item) {
			BlockState state = item.getBlock().defaultBlockState();
			if (state.canBeReplaced() || state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) return 0.1;
			float hard = state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			// Leaves and wool are light, wood is in the middle, and anything a pickaxe is needed for is heavy.
			double weight = hard < 0 ? 40 : state.requiresCorrectToolForDrops() ? 2 + Math.min(6, hard * 0.35) : name.contains("leaves") || name.contains("wool") || name.contains("carpet") ? 0.2 : Math.min(1.6, 0.4 + hard * 0.4);
			var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds();
			return Math.max(0.1, weight * Math.max(0.15, shape.getXsize() * shape.getYsize() * shape.getZsize()));
		}
		double metal = name.startsWith("netherite") ? 4 : name.startsWith("golden") ? 5 : name.startsWith("iron") || name.startsWith("copper") || name.startsWith("chainmail") ? 2.5 : name.startsWith("diamond") ? 2 : name.startsWith("stone") ? 2 : 1;
		if (name.endsWith("chestplate") || name.endsWith("leggings")) return 4 * metal;
		if (name.endsWith("helmet") || name.endsWith("boots")) return 2 * metal;
		if (stack.isDamageableItem()) return 1.5 * metal;
		if (name.contains("bucket") && !name.equals("bucket")) return 10;
		if (name.contains("ingot") || name.startsWith("raw_")) return 1.2;
		return 0.1;
	}
}
