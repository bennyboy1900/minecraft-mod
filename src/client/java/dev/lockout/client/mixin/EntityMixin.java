package dev.lockout.client.mixin;

import dev.lockout.client.Movement;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** Faster or slower strokes for the own player. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@ModifyVariable(method = "moveRelative", at = @At("HEAD"), argsOnly = true)
	private float lockout$swim(float speed) {
		return (Object) this instanceof LocalPlayer player && player.isInWater() ? speed * Movement.swim() : speed;
	}
}
