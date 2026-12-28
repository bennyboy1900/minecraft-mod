package dev.lockout.test;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Writes down which sound starts in which tick, because a film that takes ten minutes for one cannot be recorded with its
 * sound. tools/film_sound.py puts the track together from the list.
 */
final class SoundLog implements SoundEventListener {
	private final Path folder;
	private final List<String> lines = new ArrayList<>();
	private final List<SoundInstance> loops = new ArrayList<>();
	private int tick;

	SoundLog(Path folder) {
		this.folder = folder.resolve("sound");
	}

	/** Remembers where the ears are in this tick. */
	void tick(int tick) {
		this.tick = tick;
		var camera = Minecraft.getInstance().gameRenderer.mainCamera();
		Vec3 at = camera.position();
		lines.add(String.format(Locale.ROOT, "ear %d %.3f %.3f %.3f %.2f", tick, at.x, at.y, at.z, camera.yRot()));
		// What goes on and on changes all the time.
		for (int i = 0; i < loops.size(); i++) {
			SoundInstance s = loops.get(i);
			boolean over = s instanceof net.minecraft.client.resources.sounds.TickableSoundInstance t && t.isStopped();
			lines.add(String.format(Locale.ROOT, "loop %d %d %s %.4f %.4f %.1f %.3f %.3f %.3f", tick, i, name(s), over ? 0 : volume(s), Math.clamp(s.getPitch(), 0.5F, 2), 16F, s.getX(), s.getY(), s.getZ()));
		}
	}

	private static String name(SoundInstance sound) {
		return sound.getSound().getPath().toString().replace(':', '_').replace('/', '_');
	}

	private static float volume(SoundInstance sound) {
		return Math.clamp(sound.getVolume(), 0, 1) * Minecraft.getInstance().options.getSoundSourceVolume(sound.getSource());
	}

	@Override
	public void onPlaySound(SoundInstance sound, WeighedSoundEvents event, float range, boolean loaded) {
		var file = sound.getSound().getPath();
		String name = name(sound);
		float volume = volume(sound);
		boolean everywhere = sound.isRelative() || Float.isInfinite(range);
		if (sound.isLooping() && sound instanceof net.minecraft.client.resources.sounds.TickableSoundInstance) loops.add(sound);
		else lines.add(String.format(Locale.ROOT, "play %d %s %s %.4f %.4f %.1f %.3f %.3f %.3f", tick, sound.getIdentifier(), name, volume, Math.clamp(sound.getPitch(), 0.5F, 2),
				everywhere ? 0 : range, sound.getX(), sound.getY(), sound.getZ()));
		Path copy = folder.resolve(name);
		if (Files.exists(copy)) return;
		try {
			Files.createDirectories(folder);
			try (InputStream in = Minecraft.getInstance().getResourceManager().open(file)) {
				Files.copy(in, copy);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	void save() {
		try {
			Files.createDirectories(folder);
			Files.write(folder.resolve("list.txt"), lines);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
