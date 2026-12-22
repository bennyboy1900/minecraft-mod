package dev.lockout.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.game.Hooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class EntityMixin {
	@ModifyReturnValue(method = "getMaxAirSupply", at = @At("RETURN"))
	private int lockout$air(int original) {
		// Also asked while the player object is still being created, before it has a level or a connection.
		if (!((Object) this instanceof ServerPlayer player) || player.connection == null) return original;
		return (int) (original * Hooks.ask(player, m -> m.lungs(player), 1F));
	}
}
