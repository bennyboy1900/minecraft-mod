package dev.kilabor.client.mixin;

import dev.kilabor.client.Follow;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nobody sees his own head from the inside. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void kilabor$inside(Entity entity, Frustum frustum, double x, double y, double z, float part, CallbackInfoReturnable<Boolean> info) {
		if (Follow.inside(entity)) info.setReturnValue(false);
	}
}
