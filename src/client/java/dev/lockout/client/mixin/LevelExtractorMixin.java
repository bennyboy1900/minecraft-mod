package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.lockout.client.render.Warp;
import dev.lockout.client.render.WorldLoad;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Clouds are one flat sheet. Next to a world that is rolled up they would look like a mistake. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;alpha(I)I", ordinal = 0))
	private int lockout$noClouds(int alpha) {
		return Warp.active() || WorldLoad.active() ? 0 : alpha;
	}
}
