package dev.lockout.client.mixin;

import dev.lockout.client.CameraRig;
import dev.lockout.client.events.EventCamera;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.lockout.client.render.Warp;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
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
	@Unique
	private final Matrix4f lockout$projection = new Matrix4f();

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

	/** Before the matrix goes to the graphics card. Sodium takes its copy from the same one. */
	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;", ordinal = 0))
	private void lockout$bend(CallbackInfo ci, @Local(ordinal = 0) Matrix4f projection) {
		lockout$projection.set(projection);
		Warp.projection(projection);
	}

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V"))
	private void lockout$world(LevelRenderer level, GraphicsResourceAllocator pool, boolean outline, CameraRenderState camera, GpuBufferSlice fog, boolean depth, Operation<Void> original) {
		Matrix4f before = new Matrix4f(camera.viewRotationMatrix);
		Matrix4f view = new Matrix4f(before);
		Warp.view(camera.viewRotationMatrix, camera.pos);
		try {
			original.call(level, pool, outline, camera, fog, depth);
		} finally {
			camera.viewRotationMatrix.set(before);
		}
		dev.lockout.client.events.PrismView.picture(lockout$projection, new Matrix4f(camera.projectionMatrix), view, camera.pos);
		dev.lockout.client.events.RailgunView.picture(lockout$projection, new Matrix4f(camera.projectionMatrix), view, camera.pos);
	}

	/** The world is finished, nothing lies on top of it yet. */
	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void lockout$small(CallbackInfo ci) {
		dev.lockout.client.events.CrewView.capture();
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void lockout$hideHand(CallbackInfo ci) {
		if (CameraRig.shot() != null || CameraRig.onStage() || dev.lockout.client.events.Morphs.armless() || dev.lockout.client.events.BackroomsView.inside() && !dev.lockout.client.events.BackroomsView.eating()) ci.cancel();
	}

	/** From up there nothing can be reached, so nothing gets a frame. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "shouldRenderBlockOutline", at = @At("RETURN"))
	private boolean lockout$noFrame(boolean original) {
		return original && !dev.lockout.client.events.DroneView.flying() && !dev.lockout.client.events.SkyView.flying();
	}
}
