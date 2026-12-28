package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lockout.client.events.Forget;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** From outside and in the inventory the own hand is just as empty as in front of the eyes. */
@Mixin(ArmedEntityRenderState.class)
abstract class ArmedEntityRenderStateMixin {
	@WrapOperation(method = "extractArmedEntityRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemHeldByArm(Lnet/minecraft/world/entity/HumanoidArm;)Lnet/minecraft/world/item/ItemStack;"))
	private static ItemStack lockout$forgotten(LivingEntity entity, HumanoidArm arm, Operation<ItemStack> original) {
		ItemStack stack = original.call(entity, arm);
		return arm == entity.getMainArm() ? Forget.held(entity, stack) : stack;
	}
}
