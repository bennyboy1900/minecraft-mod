package dev.lockout.client.mixin;

import dev.lockout.client.render.WorldEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Outlines only the player with Hunter's Vision can see. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void lockout$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (WorldEffects.glows(entity.getId())) cir.setReturnValue(true);
	}
}
