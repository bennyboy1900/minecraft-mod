package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.client.events.TempoView;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;

/** A fast world sounds high, a slow one deep, and what already plays follows. */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin implements TempoView.Pitched {
	@Shadow
	@Final
	private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

	@Shadow
	private float calculatePitch(SoundInstance instance) {
		throw new AssertionError();
	}

	@ModifyReturnValue(method = "calculatePitch", at = @At("RETURN"))
	private float lockout$tempo(float usual, SoundInstance instance) {
		return instance.getSource() == SoundSource.UI ? usual : TempoView.pitch(usual);
	}

	@Override
	public void lockout$repitch() {
		instanceToChannel.forEach((instance, handle) -> {
			// A sound that is still waiting for its turn gets the right pitch when it starts.
			if (instance.getSound() == null) return;
			float pitch = calculatePitch(instance);
			handle.execute(channel -> channel.setPitch(pitch));
		});
	}
}
