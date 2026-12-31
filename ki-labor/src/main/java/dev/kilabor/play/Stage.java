package dev.kilabor.play;

/** The parts of the way to the dragon, in the order most people take them. */
public enum Stage {
	TOOLS("Steinwerkzeug", "stone_pickaxe", "tools"), IRON("Eisen", "iron_ingot", "iron"), PORTAL("Portal gebaut", "obsidian", "portal"), NETHER("Im Nether", "netherrack", "nether"),
	FORTRESS("Netherfestung", "nether_bricks", "fortress"), RODS("Lohenruten", "blaze_rod", "heap"), PEARLS("Enderperlen", "ender_pearl", "pearls"), STRONGHOLD("Stronghold", "ender_eye", "room"),
	END("Im Ende", "end_stone", "end"), DRAGON("Drache besiegt", "dragon_head", "dragon");

	public static final int COUNT = values().length;
	public final String title, icon;
	private final String split;

	Stage(String title, String icon, String split) {
		this.title = title;
		this.icon = icon;
		this.split = split;
	}

	static Stage of(String split) {
		for (Stage s : values()) if (s.split.equals(split)) return s;
		return null;
	}

	/** Minutes and seconds, or a line for never. */
	public static String time(int ticks) {
		if (ticks < 0) return "–";
		int s = ticks / 20;
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}
}
