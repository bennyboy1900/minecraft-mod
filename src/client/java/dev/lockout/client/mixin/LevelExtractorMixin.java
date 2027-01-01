package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.lockout.client.CameraRig;
import dev.lockout.client.render.Warp;
import dev.lockout.client.render.WorldLoad;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clouds are one flat sheet. Next to a world that is rolled up they would look like a mistake. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;alpha(I)I", ordinal = 0))
	private int lockout$noClouds(int alpha) {
		return Warp.active() || WorldLoad.active() || dev.lockout.client.events.MapsView.on() ? 0 : (int) (alpha * (1 - dev.lockout.client.events.SkyView.hidden()));
	}

	/** A camera that goes through the ground on purpose must not have earth in front of the lens. */
	@Inject(method = "getViewBlockingState", at = @At("HEAD"), cancellable = true)
	private static void lockout$free(CallbackInfoReturnable<BlockState> info) {
		if (CameraRig.shot() != null || dev.lockout.client.events.Morphs.buried()) info.setReturnValue(null);
	}
}
