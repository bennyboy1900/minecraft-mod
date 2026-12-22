package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Who walks on the ceiling. Only the event itself counts, not gravity changed by commands or other mods. */
public final class Upside {
	private static final Identifier FLIP = Lockout.id("event_gravity_flip");

	private Upside() {
	}

	public static boolean down(Entity entity) {
		if (!(entity instanceof Player player) || player.getGravity() >= 0) return false;
		var gravity = player.getAttribute(Attributes.GRAVITY);
		return gravity != null && gravity.hasModifier(FLIP);
	}
}
