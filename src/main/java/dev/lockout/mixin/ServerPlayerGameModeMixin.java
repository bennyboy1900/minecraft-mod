package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.lockout.events.Regrowth;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;

/** A block that is mined, and whatever falls off with it. */
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
	@WrapMethod(method = "destroyBlock")
	private boolean lockout$destroy(BlockPos pos, Operation<Boolean> original) {
		Regrowth.destroys();
		try {
			return original.call(pos);
		} finally {
			Regrowth.destroyed();
		}
	}
}
