package dev.lockout.client.mixin;

import dev.lockout.client.events.BackroomsView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The way into the rooms of the events is a cut to black, not a loading screen. */
@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void lockout$black(GuiGraphicsExtractor graphics, CallbackInfo info) {
		if (!BackroomsView.covers()) return;
		graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF050400);
		info.cancel();
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void lockout$quiet(GuiGraphicsExtractor graphics, CallbackInfo info) {
		if (BackroomsView.covers()) info.cancel();
	}
}
