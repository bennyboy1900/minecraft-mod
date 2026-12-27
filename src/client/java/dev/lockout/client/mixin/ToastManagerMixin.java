package dev.lockout.client.mixin;

import dev.lockout.client.events.NanoView;
import dev.lockout.client.pillars.PillarsView;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Random items unlock a recipe every few seconds, and that notice would cover the list of players. */
@Mixin(ToastManager.class)
abstract class ToastManagerMixin {
	@Shadow
	@Final
	private List<?> visibleToasts;

	/** The panel of the bots hangs in the same corner and makes room. */
	@Inject(method = "update", at = @At("TAIL"))
	private void lockout$count(CallbackInfo info) {
		NanoView.toasts = visibleToasts.size();
	}

	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void lockout$noRecipes(Toast toast, CallbackInfo info) {
		if (toast instanceof RecipeToast && PillarsView.here() || dev.lockout.client.mole.MoleView.here()) info.cancel();
	}
}
