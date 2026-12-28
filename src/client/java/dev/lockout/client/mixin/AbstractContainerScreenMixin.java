package dev.lockout.client.mixin;

import dev.lockout.client.events.Forget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The first click on a forgotten slot only shows what is in it. Nothing is taken, swapped or thrown away by accident. */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
	@Shadow
	private SlotWidget lastClickSlotWidget;
	@Shadow
	private boolean doubleclick;
	@Shadow
	private boolean skipNextRelease;
	@Shadow
	private boolean isQuickCrafting;

	@Shadow
	protected abstract SlotWidget getHoveredSlot();

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void lockout$remember(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> cir) {
		SlotWidget over = isQuickCrafting ? null : getHoveredSlot();
		if (over == null || !Forget.remember(over.slot())) return;
		// The next click is a first one again, and letting go of this one does nothing.
		lastClickSlotWidget = null;
		doubleclick = false;
		skipNextRelease = true;
		cir.setReturnValue(true);
	}

	/** The same for keys: throwing away, and swapping with the hotbar. */
	@Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
	private void lockout$key(SlotWidget widget, int id, int button, ContainerInput input, CallbackInfo ci) {
		if (widget != null && input != ContainerInput.QUICK_CRAFT && input != ContainerInput.PICKUP_ALL && Forget.remember(widget.slot())) ci.cancel();
	}
}
