package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lockout.client.events.EventCamera;
import dev.lockout.client.events.Hands;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps the mouse natural while the picture is upside down. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void lockout$scroll(CallbackInfo ci, @Local(argsOnly = true, ordinal = 1) double way) {
		if (dev.lockout.client.events.MixerView.scroll(way) || dev.lockout.client.events.SniperView.scroll(way) || dev.lockout.client.show.ShowView.scroll(way)) ci.cancel();
	}

	/** The wheel may belong to the hotbar of somebody else. */
	@WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedSlot()I"))
	private int lockout$selected(net.minecraft.world.entity.player.Inventory inventory, Operation<Integer> original) {
		return Hands.selected(original.call(inventory));
	}

	@WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
	private void lockout$select(net.minecraft.world.entity.player.Inventory inventory, int slot, Operation<Void> original) {
		if (!Hands.select(slot)) original.call(inventory, slot);
	}

	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void lockout$turn(LocalPlayer player, double x, double y, Operation<Void> original) {
		if (Hands.mouse(x, y)) return;
		float way = EventCamera.turn() * dev.lockout.client.events.SniperView.mouse() * dev.lockout.client.events.RailgunView.mouse();
		if (dev.lockout.client.events.DroneView.mouse(x * way, y * way)) return;
		original.call(player, dev.lockout.client.events.CouncilView.turn(x * way), y * way);
		dev.lockout.client.events.CouncilView.look(player);
	}
}
