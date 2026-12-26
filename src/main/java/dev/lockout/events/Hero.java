package dev.lockout.events;

import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/** Everybody one can turn into. The skin of each is the picture textures/entity/hero/&lt;key&gt;.png and may be replaced by any other skin. */
public enum Hero {
	SPIDER("cobweb", 0xFFD8262C, 1), IRON("iron_block", 0xFFFFB52E, 1), HULK("slime_block", 0xFF5FBF3A, 1.95), FLASH("lightning_rod", 0xFFFFD23C, 1),
	BATMAN("bat_spawn_egg", 0xFF6C7A92, 1), SUPERMAN("red_banner", 0xFF3E7BFF, 1), ANT("spider_eye", 0xFFE0473C, 0.42), VENOM("ink_sac", 0xFFB9C4D6, 1.12);

	/** Attack, skill key, sneak, swap hands, sneak and skill key. */
	public static final int PUNCH = 0, SKILL = 1, MOVE = 2, GUARD = 3, ULTI = 4;
	/** How long the new skin needs to grow over the old one. */
	public static final int CHANGE = 40;
	/** How long the faces rattle above the heads when everybody gets somebody else. */
	public static final int REEL = 64;
	/** A full ulti. */
	public static final int FULL = 1000;

	public final String icon;
	public final int color;
	/** How big this one is, 1 for a player. */
	public final double size;

	Hero(String icon, int color, double size) {
		this.icon = icon;
		this.color = color;
		this.size = size;
	}

	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String power(int power) {
		return key() + "_" + power;
	}

	public static Hero of(int index) {
		return index < 0 || index >= values().length ? null : values()[index];
	}

	/** Bits a client reports while its keys are down. */
	public static final int HOLD_PUNCH = 1, HOLD_SKILL = 2, HOLD_MOVE = 4, HOLD_JUMP = 8, HOLD_GUARD = 16, HOLD_AHEAD = 32, HOLD_LEFT = 64, HOLD_RIGHT = 128, HOLD_BACK = 256;

	static boolean alive(Player p) {
		return p.isAlive() && !p.isSpectator() && !p.isRemoved();
	}
}
