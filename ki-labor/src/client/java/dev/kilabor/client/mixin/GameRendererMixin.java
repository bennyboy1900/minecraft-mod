package dev.kilabor.client.mixin;

import dev.kilabor.client.LabWorld;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** As long as only the numbers are on the screen nobody has to draw the world behind them. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@ModifyVariable(method = "extract", at = @At("HEAD"), argsOnly = true)
	private boolean kilabor$passive(boolean world) {
		return world && !LabWorld.passive();
	}
}
