package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.Lockout;
import dev.lockout.quiz.Studio;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Behind their desks everybody sees the whole hall of the quiz, also with a short view distance. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@ModifyReturnValue(method = "getPlayerViewDistance", at = @At("RETURN"))
	private int lockout$seeTheHall(int distance, ServerPlayer player) {
		return player.level().dimension() == Lockout.STAGE && player.getZ() > Studio.NEAR ? Math.max(distance, player.getZ() > 18000 ? dev.lockout.mole.Town.VIEW : Studio.VIEW) : distance;
	}
}
