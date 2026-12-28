package dev.lockout.test.mixin;

import dev.lockout.test.Rest;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a film is made only its own pictures are drawn. Everything else a picture does for the game still happens. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	public ClientLevel level;
	@Shadow
	@Final
	public GameRenderer gameRenderer;
	@Shadow
	@Final
	private DeltaTracker.Timer deltaTracker;

	@Shadow
	private void pick(float partialTicks) {
	}

	@Inject(method = "renderFrame", at = @At("HEAD"), cancellable = true)
	private void lockout$rest(boolean advanceGameTime, CallbackInfo info) {
		if (!Rest.on || level == null || ((Minecraft) (Object) this).player == null) return;
		level.update();
		gameRenderer.update(deltaTracker);
		pick(1);
		info.cancel();
	}
}
