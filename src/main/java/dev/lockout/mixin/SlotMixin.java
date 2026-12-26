package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Marks;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.item.ItemStack;

/** Locked slots can neither be emptied nor swapped, and the watch of the tempo event stays with its player. */
@Mixin(Slot.class)
abstract class SlotMixin {
	@Shadow
	public abstract ItemStack getItem();

	@Shadow
	@Final
	public net.minecraft.world.Container container;

	@ModifyReturnValue(method = "mayPickup", at = @At("RETURN"))
	private boolean lockout$mayPickup(boolean original) {
		return original && !Marks.fixed(getItem());
	}

	/** The number keys put things into a slot without picking them up first. */
	@ModifyReturnValue(method = "mayPlace", at = @At("RETURN"))
	private boolean lockout$mayPlace(boolean original, ItemStack stack) {
		return original && !stack.is(Marks.TEMPO_WATCH) && !(Marks.homebound(stack) && !(container instanceof net.minecraft.world.entity.player.Inventory));
	}
}
