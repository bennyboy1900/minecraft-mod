package dev.kilabor.life;

/** The recipe book of the game. A bot only has the buttons, it has to find out by itself what comes of them. */
public enum Recipe {
	PLANKS(Thing.PLANKS, 4, 0, Thing.LOG, 1), STICKS(Thing.STICK, 4, 0, Thing.PLANKS, 2), TABLE(Thing.TABLE, 1, 0, Thing.PLANKS, 4),
	WOOD_PICK(Thing.WOOD_PICK, 1, Stuff.TABLE, Thing.PLANKS, 3, Thing.STICK, 2), WOOD_SWORD(Thing.WOOD_SWORD, 1, Stuff.TABLE, Thing.PLANKS, 2, Thing.STICK, 1),
	STONE_PICK(Thing.STONE_PICK, 1, Stuff.TABLE, Thing.COBBLE, 3, Thing.STICK, 2), STONE_SWORD(Thing.STONE_SWORD, 1, Stuff.TABLE, Thing.COBBLE, 2, Thing.STICK, 1),
	FURNACE(Thing.FURNACE, 1, Stuff.TABLE, Thing.COBBLE, 8), IRON_PICK(Thing.IRON_PICK, 1, Stuff.TABLE, Thing.INGOT, 3, Thing.STICK, 2),
	/** Needs something to burn as well and takes ten seconds. */
	SMELT(Thing.INGOT, 1, Stuff.FURNACE, Thing.RAW, 1);

	public static final Recipe[] ALL = values();
	public final Thing out;
	public final int many;
	/** The block that has to be within reach, or 0. */
	public final byte at;
	private final Thing[] of;
	private final int[] need;

	Recipe(Thing out, int many, int at, Object... of) {
		this.out = out;
		this.many = many;
		this.at = (byte) at;
		this.of = new Thing[of.length / 2];
		need = new int[of.length / 2];
		for (int i = 0; i < need.length; i++) {
			this.of[i] = (Thing) of[2 * i];
			need[i] = (Integer) of[2 * i + 1];
		}
	}

	boolean pays(int[] bag) {
		for (int i = 0; i < of.length; i++) if (bag[of[i].ordinal()] < need[i]) return false;
		return this != SMELT || bag[Thing.COAL.ordinal()] > 0 || bag[Thing.PLANKS.ordinal()] > 0 || bag[Thing.LOG.ordinal()] > 0;
	}

	void pay(int[] bag) {
		for (int i = 0; i < of.length; i++) bag[of[i].ordinal()] -= need[i];
		if (this == SMELT) bag[(bag[Thing.COAL.ordinal()] > 0 ? Thing.COAL : bag[Thing.PLANKS.ordinal()] > 0 ? Thing.PLANKS : Thing.LOG).ordinal()]--;
	}
}
