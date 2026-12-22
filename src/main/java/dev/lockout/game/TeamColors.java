package dev.lockout.game;

/** Twelve clearly different colours. The dye decides which blocks a team gets, the rgb value is used for everything drawn. */
public final class TeamColors {
	private static final String[] DYES = {"red", "blue", "lime", "yellow", "purple", "orange", "cyan", "pink", "white", "green",
			"brown", "light_blue"};
	private static final int[] RGB = {0xF2453D, 0x3F6BFF, 0x7FE03A, 0xFFD23F, 0xA24BFF, 0xFF8A2B, 0x19C3C9, 0xFF7FC4, 0xF1F1EC,
			0x2F9E44, 0xA8693B, 0x74C7FF};

	private TeamColors() {
	}

	public static String dye(int team) {
		return DYES[team];
	}

	public static int rgb(int team) {
		return RGB[team];
	}
}
