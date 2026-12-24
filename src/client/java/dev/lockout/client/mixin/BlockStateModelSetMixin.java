package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.client.render.Plastic;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Every block passes here on its way into the picture, with Sodium as well. */
@Mixin(BlockStateModelSet.class)
abstract class BlockStateModelSetMixin {
	@ModifyReturnValue(method = "get", at = @At("RETURN"))
	private BlockStateModel lockout$plastic(BlockStateModel model, @Local(argsOnly = true) BlockState state) {
		return Plastic.wrap(state, model);
	}
}
