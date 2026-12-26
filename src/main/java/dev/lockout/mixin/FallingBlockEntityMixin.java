package dev.lockout.mixin;

import dev.lockout.events.Regrowth;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sand above a hole that is going to close again. */
@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin {
	@Inject(method = "fall", at = @At("HEAD"))
	private static void lockout$falls(Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<FallingBlockEntity> info) {
		if (Regrowth.on() && level instanceof ServerLevel server) Regrowth.falls(server, pos, state);
	}
}
