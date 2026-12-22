package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Marks;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.item.ItemStack;

/** Locked slots can neither be emptied nor swapped. */
@Mixin(Slot.class)
abstract class SlotMixin {
	@Shadow
	public abstract ItemStack getItem();

	@ModifyReturnValue(method = "mayPickup", at = @At("RETURN"))
	private boolean lockout$mayPickup(boolean original) {
		return original && !Marks.locked(getItem());
	}
}
