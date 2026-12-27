package dev.lockout.client.mixin;

import dev.lockout.client.quiz.QuizView;
import dev.lockout.client.quiz.StudioRenderer;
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
		if (QuizView.dims()) {
			// The lamps of the studio: darker for a reveal, and a breath of the colour of the moment.
			float bright = StudioRenderer.bright();
			int color = StudioRenderer.color();
			state.blockFactor *= 0.42F + 0.58F * bright;
			if (StudioRenderer.lonely()) {
				state.blockFactor *= 0.12F;
				state.ambientColor = new Vector3f(state.ambientColor).mul(0.12F);
				state.brightness = 0;
				state.nightVisionEffectIntensity = 0;
			}
			Vector3f tint = new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F);
			state.blockLightTint = new Vector3f(1, 1, 1).lerp(tint, 0.24F + 0.12F * (1 - bright));
			return;
		}
		if (QuizView.active()) {
			// Gloomy halls stay gloomy, but whoever fights there sees what bites.
			state.brightness = Math.max(state.brightness, 0.8F);
			state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, 0.22F);
			return;
		}
		if (dev.lockout.client.mole.MoleView.here()) {
			// Dusk, but nobody should have to turn up the brightness for it. When the lights go out, they do.
			float blind = dev.lockout.client.mole.MoleView.dark();
			state.brightness = Math.max(state.brightness, 1) * (1 - 0.7F * blind);
			state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, 0.32F * (1 - blind));
			state.blockFactor *= 1.12F - 0.6F * blind;
			return;
		}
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
		float storm = dev.lockout.client.events.TornadoView.gloom();
		if (storm > 0) {
			// Less daylight, and what is left of it is cold. Lightning brings it back for a moment.
			state.skyFactor *= 1 - 0.42F * storm * (1 - dev.lockout.client.events.TornadoView.flash());
			state.skyLightColor = new Vector3f(state.skyLightColor).mul(1 - 0.12F * storm, 1 - 0.05F * storm, 1);
		}
		if (!TutorialClient.active()) return;
		state.brightness = Math.max(state.brightness, 1);
		state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, 0.3F);
	}
}
