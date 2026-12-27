package dev.lockout.client.events;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.core.Clip;
import dev.lockout.events.DubSounds;
import dev.lockout.net.DubPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** The voices of the players in place of the sounds of the game. */
public final class DubView {
	private static final String PATH = "dub/";
	/** Steps and the like are so quiet that nobody would recognise the voice. */
	private static final float LEAST = 0.45F;
	private static final AudioFormat FORMAT = new AudioFormat(Clip.RATE, 16, 1, true, false);

	/** A voice that can be played, and what it looks like. */
	public static final class Voice {
		public final short[] pcm;
		private final Identifier id;
		private final Sound sound;

		private Voice(short[] pcm) {
			this.pcm = pcm;
			// A new number every time, the sound engine keeps what it has once heard of.
			id = Lockout.id(PATH + count++);
			sound = new Sound(id, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, 16);
		}

		public float seconds() {
			return pcm.length / (float) Clip.RATE;
		}
	}

	/** An original of the game: one of its recordings, always the same one, so that sound and picture fit. */
	public record Original(Identifier id, CompletableFuture<short[]> pcm) {
	}

	private static int count;
	/** By the name of the sound they stand for. */
	private static final Map<String, Voice> DUBBED = new HashMap<>();
	private static final Map<String, Voice> VOICES = new ConcurrentHashMap<>();
	private static final Map<Identifier, WeighedSoundEvents> ORIGINALS = new HashMap<>();

	private DubView() {
	}

	public static void receive(DubPayload payload) {
		if (payload.sound().isEmpty()) clear();
		else {
			Voice before = DUBBED.put(payload.sound(), voice(Clip.unpack(payload.clip())));
			if (before != null) forget(before);
		}
	}

	public static void clear() {
		DUBBED.clear();
		VOICES.clear();
		ORIGINALS.clear();
	}

	public static Voice voice(short[] pcm) {
		Voice voice = new Voice(pcm);
		VOICES.put(voice.id.getPath(), voice);
		return voice;
	}

	public static void forget(Voice voice) {
		VOICES.remove(voice.id.getPath());
	}

	/** @return null if it has not arrived yet */
	public static Voice dubbed(String sound) {
		return DUBBED.get(sound);
	}

	private static Voice standing(Identifier id) {
		if (DUBBED.isEmpty() || !id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) || !Minecraft.getInstance().isSameThread() || !ClientMatch.isEvents() || !ClientMatch.state.isPlaying()) return null;
		return DUBBED.get(DubSounds.of(id.getPath()));
	}

	/** @return the voice for this sound, otherwise what came in */
	public static WeighedSoundEvents swap(Identifier id, WeighedSoundEvents before) {
		if (id.getNamespace().equals(Lockout.MOD_ID)) {
			if (!id.getPath().startsWith(PATH)) return before;
			WeighedSoundEvents original = ORIGINALS.get(id);
			if (original != null) return original;
			Voice voice = VOICES.get(id.getPath());
			return voice == null ? before : only(voice.sound, null);
		}
		Voice voice = before == null ? null : standing(id);
		return voice == null ? before : only(voice.sound, before.getSubtitle());
	}

	private static WeighedSoundEvents only(Sound sound, Component subtitle) {
		WeighedSoundEvents events = new WeighedSoundEvents(subtitle);
		events.addSound(sound);
		return events;
	}

	public static float volume(Identifier id, float usual) {
		return usual > 0 && usual < LEAST && standing(id) != null ? LEAST : usual;
	}

	/** Asked by the sound engine, for files that do not exist. */
	public static SoundBuffer buffer(Identifier file) {
		if (!file.getNamespace().equals(Lockout.MOD_ID) || !file.getPath().startsWith("sounds/" + PATH)) return null;
		Voice voice = VOICES.get(Sound.SOUND_LISTER.fileToId(file).getPath());
		if (voice == null) return null;
		ByteBuffer data = BufferUtils.createByteBuffer(voice.pcm.length * 2);
		data.asShortBuffer().put(voice.pcm);
		return new SoundBuffer(data, FORMAT);
	}

	/** Always the real one, whoever has dubbed it before. */
	public static Original original(String name) {
		DubSounds.Sound def = DubSounds.ALL.get(name);
		WeighedSoundEvents events = def == null ? null : Minecraft.getInstance().getSoundManager().getSoundEvent(Identifier.withDefaultNamespace(def.sample()));
		if (events == null) return null;
		Sound sound = events.getSound(RandomSource.create());
		Identifier id = Lockout.id(PATH + "original/" + name);
		ORIGINALS.put(id, only(sound, null));
		return new Original(id, CompletableFuture.supplyAsync(() -> read(sound.getPath()), Util.nonCriticalIoPool()));
	}

	private static short[] read(Identifier file) {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(file); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
			ByteBuffer data = ogg.readAll();
			short[] pcm = new short[data.remaining() / 2];
			data.asShortBuffer().get(pcm);
			return Clip.convert(pcm, ogg.getFormat().getChannels(), ogg.getFormat().getSampleRate());
		} catch (IOException e) {
			Lockout.LOGGER.warn("Could not read {}", file, e);
			return new short[0];
		}
	}

	public static SoundInstance play(Original original) {
		return play(original.id);
	}

	public static SoundInstance play(Voice voice) {
		return play(voice.id);
	}

	private static SoundInstance play(Identifier id) {
		SoundInstance instance = new SimpleSoundInstance(id, SoundSource.UI, 1, 1, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
		Minecraft.getInstance().getSoundManager().play(instance);
		return instance;
	}
}
