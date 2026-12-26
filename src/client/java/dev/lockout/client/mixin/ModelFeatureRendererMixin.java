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
		dev.lockout.client.events.SurfView.model(submit.model(), submit.state());
		dev.lockout.client.events.CrawlView.model(submit.model(), submit.state());
	}
}
