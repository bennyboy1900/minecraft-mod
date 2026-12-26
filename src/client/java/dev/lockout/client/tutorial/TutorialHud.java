package dev.lockout.client.tutorial;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.tutorial.Scripts;
import dev.lockout.tutorial.Shot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Black bars, the short caption at the top, the name of the mode and the hint how to skip. */
public final class TutorialHud {
	private TutorialHud() {
	}

	public static void draw(GuiGraphicsExtractor g) {
		Draw d = new Draw(g);
		float w = d.width();
		float h = d.height();
		if (!TutorialClient.active()) {
			// Stays dark while everybody is brought to the next place.
			float t = TutorialClient.sinceEnd();
			if (t < 26) d.rect(0, 0, w, h, Style.alpha(0xFF000000, Math.min(1, (26 - t) / 12)));
			return;
		}
		Shot shot = TutorialClient.shot();
		if (shot == null) {
			d.rect(0, 0, w, h, 0xFF000000);
			d.centered(Component.translatable("lockout.tutorial.wait"), w / 2, h / 2 - 4, 1, Style.MUTED);
			return;
		}
		float time = TutorialClient.time();
		boolean first = TutorialClient.number() == 1;
		float bar = Math.round(h * 0.1F);
		// The big screen of the quiz carries text itself, so there the caption keeps to the black.
		boolean quiz = shot.id.startsWith("quiz");
		if (!quiz) d.g.fillGradient(0, (int) bar, (int) w, (int) (bar + h * 0.24F), 0x90000000, 0);
		// Every cut dips into black for a moment.
		float dark = shot.dark > 0 ? time < shot.dark ? 1 : (time - shot.ticks + 4) / 4F : Math.max(1 - time / (first ? 24F : 5F), (time - shot.ticks + 4) / 4F);
		if (dark > 0) d.rect(0, 0, w, h, Style.alpha(0xFF000000, Math.min(1, dark)));
		d.rect(0, 0, w, bar, 0xFF000000);
		d.rect(0, h - bar, w, bar + 1, 0xFF000000);
		// The film about the mole keeps its words, only the hint about the key goes.
		if (TutorialClient.bare && !shot.id.startsWith("mole")) return;
		if (shot.title && time < 62) title(d, time);
		else caption(d, shot, time - (shot.title ? 62 : shot.dark + 3), bar);
		if (!TutorialClient.bare) skip(d, bar);
	}

	private static void title(Draw d, float time) {
		float in = Style.easeOut((time - 8) / 14);
		float out = 1 - Style.easeInOut((time - 50) / 11);
		float alpha = Math.min(in, out);
		if (alpha <= 0.02F) return;
		Component name = Component.translatable("lockout.tutorial.title." + Scripts.trailer(ClientMatch.settings));
		float size = Math.min(5, d.width() * 0.7F / d.font.width(name)) * (1.14F - 0.14F * in + time * 0.0006F);
		float y = d.height() * 0.36F;
		d.centeredShadowed(name, d.width() / 2F, y, size, Style.alpha(Style.GOLD, alpha));
		float line = d.font.width(name) * size / 2 * Style.easeOut((time - 14) / 16);
		d.rect(d.width() / 2F - line, y + size * 9 + 3, line * 2, 1.5F, Style.alpha(Style.WARM, alpha));
	}

	private static void caption(Draw d, Shot shot, float time, float bar) {
		float in = Style.easeOut(time / 8);
		float out = Math.min(1, (shot.ticks - TutorialClient.time()) / 6);
		float alpha = Math.min(in, out);
		if (alpha <= 0.02F) return;
		Component text = Component.translatable("lockout.tutorial." + shot.id);
		if (shot.id.startsWith("quiz")) {
			float size = d.fit(text, 2, d.width() * 0.86F);
			size = Math.min(size, bar * 0.55F / 9);
			d.centered(text, d.width() / 2F, (bar - size * 8) / 2, size, Style.alpha(Style.WARM, alpha));
			return;
		}
		float size = d.fit(text, 2, d.width() * 0.86F);
		float y = bar + 9 - (1 - in) * 8;
		d.centeredShadowed(text, d.width() / 2F, y, size, Style.alpha(Style.WARM, alpha));
		float line = Math.min(46, d.font.width(text) * size / 2) * Style.easeOut((time - 4) / 10);
		d.rect(d.width() / 2F - line, y + size * 9 + 3, line * 2, 1.5F, Style.alpha(Style.GOLD, alpha));
	}

	private static void skip(Draw d, float bar) {
		Component key = Minecraft.getInstance().options.keyJump.getTranslatedKeyMessage();
		Component text = TutorialClient.voted ? Component.translatable("lockout.tutorial.voted", TutorialClient.votes, TutorialClient.needed)
				: TutorialClient.needed > 1 ? Component.translatable("lockout.tutorial.skip_together", key, TutorialClient.votes, TutorialClient.needed)
				: Component.translatable("lockout.tutorial.skip", key);
		d.right(text, d.width() - 8, d.height() - bar / 2 - 3, 0.9F, TutorialClient.votes > 0 ? Style.GOLD : Style.MUTED);
	}
}
