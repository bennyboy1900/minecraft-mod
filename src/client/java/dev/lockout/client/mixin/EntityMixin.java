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

	/** Pieces of the world that fly are as solid for the own player as the ground they were. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"))
	private net.minecraft.world.phys.Vec3 lockout$slabs(net.minecraft.world.phys.Vec3 way) {
		return (Object) this instanceof LocalPlayer player && dev.lockout.client.events.Slabs.any() ? dev.lockout.client.events.Slabs.stop(player.getBoundingBox(), way) : way;
	}
}
