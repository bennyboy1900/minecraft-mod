package dev.lockout.client.quiz;

import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** The mixing desk: host, music and audience. Whoever is more important pushes the others down. */
public final class QuizSound {
	private static Track voice, music;
	private static String playing = "";

	private QuizSound() {
	}

	static void clear() {
		stop(voice);
		stop(music);
		voice = music = null;
		playing = "";
	}

	private static void stop(Track track) {
		if (track != null) track.leaving = true;
	}

	static boolean speaking() {
		return voice != null && !voice.leaving && Minecraft.getInstance().getSoundManager().isActive(voice);
	}

	static void say(String line) {
		stop(voice);
		voice = null;
		if (line.isEmpty() || !ClientMatch.settings.on("qz_voice")) return;
		voice = start(Lockout.id("voice." + line), SoundSource.VOICE, false, 1);
	}

	/** The noise belongs to the number of people who sit there. */
	static void crowd(String mood, float power) {
		int percent = ClientMatch.settings.getInt("qz_crowd");
		if (percent == 0) return;
		start(Lockout.id("quiz.crowd." + mood), SoundSource.PLAYERS, false, Math.clamp((0.35F + 0.65F * power) * (0.55F + 0.45F * percent / 100F), 0.1F, 1));
	}

	/** One bed for every mood of the show. */
	static void tick() {
		if (!QuizView.active()) {
			if (music != null) clear();
			return;
		}
		Minecraft.getInstance().getMusicManager().stopPlaying();
		String wanted = QuizView.data().getStringOr("music", "talk");
		if (!wanted.equals(playing)) {
			stop(music);
			playing = wanted;
			music = wanted.equals("silence") ? null : start(Lockout.id("music.quiz." + wanted), SoundSource.MUSIC, true, 1);
		}
	}

	private static Track start(Identifier sound, SoundSource source, boolean loop, float power) {
		Track track = new Track(sound, source, loop, power);
		Minecraft.getInstance().getSoundManager().play(track);
		return track;
	}

	private static final class Track extends AbstractTickableSoundInstance {
		private final float power;
		private boolean leaving;
		private float level;

		private Track(Identifier sound, SoundSource source, boolean loop, float power) {
			super(SoundEvent.createVariableRangeEvent(sound), source, SoundInstance.createUnseededRandom());
			this.power = power;
			looping = loop;
			relative = true;
			attenuation = Attenuation.NONE;
			level = source == SoundSource.MUSIC ? 0 : 1;
			volume = loud();
		}

		private float loud() {
			ClientOptions o = ClientOptions.get();
			int setting = source == SoundSource.VOICE ? o.voiceVolume : source == SoundSource.MUSIC ? o.musicVolume : o.effectVolume;
			return Math.max(0.0001F, level * power * setting / 100F);
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			float goal = leaving ? 0 : source == SoundSource.VOICE ? 1 : source == SoundSource.MUSIC ? speaking() ? 0.22F : 0.6F : speaking() ? 0.5F : 1;
			float step = leaving ? 0.1F : 0.05F;
			level = goal > level ? Math.min(goal, level + step) : Math.max(goal, level - step);
			volume = loud();
			if (leaving && level <= 0) stop();
		}
	}
}
