package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The whole world lies at the bottom of the sea. Nobody gets wet, but everybody swims. */
public final class Atlantis extends Run {
	private static final Identifier MARK = Lockout.id("event_atlantis");
	/** Set on the screen of a player who is down there: the fish of the event swim there too instead of flapping around. */
	public static boolean seen;

	/** Who swims through plain air. */
	public static boolean on(Entity entity) {
		if (entity instanceof Player player) {
			// Also asked while the player is still being created.
			if (player.getAttributes() == null) return false;
			var swim = player.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
			return swim != null && swim.hasModifier(MARK);
		}
		if (!(entity instanceof AbstractFish || entity instanceof Dolphin || entity instanceof Turtle)) return false;
		return entity.level() != null && (entity.level().isClientSide() ? seen : entity.entityTags().contains("lockout_diver"));
	}

	/** A few fish that keep together and draw their circles around somebody. */
	private static final class School {
		ServerPlayer around;
		final List<Mob> fish = new ArrayList<>();
		final List<Vec3> places = new ArrayList<>();
		double angle, pace, far, high, wide;
		double height;
		boolean known;
	}

	private final List<School> schools = new ArrayList<>();

	@Override
	protected void join(ServerPlayer p) {
		add(p, Attributes.WATER_MOVEMENT_EFFICIENCY, 0.35);
		sound(p, SoundEvents.AMBIENT_UNDERWATER_ENTER, 1, 0.9F);
		// Off the ground at once, so that everybody understands what is going on.
		if (p.onGround()) push(p, new Vec3(0, 0.45, 0));
		int most = Math.max(2, 7 - players().size());
		for (int i = 0; i < most; i++) {
			School s = new School();
			s.around = p;
			s.angle = Math.PI * 2 * i / most;
			s.pace = (0.011 + random.nextDouble() * 0.008) * (i % 2 == 0 ? 1 : -1);
			s.far = 7 + i * 2.2;
			s.high = 1.5 + random.nextDouble() * 6;
			s.wide = i == 0 ? 2.2 : 1.2 + random.nextDouble();
			var type = i == 0 ? EntityTypes.DOLPHIN : i % 4 == 1 ? EntityTypes.TROPICAL_FISH : i % 4 == 2 ? EntityTypes.COD : i % 4 == 3 ? EntityTypes.TROPICAL_FISH : EntityTypes.SALMON;
			int n = i == 0 ? 2 : 9;
			Vec3 start = goal(s);
			for (int k = 0; k < n; k++) {
				Vec3 place = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.5, random.nextGaussian()).scale(s.wide * 0.7);
				Mob made = swimmer(type, p.level(), start.add(place));
				if (made == null) continue;
				// One school, one colour.
				if (made instanceof net.minecraft.world.entity.animal.fish.TropicalFish fish && !s.fish.isEmpty()) copy((net.minecraft.world.entity.animal.fish.TropicalFish) s.fish.getFirst(), fish);
				s.fish.add(made);
				s.places.add(place);
			}
			schools.add(s);
		}
	}

	private static void copy(net.minecraft.world.entity.animal.fish.TropicalFish from, net.minecraft.world.entity.animal.fish.TropicalFish to) {
		to.setComponent(net.minecraft.core.component.DataComponents.TROPICAL_FISH_PATTERN, from.getPattern());
		to.setComponent(net.minecraft.core.component.DataComponents.TROPICAL_FISH_BASE_COLOR, from.getBaseColor());
		to.setComponent(net.minecraft.core.component.DataComponents.TROPICAL_FISH_PATTERN_COLOR, from.getPatternColor());
	}

	private <T extends Mob> Mob swimmer(EntityType<T> type, ServerLevel level, Vec3 at) {
		return spawn(type, level, at, m -> {
			m.addTag("lockout_diver");
			m.setNoAi(true);
			m.setNoGravity(true);
		});
	}

	private Vec3 goal(School s) {
		ServerPlayer p = s.around;
		double x = p.getX() + Math.cos(s.angle) * s.far, z = p.getZ() + Math.sin(s.angle) * s.far;
		double y = p.getY() + s.high + Math.sin(s.angle * 3) * 1.2;
		// Over the ground, between the trees; in a cave just next to the player.
		if (p.level().canSeeSky(p.blockPosition().above(2))) y = Math.max(y, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z)) + 1.2);
		s.height = s.known ? s.height + (y - s.height) * 0.05 : y;
		s.known = true;
		return new Vec3(x, s.height, z);
	}

	@Override
	protected void tick() {
		for (School s : schools) {
			s.angle += s.pace;
			if (!s.around.isAlive() || s.around.isRemoved()) continue;
			Vec3 goal = goal(s);
			for (int i = 0; i < s.fish.size(); i++) {
				Mob fish = s.fish.get(i);
				if (!fish.isAlive() || fish.isRemoved()) continue;
				if (fish.level() != s.around.level() || fish.distanceToSqr(goal) > 60 * 60) {
					if (fish.level() == s.around.level()) fish.setPos(goal.add(s.places.get(i)));
					else fish.discard();
					continue;
				}
				double beat = time * 0.05 + i * 1.7;
				Vec3 to = goal.add(s.places.get(i)).add(Math.sin(beat) * 0.5, Math.sin(beat * 1.3) * 0.3, Math.cos(beat * 0.8) * 0.5);
				// Everybody swims out of the way of a player who comes too close.
				for (ServerPlayer p : players()) {
					Vec3 away = fish.position().subtract(p.getEyePosition());
					double d = away.length();
					if (d < 2.6 && d > 0.01) to = to.add(away.scale((2.6 - d) * 1.6 / d));
				}
				Vec3 step = to.subtract(fish.position()).scale(0.09);
				if (step.length() > 0.55) step = step.normalize().scale(0.55);
				Vec3 next = fish.position().add(step);
				if (!fish.level().getBlockState(BlockPos.containing(next)).getCollisionShape(fish.level(), BlockPos.containing(next)).isEmpty()) next = next.add(0, 0.25, 0);
				fish.setPos(next);
				if (step.horizontalDistanceSqr() > 1e-4) {
					float yaw = (float) Math.toDegrees(Math.atan2(-step.x, step.z));
					fish.setYRot(net.minecraft.util.Mth.rotLerp(0.3F, fish.getYRot(), yaw));
					fish.setYBodyRot(fish.getYRot());
					fish.setYHeadRot(fish.getYRot());
					fish.setXRot((float) Math.clamp(-Math.toDegrees(Math.atan2(step.y, step.horizontalDistance())), -35, 35));
				}
			}
		}
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (!on(p)) add(p, Attributes.WATER_MOVEMENT_EFFICIENCY, 0.35);
		p.resetFallDistance();
	}

	@Override
	protected void stop() {
		each(p -> {
			sound(p, SoundEvents.AMBIENT_UNDERWATER_EXIT, 1, 1);
			// Whoever is still up there comes down, but softly.
			featherLanding(p, 300);
			particles(p.level(), ParticleTypes.SPLASH, p.position().add(0, 1, 0), 40, 0.5, 0.2);
		});
	}
}
