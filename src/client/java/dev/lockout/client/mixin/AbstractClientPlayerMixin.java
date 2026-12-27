package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.client.events.HeroView;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Heroes wear their own skin. The real one is never touched, so it is back by itself. */
@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
	@ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
	private PlayerSkin lockout$hero(PlayerSkin real) {
		return HeroView.skin((Player) (Object) this, dev.lockout.client.mole.MoleView.skin((Player) (Object) this, real));
	}

	/** Cramps change the speed again and again. The picture must not pump along. */
	@ModifyReturnValue(method = "getFieldOfViewModifier", at = @At("RETURN"))
	private float lockout$cramp(float lens) {
		return (Object) this == net.minecraft.client.Minecraft.getInstance().player ? dev.lockout.client.events.SickView.lens(lens) : lens;
	}
}
