package dev.lockout.client.mixin;

import dev.lockout.client.CameraRig;
import dev.lockout.client.events.EventCamera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Advances the show camera once per frame and hides the hand while it is in use. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Shadow
	@Final
	private List<Identifier> requestedPostEffects;
	@Unique
	private long lockout$last;

	@Inject(method = "update", at = @At("HEAD"))
	private void lockout$frame(DeltaTracker deltaTracker, CallbackInfo ci) {
		long now = Util.getMillis();
		float seconds = Math.min(0.1F, (now - lockout$last) / 1000F);
		EventCamera.frame(seconds);
		CameraRig.frame(seconds);
		lockout$last = now;
	}

	/** The pictures of running events are added on the client only, so that everybody can switch them off. */
	@Inject(method = "update", at = @At("RETURN"))
	private void lockout$pictures(DeltaTracker deltaTracker, CallbackInfo ci) {
		EventCamera.addPictures(requestedPostEffects);
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void lockout$hideHand(CallbackInfo ci) {
		if (CameraRig.shot() != null || CameraRig.onStage()) ci.cancel();
	}
}
