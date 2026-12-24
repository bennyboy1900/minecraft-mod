package dev.lockout.client.quiz;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The mixing desk: host, music and audience. Whoever is more important pushes the others down. */
public final class QuizSound {
	private record Note(Identifier sound, float volume, float pitch) {
	}

	/** @param notes what sounds on every tick */
	private record Piece(int length, Map<Integer, List<Note>> notes) {
	}

	private static final Map<String, Piece> BAND = read();
	private static Track voice;
	private static String playing = "";
	/** The tick of the piece, and how loud the band plays right now. */
	private static int at;
	private static float level;

	private QuizSound() {
	}

	static void clear() {
		stop(voice);
		voice = null;
		playing = "";
	}

	/** The scores are written by tools/quiz_band.py. */
	private static Map<String, Piece> read() {
		Map<String, Piece> band = new HashMap<>();
		try (InputStream in = QuizSound.class.getResourceAsStream("/assets/lockout/band.json")) {
			for (var entry : new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class).entrySet()) {
				JsonObject piece = entry.getValue().getAsJsonObject();
				Map<Integer, List<Note>> notes = new HashMap<>();
				for (var element : piece.getAsJsonArray("notes")) {
					JsonArray note = element.getAsJsonArray();
					notes.computeIfAbsent(note.get(1).getAsInt(), k -> new ArrayList<>()).add(new Note(Identifier.parse(note.get(0).getAsString()), note.get(2).getAsFloat(), note.get(3).getAsFloat()));
				}
				band.put(entry.getKey(), new Piece(piece.get("length").getAsInt(), notes));
			}
		} catch (IOException e) {
			throw new IllegalStateException("band.json is missing", e);
		}
		return band;
	}

	private static void stop(Track track) {
		if (track != null) track.leaving = true;
	}

	static boolean speaking() {
		return dev.lockout.client.tutorial.TutorialClient.speaking() || voice != null && !voice.leaving && Minecraft.getInstance().getSoundManager().isActive(voice);
	}

	static void say(String line) {
		stop(voice);
		voice = null;
		if (line.isEmpty() || !ClientMatch.settings.on("qz_voice")) return;
		voice = start(Lockout.id("voice.quiz." + line), SoundSource.VOICE, 1);
	}

	/** The noise belongs to the number of people who sit there. */
	static void crowd(String mood, float power) {
		int percent = ClientMatch.settings.getInt("qz_crowd");
		if (percent == 0) return;
		start(Lockout.id("quiz.crowd." + mood), SoundSource.PLAYERS, Math.clamp((0.35F + 0.65F * power) * (0.55F + 0.45F * percent / 100F), 0.1F, 1));
	}

	/** One piece for every mood of the show. The band plays live, so it stops and starts on the spot and never runs out of tape. */
	static void tick() {
		if (!QuizView.active()) {
			if (!playing.isEmpty()) clear();
			return;
		}
		Minecraft client = Minecraft.getInstance();
		client.getMusicManager().stopPlaying();
		if (client.isPaused()) return;
		String wanted = QuizView.data().getStringOr("music", "talk");
		if (!wanted.equals(playing)) {
			playing = wanted;
			at = 0;
			level = 0.8F;
		}
		Piece piece = BAND.get(playing);
		if (piece == null) return;
		float goal = speaking() ? 0.3F : 0.85F;
		level += Math.clamp(goal - level, -0.12F, 0.05F);
		float loud = level * ClientOptions.get().musicVolume / 100F;
		if (loud > 0) for (Note note : piece.notes.getOrDefault(at, List.of())) {
			client.getSoundManager().play(new SimpleSoundInstance(note.sound, SoundSource.RECORDS, note.volume * loud, note.pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
		}
		at = (at + 1) % piece.length;
	}

	private static Track start(Identifier sound, SoundSource source, float power) {
		Track track = new Track(sound, source, power);
		Minecraft.getInstance().getSoundManager().play(track);
		return track;
	}

	/** The narrator of the random event, in the language of the text on the screen. Without a recording nothing is played. */
	public static void roast(String line) {
		stop(voice);
		voice = null;
		String language = Minecraft.getInstance().getLanguageManager().getSelected().startsWith("de") ? "de" : "en";
		Identifier id = Lockout.id("voice.roast." + language + "." + line);
		if (Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null) voice = start(id, SoundSource.VOICE, 1);
	}

	private static final class Track extends AbstractTickableSoundInstance {
		private final float power;
		private boolean leaving;
		private float level;

		private Track(Identifier sound, SoundSource source, float power) {
			super(SoundEvent.createVariableRangeEvent(sound), source, SoundInstance.createUnseededRandom());
			this.power = power;
			relative = true;
			attenuation = Attenuation.NONE;
			level = 1;
			volume = loud();
		}

		private float loud() {
			ClientOptions o = ClientOptions.get();
			int setting = source == SoundSource.VOICE ? o.voiceVolume : o.effectVolume;
			return Math.max(0.0001F, level * power * setting / 100F);
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			float goal = leaving ? 0 : source == SoundSource.VOICE ? 1 : speaking() ? 0.5F : 1;
			float step = leaving ? 0.1F : 0.05F;
			level = goal > level ? Math.min(goal, level + step) : Math.max(goal, level - step);
			volume = loud();
			if (leaving && level <= 0) stop();
		}
	}
}
