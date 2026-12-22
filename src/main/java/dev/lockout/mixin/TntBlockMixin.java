package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TntBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TntBlock.class)
abstract class TntBlockMixin {
	@ModifyReturnValue(method = "prime(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"))
	private static boolean lockout$primed(boolean primed, Level level, BlockPos pos, LivingEntity source, ItemStack stack) {
		if (!primed || level.isClientSide()) return primed;
		if (source instanceof ServerPlayer player) {
			Hooks.happened(player, "ignite_tnt");
		} else if (source == null && level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 12, false) instanceof ServerPlayer player) {
			// Redstone has no owner, so whoever stands next to it gets the credit.
			Hooks.happened(player, "ignite_tnt");
		}
		return true;
	}
}
