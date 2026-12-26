package dev.lockout.mixin;

import dev.lockout.events.ArrowRide;
import dev.lockout.events.GatlingBow;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A bow that has been shooting all the time does not shoot once more when it is let go, and one of them shoots its owner. */
@Mixin(BowItem.class)
abstract class BowItemMixin {
	@Inject(method = "releaseUsing", at = @At("HEAD"), cancellable = true)
	private void lockout$released(ItemStack bow, Level level, LivingEntity user, int left, CallbackInfoReturnable<Boolean> cir) {
		if (GatlingBow.released(bow, user)) cir.setReturnValue(false);
		else if (ArrowRide.shoot(bow, level, user, bow.getUseDuration(user) - left)) cir.setReturnValue(true);
	}
}
