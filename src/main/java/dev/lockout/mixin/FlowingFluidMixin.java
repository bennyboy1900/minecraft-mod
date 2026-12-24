package dev.lockout.mixin;

import dev.lockout.world.TempBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Water of an event stands where the event has put it, otherwise some of it would stay behind. */
@Mixin(FlowingFluid.class)
abstract class FlowingFluidMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void lockout$still(ServerLevel level, BlockPos pos, BlockState block, FluidState fluid, CallbackInfo ci) {
		if (TempBlocks.still(level, pos)) ci.cancel();
	}
}
