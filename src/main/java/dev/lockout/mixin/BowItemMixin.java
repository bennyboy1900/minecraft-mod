package dev.lockout.mixin;

import dev.lockout.events.ArrowRide;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** One of the bows shoots its owner. */
@Mixin(BowItem.class)
abstract class BowItemMixin {
	@Inject(method = "releaseUsing", at = @At("HEAD"), cancellable = true)
	private void lockout$ride(ItemStack bow, Level level, LivingEntity shooter, int left, CallbackInfoReturnable<Boolean> info) {
		if (ArrowRide.shoot(bow, level, shooter, bow.getUseDuration(shooter) - left)) info.setReturnValue(true);
	}
}
