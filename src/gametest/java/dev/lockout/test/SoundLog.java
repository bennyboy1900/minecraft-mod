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
	}

	@Override
	public void onPlaySound(SoundInstance sound, WeighedSoundEvents event, float range, boolean loaded) {
		var file = sound.getSound().getPath();
		String name = file.toString().replace(':', '_').replace('/', '_');
		float volume = Math.clamp(sound.getVolume(), 0, 1) * Minecraft.getInstance().options.getSoundSourceVolume(sound.getSource());
		boolean everywhere = sound.isRelative() || Float.isInfinite(range);
		lines.add(String.format(Locale.ROOT, "play %d %s %s %.4f %.4f %.1f %.3f %.3f %.3f", tick, sound.getIdentifier(), name, volume, Math.clamp(sound.getPitch(), 0.5F, 2),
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
