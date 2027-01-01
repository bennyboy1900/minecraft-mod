package dev.kilabor.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

public final class KiLaborClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Follow.init();
		ClientTickEvents.START_CLIENT_TICK.register(Follow::early);
		ClientTickEvents.END_CLIENT_TICK.register(LabWorld::tick);
		ClientTickEvents.END_CLIENT_TICK.register(Follow::tick);
		// The logo of Rambazamba hangs next to the buttons at this place. If it is there, this one goes right below it.
		boolean neighbour = FabricLoader.getInstance().isModLoaded("lockout");
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof TitleScreen) Screens.getWidgets(screen).add(new LabButton(width / 2 + 105, height / 4 + (neighbour ? 89 : 60)));
		});
	}

	/** A small board with a face that blinks and the name. */
	private static final class LabButton extends AbstractButton {
		private float lift;
		private long last;

		LabButton(int x, int y) {
			super(x, y, 81, 22, Component.literal("KI-Labor"));
			setTooltip(Tooltip.create(Component.literal("Bots trainieren, beobachten und herausfordern")));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			LabScreen.show(null);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			long now = Util.getMillis();
			float frame = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1000F);
			last = now;
			lift = Math.clamp(lift + (isHovered() || isFocused() ? 1 : -1) * frame * 8, 0, 1);
			Pen d = new Pen(g);
			float y = getY() - 2 * Look.out(lift), x = getX();
			d.round(x - 1, y - 1, width + 2, height + 2, 3, Look.mix(0xFF05090D, Look.GREEN, lift * 0.7F));
			d.round(x, y, width, height, 3, Look.mix(Look.BOARD, Look.ROW, lift));
			d.round(x + 4, y + 4, 14, 14, 2, Look.GREEN);
			boolean blink = now % 3600 < 140;
			d.rect(x + 7, y + (blink ? 10 : 8), 2, blink ? 1 : 4, Look.INK);
			d.rect(x + 13, y + (blink ? 10 : 8), 2, blink ? 1 : 4, Look.INK);
			d.rect(x + 8, y + 14, 6, 1, Look.INK);
			d.text("KI-Labor", x + 23, y + 7, 1.1F, Look.mix(Look.TEXT, 0xFFFFFFFF, lift));
			boolean any = LabScreen.lab() != null && LabScreen.lab().any();
			if (any) d.dot(x + width - 6, y + 6, 2 + 0.5F * (float) Math.sin(now / 200.0), Look.GREEN);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
