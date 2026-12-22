package dev.lockout.mixin;

import dev.lockout.game.Marks;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class InventoryMixin {
	@Shadow
	public abstract ItemStack getSelectedItem();

	@Inject(method = "removeFromSelected", at = @At("HEAD"), cancellable = true)
	private void lockout$keepLock(boolean all, CallbackInfoReturnable<ItemStack> cir) {
		if (Marks.locked(getSelectedItem())) cir.setReturnValue(ItemStack.EMPTY);
	}
}
