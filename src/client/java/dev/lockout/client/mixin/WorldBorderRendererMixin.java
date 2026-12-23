package dev.lockout.client.mixin;

import dev.lockout.client.pillars.PillarsView;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.state.level.WorldBorderRenderState;
import net.minecraft.world.level.border.BorderStatus;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The border of an arena is never far away. Its stripes only show close to it, or else they would cover the whole sky. */
@Mixin(WorldBorderRenderer.class)
abstract class WorldBorderRendererMixin {
	@Inject(method = "extract", at = @At("TAIL"))
	private void lockout$near(WorldBorder border, float partial, Vec3 camera, double distance, WorldBorderRenderState state, CallbackInfo info) {
		if (state.alpha <= 0 || !PillarsView.here()) return;
		double reach = border.getStatus() == BorderStatus.STATIONARY ? 10 : 26;
		state.alpha = Math.pow(Math.clamp(1 - border.getDistanceToBorder(camera.x, camera.z) / reach, 0, 1), 1.5);
	}
}
