package dev.kilabor.mixin;

import dev.kilabor.play.Replay;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The dragon of a recording is the only one. */
@Mixin(EnderDragonFight.class)
abstract class EnderDragonFightMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void kilabor$still(CallbackInfo ci) {
		if (Replay.world) ci.cancel();
	}
}
