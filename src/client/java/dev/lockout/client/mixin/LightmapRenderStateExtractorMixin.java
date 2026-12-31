package dev.lockout.client.mixin;

import dev.lockout.client.tutorial.TutorialClient;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Night in a trailer is night in a film: blue, but nobody disappears in it. */
@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapRenderStateExtractorMixin {
	@Inject(method = "extract", at = @At("TAIL"))
	private void lockout$filmLight(LightmapRenderState state, float partialTicks, CallbackInfo info) {
		if (dev.lockout.client.events.HeroView.nocturnal()) {
			state.brightness = Math.max(state.brightness, 1);
			state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, 0.75F);
			return;
		}
		float night = dev.lockout.client.events.DroneView.night();
		if (night > 0) {
			// The camera of a drone finds its way through a cave.
			state.brightness = Math.max(state.brightness, night);
			state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, 0.55F * night);
			return;
		}
		float storm = dev.lockout.client.events.StormSky.gloom();
		if (storm > 0) {
			// Less daylight, and what is left of it is cold. Lightning brings it back for a moment.
			state.skyFactor *= 1 - 0.42F * storm * (1 - dev.lockout.client.events.StormSky.flash());
			state.skyLightColor = new Vector3f(state.skyLightColor).mul(1 - 0.12F * storm, 1 - 0.05F * storm, 1);
		}
		if (!TutorialClient.active()) return;
		state.brightness = Math.max(state.brightness, 1);
		state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, 0.3F);
	}
}
