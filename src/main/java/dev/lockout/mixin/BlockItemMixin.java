package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
	@WrapMethod(method = "place")
	private InteractionResult lockout$place(BlockPlaceContext context, Operation<InteractionResult> original) {
		if (context.getPlayer() instanceof ServerPlayer p && !Hooks.ask(p, m -> m.allowPlace(p, context.getClickedPos()), true)) {
			// His screen has already taken the block out of his hand.
			p.containerMenu.sendAllDataToRemote();
			return InteractionResult.FAIL;
		}
		ItemStack before = context.getItemInHand().copy();
		InteractionResult result = original.call(context);
		if (result.consumesAction() && context.getPlayer() instanceof ServerPlayer player) Hooks.placed(player, context.getClickedPos(), before, context.getClickedFace());
		return result;
	}
}
