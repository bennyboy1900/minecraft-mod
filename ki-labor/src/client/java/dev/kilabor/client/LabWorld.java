package dev.kilabor.client;

import dev.kilabor.lab.Group;
import dev.kilabor.macro.Quest;
import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Live;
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
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The worlds that belong to the laboratory. It is made the first time somebody needs it, one for each goal. */
public final class LabWorld {
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, KiLabor.id("labor"));
	private static Runnable then;
	/** What the world that is just being opened is for. */
	private static Quest goal;
	private static boolean inside;

	private LabWorld() {
	}

	/** Every goal has a world of its own. The first one keeps the folder it has always had. */
	static String folder(Quest q) {
		return q == Quest.SPEEDRUN ? "KI-Labor" : "KI-Labor " + LabScreen.brief(q);
	}

	private static Path note() {
		return Live.server().getWorldPath(LevelResource.ROOT).resolve("ki-labor-ziel.txt");
	}

	/** Remembers what this world is for. */
	private static void write(Quest q) {
		if (Live.server() == null) return;
		try {
			Files.writeString(note(), q.name());
		} catch (IOException e) {
			KiLabor.LOGGER.warn("Das Ziel der Welt ließ sich nicht merken", e);
		}
	}

	private static Quest read() {
		try {
			return Files.exists(note()) ? Quest.valueOf(Files.readString(note()).strip()) : null;
		} catch (IOException | IllegalArgumentException e) {
			return null;
		}
	}

	/** Somebody has come into a world with arenas. A new one first asks what it is for. */
	private static void entered() {
		Quest q = read();
		if (q == null) {
			LabScreen.ask(LabWorld::write);
			return;
		}
		Group g = LabScreen.best(q);
		if (g != null && (LabScreen.group() == null || LabScreen.group().config.quest != q)) LabScreen.choose(g);
	}

	/** @param after what to do as soon as the player is in there */
	public static void open(Minecraft client, Quest quest, Runnable after) {
		then = after;
		goal = quest;
		String name = folder(quest);
		var flows = client.createWorldOpenFlows();
		if (client.getLevelSource().levelExists(name)) flows.openWorld(name, () -> client.gui.setScreen(new TitleScreen()));
		else flows.createFreshLevel(name, new LevelSettings(name, GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT),
				WorldOptions.defaultWithRandomSeed(), registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().createWorldDimensions(), new TitleScreen());
	}

	static void tick(Minecraft client) {
		// The game warns about every world with an own dimension, each time it is opened. This one has it on purpose.
		if (then != null && client.gui.screen() instanceof BackupConfirmScreen ask && ask.getTitle().equals(Component.translatable("selectWorld.backupQuestion.experimental")))
			for (var child : ask.children()) if (child instanceof Button b && b.getMessage().equals(Component.translatable("selectWorld.backupJoinSkipButton"))) {
				b.onPress(new KeyEvent(0, 0, 0, false));
				return;
			}
		if (client.level == null) inside = false;
		if (client.player == null || client.level == null || client.gui.screen() != null) return;
		if (then == null) {
			if (!inside && Live.ready()) entered();
			inside = true;
			return;
		}
		inside = true;
		write(goal);
		Runnable run = then;
		then = null;
		run.run();
	}
}
