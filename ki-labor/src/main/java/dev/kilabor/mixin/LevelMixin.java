package dev.kilabor.mixin;

import dev.kilabor.play.Lane;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Level.class)
abstract class LevelMixin {
	/** Furnaces and spawners only do what has been recorded. */
	@Inject(method = "tickBlockEntities", at = @At("HEAD"), cancellable = true)
	private void kilabor$still(CallbackInfo ci) {
		if (Lane.still((Level) (Object) this)) ci.cancel();
	}
}
