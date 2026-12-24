package dev.lockout.client.mixin;

import dev.lockout.client.ClientMatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.BlockDisplayEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Grass that flies through the air keeps the colour of its biome. The game would paint it the same green everywhere. */
@Mixin(DisplayRenderer.BlockDisplayRenderer.class)
abstract class BlockDisplayRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display$BlockDisplay;Lnet/minecraft/client/renderer/entity/state/BlockDisplayEntityRenderState;F)V", at = @At("TAIL"))
	private void lockout$tint(Display.BlockDisplay entity, BlockDisplayEntityRenderState state, float partial, CallbackInfo ci) {
		if (!ClientMatch.present || !ClientMatch.isEvents() || entity.blockRenderState() == null || state.blockModel.tintLayers().isEmpty()) return;
		var block = entity.blockRenderState().blockState();
		var sources = Minecraft.getInstance().getBlockColors().getTintSources(block);
		var layers = state.blockModel.tintLayers();
		for (int i = 0; i < Math.min(layers.size(), sources.size()); i++) {
			var source = sources.get(i);
			if (source != null) layers.set(i, source.colorInWorld(block, Minecraft.getInstance().level, BlockPos.containing(entity.position())));
		}
	}
}
