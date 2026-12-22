package dev.lockout.client;

import dev.lockout.Sounds;
import dev.lockout.core.GameState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Own music for lobby, auction and ceremony. In the survival world the game plays its own. */
final class StageMusic {
	private static Track current;

	private StageMusic() {
	}

	static void tick(Minecraft client) {
		SoundEvent wanted = client.level != null && ClientMatch.present && ClientOptions.get().musicVolume > 0 ? forState(ClientMatch.state) : null;
		if (current != null && !client.getSoundManager().isActive(current) && current.age > 40) current = null;
		if (current != null && current.event != wanted) {
			current.leaving = true;
			current = null;
		}
		if (wanted == null) return;
		client.getMusicManager().stopPlaying();
		if (current == null) {
			current = new Track(wanted);
			client.getSoundManager().play(current);
		}
	}

	private static SoundEvent forState(GameState state) {
		return switch (state) {
			case LOBBY -> Sounds.MUSIC_LOBBY;
			case AUCTION_INTRO, AUCTION_REVEAL, AUCTION_BIDDING, AUCTION_RESULT, LOADOUT_RECAP, BOARD_PREVIEW -> Sounds.MUSIC_AUCTION;
			case CEREMONY -> Sounds.MUSIC_CEREMONY;
			default -> null;
		};
	}

	private static final class Track extends AbstractTickableSoundInstance {
		private static final float FADE = 0.04F;
		private final SoundEvent event;
		private boolean leaving;
		private float level;
		private int age;

		Track(SoundEvent event) {
			super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
			this.event = event;
			looping = true;
			delay = 0;
			relative = true;
			attenuation = Attenuation.NONE;
			volume = 0.01F;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			age++;
			level = Math.clamp(level + (leaving ? -FADE : FADE), 0, 1);
			volume = Math.max(0.001F, level * 0.55F * ClientOptions.get().musicVolume / 100F);
			if (leaving && level == 0) stop();
		}
	}
}
