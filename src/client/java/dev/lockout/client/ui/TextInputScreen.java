package dev.lockout.client.ui;

import dev.lockout.client.Style;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Small dialog for a team name or a seed. */
public final class TextInputScreen extends Screen {
	private final String initial;
	private final int maxLength;
	private final Consumer<String> done;
	private final Screen parent;
	private EditBox box;

	public TextInputScreen(Component title, String initial, int maxLength, Consumer<String> done) {
		this(title, initial, maxLength, done, null);
	}

	/** @param parent where to go back to, or null for the game */
	public TextInputScreen(Component title, String initial, int maxLength, Consumer<String> done, Screen parent) {
		super(title);
		this.parent = parent;
		this.initial = initial;
		this.maxLength = maxLength;
		this.done = done;
	}

	@Override
	protected void init() {
		box = new EditBox(font, width / 2 - 100, height / 2 - 12, 200, 20, title);
		box.setMaxLength(maxLength);
		box.setValue(initial);
		addRenderableWidget(box);
		setInitialFocus(box);
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
			done.accept(box.getValue());
			onClose();
		}).bounds(width / 2 - 100, height / 2 + 16, 98, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(width / 2 + 2, height / 2 + 16, 98, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		graphics.fill(width / 2 - 112, height / 2 - 40, width / 2 + 112, height / 2 + 46, Style.PANEL);
		graphics.outline(width / 2 - 112, height / 2 - 40, 224, 86, Style.GOLD);
		graphics.centeredText(font, title, width / 2, height / 2 - 28, Style.WARM);
		super.extractRenderState(graphics);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
