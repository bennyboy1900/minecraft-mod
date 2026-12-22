package dev.lockout.client;

import dev.lockout.Lockout;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/** Button on the title screen that opens world creation with the LOCKOUT world type already chosen. */
public final class QuickStart {
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, Lockout.id("lockout"));

	private QuickStart() {
	}

	static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof TitleScreen)) return;
			Screens.getWidgets(screen).add(Button.builder(Component.translatable("lockout.quick_start").withColor(Style.GOLD & 0xFFFFFF),
							b -> open(client)).bounds(width / 2 + 104, height / 4 + 48, 72, 20)
					.tooltip(Tooltip.create(Component.translatable("lockout.quick_start.desc"))).build());
		});
	}

	public static void open(Minecraft client) {
		CreateWorldScreen.openCreateWorldScreen(client, () -> client.gui.setScreen(new TitleScreen()),
				context -> new WorldGenSettings(WorldOptions.defaultWithRandomSeed(),
						context.datapackWorldRegistries().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().createWorldDimensions()),
				(managers, registries, cookie) -> new WorldCreationContext(cookie.worldGenSettings(), registries, managers, cookie.dataConfiguration()),
				PRESET,
				(screen, layers, settings, rules, packs) -> screen.createNewWorld(layers, settings, rules));
	}
}
