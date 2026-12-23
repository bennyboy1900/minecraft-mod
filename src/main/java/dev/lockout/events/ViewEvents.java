package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import java.util.List;

/** The world stays as it is and looks completely different: folded, rolled up, breathing. All of it happens on the client. */
final class ViewEvents {
	private ViewEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("camera");
		g.add("inception", "clock", "mixed", 3, 50, 1.2, "picture bend", s -> s.anyOutside() && !s.end(), Quiet::new);
		g.add("little_planet", "slime_ball", "mixed", 3, 45, 1.2, "picture bend", s -> s.anyOutside() && !s.end(), Quiet::new);
		g.add("tube_world", "bamboo", "mixed", 3, 50, 1.2, "picture bend", s -> s.anyOutside() && !s.end(), Quiet::new);
		g.add("loading_world", "structure_void", "mixed", 3, 50, 1.2, "picture bend light", s -> s.overworld(), Quiet::new);
		g.add("breathing_world", "sculk_catalyst", "mixed", 2, 45, 1.1, "picture bend", s -> true, Quiet::new);
		g.add("panorama", "recovery_compass", "mixed", 3, 35, 1, "camera picture bend", s -> true, Outside::new);
		g.add("toy_world", "minecart", "mixed", 2, 45, 1.1, "picture", s -> true, Quiet::new);
		g.add("only_red", "redstone", "good", 3, 50, 1.1, "picture light", s -> true, Quiet::new);
		g.add("face_cam", "player_head", "mixed", 2, 35, 1, "camera picture", s -> !s.end(), Outside::new);
		return g.list;
	}

	/** Whoever sees that little takes half the damage. */
	private static final class Outside extends Run {
		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return amount * 0.5F;
		}
	}
}
