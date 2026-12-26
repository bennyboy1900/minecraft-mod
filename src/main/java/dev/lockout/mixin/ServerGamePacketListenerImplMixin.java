package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Balloons, gliding and turned gravity keep players in the air for longer than the flight check of a server allows. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@ModifyReturnValue(method = "getMaximumFlyingTicks", at = @At("RETURN"))
	private int lockout$airtime(int original, Entity entity) {
		return entity instanceof ServerPlayer player && Hooks.ask(player, m -> true, false) ? Integer.MAX_VALUE : original;
	}

	@Inject(method = "handlePunch", at = @At("TAIL"))
	private void lockout$punch(ServerboundPunchPacket packet, CallbackInfo ci) {
		Hooks.punched(((ServerGamePacketListenerImpl) (Object) this).player);
	}

	/** Another slot, the other hand or a recipe out of the book. */
	@Inject(method = {"handleSetCarriedItem", "handlePlayerAction", "handlePlaceRecipe"}, at = @At("TAIL"))
	private void lockout$moved(CallbackInfo ci) {
		ServerPlayer player = ((ServerGamePacketListenerImpl) (Object) this).player;
		Hooks.run(player, m -> m.onInventory(player));
	}

	/** Some events make players faster than a server believes. */
	@ModifyReturnValue(method = "shouldCheckPlayerMovement", at = @At("RETURN"))
	private boolean lockout$fast(boolean original) {
		return original && !Hooks.ask(((ServerGamePacketListenerImpl) (Object) this).player, m -> m instanceof dev.lockout.events.EventsMode, false);
	}
}
