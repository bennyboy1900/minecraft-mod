package dev.lockout.mixin;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nobody tramples the fields on our stages, however much they jump around. */
@Mixin(FarmlandBlock.class)
abstract class FarmlandBlockMixin {
	@Inject(method = "fallOn", at = @At("HEAD"), cancellable = true)
	private void lockout$keep(Level level, BlockState state, BlockPos pos, Entity entity, double distance, CallbackInfo info) {
		if (level.dimension() == Lockout.STAGE) info.cancel();
	}
}
