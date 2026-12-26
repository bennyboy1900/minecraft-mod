package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.lockout.events.Mixer;
import dev.lockout.events.Regrowth;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin {
	/** The mixing desk also turns the size of explosions. */
	@ModifyVariable(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER), argsOnly = true)
	private float lockout$size(float radius, ServerLevel level) {
		return Mixer.blast(level, radius);
	}

	/** A crater can close again. */
	@WrapMethod(method = "interactWithBlocks")
	private void lockout$crater(List<BlockPos> blocks, Operation<Void> original) {
		Regrowth.destroys();
		try {
			original.call(blocks);
		} finally {
			Regrowth.destroyed();
		}
	}
}
