package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Both the table and the small grid of the inventory ask here what comes out. */
@Mixin(CraftingMenu.class)
abstract class CraftingMenuMixin {
	@ModifyExpressionValue(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;)Lnet/minecraft/world/item/ItemStack;"))
	private static ItemStack lockout$result(ItemStack result, @Local(argsOnly = true) Player player, @Local CraftingRecipe recipe) {
		return player instanceof ServerPlayer p ? Hooks.ask(p, m -> m.crafted(p, recipe, result), result) : result;
	}
}
