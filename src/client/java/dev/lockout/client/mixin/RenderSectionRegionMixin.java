package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.client.render.WorldLoad;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Leaves out what has not been loaded yet in the event about a loading world. */
@Mixin(RenderSectionRegion.class)
abstract class RenderSectionRegionMixin {
	@ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
	private BlockState lockout$state(BlockState state, @Local(argsOnly = true) BlockPos pos) {
		return WorldLoad.active() && WorldLoad.missing(pos.getX(), pos.getY(), pos.getZ()) ? WorldLoad.air() : state;
	}

	@ModifyReturnValue(method = "getFluidState", at = @At("RETURN"))
	private FluidState lockout$fluid(FluidState state, @Local(argsOnly = true) BlockPos pos) {
		return WorldLoad.active() && WorldLoad.missing(pos.getX(), pos.getY(), pos.getZ()) ? Fluids.EMPTY.defaultFluidState() : state;
	}
}
