package dev.kilabor.client;

import dev.kilabor.macro.Quest;
import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Live;
import dev.kilabor.life.Academy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The worlds that belong to the laboratory: one for the fights and one to look at those who learn. */
public final class LabWorld {
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, KiLabor.id("labor"));
	/** Only worlds with this file in them are ever thrown away. */
	private static final String MARK = "ki-labor-lauf.txt";
	private static Runnable then;
	/** Opens the next world as soon as the last one is closed. */
	private static Runnable next;
	/** Ticks a second while somebody watches. */
	static int pace = 20;

	private LabWorld() {
	}

	/** Every goal has a world of its own. The first one keeps the folder it has always had. */
	static String folder(Quest q) {
		return q == Quest.SPEEDRUN ? "KI-Labor" : "KI-Labor " + LabScreen.brief(q);
	}

	/** Closes whatever is open, and then goes on.
	 * @return what is in the way, or null */
	private static String after(Minecraft client, Runnable open) {
		if (client.level != null && Live.server() == null) return "Verlasse erst den Server, auf dem du spielst";
		next = open;
		if (client.level == null) turn(client);
		else client.gui.setScreen(null);
		return null;
	}

	private static void turn(Minecraft client) {
		if (next == null) return;
		if (client.level != null) {
			Follow.stop();
			client.disconnectFromWorld(Component.literal("Neue Welt"));
			return;
		}
		if (Live.server() != null || client.gui.screen() == null) return;
		Runnable open = next;
		next = null;
		open.run();
	}

	/** The world with the arenas.
	 * @param after what to do as soon as the player is in there */
	public static String open(Minecraft client, Quest quest, Runnable after) {
		return after(client, () -> {
			then = after;
			String name = folder(quest);
			var flows = client.createWorldOpenFlows();
			if (client.getLevelSource().levelExists(name)) flows.openWorld(name, () -> client.gui.setScreen(new TitleScreen()));
			else flows.createFreshLevel(name, new LevelSettings(name, GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT),
					WorldOptions.defaultWithRandomSeed(), registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().createWorldDimensions(), new TitleScreen());
		});
	}

	/** Into the world where one can look at those who learn. @return what is in the way, or null */
	static String enter(Runnable after) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || !Live.ready()) return open(client, Quest.SPEEDRUN, after);
		client.gui.setScreen(null);
		after.run();
		return null;
	}

	/** Ends what is going on, and then it is the menu again. */
	static void leave(Minecraft client) {
		Follow.stop();
		after(client, () -> LabScreen.show(Page.RACE));
	}

	/**
	 * Closes the world and throws away everything the laboratory has ever put onto the disk, its worlds as well.
	 * @return what is in the way, or null
	 */
	static String wipe() {
		Minecraft client = Minecraft.getInstance();
		then = null;
		Follow.stop();
		return after(client, () -> {
			boolean gone = Academy.wipe() & LabScreen.lab().wipe() & worlds(client);
			pace = 20;
			LabScreen.show(Page.RACE);
			if (client.gui.screen() instanceof LabScreen t) t.say(gone ? "Alles gelöscht. Das KI-Labor ist wieder wie neu." : "Gelöscht, aber einzelne Dateien waren gesperrt. Starte Minecraft neu und lösche noch einmal.", gone ? Look.GREEN : Look.GOLD);
		});
	}

	/** Only worlds that carry one of the names of the laboratory and have been made by it. */
	private static boolean worlds(Minecraft client) {
		var source = client.getLevelSource();
		boolean gone = true;
		try (var all = Files.list(source.getBaseDir())) {
			for (Path at : all.filter(p -> Files.isDirectory(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)).toList()) {
				String name = at.getFileName().toString();
				boolean run = name.startsWith("KI-Labor Lauf") && Files.exists(at.resolve(MARK));
				boolean arena = java.util.Arrays.stream(Quest.values()).anyMatch(q -> folder(q).equals(name)) && Files.isDirectory(at.resolve("dimensions").resolve(KiLabor.MOD_ID));
				if (!run && !arena) continue;
				try (var access = source.createAccess(name)) {
					access.deleteLevel();
				} catch (IOException | RuntimeException e) {
					KiLabor.LOGGER.warn("Die Welt {} bleibt liegen", name, e);
				}
				gone &= !Files.exists(at);
			}
		} catch (IOException e) {
			return !Files.exists(source.getBaseDir());
		}
		return gone;
	}

	static void tick(Minecraft client) {
		// The game warns about every world with an own dimension, each time it is opened. This one has it on purpose.
		if (then != null && client.gui.screen() instanceof BackupConfirmScreen ask && ask.getTitle().equals(Component.translatable("selectWorld.backupQuestion.experimental")))
			for (var child : ask.children()) if (child instanceof Button b && b.getMessage().equals(Component.translatable("selectWorld.backupJoinSkipButton"))) {
				b.onPress(new KeyEvent(0, 0, 0, false));
				return;
			}
		if (next != null) {
			turn(client);
			return;
		}
		if (client.player == null || client.level == null || then == null || client.gui.screen() != null) return;
		Runnable run = then;
		then = null;
		run.run();
	}
}
