package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lockout.client.events.Forget;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A slot that has been forgotten looks exactly like an empty one, also to the mouse and to the narrator. */
@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin {
	@Shadow
	@Final
	private Slot slot;

	@WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack lockout$forgotten(Slot from, Operation<ItemStack> original) {
		return Forget.shown(from, original.call(from));
	}

	@WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/item/ItemStack;III)V"))
	private void lockout$item(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int seed, Operation<Void> original) {
		Forget.draw(g, slot, x, y, () -> original.call(g, stack, x, y, seed));
	}

	@WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"))
	private void lockout$count(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y, String count, Operation<Void> original) {
		Forget.draw(g, slot, x, y, () -> original.call(g, font, stack, x, y, count));
	}

	@WrapOperation(method = {"updateTooltip", "updateTooltipNarration"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/inventory/SlotWidget$TooltipProvider;forSlot(Lnet/minecraft/world/inventory/Slot;)Lnet/minecraft/client/gui/components/Tooltip;"))
	private Tooltip lockout$tooltip(SlotWidget.TooltipProvider provider, Slot from, Operation<Tooltip> original) {
		return Forget.lost(from) ? null : original.call(provider, from);
	}

	@WrapMethod(method = "createNarrationContents")
	private Component lockout$narration(Operation<Component> original) {
		return Forget.lost(slot) ? Component.translatable("narration.slot.empty") : original.call();
	}

	/** Nothing in there that could be scrolled through. */
	@WrapMethod(method = "mouseScrolled")
	private boolean lockout$scroll(double x, double y, double scrollX, double scrollY, Operation<Boolean> original) {
		return !Forget.lost(slot) && original.call(x, y, scrollX, scrollY);
	}
}
