package dev.lockout.mixin;

import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@Inject(method = "awardStat(Lnet/minecraft/stats/Stat;I)V", at = @At("HEAD"))
	private void lockout$onStat(Stat<?> stat, int count, CallbackInfo ci) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		Hooks.run(player, m -> m.onStat(player, stat, count));
	}

	@ModifyVariable(method = "giveExperiencePoints", at = @At("HEAD"), argsOnly = true)
	private int lockout$experience(int amount) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		return amount <= 0 ? amount : Hooks.ask(player, m -> m.experience(player, amount), amount);
	}
}
