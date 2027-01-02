package dev.lockout.events;

import dev.lockout.Lockout;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Who has already chosen a microphone, for all events that listen, also in later rounds and after a restart. Which one it
 * is only their own computer knows. Whoever plays without one is asked again after a restart.
 */
public final class Microphones {
	private static final Set<UUID> WITHOUT = new HashSet<>();
	private static Set<UUID> with;

	private Microphones() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(Lockout.MOD_ID).resolve("microphones.txt");
	}

	private static Set<UUID> with() {
		if (with != null) return with;
		with = new HashSet<>();
		try {
			if (Files.exists(file())) for (String line : Files.readAllLines(file())) if (!line.isBlank()) with.add(UUID.fromString(line.strip()));
		} catch (IOException | IllegalArgumentException e) {
			Lockout.LOGGER.warn("Could not read {}", file(), e);
		}
		return with;
	}

	static boolean works(UUID player) {
		return with().contains(player);
	}

	/** Has said that there is none. */
	static boolean silent(UUID player) {
		return WITHOUT.contains(player);
	}

	static boolean known(UUID player) {
		return works(player) || silent(player);
	}

	static void answer(UUID player, boolean works) {
		if (works) WITHOUT.remove(player);
		else WITHOUT.add(player);
		if (works ? with().add(player) : with().remove(player)) save();
	}

	/** The next event that listens asks again. */
	public static void forget(UUID player) {
		WITHOUT.remove(player);
		if (with().remove(player)) save();
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.write(file(), with().stream().map(UUID::toString).sorted().toList());
		} catch (IOException e) {
			Lockout.LOGGER.warn("Could not write {}", file(), e);
		}
	}
}
