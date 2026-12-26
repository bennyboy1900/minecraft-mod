package dev.lockout.client.mole;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.client.Keys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Gives the mouse to the tablet. It draws nothing itself, and the legs keep working. */
final class TabletScreen extends Screen {
	TabletScreen() {
		super(Component.translatable("lockout.mole.tablet"));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
	}

	private List<KeyMapping> legs() {
		var o = minecraft.options;
		return List.of(o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (Keys.BOARD.matches(event) || minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		if (minecraft.options.keyChat.matches(event) && MoleView.phase().equals("meeting")) {
			Tablet.hide();
			minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
			return true;
		}
		for (KeyMapping key : legs()) if (key.matches(event)) {
			KeyMapping.set(InputConstants.getKey(event), true);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		for (KeyMapping key : legs()) if (key.matches(event)) {
			KeyMapping.set(InputConstants.getKey(event), false);
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.isLeftMouse()) Tablet.click();
		return true;
	}

	/** The right button turns the head, so that nobody has to put the tablet away to look around. */
	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (event.isRightMouse() && minecraft.player != null) minecraft.player.turn(dx * 4, dy * 4);
		return true;
	}

	@Override
	public void onClose() {
		Tablet.hide();
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
