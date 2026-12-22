package dev.lockout.mixin;

import dev.lockout.game.Hooks;
import net.minecraft.advancements.triggers.UsedTotemTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UsedTotemTrigger.class)
abstract class UsedTotemTriggerMixin {
	@Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
	private void lockout$notice(ServerPlayer player, ItemStack stack, CallbackInfo ci) {
		Hooks.run(player, m -> m.onHappening(player, "use_totem"));
	}
}
