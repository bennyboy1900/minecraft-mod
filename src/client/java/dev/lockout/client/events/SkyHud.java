package dev.lockout.client.events;

import dev.lockout.Lockout;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.core.Flight;
import dev.lockout.core.Pace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

import java.util.function.UnaryOperator;

/** The display of the flight event: the speed over a thin line that fills up. It turns red and trembles before the flash. */
final class SkyHud {
	private static final float WIDE = 176;
	private static final UnaryOperator<net.minecraft.network.chat.Style> FONT = style -> style.withFont(new FontDescription.Resource(Lockout.id("flight")));

	private SkyHud() {
	}

	private static MutableComponent text(String key, Object... args) {
		return Component.translatable("event.lockout.supersonic." + key, args);
	}

	static void draw(Draw d) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || !SkyView.flying()) return;
		boolean calm = EventView.calm();
		float now = EventView.now(), shown = SkyView.shown(), heat = SkyView.heat(), since = now - SkyView.reached();
		int form = SkyView.form(), own = SkyView.color(p);
		boolean light = form == Flight.BOLT;
		if (light) Figures.edge(d, own, 0.22F * Math.min(1, since / 8));
		else if (heat > 0) Figures.edge(d, 0xFFFF2A1E, heat * (0.4F + 0.2F * Mth.sin(now * 1.6F)));

		int color = heat > 0 ? Style.mix(own, 0xFFFF2A1E, Math.min(1, heat * 1.6F)) : own, white = heat > 0 ? Style.mix(0xFFFFFFFF, 0xFFFF5A4C, heat) : 0xFFFFFFFF;
		float wild = calm ? 0 : heat * heat * 4 + (light ? 0.5F : 0);
		float x = d.width() / 2F + wild * Mth.sin(now * 7.3F), y = d.height() - 56 + wild * Mth.cos(now * 9.1F);
		float pop = calm ? 1 : 1 + 0.22F * heat + 0.35F * Math.max(0, 1 - since / 7);

		// The speed in large letters. When it gets too much, its colours come apart.
		Component kmh = Component.literal(Integer.toString(Pace.shown(shown))).withStyle(FONT);
		if (wild > 0.4F && !light) {
			d.centered(kmh, x - wild * 0.7F, y - 21 * pop, 1.9F * pop, Style.alpha(0xFFFF2A1E, 0.55F));
			d.centered(kmh, x + wild * 0.7F, y - 21 * pop, 1.9F * pop, Style.alpha(0xFF35E0FF, 0.45F));
		}
		soft(d, kmh, x, y - 21 * pop, 1.9F * pop, white, 1);
		float beside = d.font.width(kmh) * 0.95F * pop + 4;
		d.shadowed(Component.literal("km/h").withStyle(FONT), x + beside, y - 13, 0.8F, Style.alpha(white, 0.75F));

		// A thin line that fills up, with a mark for the wings and one for the light.
		float left = x - WIDE / 2F, full = (float) Math.min(1, shown / Flight.FASTEST);
		d.rect(left - 1, y - 1.5F, WIDE + 2, 4, 0x55060A12);
		d.rect(left, y, WIDE, 1, Style.alpha(0xFFFFFFFF, 0.35F));
		d.rect(left, y - 0.5F, WIDE * full, 2, color);
		d.rect(left + WIDE * full - 1, y - 2, 2, 5, white);
		// The boost right below it. It blinks when it is full enough to fire again.
		float fuel = SkyView.fuel();
		d.rect(left - 1, y + 3.5F, WIDE + 2, 3, 0x55060A12);
		d.rect(left, y + 4.5F, WIDE * fuel, 1, SkyView.boosts() ? 0xFFFFFFFF : Style.alpha(fuel >= 1 ? 0xFFFFFFFF : color, fuel < 0.12F ? 0.35F : 0.85F));
		for (double mark : new double[]{Flight.WINGS, Flight.LIGHT}) {
			boolean reached = shown >= mark;
			d.rect(left + WIDE * (float) (mark / Flight.FASTEST) - 0.5F, y - 3, 1, 7, reached ? color : Style.alpha(0xFFFFFFFF, 0.55F));
		}

		Component word = text(SkyView.loading() ? "loading" : heat > 0 ? "overload" : light ? "light" : form == Flight.JETS ? "jets" : "free").withStyle(FONT);
		if (heat <= 0 || calm || Mth.sin(now * (1 + heat * 1.5F)) > -0.4F) d.shadowed(word, left, y - 12, 0.8F, color);
		float climb = (float) p.getDeltaMovement().y;
		Component height = Component.literal((climb > 0.15F ? "↑ " : climb < -0.15F ? "↓ " : "") + Math.round(p.getY()) + " m").withStyle(FONT);
		d.shadowed(height, left + WIDE - d.font.width(height) * 0.8F, y - 12, 0.8F, Style.alpha(white, 0.9F));

		if (since >= 0 && since < 34 && form >= Flight.JETS) {
			float in = calm ? 1 : Style.easeOut(Math.min(1, since / 9)), gone = Math.min(1, (34 - since) / 10), size = (light ? 2.6F : 2.1F) * (1.5F - 0.5F * in);
			Component name = text(light ? "now_light" : "now_jets").withStyle(FONT);
			float high = d.height() * 0.35F;
			soft(d, name, d.width() / 2F, high, size, light ? Style.mix(own, 0xFFFFFFFF, 0.6F) : 0xFFFFFFFF, Math.max(0.05F, gone * in));
			float line = d.font.width(name) * size * 0.5F * in + 18;
			d.rect(d.width() / 2F - line, high + 12 * size, line * 2, 1, Style.alpha(own, gone * 0.9F));
		}
	}

	/** Large letters with a thin shadow. The one of the game grows with them and makes them hard to read. */
	private static void soft(Draw d, Component text, float x, float y, float size, int color, float alpha) {
		d.centered(text, x + 0.8F, y + 0.8F, size, Style.alpha(0xFF05070C, 0.6F * alpha));
		d.centered(text, x, y, size, Style.alpha(color, alpha));
	}
}
