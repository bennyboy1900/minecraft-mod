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
		dev.lockout.client.events.StrikeView.extract(entity, state);
		if (EventWorld.isShadow(entity.getId())) state.lightCoords = 0;
		if (dev.lockout.client.events.BackroomsView.pale(entity.getId())) state.lightCoords = net.minecraft.util.LightCoordsUtil.FULL_BRIGHT;
		if (entity instanceof net.minecraft.world.entity.player.Player && dev.lockout.client.events.Trip.lies(entity.getId())) {
			state.pose = net.minecraft.world.entity.Pose.SLEEPING;
			state.bedOrientation = null;
		}
	}

	/** Danger is painted red. */
	@ModifyExpressionValue(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getModelTint(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)I"))
	private int lockout$red(int tint, @Local(argsOnly = true) LivingEntityRenderState state) {
		int lost = dev.lockout.client.events.StrikeView.tint(state);
		if (lost != 0) return lost;
		int black = dev.lockout.client.events.DuoView.tint(state);
		if (black != 0) return black;
		int stone = dev.lockout.client.events.CrewView.tint(state);
		return state.outlineColor == EventBends.DANGER ? 0xFFFF4A38 : stone != 0 ? stone : tint;
	}

	/** A pig with the inside of a creeper. */
	@ModifyExpressionValue(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getWhiteOverlayProgress(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)F"))
	private float lockout$fuse(float white, @Local(argsOnly = true) LivingEntityRenderState state) {
		return Math.max(white, dev.lockout.client.events.SwapView.flash(state));
	}

	private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", shift = At.Shift.AFTER))
	private void lockout$lean(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state, @Local(argsOnly = true) com.mojang.blaze3d.vertex.PoseStack pose) {
		dev.lockout.client.events.Bodies.pose(state, pose);
		dev.lockout.client.events.HeroView.pose(state, pose);
		dev.lockout.client.events.HardwareView.pose(state, pose);
		dev.lockout.client.events.TossView.pose(state, pose);
		dev.lockout.client.events.ChainView.pose(state, pose);
		dev.lockout.client.events.ExoView.pose(state, pose);
		dev.lockout.client.events.BodyPowers.pose(state, pose);
		dev.lockout.client.events.SwapView.pose(state, pose);
	}

	/** From here on everything is drawn in the pixels of the model, whatever the size of the creature. */
	@Inject(method = SUBMIT, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 1, shift = At.Shift.AFTER))
	private void lockout$crawl(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state, @Local(argsOnly = true) com.mojang.blaze3d.vertex.PoseStack pose, @Local(argsOnly = true) net.minecraft.client.renderer.state.level.CameraRenderState camera) {
		dev.lockout.client.events.RagdollView.pose(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state, pose, camera.pos);
		dev.lockout.client.events.SickView.pose(state, pose);
		dev.lockout.client.events.GeneView.pose(state, pose);
		dev.lockout.client.events.CrawlView.pose(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state, pose);
	}

	/** Things in the hand and on the head hang on the same limbs. */
	@Inject(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
	private void lockout$limbs(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state) {
		dev.lockout.client.events.Bending.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.DreamView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.TempoView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.HardwareView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.FeastView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.MixerView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.Bodies.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.HeroView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.PiggyView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.TossView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.ChainView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.DuoView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.StrikeView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.SurfView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.RideView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.SkyView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.DroneView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.ExoView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.SickView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.CrawlView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.RagdollView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.FatView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.BodyPowers.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.SwapView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.events.GeneView.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
		dev.lockout.client.ui.gamble.MogPortrait.model(((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel(), state);
	}

	/** In the body of a monster nothing of the player is drawn but the face. */
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
	private void lockout$morph(net.minecraft.client.renderer.SubmitNodeCollector out, net.minecraft.client.model.Model<?> model, Object state, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.rendertype.RenderType type, int light, int overlay, int tint, net.minecraft.client.renderer.texture.UvMapping mapping, int outline, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		if (state instanceof LivingEntityRenderState living && dev.lockout.client.events.Morphs.is(living)) dev.lockout.client.events.Morphs.draw(living, pose, out, overlay);
		else if (state instanceof LivingEntityRenderState living) {
			if (dev.lockout.client.events.HeroView.draw(living, model, pose, out, light, overlay, tint, outline)) return;
			if (dev.lockout.client.events.DreamView.apart(living, model, pose, type)) return;
			int ghost = dev.lockout.client.events.DreamView.tint(living);
			original.call(out, model, state, pose, type, light, overlay, ghost != 0 ? ghost : tint, mapping, outline);
			if (ghost != 0) return;
			dev.lockout.client.events.FatView.skin(living, model, pose, out, light);
			dev.lockout.client.events.GeneView.skin(living, model, pose, out, light);
			dev.lockout.client.events.BodyPowers.skin(living, model, pose, out, light);
			dev.lockout.client.events.SickView.skin(living, model, pose, out, light);
		} else original.call(out, model, state, pose, type, light, overlay, tint, mapping, outline);
	}

	@ModifyExpressionValue(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;shouldRenderLayers(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Z"))
	private boolean lockout$naked(boolean layers, @Local(argsOnly = true) LivingEntityRenderState state) {
		return layers && !dev.lockout.client.events.Morphs.is(state) && !dev.lockout.client.events.DreamView.fallen(state) && !dev.lockout.client.events.DuoView.bare(state);
	}
}
