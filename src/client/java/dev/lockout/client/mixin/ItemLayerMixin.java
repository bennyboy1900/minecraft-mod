package dev.lockout.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.events.HabitView;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A weapon that is hot from waiting. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class ItemLayerMixin {
	@Shadow
	private ItemQuads quads;

	@Inject(method = "submit", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
	private void lockout$heat(PoseStack pose, SubmitNodeCollector out, int light, int overlay, int outline, CallbackInfo ci) {
		HabitView.item(pose, out, quads);
	}
}
