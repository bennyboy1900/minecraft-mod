package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.lockout.client.pillars.PillarsHud;
import dev.lockout.client.pillars.PillarsView;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The stage has no sky, the arenas of Lucky Pillars have one each. */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;skybox()Lnet/minecraft/world/level/dimension/DimensionType$Skybox;"))
	private DimensionType.Skybox lockout$sky(DimensionType.Skybox skybox) {
		if (!PillarsView.here()) return skybox;
		return PillarsHud.map().equals("abyss") ? DimensionType.Skybox.END : DimensionType.Skybox.OVERWORLD;
	}
}
