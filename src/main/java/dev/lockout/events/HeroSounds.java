package dev.lockout.events;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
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
import java.util.function.BiConsumer;

/** The sounds of the heroes: each of them is made of several recordings at once. What they are is written in tools/sounds.py. */
final class HeroSounds {
	private record Layer(Holder<SoundEvent> sound, int delay, float volume, float pitch) {
	}

	private static final Map<String, List<Layer>> ALL = read();

	private HeroSounds() {
	}

	private static Map<String, List<Layer>> read() {
		Map<String, List<Layer>> all = new HashMap<>();
		try (InputStream in = HeroSounds.class.getResourceAsStream("/assets/lockout/cues.json")) {
			JsonObject json = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
			for (Map.Entry<String, JsonElement> cue : json.entrySet()) {
				if (!cue.getKey().startsWith("hero.")) continue;
				List<Layer> layers = new ArrayList<>();
				for (JsonElement element : cue.getValue().getAsJsonArray()) {
					JsonArray one = element.getAsJsonArray();
					layers.add(new Layer(Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.parse(one.get(0).getAsString()))), one.get(1).getAsInt(), one.get(2).getAsFloat(), one.get(3).getAsFloat()));
				}
				all.put(cue.getKey().substring(5), layers);
			}
		} catch (IOException e) {
			throw new IllegalStateException("cues.json is missing", e);
		}
		return all;
	}

	static boolean has(String name) {
		return ALL.containsKey(name);
	}

	/** @param later runs something after so many ticks. Without it everything starts at once. */
	static void play(List<ServerPlayer> ears, Vec3 at, String name, double volume, double pitch, long seed, BiConsumer<Integer, Runnable> later) {
		for (Layer l : ALL.getOrDefault(name, List.of())) {
			Runnable now = () -> ears.forEach(p -> {
				if (!p.hasDisconnected()) p.connection.send(new ClientboundSoundPacket(l.sound, SoundSource.PLAYERS, at.x, at.y, at.z, (float) volume * l.volume, (float) Math.clamp(pitch * l.pitch, 0.5, 2), seed));
			});
			if (l.delay > 0 && later != null) later.accept(l.delay, now);
			else now.run();
		}
	}
}
