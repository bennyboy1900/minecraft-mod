package dev.lockout.client.ui.gamble;

import dev.lockout.client.events.EventView;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Util;

/** The clock of the round stands still while everybody sits at a menu, so the menu brings its own. */
public final class MenuClock {
	private static CompoundTag seen;
	private static long at;

	private MenuClock() {
	}

	/** What the server tells about the menu of an event, or null if it is closed. */
	public static CompoundTag menu(String event) {
		EventView.Live l = EventView.get(event);
		if (l == null || !l.data().contains("menu") || dev.lockout.client.ClientMatch.team < 0) return null;
		CompoundTag menu = l.data().getCompoundOrEmpty("menu");
		if (menu != seen) {
			seen = menu;
			at = Util.getMillis();
		}
		return menu;
	}

	static int seconds(CompoundTag menu) {
		return (int) (ticks(menu) + 19) / 20;
	}

	/** Until the menu goes on or closes. */
	static float ticks(CompoundTag menu) {
		return menu == null ? 0 : Math.max(0, menu.getIntOr("left", 0) - (Util.getMillis() - at) / 50F);
	}
}
