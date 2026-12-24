package dev.lockout.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.events.WideView;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

/** Creatures pulled apart sideways, before they turn into the direction they look. */
@Mixin({LivingEntityRenderer.class, EnderDragonRenderer.class, EndCrystalRenderer.class})
abstract class WideRendererMixin {
	@Inject(method = "submit*", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER), require = 1)
	private void lockout$wide(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
		WideView.creature(pose);
	}
}
