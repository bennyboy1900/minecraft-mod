package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.game.Marks;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BiConsumer;

/** Enchantments of the event "Wild Magic" work on whatever they landed on. All other stacks keep the normal rules. */
@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
	@WrapOperation(method = "runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/Enchantment;matchingSlot(Lnet/minecraft/world/entity/EquipmentSlot;)Z"))
	private static boolean lockout$slot(Enchantment self, EquipmentSlot slot, Operation<Boolean> original, @Local(argsOnly = true) ItemStack stack) {
		return original.call(self, slot) || Marks.wild(stack, slot);
	}

	/** Attributes such as Swift Sneak or Efficiency: normal ones first, then those in an unusual slot. */
	@WrapMethod(method = "forEachModifier(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V")
	private static void lockout$modifiers(ItemStack stack, EquipmentSlot slot, BiConsumer<Holder<Attribute>, AttributeModifier> consumer, Operation<Void> original) {
		original.call(stack, slot, consumer);
		if (!Marks.wild(stack, slot)) return;
		EnchantmentHelper.runIterationOnItem(stack, (enchantment, level) -> {
			if (enchantment.value().matchingSlot(slot)) return;
			enchantment.value().getEffects(net.minecraft.world.item.enchantment.EnchantmentEffectComponents.ATTRIBUTES).forEach(e -> consumer.accept(e.attribute(), e.getModifier(level, slot)));
		});
	}
}
