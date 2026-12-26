package dev.lockout.mixin;

import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Throwing things out of an open inventory, with the key or with a click next to it. */
@Mixin(AbstractContainerMenu.class)
abstract class AbstractContainerMenuMixin {
	@Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
	private void lockout$allowDrop(int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
		boolean outside = input == ContainerInput.PICKUP && slot == AbstractContainerMenu.SLOT_CLICKED_OUTSIDE;
		if (input != ContainerInput.THROW && !outside || !(player instanceof ServerPlayer p)) return;
		if (!Hooks.ask(p, m -> m.allowDrop(p), true)) ci.cancel();
	}

	@Inject(method = "clicked", at = @At("TAIL"))
	private void lockout$moved(int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
		if (player instanceof ServerPlayer p) Hooks.run(p, m -> m.onInventory(p));
	}
}
