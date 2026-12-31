package dev.kilabor.sim;

/** What a fighter carries. Tiers: 0 nothing, 1 wood, 2 stone, 3 iron, 4 diamond, 5 netherite. */
public record Kit(int sword, int axe, boolean bow, int arrows, boolean shield, int armor, int blocks, boolean bucket, int apples, Arms arms) {
	/**
	 * The things that only some ways of fighting need.
	 * @param enchanted Protection IV on all armor, Sharpness V on swords, axes and spears, Power V and Flame on bows
	 * @param mace with Density V
	 * @param burst level of Wind Burst on the mace
	 * @param spear of netherite with Lunge III
	 * @param carts minecarts with TNT, and as many rails
	 */
	public record Arms(boolean enchanted, boolean mace, int burst, boolean spear, int wind, int carts, int totems) {
		/** Whether there is more to it than coming close and hitting. */
		public boolean special() {
			return mace || spear || carts > 0;
		}

		static final Arms NONE = new Arms(false, false, 0, false, 0, 0, 0);
	}

	public static final Kit BARE = new Kit(0, 0, false, 0, false, 0, 0, false, 0);

	public Kit(int sword, int axe, boolean bow, int arrows, boolean shield, int armor, int blocks, boolean bucket, int apples) {
		this(sword, axe, bow, arrows, shield, armor, blocks, bucket, apples, Arms.NONE);
	}

	/** The order is written into files, new ones only at the end. */
	public enum Preset {
		SWORD("Schwert", "iron_sword", new Kit(3, 0, false, 0, false, 3, 0, false, 0)),
		AXE("Axt und Schild", "iron_axe", new Kit(0, 3, false, 0, true, 3, 0, false, 0)),
		SHIELD("Schwert und Schild", "shield", new Kit(3, 3, false, 0, true, 3, 0, false, 0)),
		BOW("Bogen", "bow", new Kit(2, 0, true, 32, false, 2, 0, false, 0)),
		FULL("Volle Ausrüstung", "diamond_chestplate", new Kit(4, 4, true, 16, true, 4, 0, false, 2)),
		FISTS("Fäuste", "leather", BARE),
		MIXED("Zufällig gemischt", "ender_pearl", BARE),
		MACE("Mace", "mace", new Kit(0, 5, false, 0, true, 5, 0, false, 8, new Arms(true, true, 1, false, 64, 0, 0))),
		SPEAR_MACE("Speer und Mace", "wind_charge", new Kit(0, 0, false, 0, false, 5, 0, false, 8, new Arms(true, true, 1, true, 64, 0, 2))),
		SPEAR("Speer", "netherite_spear", new Kit(5, 0, false, 0, true, 5, 0, false, 8, new Arms(true, false, 0, true, 0, 0, 0))),
		CART("TNT-Lore", "tnt_minecart", new Kit(5, 0, true, 64, false, 5, 0, false, 8, new Arms(true, false, 0, false, 0, 12, 2))),
		TOTEM("Netherite und Totem", "totem_of_undying", new Kit(5, 5, false, 0, false, 5, 0, false, 8, new Arms(true, false, 0, false, 0, 0, 2))),
		ALL("Alles abwechselnd", "nether_star", BARE);

		public static final int COUNT = values().length;
		public final String title, icon;
		public final Kit kit;

		Preset(String title, String icon, Kit kit) {
			this.title = title;
			this.icon = icon;
			this.kit = kit;
		}

		/** Whether it stands for several others and not for fixed things. */
		public boolean many() {
			return this == MIXED || this == ALL;
		}
	}

	private static final float[] SWORDS = {1, 4, 5, 6, 7, 8}, AXES = {1, 7, 9, 9, 9, 10}, AXE_SPEED = {4, 0.8F, 0.8F, 0.9F, 1, 1};
	private static final int[] ARMOR = {0, 7, 12, 15, 20, 20};
	private static final int[] TOUGH = {0, 0, 0, 0, 8, 12};

	/** Only what makes this way of fighting special. Whoever has a mace and a spear keeps one of them half of the time. */
	public Kit pure(int which) {
		boolean both = arms.mace && arms.spear;
		Arms a = new Arms(arms.enchanted, arms.mace && !(both && which == 0), arms.burst, arms.spear && !(both && which == 1), arms.wind, arms.carts, arms.totems);
		return new Kit(both ? sword : 0, both ? axe : 0, bow, arrows, shield, armor, blocks, bucket, apples, a);
	}

	/** Whether somebody with these things can get high up into the air. */
	public boolean flies() {
		return arms.wind > 0 || arms.spear || arms.burst > 0;
	}

	public float damage(int slot) {
		float sharp = arms.enchanted ? 3 : 0;
		return slot == Fighter.SWORD ? SWORDS[sword] + (sword > 0 ? sharp : 0) : slot == Fighter.AXE ? AXES[axe] + sharp : slot == Fighter.MACE ? 6 : slot == Fighter.SPEAR ? 5 + sharp : 1;
	}

	/** Ticks until the next blow has its full strength. */
	public float cooldown(int slot) {
		return 20 / (slot == Fighter.SWORD && sword > 0 ? 1.6F : slot == Fighter.AXE ? AXE_SPEED[axe] : slot == Fighter.MACE ? 0.6F : slot == Fighter.SPEAR ? 1 / 1.15F : 4);
	}

	/** What a fall adds to the blow of a mace, Density included. */
	public static float smash(double fallen) {
		if (fallen <= 1.5) return 0;
		double d = fallen <= 3 ? 4 * fallen : fallen <= 8 ? 12 + 2 * (fallen - 3) : 22 + fallen - 8;
		return (float) (d + 2.5 * fallen);
	}

	public float after(float damage) {
		int a = ARMOR[armor];
		float t = 2 + TOUGH[armor] / 4F;
		return magic(damage * (1 - Math.clamp(a - damage / t, a * 0.2F, 20) / 25));
	}

	/** What Protection leaves of damage that armor does not stop, like fire. */
	public float magic(float damage) {
		return arms.enchanted ? damage * 0.36F : damage;
	}

	/** How little a blow moves its wearer. */
	public float firm() {
		return armor == 5 ? 0.6F : 1;
	}
}
