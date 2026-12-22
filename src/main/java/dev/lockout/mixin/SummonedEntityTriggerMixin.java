package dev.lockout.mixin;

import dev.lockout.game.Hooks;
import net.minecraft.advancements.triggers.SummonedEntityTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SummonedEntityTrigger.class)
abstract class SummonedEntityTriggerMixin {
	@Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
	private void lockout$notice(ServerPlayer player, Entity entity, CallbackInfo ci) {
		Hooks.run(player, m -> m.onEntity(player, "summon", entity));
	}
}
