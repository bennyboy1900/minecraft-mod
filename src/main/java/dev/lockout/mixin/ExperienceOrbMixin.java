package dev.lockout.mixin;

import dev.lockout.events.LevelUp;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What was knocked out of a player lies where it fell and has to be fetched. */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
	@Inject(method = "followNearbyPlayer", at = @At("HEAD"), cancellable = true)
	private void lockout$lies(CallbackInfo ci) {
		if (!LevelUp.LOOSE.isEmpty() && LevelUp.LOOSE.contains(((Entity) (Object) this).getUUID())) ci.cancel();
	}

	@Inject(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;)Z", at = @At("HEAD"), cancellable = true)
	private void lockout$alone(ExperienceOrb other, CallbackInfoReturnable<Boolean> cir) {
		if (!LevelUp.LOOSE.isEmpty() && (LevelUp.LOOSE.contains(other.getUUID()) || LevelUp.LOOSE.contains(((Entity) (Object) this).getUUID()))) cir.setReturnValue(false);
	}
}
