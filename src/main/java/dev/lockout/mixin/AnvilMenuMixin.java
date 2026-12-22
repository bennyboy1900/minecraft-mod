package dev.lockout.mixin;

import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
	@Inject(method = "onTake", at = @At("HEAD"))
	private void lockout$used(Player player, ItemStack stack, CallbackInfo ci) {
		if (player instanceof ServerPlayer p) Hooks.happened(p, "anvil");
	}
}
