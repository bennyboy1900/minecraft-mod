package dev.lockout.mixin;

import dev.lockout.events.Mixer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The mixing desk also turns the size of explosions. */
@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin {
	@ModifyVariable(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER), argsOnly = true)
	private float lockout$size(float radius, ServerLevel level) {
		return Mixer.blast(level, radius);
	}
}
