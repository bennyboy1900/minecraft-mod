package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.lockout.client.events.SoundMix;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractSoundInstance.class)
abstract class AbstractSoundInstanceMixin {
	@Shadow
	@Final
	protected Identifier identifier;
	@Shadow
	@Final
	protected SoundSource source;

	/** While the sounds are mixed up, or the Goofy Pack is on, every sound is taken from a different drawer. What somebody has dubbed comes before all of that. */
	@ModifyExpressionValue(method = "resolveAndSelectSound", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundManager;getSoundEvent(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/sounds/WeighedSoundEvents;"))
	private WeighedSoundEvents lockout$mix(WeighedSoundEvents before) {
		return dev.lockout.client.events.DubView.swap(identifier, dev.lockout.client.events.GoofySounds.swap(identifier, SoundMix.swap(identifier, source, before)));
	}

	/** For somebody as small as an ant everything is slow, deep and huge. */
	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getPitch", at = @At("RETURN"))
	private float lockout$deep(float pitch) {
		return dev.lockout.client.events.HeroView.tiny(source) ? pitch * 0.62F : pitch;
	}

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getVolume", at = @At("RETURN"))
	private float lockout$huge(float volume) {
		volume = dev.lockout.client.events.DubView.volume(identifier, dev.lockout.client.events.GoofySounds.volume(identifier, volume));
		return dev.lockout.client.events.BangView.volume(source) * (dev.lockout.client.events.HeroView.tiny(source) ? volume * 1.35F : volume);
	}
}
