package dev.lockout.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Lockout;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public final class Keys {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Lockout.id("lockout"));
	public static final KeyMapping BOARD = key("board", InputConstants.KEY_B);
	public static final KeyMapping LOADOUT = key("loadout", InputConstants.KEY_V);
	public static final KeyMapping ABILITY_1 = key("ability_1", InputConstants.KEY_R);
	public static final KeyMapping ABILITY_2 = key("ability_2", InputConstants.KEY_G);
	public static final KeyMapping ABILITY_3 = key("ability_3", InputConstants.KEY_H);
	/** The one ability of Lucky Pillars. */
	public static final KeyMapping SKILL = key("skill", InputConstants.KEY_Z);
	/** Orders for the nanobots. */
	public static final KeyMapping SWARM = key("swarm", InputConstants.KEY_X);
	/** Both only while all events are gone through one by one. */
	public static final KeyMapping REVIEW_NEXT = key("review_next", InputConstants.KEY_N);
	public static final KeyMapping REVIEW_MENU = key("review_menu", InputConstants.KEY_M);
	public static final KeyMapping HOST_MENU = key("host_menu", InputConstants.KEY_O);

	/** Minecraft's own narrator shortcut is nailed to Ctrl+B. This one replaces it and starts out without a key. */
	public static final KeyMapping NARRATOR = key("narrator", InputConstants.UNKNOWN.getValue());

	private Keys() {
	}

	private static KeyMapping key(String name, int code) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lockout." + name, code, CATEGORY));
	}

	static void init() {
	}
}
