package dev.lockout.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lockout.Lockout;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Personal settings, stored in config/lockout-client.json. */
public final class ClientOptions {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("lockout-client.json");
	private static ClientOptions current;

	/** cinematic, static or first_person */
	public String camera = "cinematic";
	public boolean reducedMotion;
	public boolean skipIntro;
	/** off, small or large */
	public String miniBoard = "small";
	/** bottom_right, bottom_left, top_left */
	public String miniBoardPlace = "bottom_right";
	public int effectVolume = 80;
	public int musicVolume = 50;
	/** The narrator of the trailers. */
	public int voiceVolume = 100;
	public boolean cameraEvents = true;
	/** For dubbing sounds, empty for the one the system uses. */
	public String microphone = "";

	public static ClientOptions get() {
		if (current == null) {
			current = new ClientOptions();
			if (Files.exists(FILE)) {
				try {
					ClientOptions read = GSON.fromJson(Files.readString(FILE), ClientOptions.class);
					if (read != null) current = read;
				} catch (IOException | com.google.gson.JsonParseException e) {
					Lockout.LOGGER.warn("Could not read {}, using the defaults", FILE, e);
				}
			}
		}
		return current;
	}

	public void save() {
		try {
			Files.writeString(FILE, GSON.toJson(this));
		} catch (IOException e) {
			Lockout.LOGGER.warn("Could not write {}", FILE, e);
		}
	}

	public boolean calm() {
		return reducedMotion || !camera.equals("cinematic");
	}
}
