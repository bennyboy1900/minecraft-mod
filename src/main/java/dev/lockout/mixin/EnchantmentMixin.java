package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.game.Marks;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Looting on a chestplate counts if the chestplate got it from the event that ignores the rules. */
@Mixin(Enchantment.class)
abstract class EnchantmentMixin {
	@WrapOperation(method = "getSlotItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/Enchantment;matchingSlot(Lnet/minecraft/world/entity/EquipmentSlot;)Z"))
	private boolean lockout$slot(Enchantment self, EquipmentSlot slot, Operation<Boolean> original, @Local(argsOnly = true) LivingEntity entity) {
		return original.call(self, slot) || Marks.wild(entity.getItemBySlot(slot), slot);
	}
}
