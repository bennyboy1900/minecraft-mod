package dev.lockout.client.ui;

import dev.lockout.Sounds;
import dev.lockout.client.ClientOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Every own sound goes through here, so that one volume setting covers them all. */
public final class UiSounds {
	private UiSounds() {
	}

	public static void hover() {
		play(Sounds.HOVER, 1, 0.35F);
	}

	public static void click() {
		play(Sounds.CLICK, 1, 0.6F);
	}

	public static void play(CompoundTag tag) {
		SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(tag.getStringOr("id", "")));
		if (sound != null) play(sound, tag.getFloatOr("pitch", 1), tag.getFloatOr("volume", 1));
	}

	public static void play(SoundEvent sound, float pitch, float volume) {
		float loud = volume * ClientOptions.get().effectVolume / 100F;
		if (loud > 0) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), pitch, loud));
	}
}
