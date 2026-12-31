package dev.kilabor.client;

import net.minecraft.util.ARGB;

import java.util.Locale;

/** Colours, easing and number formats that everything here has in common. */
final class Look {
	static final int BACK = 0xFF0C1720, BOARD = 0xFF172631, HOLE = 0xFF0B141B, EDGE = 0xFF22364A, ROW = 0xFF22394A, CHOSEN = 0xFF1C4A2C, HOVER = 0xFF2B4659,
			GREEN = 0xFF14E62E, GOLD = 0xFFFFC23D, GREY = 0xFF8FA3B0, TEXT = 0xFFEAF2F6, RED = 0xFFFF5D5D, INK = 0xFF04180A, GRID = 0xFF22333F;

	private Look() {
	}

	static int alpha(int color, float alpha) {
		return ARGB.color(Math.clamp((int) (ARGB.alpha(color) * alpha), 0, 255), color);
	}

	static int mix(int from, int to, float t) {
		return ARGB.srgbLerp(Math.clamp(t, 0, 1), from, to);
	}

	static float out(float t) {
		float u = 1 - Math.clamp(t, 0, 1);
		return 1 - u * u * u;
	}

	/** Overshoots a little before it settles. */
	static float back(float t) {
		float u = Math.clamp(t, 0, 1) - 1;
		return 1 + 2.7F * u * u * u + 1.7F * u * u;
	}

	static String number(double v) {
		if (v >= 1e9) return String.format(Locale.GERMAN, "%.1f Mrd.", v / 1e9);
		if (v >= 1e6) return String.format(Locale.GERMAN, "%.1f Mio.", v / 1e6);
		return String.format(Locale.GERMAN, "%,.0f", v);
	}

	static String percent(double part) {
		double p = part * 100;
		return part < 0 ? "–" : String.format(Locale.GERMAN, p > 0 && p < 10 ? "%.1f %%" : "%.0f %%", p);
	}

	static String one(double v) {
		return String.format(Locale.GERMAN, "%.1f", v);
	}

	/** Ticks as minutes and seconds. */
	static String time(double ticks) {
		int s = (int) (ticks / 20);
		return s >= 3600 ? String.format("%d:%02d:%02d Std.", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d min", s / 60, s % 60);
	}

	static String span(long seconds) {
		return seconds >= 3600 ? seconds / 3600 + " Std. " + seconds / 60 % 60 + " min" : seconds >= 60 ? seconds / 60 + " min" : seconds + " s";
	}
}
