package dev.lockout.test.mixin;

import dev.lockout.manhunt.Sprint;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only for long pools of runs: cows and villagers nobody is anywhere near to cost more than half of the time. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
	private void lockoutTest$rest(Entity entity, CallbackInfo info) {
		if (Sprint.rests(entity)) info.cancel();
	}
}
