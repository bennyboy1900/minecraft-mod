package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.client.events.Bodies;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Last chance to change the limbs of a creature before they are drawn. */
@Mixin(ModelFeatureRenderer.class)
abstract class ModelFeatureRendererMixin {
	@Inject(method = "prepareModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
	private void lockout$body(CallbackInfo ci, @Local(argsOnly = true) ModelFeatureRenderer.Submit<?> submit) {
		dev.lockout.client.events.Bending.model(submit.model(), submit.state());
		dev.lockout.client.events.DreamView.model(submit.model(), submit.state());
		dev.lockout.client.events.TempoView.model(submit.model(), submit.state());
		dev.lockout.client.events.HardwareView.model(submit.model(), submit.state());
		dev.lockout.client.events.FeastView.model(submit.model(), submit.state());
		dev.lockout.client.events.MixerView.model(submit.model(), submit.state());
		Bodies.model(submit.model(), submit.state());
		dev.lockout.client.events.PiggyView.model(submit.model(), submit.state());
		dev.lockout.client.events.TossView.model(submit.model(), submit.state());
		dev.lockout.client.events.ChainView.model(submit.model(), submit.state());
		dev.lockout.client.events.DuoView.model(submit.model(), submit.state());
		dev.lockout.client.events.SurfView.model(submit.model(), submit.state());
		dev.lockout.client.events.RideView.model(submit.model(), submit.state());
		dev.lockout.client.events.SkyView.model(submit.model(), submit.state());
		dev.lockout.client.events.DroneView.model(submit.model(), submit.state());
		dev.lockout.client.events.ExoView.model(submit.model(), submit.state());
		dev.lockout.client.events.SickView.model(submit.model(), submit.state());
		dev.lockout.client.events.CrawlView.model(submit.model(), submit.state());
		dev.lockout.client.events.RagdollView.model(submit.model(), submit.state());
		dev.lockout.client.events.FatView.model(submit.model(), submit.state());
		dev.lockout.client.events.BodyPowers.model(submit.model(), submit.state());
		dev.lockout.client.events.StatView.model(submit.model(), submit.state());
		dev.lockout.client.events.HabitView.model(submit.model(), submit.state());
		dev.lockout.client.events.GeneView.model(submit.model(), submit.state());
		dev.lockout.client.ui.gamble.MogPortrait.model(submit.model(), submit.state());
	}

	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "prepareModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
	private void lockout$fat(net.minecraft.client.model.Model<?> model, com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer out, int light, int overlay, int color,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, @Local(argsOnly = true) ModelFeatureRenderer.Submit<?> submit) {
		if (!dev.lockout.client.events.FatView.draw(model, submit.state(), pose, out, light, overlay, color)) original.call(model, pose, out, light, overlay, color);
	}
}
