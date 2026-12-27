package dev.lockout.client.events;

import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.core.Flight;
import dev.lockout.core.Pace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The display of the flight event: a round gauge with the speed in it. It turns red and trembles before the flash. */
final class SkyHud {
	/** The gauge is open at the bottom. */
	private static final float FROM = 140, SWEEP = 260, RADIUS = 25;

	private SkyHud() {
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("event.lockout.supersonic." + key, args);
	}

	static void draw(Draw d) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || !SkyView.flying()) return;
		boolean calm = EventView.calm();
		float now = EventView.now(), shown = SkyView.shown(), heat = SkyView.heat(), since = now - SkyView.reached();
		int form = SkyView.form(), own = SkyView.color(p);
		boolean light = form == Flight.BOLT;
		if (light) Figures.edge(d, own, 0.45F * Math.min(1, since / 8));
		else if (heat > 0) Figures.edge(d, 0xFFFF2A1E, heat * (0.4F + 0.2F * Mth.sin(now * 1.6F)));

		int color = heat > 0 ? Style.mix(own, 0xFFFF2A1E, Math.min(1, heat * 1.6F)) : own, white = heat > 0 ? Style.mix(0xFFFFFFFF, 0xFFFF6A5E, heat) : 0xFFFFFFFF;
		float wild = calm ? 0 : heat * heat * 4.5F + (light ? 0.7F : 0);
		float x = d.width() / 2F + wild * Mth.sin(now * 7.3F), y = d.height() - 68 + wild * Mth.cos(now * 9.1F);
		float pop = calm ? 1 : 1 + 0.14F * heat + 0.3F * Math.max(0, 1 - since / 7);
		d.at(x, y, pop, () -> gauge(d, shown, color, white, heat, now));

		Component word = text(SkyView.loading() ? "loading" : heat > 0 ? "overload" : light ? "light" : form == Flight.JETS ? "jets" : "free");
		float wide = d.font.width(word) * 0.8F + 12, top = y - 40 * pop;
		if (heat <= 0 || calm || Mth.sin(now * (1 + heat * 1.5F)) > -0.4F) {
			d.rect(x - wide / 2, top - 3, wide, 12, Style.alpha(0xFF0A0D14, 0.45F));
			d.frame(x - wide / 2, top - 3, wide, 12, color);
			d.centered(word, x, top, 0.8F, white);
		}
		// Height on the right, like in a cockpit.
		d.shadowed(text("height"), x + 38, y - 9, 0.7F, color);
		d.shadowed(Component.literal(Math.round(p.getY()) + " m"), x + 38, y, 1.1F, white);
		float climb = (float) p.getDeltaMovement().y;
		if (Math.abs(climb) > 0.15F) d.shadowed(Component.literal(climb > 0 ? "▲" : "▼"), x + 31, y + 1, 0.8F, color);

		if (since >= 0 && since < 30 && form >= Flight.JETS) {
			float in = Style.easeBack(Math.min(1, since / 6)), gone = Math.min(1, (30 - since) / 8);
			d.centeredShadowed(text(light ? "now_light" : "now_jets"), d.width() / 2F, d.height() * 0.36F, calm ? 2 : (light ? 1.2F : 0.9F) + 1.3F * in, Style.alpha(light ? own : 0xFFFFFFFF, Math.max(0.05F, gone)));
		}
	}

	private static void gauge(Draw d, float shown, int color, int white, float heat, float now) {
		float full = (float) Math.min(1, shown / Flight.FASTEST), red = (float) (Flight.LIGHT * 0.68 / Flight.FASTEST), flash = (float) (Flight.LIGHT / Flight.FASTEST);
		int parts = 52;
		for (int i = 0; i <= parts; i++) {
			float part = i / (float) parts;
			boolean on = part <= full, danger = part >= red && part <= flash;
			int c = on ? danger ? 0xFFFF3A2E : color : Style.alpha(danger ? 0xFFFF3A2E : 0xFFFFFFFF, danger ? 0.35F : 0.18F);
			tick(d, part, RADIUS, on ? 5 : 3, 1.6F, c);
			if (i % 13 == 0) tick(d, part, RADIUS - 6, 2, 1, Style.alpha(white, 0.7F));
		}
		tick(d, full, RADIUS - 5, 9, 1.6F, white);
		String kmh = Integer.toString(Pace.shown(shown));
		d.centeredShadowed(Component.literal(kmh), 0, -8, 1.7F, white);
		d.centeredShadowed(Component.literal("km/h"), 0, 8, 0.65F, color);
	}

	/** One line of the circle, pointing at its middle. */
	private static void tick(Draw d, float part, float radius, float length, float wide, int color) {
		var pose = d.g.pose();
		pose.pushMatrix();
		pose.rotate((float) Math.toRadians(FROM + SWEEP * part));
		pose.translate(radius, 0);
		pose.scale(length / 10, wide / 10);
		d.g.fill(0, -5, 10, 5, color);
		pose.popMatrix();
	}
}
