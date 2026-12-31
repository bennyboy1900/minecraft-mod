package dev.kilabor.client;

import dev.kilabor.mc.KiLabor;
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

/** The world that belongs to the laboratory. It is made the first time somebody needs it. */
public final class LabWorld {
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, KiLabor.id("labor"));
	private static final String FOLDER = "KI-Labor";
	private static Runnable then;

	private LabWorld() {
	}

	/** @param after what to do as soon as the player is in there */
	public static void open(Minecraft client, Runnable after) {
		then = after;
		var flows = client.createWorldOpenFlows();
		if (client.getLevelSource().levelExists(FOLDER)) flows.openWorld(FOLDER, () -> client.gui.setScreen(new TitleScreen()));
		else flows.createFreshLevel(FOLDER, new LevelSettings("KI-Labor", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true, WorldDataConfiguration.DEFAULT),
				WorldOptions.defaultWithRandomSeed(), registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().createWorldDimensions(), new TitleScreen());
	}

	static void tick(Minecraft client) {
		// The game warns about every world with an own dimension, each time it is opened. This one has it on purpose.
		if (then != null && client.gui.screen() instanceof BackupConfirmScreen ask && ask.getTitle().equals(Component.translatable("selectWorld.backupQuestion.experimental")))
			for (var child : ask.children()) if (child instanceof Button b && b.getMessage().equals(Component.translatable("selectWorld.backupJoinSkipButton"))) {
				b.onPress(new KeyEvent(0, 0, 0, false));
				return;
			}
		if (then == null || client.player == null || client.level == null || client.gui.screen() != null) return;
		Runnable run = then;
		then = null;
		run.run();
	}
}
