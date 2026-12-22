package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class ItemStackMixin {
	@ModifyReturnValue(method = "processDurabilityChange", at = @At("RETURN"))
	private int lockout$durability(int original, int amount, ServerLevel level, ServerPlayer player) {
		if (player == null || original <= 0) return original;
		return Hooks.ask(player, m -> m.durability(player, (ItemStack) (Object) this, original), original);
	}
}
