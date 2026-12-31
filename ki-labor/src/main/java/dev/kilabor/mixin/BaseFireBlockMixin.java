package dev.kilabor.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.kilabor.play.Lane;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Portals can be lit in the copies of the worlds as well. */
@Mixin(BaseFireBlock.class)
abstract class BaseFireBlockMixin {
	@ModifyExpressionValue(method = "inPortalDimension", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;dimension()Lnet/minecraft/resources/ResourceKey;"))
	private static ResourceKey<Level> kilabor$kind(ResourceKey<Level> key) {
		return Lane.canon(key);
	}
}
