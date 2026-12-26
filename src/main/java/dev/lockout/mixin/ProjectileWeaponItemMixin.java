package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.events.HomingBow;
import dev.lockout.events.MagicBow;
import dev.lockout.events.SwapBow;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The bows of the events shoot arrows of their own: some find their way alone, some trade places. */
@Mixin(ProjectileWeaponItem.class)
abstract class ProjectileWeaponItemMixin {
	@Inject(method = "createProjectile", at = @At("HEAD"), cancellable = true)
	private void lockout$homing(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean crit, CallbackInfoReturnable<Projectile> info) {
		Projectile arrow = HomingBow.shoot(level, shooter, weapon, ammo, crit);
		if (arrow == null) arrow = SwapBow.shoot(level, shooter, weapon, ammo, crit);
		if (arrow != null) info.setReturnValue(arrow);
	}

	/** Under a spell the arrows stay in the pocket. */
	@ModifyVariable(method = "useAmmo", at = @At("HEAD"), argsOnly = true)
	private static boolean lockout$endless(boolean infinite, ItemStack weapon) {
		return infinite || MagicBow.endless(weapon);
	}

	@ModifyExpressionValue(method = "shoot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ProjectileWeaponItem;getDurabilityUse(Lnet/minecraft/world/item/ItemStack;)I"))
	private int lockout$unworn(int wear, @Local(argsOnly = true) ItemStack weapon) {
		return MagicBow.endless(weapon) ? 0 : wear;
	}
}
