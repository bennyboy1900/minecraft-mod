package dev.lockout.mixin;

import dev.lockout.events.Puppet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A spawner wakes up for the bots as well, not only for people. */
@Mixin(BaseSpawner.class)
abstract class BaseSpawnerMixin {
	@Shadow
	private int requiredPlayerRange;

	@Inject(method = "isNearPlayer", at = @At("RETURN"), cancellable = true)
	private void lockout$bots(Level level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() || !(level instanceof ServerLevel)) return;
		if (!level.getEntitiesOfClass(Puppet.class, new AABB(pos).inflate(requiredPlayerRange), Puppet::isAlive).isEmpty()) cir.setReturnValue(true);
	}
}
