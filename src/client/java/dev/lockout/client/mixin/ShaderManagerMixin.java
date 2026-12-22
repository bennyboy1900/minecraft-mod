package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.Lockout;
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
}
