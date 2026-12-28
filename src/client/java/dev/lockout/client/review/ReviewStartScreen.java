package dev.lockout.client.review;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.events.Catalog;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** The door to the review: first the password, then how far along everybody is and the button that starts it. */
public final class ReviewStartScreen extends BaseScreen {
	private final Screen parent;
	private boolean known, sure;
	private EditBox box;
	private String typed = "";
	private float wrong = -10, since;

	ReviewStartScreen(Screen parent, boolean known) {
		super(Component.translatable("lockout.review.title"));
		this.parent = parent;
		this.known = known;
	}

	void answer(String what) {
		if (what.equals("wrong")) {
			wrong = age;
			UiSounds.play(Sounds.DENY, 1, 0.7F);
			if (box != null) box.setValue("");
		} else if (what.equals("welcome") && !known) {
			known = true;
			since = age;
			UiSounds.play(Sounds.ABILITY_READY, 1, 0.8F);
			rebuildWidgets();
		}
	}

	@Override
	protected void init() {
		box = null;
		if (known) return;
		box = new EditBox(font, width / 2 - 74, height / 2 + 5, 148, 14, Component.translatable("lockout.review.password"));
		box.setBordered(false);
		box.setMaxLength(32);
		box.addFormatter((text, from) -> FormattedCharSequence.forward("•".repeat(text.length()), net.minecraft.network.chat.Style.EMPTY));
		box.setHint(Component.translatable("lockout.review.password").withColor(Style.MUTED));
		box.setValue(typed);
		box.setResponder(text -> typed = text);
		addRenderableWidget(box);
		setInitialFocus(box);
	}

	@Override
	protected void draw() {
		float w = Math.min(280, width - 16), h = known ? 196 : 144, x = Math.round((width - w) / 2), y = Math.round((height - h) / 2);
		float shake = age - wrong < 0.4F ? 4 * Mth.sin((age - wrong) * 50) * (1 - (age - wrong) / 0.4F) : 0;
		d.plate(x, y, w, h, 1);
		ReviewClient.gradient(d, x + 1, y, w - 2, 2, 1);
		d.item("writable_book", x + w / 2, y + 22, 24);
		d.fittedCentered(title, x + w / 2, y + 38, 1.4F, w - 20, 0xFFFFFFFF);
		if (!known) {
			d.fittedCentered(Component.translatable("lockout.review.password.desc"), x + w / 2, y + 54, 0.8F, w - 20, Style.MUTED);
			float bx = width / 2F - 82 + shake, by = Math.round(height / 2F);
			d.rect(bx, by, 164, 17, Style.INK);
			d.frame(bx, by, 164, 17, age - wrong < 1.5F ? Style.BAD : ReviewClient.ACCENT);
			box.setPosition(Math.round(bx) + 7, Math.round(by) + 5);
			if (age - wrong < 1.5F) d.fittedCentered(Component.translatable("lockout.review.password.wrong"), x + w / 2, by + 20, 0.75F, w - 20, Style.BAD);
			button("back", Component.translatable("gui.back"), x + 12, y + h - 28, 70, 18, Style.LINE, this::onClose);
			float over = widget("enter", x + 90, y + h - 28, w - 102, 18, b -> enter());
			ReviewClient.big(d, Component.translatable("lockout.review.enter"), null, x + 90, y + h - 28, w - 102, 18, over);
			return;
		}
		int all = Catalog.ALL.size(), looked = ReviewClient.looked(), notes = ReviewClient.book().written();
		d.fittedCentered(Component.translatable("lockout.review.start.desc"), x + w / 2, y + 54, 0.8F, w - 20, Style.MUTED);
		float in = Style.easeOut((age - since) * 1.6F);
		d.rect(x + 16, y + 72, w - 32, 6, Style.INK);
		ReviewClient.gradient(d, x + 16, y + 72, (w - 32) * looked / all * in, 6, 1);
		d.fitted(Component.translatable("lockout.review.looked", looked, all), x + 16, y + 82, 0.8F, w / 2 - 20, Style.WARM);
		Component written = Component.translatable("lockout.review.written", notes);
		d.right(written, x + w - 16, y + 82, d.fit(written, 0.8F, w / 2 - 20), Style.WARM);
		float over = widget("start", x + 16, y + 98, w - 32, 32, b -> {
			UiSounds.click();
			ReviewClient.send("review_start", "", 0);
			minecraft.gui.setScreen(null);
		});
		ReviewClient.big(d, Component.translatable(looked > 0 && looked < all ? "lockout.review.continue" : "lockout.review.start"), null, x + 16, y + 98, w - 32, 32, over);
		float half = (w - 38) / 2;
		button("notes", Component.translatable("lockout.review.show_notes"), x + 16, y + 138, half, 18, ReviewClient.ACCENT, () -> minecraft.gui.setScreen(new ReviewScreen(this)));
		button("forget", Component.translatable(sure ? "lockout.review.forget_sure" : "lockout.review.forget"), x + 22 + half, y + 138, half, 18, sure ? Style.BAD : Style.LINE, () -> {
			if (sure) ReviewClient.send("review_forget", "", 0);
			sure = !sure;
		}, Component.translatable("lockout.review.forget.desc"));
		button("back", Component.translatable("gui.back"), x + 16, y + 160, w - 32, 16, Style.LINE, this::onClose);
		d.fittedCentered(Component.translatable("lockout.review.file"), x + w / 2, y + h - 13, 0.65F, w - 20, Style.MUTED);
	}

	private void enter() {
		if (typed.isEmpty()) return;
		UiSounds.click();
		ReviewClient.send("review_ask", typed, 0);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!known && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
			enter();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ClientMatch.present || ClientMatch.state != GameState.LOBBY) minecraft.gui.setScreen(null);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
