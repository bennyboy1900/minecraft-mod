package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.lockout.events.Regrowth;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remembers what is destroyed while everything grows back. */
@Mixin(Level.class)
abstract class LevelMixin {
	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"))
	private void lockout$changes(BlockPos pos, BlockState state, int flags, int limit, CallbackInfoReturnable<Boolean> info) {
		if (Regrowth.on() && (Object) this instanceof ServerLevel level) Regrowth.changes(level, pos, state);
	}

	@WrapMethod(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z")
	private boolean lockout$destroy(BlockPos pos, boolean drops, Entity breaker, int limit, Operation<Boolean> original) {
		if (!((Object) this instanceof ServerLevel)) return original.call(pos, drops, breaker, limit);
		Regrowth.destroys();
		try {
			return original.call(pos, drops, breaker, limit);
		} finally {
			Regrowth.destroyed();
		}
	}
}
