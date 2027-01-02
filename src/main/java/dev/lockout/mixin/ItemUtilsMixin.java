package dev.lockout.mixin;

import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What is special about a bucket stays, no matter what is filled into it. */
@Mixin(ItemUtils.class)
abstract class ItemUtilsMixin {
	@Inject(method = "createFilledResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"))
	private static void lockout$keepMark(ItemStack used, Player player, ItemStack filled, boolean limit, CallbackInfoReturnable<ItemStack> cir) {
		if (Marks.auctioned(used)) filled.set(Marks.AUCTIONED, true);
		if (used.has(Marks.AUTO_MLG) && filled.getItem().getDescriptionId().endsWith("bucket")) {
			filled.set(Marks.AUTO_MLG, true);
			if (used.has(DataComponents.LORE)) filled.set(DataComponents.LORE, used.get(DataComponents.LORE));
		}
		if (Marks.borrowed(used)) filled.set(Marks.BORROWED, true);
	}
}
