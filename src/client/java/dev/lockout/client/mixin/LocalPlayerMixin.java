package dev.lockout.client.mixin;

import dev.lockout.client.ClientMatch;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
	/** After a far teleport the ground may still be on its way. Without this the player sinks through it. */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void lockout$waitForGround(CallbackInfo ci) {
		LocalPlayer player = (LocalPlayer) (Object) this;
		if (ClientMatch.present && !player.level().hasChunkAt(player.blockPosition())) {
			player.setDeltaMovement(0, 0, 0);
			ci.cancel();
			return;
		}
		dev.lockout.client.events.Slabs.carry(player);
	}

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "isSprintingPossible", at = @At("RETURN"))
	private boolean lockout$walkOnly(boolean original) {
		return original && !dev.lockout.client.events.CouncilView.banned("sprint") && !dev.lockout.client.events.SickView.breathless();
	}

	/** Whoever digs through stone is not pushed out of it. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "suffocatesAt", at = @At("RETURN"))
	private boolean lockout$dig(boolean original) {
		return original && !dev.lockout.events.Phase.on((LocalPlayer) (Object) this);
	}
}
