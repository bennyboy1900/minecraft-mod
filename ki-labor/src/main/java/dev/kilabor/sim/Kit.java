package dev.kilabor.sim;

/** What a fighter carries. Tiers: 0 nothing, 1 wood, 2 stone, 3 iron, 4 diamond. */
public record Kit(int sword, int axe, boolean bow, int arrows, boolean shield, int armor, int blocks, boolean bucket, int apples) {
	public static final Kit BARE = new Kit(0, 0, false, 0, false, 0, 0, false, 0);

	public enum Preset {
		SWORD("Schwert", "iron_sword", new Kit(3, 0, false, 0, false, 3, 0, false, 0)),
		AXE("Axt und Schild", "iron_axe", new Kit(0, 3, false, 0, true, 3, 0, false, 0)),
		SHIELD("Schwert und Schild", "shield", new Kit(3, 3, false, 0, true, 3, 0, false, 0)),
		BOW("Bogen", "bow", new Kit(2, 0, true, 32, false, 2, 0, false, 0)),
		FULL("Volle Ausrüstung", "diamond_chestplate", new Kit(4, 4, true, 16, true, 4, 0, false, 2)),
		FISTS("Fäuste", "leather", BARE),
		MIXED("Zufällig gemischt", "ender_pearl", BARE);

		public final String title, icon;
		public final Kit kit;

		Preset(String title, String icon, Kit kit) {
			this.title = title;
			this.icon = icon;
			this.kit = kit;
		}
	}

	private static final float[] SWORDS = {1, 4, 5, 6, 7}, AXES = {1, 7, 9, 9, 9}, AXE_SPEED = {4, 0.8F, 0.8F, 0.9F, 1};
	private static final int[] ARMOR = {0, 7, 12, 15, 20};
	private static final int[] TOUGH = {0, 0, 0, 0, 8};

	public float damage(int slot) {
		return slot == Fighter.SWORD ? SWORDS[sword] : slot == Fighter.AXE ? AXES[axe] : 1;
	}

	/** Ticks until the next blow has its full strength. */
	public float cooldown(int slot) {
		return 20 / (slot == Fighter.SWORD && sword > 0 ? 1.6F : slot == Fighter.AXE ? AXE_SPEED[axe] : 4);
	}

	public float after(float damage) {
		int a = ARMOR[armor];
		float t = 2 + TOUGH[armor] / 4F;
		return damage * (1 - Math.clamp(a - damage / t, a * 0.2F, 20) / 25);
	}
}
