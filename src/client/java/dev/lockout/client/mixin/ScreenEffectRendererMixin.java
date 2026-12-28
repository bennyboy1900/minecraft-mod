package dev.lockout.client.mixin;

import dev.lockout.client.events.RailgunView;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
	/** Nothing burns in space, even if the body down there does. */
	@Inject(method = "submit", at = @At("HEAD"), cancellable = true)
	private void lockout$film(CallbackInfo info) {
		if (RailgunView.filming()) info.cancel();
	}
}
