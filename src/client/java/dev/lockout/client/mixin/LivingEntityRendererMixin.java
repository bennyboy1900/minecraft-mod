package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.client.events.EventBends;
import dev.lockout.client.events.EventWorld;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import dev.lockout.events.Upside;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Players on the ceiling stand on their feet, and shadows are dark. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
	@ModifyExpressionValue(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;isEntityUpsideDown(Lnet/minecraft/world/entity/LivingEntity;)Z"))
	private boolean lockout$upsideDown(boolean original, @Local(argsOnly = true) LivingEntity entity) {
		return original || Upside.down(entity);
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void lockout$shadow(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
		if (EventWorld.isShadow(entity.getId())) state.lightCoords = 0;
		if (state instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState human && dev.lockout.client.events.ChairsView.seated(entity)) human.isPassenger = true;
		if (entity instanceof net.minecraft.world.entity.player.Player && dev.lockout.client.events.Trip.lies(entity.getId())) {
			state.pose = net.minecraft.world.entity.Pose.SLEEPING;
			state.bedOrientation = null;
		}
	}

	/** Danger is painted red. */
	@ModifyExpressionValue(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getModelTint(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)I"))
	private int lockout$red(int tint, @Local(argsOnly = true) LivingEntityRenderState state) {
		return state.outlineColor == EventBends.DANGER ? 0xFFFF4A38 : tint;
	}

	private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", shift = At.Shift.AFTER))
	private void lockout$lean(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state, @Local(argsOnly = true) com.mojang.blaze3d.vertex.PoseStack pose) {
		dev.lockout.client.events.Bodies.pose(state, pose);
	}

	/** Things in the hand and on the head hang on the same limbs. */
	@Inject(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
	private void lockout$limbs(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state) {
		dev.lockout.client.events.Bodies.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
	}
}
