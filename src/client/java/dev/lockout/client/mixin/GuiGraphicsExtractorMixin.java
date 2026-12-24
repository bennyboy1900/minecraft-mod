package dev.lockout.client.mixin;

import dev.lockout.client.events.Rush;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
	@ModifyVariable(method = "itemCount", at = @At("HEAD"), argsOnly = true)
	private String lockout$rattle(String text, Font font, ItemStack stack, int x, int y) {
		String number = text == null ? Rush.rattle(stack) : null;
		return number == null ? text : number;
	}
}
