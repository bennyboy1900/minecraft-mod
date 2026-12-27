package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A wave as high as a house tower comes over the horizon, takes along whatever is loose and leaves the land under water for a
 * while. Whoever comes up in it can ride on its crest. Its shape and its force are in Breaker, TsunamiView shows it.
 */
final class Tsunami extends Run {
	/** The front is so far away when the warning is over. */
	private static final int FAR = 90;
	/** So long one has to stay on top of it. */
	private static final int RIDE = 60;
	private final Set<UUID> hit = new HashSet<>(), over = new HashSet<>();
	private final Map<UUID, Integer> riding = new HashMap<>();
	private ServerLevel level;
	private Breaker wave;
	private Debris debris;

	@Override
	protected void warn(int left) {
		if (wave != null) return;
		List<ServerPlayer> all = players();
		ServerPlayer p = all.stream().filter(o -> o.level().canSeeSky(o.blockPosition().above())).findFirst().orElse(all.getFirst());
		level = p.level();
		debris = new Debris(match, level);
		// It comes from where the player looks, so that nobody misses it.
		double angle = Math.toRadians(-p.getYRot()) + (random.nextDouble() - 0.5) * 0.7 + Math.PI;
		Vec3 ahead = new Vec3(Math.sin(angle), 0, Math.cos(angle));
		// Everybody has the same time to get away, also whoever stands closest to it.
		double first = all.stream().filter(o -> o.level() == level).mapToDouble(o -> o.position().subtract(p.position()).dot(ahead)).min().orElse(0);
		double low = all.stream().filter(o -> o.level() == level).mapToDouble(o -> Math.min(o.getY(), surface(level, o.getBlockX(), o.getBlockZ()))).min().orElse(p.getY());
		Vec3 from = p.position().add(ahead.scale(Math.max(first, -200) - FAR));
		wave = new Breaker(new Vec3(from.x, low, from.z), angle);
		CompoundTag tag = at(wave.origin());
		tag.putDouble("angle", angle);
		tag.putString("level", level.dimension().identifier().toString());
		data.put("tsunami", tag);
		match.markDirty();
	}

	@Override
	protected void tick() {
		if (wave == null) warn(0);
		List<ServerPlayer> here = players().stream().filter(p -> p.level() == level && p.isAlive()).toList();
		for (ServerPlayer p : here) if (!p.isSpectator()) sweep(p);
		Set<Entity> met = new HashSet<>();
		for (ServerPlayer p : here) {
			for (Entity e : level.getEntities((Entity) null, new AABB(p.position(), p.position()).inflate(56, 34, 56), e -> e instanceof LivingEntity && !(e instanceof ServerPlayer) || e instanceof ItemEntity || e instanceof AbstractBoat)) if (met.add(e)) carry(e);
			tear(p);
		}
		CompoundTag news = debris.news();
		if (news != null) showAll("tsunami_rip", news);
		// All the water has run off everywhere.
		if (!here.isEmpty() && here.stream().allMatch(p -> wave.behind(p.position(), time) > Breaker.TAIL + 20)) endNow();
	}

	/** Down here no water comes in. */
	private boolean dry(Entity e) {
		return e.getY() < surface(level, e.getBlockX(), e.getBlockZ()) - 7;
	}

	/** Only what is under the open sky is swept away. Walls and a roof hold. */
	private boolean roofed(Entity e) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, e.getBlockX(), e.getBlockZ()) > e.getY() + 1.5;
	}

	/** The water itself is done by the client of the player, see TsunamiView. */
	private void sweep(ServerPlayer p) {
		if (!match.isPlaying(p) || p.getAbilities().flying) return;
		UUID id = p.getUUID();
		double behind = wave.behind(p.position(), time), depth = wave.depth(p.position(), time);
		if (depth <= 0 || dry(p)) {
			// It has gone by below.
			if (behind > Breaker.STEEP + 4 && behind < Breaker.CREST && !hit.contains(id) && over.add(id)) {
				say(p, "dry");
				reward(p, 1);
			}
			return;
		}
		p.fallDistance = 0;
		softLanding(p, 200);
		boolean boat = p.getVehicle() instanceof AbstractBoat;
		if (hit.add(id) && !boat && behind < Breaker.CREST) hurtBy(p, p.damageSources().flyIntoWall(), (roofed(p) ? 1 : 3) * power);
		boolean under = depth > p.getEyeHeight() + 0.1 && !boat;
		if (under && !p.canBreatheUnderwater() && !MobEffectUtil.hasWaterBreathing(p)) breathe(p);
		// The show goes on for the others, so this is no win that ends it.
		if (under || behind > Breaker.CREST || roofed(p) || riding.merge(id, 1, Integer::sum) != RIDE) return;
		say(p, "ride");
		reward(p, 2);
	}

	/** The game does not know that this is water and gives back 4 in every tick. */
	private void breathe(ServerPlayer p) {
		int left = p.getAirSupply() - 6;
		if (left > 0) {
			p.setAirSupply(left);
			return;
		}
		p.setAirSupply(0);
		if (every(20)) hurtBy(p, p.damageSources().drown(), 2);
	}

	private void carry(Entity e) {
		if (e.isPassenger() || dry(e)) return;
		boolean boat = e instanceof AbstractBoat;
		// The client of whoever steers it does this one.
		if (boat && e.getControllingPassenger() instanceof ServerPlayer) return;
		Vec3 pull = wave.pull(e.position(), e.getDeltaMovement(), time, boat ? 0.2 : e.getBbHeight() * 0.7, boat ? 1 : 0.8 + (e.getId() & 7) * 0.02, roofed(e) ? 0.15 : 1, e.getGravity());
		if (pull == Vec3.ZERO) return;
		e.fallDistance = 0;
		push(e, pull);
	}

	/** Leaves, roofs and earth, where the wave is breaking right now. */
	private void tear(ServerPlayer p) {
		double behind = wave.behind(p.position(), time);
		if (behind < -70 || behind > 80) return;
		Vec3 ahead = wave.ahead(), side = wave.side();
		for (int i = 0; i < 14 && debris.fresh() < 4; i++) {
			double across = (random.nextDouble() + random.nextDouble() - 1) * 46;
			Vec3 at = p.position().add(side.scale(across));
			at = at.add(ahead.scale(wave.behind(at, time) - 1 - random.nextDouble() * 6));
			debris.rip(Mth.floor(at.x), Mth.floor(at.z), wave.origin().y + 4, 15);
		}
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) && hit.contains(player.getUUID()) ? amount * 0.1F : amount;
	}

	@Override
	protected void stop() {
		each(p -> softLanding(p, 200));
		if (debris != null) debris.heal(random);
	}
}
