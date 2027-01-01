package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.*;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*;

import java.util.*;
/** Events for the eyes. Everything here happens in the picture of the players, the server only keeps the time. */
final class CameraEvents {
	private CameraEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("camera");
		g.add("drunk", "honey_bottle", "mixed", 3, 30, 1, "camera picture", s -> true, Drunk::new);
		g.add("upside_down", "ender_eye", "bad", 5, 25, 1, "camera", s -> !s.end(), Quiet::new);
		g.add("director", "spyglass", "mixed", 4, 28, 0.9, "camera", s -> s.players().stream().allMatch(p -> monstersNear(p) == 0), Director::new);
		g.add("old_movie", "painting", "mixed", 3, 40, 1, "picture", s -> true, Quiet::new);
		g.add("eight_bit", "note_block", "mixed", 3, 40, 1, "picture", s -> true, Quiet::new);
		g.add("vertigo", "ladder", "mixed", 3, 30, 1, "camera", s -> true, Quiet::new);
		g.add("keyhole", "trial_key", "bad", 5, 28, 1, "picture", s -> !s.end(), Quiet::new);
		g.add("mirror_world", "glass_pane", "bad", 5, 30, 1, "picture input", s -> !s.end(), Quiet::new);
		g.add("comic", "ink_sac", "mixed", 3, 40, 1, "picture", s -> true, Quiet::new);
		g.add("bodycam", "observer", "mixed", 3, 45, 1, "camera picture", s -> true, Quiet::new);
		g.add("google_maps", "map", "mixed", 4, 40, 1, "camera picture", s -> s.outside() && !s.end(), External::new);
		g.add("top_down", "cartography_table", "mixed", 3, 40, 1, "camera", s -> !s.end(), External::new);
		g.add("third_person", "player_head", "mixed", 2, 45, 1, "camera", s -> true, External::new);
		g.add("delayed_vision", "repeater", "bad", 5, 28, 0.9, "camera picture", s -> !s.end(), External::new);
		g.add("tunnel_vision", "hopper", "bad", 4, 35, 1, "picture", s -> !s.end(), Quiet::new);
		g.add("flat_world", "paper", "mixed", 3, 40, 1, "picture light", s -> !s.nether(), Quiet::new);
		g.add("dynamic_zoom", "target", "mixed", 3, 45, 1, "camera", s -> true, Quiet::new);
		g.add("oil_painting", "brush", "mixed", 3, 45, 1, "picture", s -> true, Quiet::new);
		g.add("matrix", "lime_stained_glass", "mixed", 3, 40, 1, "picture", s -> true, Quiet::new);
		g.add("synthwave", "purple_stained_glass", "mixed", 3, 45, 1, "picture", s -> true, Quiet::new);
		g.add("thermal", "spyglass", "good", 3, 45, 1, "picture", s -> true, Thermal::new);
		return g.list;
	}

	private static int monstersNear(ServerPlayer p) {
		return Run.monsters(p.level(), p.position(), 12).size();
	}

	/** Swaying goes into the legs as well, but it takes the edge off every blow. */
	private static final class Drunk extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			if (player.onGround() && player.getKnownMovement().horizontalDistanceSqr() > 0.004) {
				Vec3 side = Vec3.directionFromRotation(0, player.getYRot() + 90);
				push(player, side.scale(Math.sin(time * 0.09) * 0.045));
			}
			if (every(90)) sound(player, SoundEvents.PLAYER_BURP, 0.7F, 0.7F);
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return amount * 0.6F;
		}
	}

	/** Everything warm shows through walls. */
	private static final class Thermal extends Run {
		@Override
		protected void tick(ServerPlayer player) {
			if (every(20)) for (Mob mob : mobs(player.level(), player.position(), 28)) mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
		}
	}

	/** Whoever sees himself from outside, or too late, takes half the damage. */
	private static final class External extends Run {
		private final OrbitMap.Sheets maps = new OrbitMap.Sheets(this);

		@Override
		protected void warn(int left) {
			if (def.id().equals("google_maps")) each(maps::send);
		}

		@Override
		protected void join(ServerPlayer player) {
			if (def.id().equals("google_maps")) maps.send(player);
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return amount * 0.5F;
		}
	}

	/** Shot from far away you see less, so the hero of the scene takes only half the damage. */
	private static final class Director extends Run {
		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return amount * 0.5F;
		}
	}
}
