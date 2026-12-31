package dev.lockout.client.mixin;

import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Dolls in a screen never tick, so somebody has to dress them by hand. */
@Mixin(ClientMannequin.class)
public interface ClientMannequinMixin {
	@Invoker("setSkin")
	void lockout$dress(PlayerSkin skin);
}
