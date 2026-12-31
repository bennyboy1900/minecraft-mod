package dev.lockout.client.events;

import dev.lockout.Lockout;
import dev.lockout.client.ClientOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** The narrator of the random event, in the language of the text on the screen. */
final class RoastVoice {
	private static Track voice;

	private RoastVoice() {
	}

	/** Without a recording nothing is played. */
	static void say(String line) {
		if (voice != null) voice.leaving = true;
		voice = null;
		Minecraft client = Minecraft.getInstance();
		String language = client.getLanguageManager().getSelected().startsWith("de") ? "de" : "en";
		Identifier id = Lockout.id("voice.roast." + language + "." + line);
		if (client.getSoundManager().getSoundEvent(id) == null) return;
		voice = new Track(id);
		client.getSoundManager().play(voice);
	}

	private static final class Track extends AbstractTickableSoundInstance {
		private boolean leaving;
		private float level = 1;

		private Track(Identifier sound) {
			super(SoundEvent.createVariableRangeEvent(sound), SoundSource.VOICE, SoundInstance.createUnseededRandom());
			relative = true;
			attenuation = Attenuation.NONE;
			volume = loud();
		}

		private float loud() {
			return Math.max(0.0001F, level * ClientOptions.get().voiceVolume / 100F);
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			if (leaving) level = Math.max(0, level - 0.1F);
			volume = loud();
			if (leaving && level <= 0) stop();
		}
	}
}
