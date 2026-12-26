package dev.lockout.client.tutorial;

import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.core.GameState;
import dev.lockout.tutorial.Cam;
import dev.lockout.tutorial.FilmSet;
import dev.lockout.tutorial.Scripts;
import dev.lockout.tutorial.Shot;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/** The viewer's side of a trailer: camera, narrator, music. The pictures themselves are real entities in the valley. */
public final class TutorialClient {
	/** Records of the game itself, so that every trailer has its own mood. */
	private static final Map<String, String> MUSIC = Map.of("lockout", "music_disc.creator", "events", "music_disc.pigstep", "swap", "music_disc.precipice",
			"market", "music_disc.chirp", "force", "music_disc.otherside", "pillars", "music_disc.blocks", "mole", "music_disc.stal");
	/** Ticks each sentence takes in the trailers that have been filmed. */
	private static final Map<String, Integer> SPOKEN = Map.ofEntries(Map.entry("quiz_open", 50), Map.entry("quiz_studio", 90), Map.entry("quiz_formats", 104), Map.entry("quiz_bid", 112), Map.entry("quiz_lab", 110), Map.entry("quiz_games", 84), Map.entry("quiz_finale", 96), Map.entry("quiz_end", 108), Map.entry("mole_town", 130), Map.entry("mole_work", 166), Map.entry("mole_traitor", 102), Map.entry("mole_kills", 88), Map.entry("mole_tablet", 128), Map.entry("mole_meeting", 112), Map.entry("mole_vote", 94), Map.entry("mole_end", 96));
	/** Pictures without words, for filming the trailer. */
	public static boolean bare;
	private static boolean running;
	private static Shot shot;
	private static int tick;
	private static int number;
	private static int sinceEnd = 1000;
	static int votes;
	static int needed;
	static boolean voted;
	private static Track music;
	private static Track voice;

	private TutorialClient() {
	}

	/** True from the first black picture until the round takes over. */
	public static boolean active() {
		return running && ClientMatch.present;
	}

	/** True while the pictures come from the set in the sky above nothing. */
	public static boolean aloft() {
		return active() && shot != null && Scripts.trailer(ClientMatch.settings).equals("pillars");
	}

	public static boolean speaking() {
		// A film takes longer than its sound, so there the sound card is no clock.
		if (bare) return shot != null && tick >= shot.voice && tick < shot.voice + SPOKEN.getOrDefault(shot.id, 0);
		return voice != null && Minecraft.getInstance().getSoundManager().isActive(voice);
	}

	/** Which shot is on the screen and since how many ticks, for tests. */
	public static String progress() {
		return shot == null ? "none 0" : shot.id + " " + tick;
	}

	static Shot shot() {
		return shot;
	}

	static int number() {
		return number;
	}

	static float time() {
		return tick + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	/** Ticks since the last trailer ended, to open the curtain slowly. */
	static float sinceEnd() {
		return sinceEnd + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	public static void accept(CompoundTag tag) {
		votes = tag.getIntOr("votes", 0);
		needed = tag.getIntOr("needed", 1);
		switch (tag.getStringOr("what", "")) {
			case "wait" -> begin();
			case "shot" -> {
				begin();
				shot = Scripts.find(ClientMatch.settings, tag.getStringOr("shot", ""));
				tick = 0;
				number++;
				if (voice != null) voice.leaving = true;
				if (shot != null) play();
			}
			case "end" -> {
				if (running) sinceEnd = 0;
				stop();
			}
			default -> {
			}
		}
	}

	private static void begin() {
		if (running) return;
		running = true;
		shot = null;
		number = 0;
		voted = false;
		sinceEnd = 1000;
	}

	private static void stop() {
		running = false;
		shot = null;
		if (music != null) music.leaving = true;
		if (voice != null) voice.leaving = true;
		music = null;
		voice = null;
		CameraRig.tilt(0, 1);
	}

	public static void clear() {
		if (running) stop();
		sinceEnd = 1000;
	}

	private static void speak(String id) {
		var sounds = Minecraft.getInstance().getSoundManager();
		voice = new Track(Lockout.id("voice." + id), SoundSource.VOICE);
		sounds.play(voice);
	}

	private static void play() {
		var sounds = Minecraft.getInstance().getSoundManager();
		String track = MUSIC.get(Scripts.trailer(ClientMatch.settings));
		// The quiz brings its own band.
		if (music == null && track != null) {
			music = new Track(Identifier.withDefaultNamespace(track), SoundSource.MUSIC);
			sounds.play(music);
		}
	}

	public static void tick(Minecraft client) {
		tick++;
		sinceEnd++;
		if (!running) return;
		client.getMusicManager().stopPlaying();
		if (shot != null && tick == shot.voice) speak(shot.id);
		// The server went on without telling us, for example because it was closed.
		if (ClientMatch.state != GameState.TUTORIAL && ClientMatch.state != GameState.LOBBY) stop();
	}

	/** While the trailer runs, the keys belong to it. */
	public static void keys(Minecraft client) {
		if (!active()) return;
		while (client.options.keyJump.consumeClick()) {
			if (voted) continue;
			voted = true;
			ClientMatch.send("tutorial_skip", 0);
		}
		for (KeyMapping key : List.of(client.options.keyAttack, client.options.keyUse, client.options.keyPickItem, client.options.keySwapOffhand, client.options.keyInventory, client.options.keyDrop)) {
			while (key.consumeClick()) {
			}
		}
		for (KeyMapping key : client.options.keyHotbarSlots) {
			while (key.consumeClick()) {
			}
		}
	}

	public static CameraRig.Shot camera(Minecraft client) {
		if (shot == null) return null;
		float time = time();
		boolean calm = ClientOptions.get().calm();
		Cam.View view = calm ? shot.view(calmTick(time)) : shot.view(time);
		Vec3 from = view.position();
		Vec3 to = view.target();
		if (!calm) {
			// A breath of movement as if somebody carried the camera, and a jolt when something explodes.
			double jolt = shot.shake(time) * 0.22;
			double seconds = time / 20.0;
			from = from.add(Math.sin(seconds * 1.1) * 0.03, Math.sin(seconds * 1.7 + 1) * 0.025, Math.cos(seconds * 0.9) * 0.03);
			to = to.add(Math.sin(seconds * 41) * jolt, Math.sin(seconds * 53 + 2) * jolt, Math.cos(seconds * 47) * jolt);
		}
		Vec3 way = to.subtract(from);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		float pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z)));
		CameraRig.tilt(calm ? 0 : view.roll(), 1);
		return new CameraRig.Shot(FilmSet.middle(ClientMatch.settings).add(from), yaw, pitch, view.fov());
	}

	/** For reduced motion: every camera stands still in the middle of its move. */
	private static double calmTick(float time) {
		int i = 0;
		while (i < shot.cuts.size() - 1 && shot.cuts.get(i + 1).tick() <= time) i++;
		int end = i < shot.cuts.size() - 1 ? shot.cuts.get(i + 1).tick() : shot.ticks;
		return (shot.cuts.get(i).tick() + end) / 2.0;
	}

	/** Voice or music. The music makes room as long as somebody speaks. */
	private static final class Track extends AbstractTickableSoundInstance {
		private final boolean speech;
		private boolean leaving;
		private float level;

		Track(Identifier sound, SoundSource source) {
			super(SoundEvent.createVariableRangeEvent(sound), source, SoundInstance.createUnseededRandom());
			speech = source == SoundSource.VOICE;
			looping = !speech;
			relative = true;
			attenuation = Attenuation.NONE;
			level = speech ? 1 : 0;
			volume = loudness();
		}

		private float loudness() {
			ClientOptions options = ClientOptions.get();
			return Math.max(0.0001F, level * (speech ? options.voiceVolume : options.musicVolume) / 100F);
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			float goal = leaving ? 0 : speech ? 1 : speaking() ? 0.3F : 0.7F;
			float step = leaving && speech ? 0.2F : 0.04F;
			level = goal > level ? Math.min(goal, level + step) : Math.max(goal, level - step);
			volume = loudness();
			if (leaving && level <= 0) stop();
		}
	}
}
