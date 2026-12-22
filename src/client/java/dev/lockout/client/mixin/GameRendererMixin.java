package dev.lockout.client.mixin;

import dev.lockout.client.CameraRig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Advances the show camera once per frame and hides the hand while it is in use. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Unique
	private long lockout$last;

	@Inject(method = "update", at = @At("HEAD"))
	private void lockout$frame(DeltaTracker deltaTracker, CallbackInfo ci) {
		long now = Util.getMillis();
		CameraRig.frame(Math.min(0.1F, (now - lockout$last) / 1000F));
		lockout$last = now;
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void lockout$hideHand(CallbackInfo ci) {
		if (CameraRig.shot() != null || CameraRig.onStage()) ci.cancel();
	}
}
