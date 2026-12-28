package dev.lockout.client.mixin;

import dev.lockout.client.events.Forget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Handles its slots by itself, see {@link AbstractContainerScreenMixin}. */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeModeInventoryScreenMixin {
	@Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
	private void lockout$key(SlotWidget widget, int id, int button, ContainerInput input, CallbackInfo ci) {
		if (widget != null && input != ContainerInput.QUICK_CRAFT && input != ContainerInput.PICKUP_ALL && Forget.remember(widget.slot())) ci.cancel();
	}
}
