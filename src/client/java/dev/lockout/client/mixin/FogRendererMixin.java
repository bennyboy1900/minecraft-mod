package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.client.events.EventBends;
import dev.lockout.client.events.EventCamera;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The dense fog of the event with the same name. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@ModifyReturnValue(method = "setupFog", at = @At("RETURN"))
	private FogData lockout$fog(FogData fog) {
		if (EventCamera.clear()) {
			fog.environmentalStart = fog.renderDistanceStart = 1000;
			fog.environmentalEnd = fog.renderDistanceEnd = 1200;
			return fog;
		}
		if (dev.lockout.client.events.Morphs.buried()) {
			fog.environmentalStart = fog.renderDistanceStart = 0.5F;
			fog.environmentalEnd = fog.renderDistanceEnd = 11;
			fog.skyEnd = fog.cloudEnd = 1;
			fog.color.set(0.16F, 0.13F, 0.11F, fog.color.w);
			return fog;
		}
		float deep = dev.lockout.client.events.DeepView.strength();
		if (deep > 0) {
			// Blue that swallows everything after a while, darker at night.
			float light = Math.max(0.22F, (fog.color.x + fog.color.y + fog.color.z) / 3);
			fog.environmentalStart = fog.renderDistanceStart = net.minecraft.util.Mth.lerp(deep, fog.renderDistanceStart, 1);
			fog.environmentalEnd = fog.renderDistanceEnd = Math.min(fog.renderDistanceEnd, net.minecraft.util.Mth.lerp(deep, fog.renderDistanceEnd, 58));
			fog.skyEnd = fog.cloudEnd = net.minecraft.util.Mth.lerp(deep, Math.max(16, fog.skyEnd), 12);
			fog.color.lerp(new org.joml.Vector4f(0.03F * light, 0.38F * light, 0.62F * light, fog.color.w), deep);
			return fog;
		}
		float dark = EventBends.haze();
		if (dark > 0) {
			fog.environmentalStart = fog.renderDistanceStart = 14;
			fog.environmentalEnd = fog.renderDistanceEnd = 46;
			fog.skyEnd = fog.cloudEnd = 1;
			fog.color.lerp(new org.joml.Vector4f(0.025F, 0.022F, 0.05F, fog.color.w), dark);
			return fog;
		}
		float sunk = dev.lockout.client.events.TsunamiView.under();
		if (sunk > 0) {
			// Brown and green, full of sand and air. One hardly sees the own hand in it.
			float light = Math.max(0.12F, (fog.color.x + fog.color.y + fog.color.z) / 3);
			fog.environmentalStart = fog.renderDistanceStart = net.minecraft.util.Mth.lerp(sunk, fog.renderDistanceStart, -3);
			fog.environmentalEnd = fog.renderDistanceEnd = net.minecraft.util.Mth.lerp(sunk, Math.min(fog.renderDistanceEnd, 64), 17);
			fog.skyEnd = fog.cloudEnd = 1;
			fog.color.lerp(new org.joml.Vector4f(0.1F * light, 0.3F * light, 0.31F * light, fog.color.w), sunk);
			return fog;
		}
		float storm = dev.lockout.client.events.StormSky.gloom();
		if (storm > 0) {
			// Grey from one end to the other. The clouds themselves are drawn over it.
			float light = Math.max(0.05F, (fog.color.x + fog.color.y + fog.color.z) / 3);
			fog.environmentalStart = Math.min(fog.environmentalStart, net.minecraft.util.Mth.lerp(storm, fog.renderDistanceEnd, 30));
			fog.environmentalEnd = Math.min(fog.environmentalEnd, net.minecraft.util.Mth.lerp(storm, fog.renderDistanceEnd * 1.5F, 260));
			fog.skyEnd = net.minecraft.util.Mth.lerp(storm, Math.min(fog.skyEnd, 512), 1);
			fog.cloudEnd = net.minecraft.util.Mth.lerp(storm, Math.min(fog.cloudEnd, 1024), 1);
			fog.color.lerp(new org.joml.Vector4f(0.6F * light, 0.61F * light, 0.65F * light, fog.color.w), storm);
		}
		float acid = dev.lockout.client.events.AcidView.strength();
		if (acid > 0) {
			float light = Math.max(0.14F, (fog.color.x + fog.color.y + fog.color.z) / 3);
			fog.environmentalStart = net.minecraft.util.Mth.lerp(acid, fog.environmentalStart, Math.min(fog.environmentalStart, 18));
			fog.environmentalEnd = net.minecraft.util.Mth.lerp(acid, fog.environmentalEnd, Math.min(fog.environmentalEnd, 150));
			fog.color.lerp(new org.joml.Vector4f(0.42F * light, 1.02F * light, 0.2F * light, fog.color.w), acid * 0.75F);
		}
		float t = EventCamera.fog();
		if (t <= 0) return fog;
		float far = Math.max(16, fog.renderDistanceEnd);
		fog.environmentalStart = Math.min(fog.environmentalStart, far + (0.5F - far) * t);
		fog.environmentalEnd = Math.min(fog.environmentalEnd, far + (13 - far) * t);
		fog.renderDistanceStart = Math.min(fog.renderDistanceStart, far + (5 - far) * t);
		fog.renderDistanceEnd = Math.min(fog.renderDistanceEnd, far + (15 - far) * t);
		fog.skyEnd = Math.min(fog.skyEnd, far + (13 - far) * t);
		fog.cloudEnd = Math.min(fog.cloudEnd, far + (13 - far) * t);
		float light = Math.max(0.16F, (fog.color.x + fog.color.y + fog.color.z) / 3 * 0.85F);
		fog.color.lerp(new org.joml.Vector4f(light, light * 1.02F, light * 1.05F, fog.color.w), t);
		return fog;
	}
}
