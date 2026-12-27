package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.lockout.client.render.LobbyRenderer;
import dev.lockout.client.render.Warp;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sky stays far away, also when the picture is taken from outside, and it has no edge to a ground that is bent up. */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void lockout$stay(CallbackInfo ci) {
		Vec3 back = Warp.back();
		RenderSystem.getModelViewStack().pushMatrix().translate((float) back.x, (float) back.y, (float) back.z);
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void lockout$back(CallbackInfo ci) {
		RenderSystem.getModelViewStack().popMatrix();
	}

	/** The stage is a black room, but the island of the lobby floats under an evening sky. */
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;skybox()Lnet/minecraft/world/level/dimension/DimensionType$Skybox;"))
	private DimensionType.Skybox lockout$evening(DimensionType.Skybox skybox) {
		return LobbyRenderer.visible() || dev.lockout.client.mole.MoleView.here() ? DimensionType.Skybox.OVERWORLD : skybox;
	}

	/** Behind the clouds of a storm there is no sun and no star. */
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void lockout$storm(net.minecraft.client.multiplayer.ClientLevel level, float partial, net.minecraft.client.Camera camera, SkyRenderState state, CallbackInfo ci) {
		float storm = dev.lockout.client.events.TornadoView.gloom();
		if (storm <= 0) return;
		state.rainBrightness *= 1 - storm;
		state.starBrightness *= 1 - storm;
		Vector4f dusk = new Vector4f(state.sunriseAndSunsetColor);
		dusk.w *= 1 - storm;
		state.sunriseAndSunsetColor = dusk;
	}

	@ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/level/SkyRenderState;skyColor:Lorg/joml/Vector3fc;"))
	private Vector3fc lockout$haze(Vector3fc sky, SkyRenderState state, RenderPass pass, Vector4f fog) {
		float haze = Warp.sky();
		return haze <= 0 ? sky : new Vector3f(sky).lerp(new Vector3f(fog.x, fog.y, fog.z), haze);
	}
}
