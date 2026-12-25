package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import dev.lockout.game.Marks;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class InventoryMixin {
	@Shadow
	public abstract ItemStack getSelectedItem();

	@Shadow
	@Final
	public Player player;

	@Shadow
	@Final
	private NonNullList<ItemStack> items;

	/** Whatever is picked up goes past a slot that waits for something. */
	@ModifyReturnValue(method = "getFreeSlot", at = @At("RETURN"))
	private int lockout$reserved(int slot) {
		if (slot < 0 || !(player instanceof ServerPlayer p)) return slot;
		for (int i = slot; i < items.size(); i++) {
			int free = i;
			if (items.get(i).isEmpty() && !Hooks.ask(p, m -> m.reserved(p, free), false)) return i;
		}
		return -1;
	}

	@Inject(method = "removeFromSelected", at = @At("HEAD"), cancellable = true)
	private void lockout$keepLock(boolean all, CallbackInfoReturnable<ItemStack> cir) {
		if (Marks.locked(getSelectedItem())) cir.setReturnValue(ItemStack.EMPTY);
	}
}
