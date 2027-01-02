package dev.kilabor.client.mixin;

import dev.kilabor.client.Follow;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The name of the one in the picture stands in the corner already. In a tunnel it would cover half of it. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
	private void kilabor$name(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> info) {
		if (Follow.followed(entity)) info.setReturnValue(false);
	}
}
