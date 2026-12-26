package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import dev.lockout.game.Match;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.level.portal.TeleportTransition;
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

	/** Neither hunger nor fire nor lack of air goes on while the world waits for everybody. */
	@Inject(method = "doTick", at = @At("HEAD"), cancellable = true)
	private void lockout$halt(CallbackInfo ci) {
		if (dev.lockout.game.Halt.onServer()) ci.cancel();
	}

	@Inject(method = "drop(Z)V", at = @At("HEAD"), cancellable = true)
	private void lockout$allowDrop(boolean all, CallbackInfo ci) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		if (Hooks.ask(player, m -> m.allowDrop(player), true)) return;
		ci.cancel();
		// The client has already taken it out of the hand.
		player.containerMenu.sendAllDataToRemote();
	}

	@ModifyVariable(method = "giveExperiencePoints", at = @At("HEAD"), argsOnly = true)
	private int lockout$experience(int amount) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		return amount <= 0 ? amount : Hooks.ask(player, m -> m.experience(player, amount), amount);
	}

	/** Nobody wakes up at the spawn of the world, where the trailers are filmed. */
	@ModifyReturnValue(method = "findRespawnPositionAndUseSpawnBlock", at = @At("RETURN"))
	private TeleportTransition lockout$respawn(TeleportTransition usual) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		Match match = Match.of(player);
		return match == null ? usual : match.respawn(player, usual);
	}
}
