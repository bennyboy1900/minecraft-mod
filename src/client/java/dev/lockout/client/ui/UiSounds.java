package dev.lockout.client.ui;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every own sound goes through here, so that one volume setting covers them all. Most are arrangements of several recordings, see tools/sounds.py. */
public final class UiSounds {
	private static final Map<Identifier, List<Layer>> CUES = read();

	private record Layer(Identifier sound, int delay, float volume, float pitch) {
	}

	private UiSounds() {
	}

	private static Map<Identifier, List<Layer>> read() {
		Map<Identifier, List<Layer>> cues = new HashMap<>();
		try (InputStream in = UiSounds.class.getResourceAsStream("/assets/lockout/cues.json")) {
			JsonObject json = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
			for (Map.Entry<String, JsonElement> cue : json.entrySet()) {
				List<Layer> layers = new ArrayList<>();
				for (JsonElement element : cue.getValue().getAsJsonArray()) {
					JsonArray layer = element.getAsJsonArray();
					// The first one is played as the event itself, which is what carries the subtitle.
					Identifier sound = layers.isEmpty() ? Lockout.id(cue.getKey()) : Identifier.parse(layer.get(0).getAsString());
					layers.add(new Layer(sound, layer.get(1).getAsInt(), layer.get(2).getAsFloat(), layer.get(3).getAsFloat()));
				}
				cues.put(Lockout.id(cue.getKey()), layers);
			}
		} catch (IOException e) {
			throw new IllegalStateException("cues.json is missing", e);
		}
		return cues;
	}

	public static void hover() {
		play(Sounds.HOVER, 1, 0.6F);
	}

	public static void click() {
		play(Sounds.CLICK, 1, 0.8F);
	}

	public static void play(CompoundTag tag) {
		SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(tag.getStringOr("id", "")));
		if (sound != null) play(sound, tag.getFloatOr("pitch", 1), tag.getFloatOr("volume", 1));
	}

	public static void play(SoundEvent sound, float pitch, float volume) {
		play(sound, pitch, volume, null);
	}

	/** Heard from a place in the world. A volume above 1 carries further. */
	public static void playAt(SoundEvent sound, Vec3 at, float pitch, float volume) {
		play(sound, pitch, volume, at);
	}

	private static void play(SoundEvent sound, float pitch, float volume, Vec3 at) {
		float loud = volume * ClientOptions.get().effectVolume / 100F;
		if (loud <= 0) return;
		for (Layer layer : CUES.getOrDefault(sound.location(), List.of(new Layer(sound.location(), 0, 1, 1)))) {
			SoundInstance instance = new SimpleSoundInstance(layer.sound, at == null ? SoundSource.UI : SoundSource.PLAYERS, loud * layer.volume, pitch * layer.pitch,
					SoundInstance.createUnseededRandom(), false, 0, at == null ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR,
					at == null ? 0 : at.x, at == null ? 0 : at.y, at == null ? 0 : at.z, at == null);
			if (layer.delay > 0) Minecraft.getInstance().getSoundManager().playDelayed(instance, layer.delay);
			else Minecraft.getInstance().getSoundManager().play(instance);
		}
	}
}
