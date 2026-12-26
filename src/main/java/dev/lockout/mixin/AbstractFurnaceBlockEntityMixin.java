package dev.lockout.mixin;

import dev.lockout.events.Mixer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ovens in a hurry do several steps in one tick, lazy ones leave some out. The fuel lasts for as many items as ever. */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class AbstractFurnaceBlockEntityMixin {
	@Unique
	private static boolean lockout$repeating;

	@Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
	private static void lockout$speed(ServerLevel level, BlockPos pos, BlockState state, AbstractFurnaceBlockEntity entity, CallbackInfo ci) {
		if (lockout$repeating) return;
		int steps = Mixer.oven(level);
		if (steps == 1) return;
		ci.cancel();
		lockout$repeating = true;
		try {
			// Every step may light the fire or let it go out.
			for (int i = 0; i < steps && !entity.isRemoved(); i++) AbstractFurnaceBlockEntity.serverTick(level, pos, level.getBlockState(pos), entity);
		} finally {
			lockout$repeating = false;
		}
	}
}
