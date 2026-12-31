package dev.kilabor.macro;

/** Everything that gives effects, for the way to "How Did We Get Here?". Together these are all 35 effects of the advancement. */
public enum Boost {
	// The shortest effect of each source counts, because all of them have to be there at the same moment.
	DRINKS("Tränke der Oberwelt", "potion", 800, "speed", "slowness", "strength", "jump_boost", "night_vision", "invisibility", "water_breathing", "weakness", "slow_falling", "resistance"),
	FIRE("Tränke des Nethers", "ghast_tear", 1800, "fire_resistance", "regeneration"),
	WIND("Tränke der Prüfungskammer", "breeze_rod", 1800, "wind_charged", "weaving", "oozing", "infested", "freezing"),
	APPLE("Goldener Apfel", "golden_apple", 2400, "absorption"),
	PUFFER("Kugelfisch", "pufferfish", 300, "hunger", "nausea", "poison"),
	BLIND("Verdächtiger Eintopf", "suspicious_stew", 220, "blindness"),
	GLOW("Spektralpfeil", "spectral_arrow", 200, "glowing"),
	FLOAT("Shulker", "shulker_shell", 200, "levitation"),
	DARK("Sculk-Kreischer", "sculk_shrieker", 260, "darkness"),
	WITHER("Witherrose", "wither_rose", 140, "wither"),
	FATIGUE("Großer Wächter", "prismarine_crystals", 6000, "mining_fatigue"),
	OMEN("Unheilsflasche", "ominous_bottle", 120000, "bad_omen"),
	RAID("Dorf mit Unheil", "crossbow", 600, "raid_omen"),
	TRIAL("Prüfungskammer mit Unheil", "ominous_trial_key", 18000, "trial_omen"),
	HERO("Überfall abgewehrt", "totem_of_undying", 48000, "hero_of_the_village"),
	// Last as long as the base stands.
	BEACON("Leuchtfeuer", "beacon", 0, "haste"),
	SEA("Aquisator und Meerestiere", "conduit", 0, "conduit_power", "dolphins_grace", "breath_of_the_nautilus");

	public static final int COUNT = values().length, ALL;
	public final String title, icon;
	/** How long it lasts, 0 as long as the base stands. */
	public final int ticks;
	public final String[] effects;

	static {
		int n = 0;
		for (Boost b : values()) n += b.effects.length;
		ALL = n;
	}

	Boost(String title, String icon, int ticks, String... effects) {
		this.title = title;
		this.icon = icon;
		this.ticks = ticks;
		this.effects = effects;
	}
}
