package dev.lockout.client;

import dev.lockout.Lockout;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/** Button on the title screen that opens world creation with the world type of the mod already chosen. */
public final class QuickStart {
	public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, Lockout.id("lockout"));

	/** Name and mascot of the mod, drawn by tools/make_logo.py at four times this size. */
	public static final Identifier LOGO = Lockout.id("textures/gui/logo.png");
	public static final int LOGO_WIDTH = 81;
	public static final int LOGO_HEIGHT = 32;

	private QuickStart() {
	}

	static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			dev.lockout.client.events.EventGear.watch(screen);
			if (!(screen instanceof TitleScreen)) return;
			Screens.getWidgets(screen).add(new LogoButton(client, width / 2 + 105, height / 4 + 53));
		});
	}

	/** The logo itself is the button, right next to the usual ones. */
	private static final class LogoButton extends AbstractButton {
		private final Minecraft client;

		LogoButton(Minecraft client, int x, int y) {
			super(x, y, LOGO_WIDTH, LOGO_HEIGHT, Component.translatable("lockout.quick_start"));
			this.client = client;
			setTooltip(Tooltip.create(Component.translatable("lockout.quick_start.desc")));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			open(client);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			int hop = isHovered() || isFocused() ? 2 : 0;
			g.blit(GuiPipeline.TEXTURED, LOGO, getX(), getY() - hop, 0, 0, width, height, width, height);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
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
