package dev.lockout.client.mixin;

import dev.lockout.client.events.HeroHud;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Superheroes have their own inventory. */
@Mixin(InventoryScreen.class)
abstract class InventoryScreenMixin {
	@ModifyArg(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"), index = 1, require = 0)
	private Identifier lockout$hero(Identifier texture) {
		return HeroHud.inventory(texture);
	}
}
