package dev.lockout.client.mixin;

import dev.lockout.client.render.WorldEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lockout.client.events.Hands;
import net.minecraft.client.KeyMapping;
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
		if (WorldEffects.glows(entity.getId()) || dev.lockout.client.events.HeroView.echo(entity)) cir.setReturnValue(true);
	}

	/** Some events take the hands away, or give them to somebody else. */
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z"))
	private boolean lockout$click(KeyMapping key, Operation<Boolean> original) {
		return Hands.click(key, original.call(key));
	}

	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
	private boolean lockout$held(KeyMapping key, Operation<Boolean> original) {
		return Hands.held(key, original.call(key));
	}
}
