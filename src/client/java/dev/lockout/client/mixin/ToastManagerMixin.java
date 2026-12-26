package dev.lockout.client.mixin;

import dev.lockout.client.pillars.PillarsView;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Random items unlock a recipe every few seconds, and that notice would cover the list of players. */
@Mixin(ToastManager.class)
abstract class ToastManagerMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void lockout$noRecipes(Toast toast, CallbackInfo info) {
		if (toast instanceof RecipeToast && PillarsView.here() || dev.lockout.client.mole.MoleView.here()) info.cancel();
	}
}
