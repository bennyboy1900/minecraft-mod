package dev.kilabor.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kilabor.client.Follow;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The picture never has more than 20 ticks a second, and it lets nobody move his legs faster than a runner does. With the
 * time turned up everybody would glide over the ground in slow motion. The legs keep up with the way he really makes.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@ModifyExpressionValue(method = "updateWalkAnimation", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F"))
	private float kilabor$legs(float speed, float distance) {
		LivingEntity me = (LivingEntity) (Object) this;
		return me.level().isClientSide() && Follow.hurries() ? Math.min(distance * 4, 5) : speed;
	}
}
