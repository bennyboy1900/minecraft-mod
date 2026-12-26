package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lockout.events.Regrowth;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lava that runs down into water. */
@Mixin(LavaFluid.class)
abstract class LavaFluidMixin {
	@WrapOperation(method = "spreadTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
	private boolean lockout$hardens(LevelAccessor level, BlockPos pos, BlockState state, Operation<Boolean> original) {
		if (Regrowth.on() && level instanceof ServerLevel server) Regrowth.hardens(server, pos);
		return original.call(level, pos, state);
	}
}
