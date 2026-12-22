package dev.lockout.client;

import net.minecraft.util.ARGB;

/** Shared colours and easing, so that walls, HUD and screens look like one product. */
public final class Style {
	public static final int INK = 0xFF0F1013;
	public static final int PANEL = 0xE6191B20;
	public static final int CARD = 0xFF24262D;
	public static final int CARD_HOVER = 0xFF363A44;
	public static final int LINE = 0xFF3C404A;
	public static final int GOLD = 0xFFFFC83D;
	public static final int WARM = 0xFFF4EFE3;
	public static final int MUTED = 0xFF9B9EA8;
	public static final int GOOD = 0xFF6BD65F;
	public static final int BAD = 0xFFFF6B5E;

	private Style() {
	}

	public static int alpha(int color, float alpha) {
		return ARGB.color(Math.clamp((int) (ARGB.alpha(color) * alpha), 0, 255), color);
	}

	public static int mix(int from, int to, float t) {
		return ARGB.srgbLerp(Math.clamp(t, 0, 1), from, to);
	}

	public static float easeOut(float t) {
		float u = 1 - Math.clamp(t, 0, 1);
		return 1 - u * u * u;
	}

	public static float easeInOut(float t) {
		t = Math.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** Overshoots slightly before it settles. */
	public static float easeBack(float t) {
		float u = Math.clamp(t, 0, 1) - 1;
		return 1 + 2.7F * u * u * u + 1.7F * u * u;
	}

	public static String time(int ticks) {
		int seconds = Math.max(0, (ticks + 19) / 20);
		return seconds >= 3600 ? String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
				: String.format("%d:%02d", seconds / 60, seconds % 60);
	}
}
