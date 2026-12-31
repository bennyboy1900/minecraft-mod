package dev.lockout.client.mixin.jade;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.events.BackroomsView;
import dev.lockout.client.events.RailgunView;
import dev.lockout.client.show.ShowView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The name of the wallpaper would sit right on the compass of the backrooms, and in space there is nothing to name. Whoever watches bots has the score up there. Without Jade this does nothing. */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.OverlayRenderer", remap = false)
abstract class OverlayRendererMixin {
	@Inject(method = "shouldShow", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
	private static void lockout$quiet(CallbackInfoReturnable<Boolean> info) {
		if (BackroomsView.inside() || RailgunView.filming() || RailgunView.scoped() || ShowView.on() || ClientMatch.is("warlord")) info.setReturnValue(false);
	}
}
