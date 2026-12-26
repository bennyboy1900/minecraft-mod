package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Halt;
import net.minecraft.world.TickRateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TickRateManager.class)
abstract class TickRateManagerMixin {
	/** The game itself never freezes players and what they ride. While everybody sits at a menu nobody may fall any further. */
	@ModifyReturnValue(method = "isEntityFrozen", at = @At("RETURN"))
	private boolean lockout$everybody(boolean original) {
		return original || Halt.on((TickRateManager) (Object) this);
	}
}
