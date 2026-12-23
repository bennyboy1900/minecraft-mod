package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.Lockout;
import dev.lockout.client.render.Warp;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A graphics driver that rejects one of our pictures only loses that picture. Vanilla would leave the world. */
@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	@WrapOperation(method = "getPostChain", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderManager;tryTriggerRecovery(Ljava/lang/Exception;)V"))
	private void lockout$stay(ShaderManager self, Exception exception, Operation<Void> original, @Local(argsOnly = true) Identifier id) {
		if (!id.getNamespace().equals(Lockout.MOD_ID)) original.call(self, exception);
	}

	/** Every shader of the world learns to bend it. */
	@ModifyExpressionValue(method = "loadShader", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
	private static String lockout$bend(String source, @Local(argsOnly = true) Identifier location) {
		return location.getPath().endsWith(".vsh") ? Warp.patch(location.getPath().substring(0, location.getPath().length() - 4), source) : source;
	}

	@ModifyExpressionValue(method = "loadInclude", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
	private static String lockout$depth(String source) {
		return Warp.patchInclude(source);
	}
}
