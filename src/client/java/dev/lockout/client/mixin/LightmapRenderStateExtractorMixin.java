package dev.lockout.client.mixin;

import dev.lockout.client.tutorial.TutorialClient;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Night in a trailer is night in a film: blue, but nobody disappears in it. */
@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapRenderStateExtractorMixin {
	@Inject(method = "extract", at = @At("TAIL"))
	private void lockout$filmLight(LightmapRenderState state, float partialTicks, CallbackInfo info) {
		if (!TutorialClient.active()) return;
		state.brightness = Math.max(state.brightness, 1);
		state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, 0.3F);
	}
}
