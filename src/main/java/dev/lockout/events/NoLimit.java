package dev.lockout.events;

import dev.lockout.core.Pace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Faster with every step, up to 999 km/h. Only a wall ends it, or somebody who comes the other way. */
final class NoLimit extends Impact {
	/** Somebody who lies on the ground after a crash or is still on the way there does not run. */
	private static final int DAZED = 14, FLIGHT = 110;
	private final Map<UUID, Integer> still = new HashMap<>();
	private final Map<UUID, Integer> hits = new HashMap<>();
	private final Map<UUID, Integer> stages = new HashMap<>();
	private final Map<UUID, Integer> crashed = new HashMap<>();
	private final Map<UUID, Vec3> last = new HashMap<>();
	private final Map<UUID, Vec3> pace = new HashMap<>();

	@Override
	protected void join(ServerPlayer p) {
		add(p, Attributes.STEP_HEIGHT, 1);
		p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, left() + 200, 0, false, false));
	}

	@Override
	protected void tick() {
		aftermath();
		List<ServerPlayer> all = players();
		for (int i = 0; i < all.size(); i++) for (int k = i + 1; k < all.size(); k++) meet(all.get(i), all.get(k));
		last.clear();
		all.forEach(p -> last.put(p.getUUID(), p.position()));
	}

	@Override
	protected double deep(double force) {
		return Pace.deep(force);
	}

	private boolean dazed(ServerPlayer p) {
		Integer since = crashed.get(p.getUUID());
		if (since == null) return false;
		int age = time - since;
		if (age < DAZED || age < FLIGHT && !p.onGround() && !p.isInWater()) return true;
		crashed.remove(p.getUUID());
		return false;
	}

	@Override
	protected void tick(ServerPlayer p) {
		softLanding(p, 80);
		if (dazed(p)) {
			number(p, 0);
			pace.remove(p.getUUID());
			gauge(p, 0, Pace.FULL / 10);
			return;
		}
		ServerLevel level = p.level();
		Vec3 v = p.getKnownMovement().multiply(1, 0, 1);
		pace.put(p.getUUID(), v);
		double speed = v.length();
		int n = number(p);
		boolean moving = speed > 0.12;
		// Faster than the world can load: slow down a little before the end of the world comes into reach. That is nobody's fault.
		Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot());
		boolean near = n > 100 && !there(level, p, ahead.scale(Math.max(16, speed * 4))), far = n > 100 && !there(level, p, ahead.scale(Math.max(16, speed * 9)));
		int rest = moving || near ? 0 : still.getOrDefault(p.getUUID(), 0) + 1;
		still.put(p.getUUID(), rest);
		if (near && speed > 1.5) n = Math.max(100, n - 8);
		else if (moving && !far) n = Math.min(Pace.FULL, n + 1);
		else if (rest > 3) n = Math.max(0, n - 14);
		number(p, n);
		if (every(2)) {
			multiply(p, Attributes.MOVEMENT_SPEED, Pace.factor(n));
			// Small hills are nothing at this speed.
			add(p, Attributes.STEP_HEIGHT, 1 + Math.clamp((speed - 1) * 0.8, 0, 8.4));
		}
		gauge(p, n / 10, Pace.FULL / 10);
		if (speed < 0.35) {
			if (n < 60) stages.remove(p.getUUID());
			return;
		}
		int stage = Pace.stage(speed);
		if (stage > stages.getOrDefault(p.getUUID(), 0)) {
			stages.put(p.getUUID(), stage);
			boom(p, level, v.scale(1 / speed), stage);
		}
		// The world ahead has to be there before the runner is, and making a new one takes a while. So this starts early.
		if (n > 30 && every(4)) for (double d = 0, reach = Math.min(640, 160 + speed * 42); d <= reach; d += 48)
			level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(BlockPos.containing(p.position().add(v.scale(d / speed)))), 2);
		if (every(6)) sound(p, SoundEvents.ELYTRA_FLYING, (float) Math.min(1.2, speed * 0.2), (float) Math.min(2, 0.9 + speed * 0.3));
		if (stage >= 7 && every(10)) sound(p, SoundEvents.BEACON_AMBIENT, 2, 2);
		if (stage >= 9 && every(7)) sound(p, SoundEvents.TRIDENT_THUNDER, 0.7F, 1.7F);
		if (speed > 0.7) {
			BlockState ground = level.getBlockState(under(p));
			if (!ground.isAir()) farParticles(level, dust(ground), p.position().add(0, 0.1, 0), (int) Math.min(80, speed * 10), Math.min(1.4, 0.35 + speed * 0.12), 0.2 + speed * 0.1);
			BlockPos feet = under(p);
			if (!level.getFluidState(feet).isEmpty() || !level.getFluidState(p.blockPosition()).isEmpty()) {
				farParticles(level, inLava(level, feet) ? ParticleTypes.LAVA : ParticleTypes.SPLASH, p.position(), (int) Math.min(200, 30 + speed * 25), Math.min(2.4, 0.7 + speed * 0.2), 0.4);
				if (every(4)) sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.5F, 1.4F);
			}
		}
		if (stage >= 2) plough(p, level, v, speed, stage);
		if (stage >= 4 && p.onGround()) burn(level, p.position(), v);
		double wide = 0.8 + Math.clamp((speed - 2) * 0.7, 0, 5);
		AABB swept = p.getBoundingBox().inflate(wide, 0.8, wide).expandTowards(v.scale(-1));
		for (Mob mob : level.getEntitiesOfClass(Mob.class, swept)) {
			if (time - hits.getOrDefault(mob.getUUID(), -40) < 20) continue;
			hits.put(mob.getUUID(), time);
			push(mob, v.normalize().scale(Math.min(4, 0.8 + speed)).add(0, Math.min(2.4, 0.5 + speed * 0.3), 0));
			mob.hurtServer(level, p.damageSources().playerAttack(p), (float) (4 + speed * 8));
			sound(mob, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
			particles(level, stage >= 6 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, mob.position().add(0, 0.8, 0), 1, 0, 0);
		}
	}

	private static boolean there(ServerLevel level, ServerPlayer p, Vec3 way) {
		return level.hasChunkAt(BlockPos.containing(p.position().add(way)));
	}

	/** Every stage breaks through another wall of air, and each one is louder. */
	private void boom(ServerPlayer p, ServerLevel level, Vec3 dir, int stage) {
		CompoundTag tag = at(p.position().add(0, 0.9, 0));
		tag.putDouble("dx", dir.x);
		tag.putDouble("dz", dir.z);
		tag.putInt("stage", stage);
		tag.putInt("entity", p.getId());
		showAll("boom", tag);
		sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.6F + stage * 0.4F, Math.max(0.5F, 1.4F - stage * 0.1F));
		sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6F + stage * 0.15F, Math.max(0.5F, 1.7F - stage * 0.12F));
		if (stage > 2) sound(p, SoundEvents.GENERIC_EXPLODE, stage * 0.6F, 0.7F);
		if (stage > 5) {
			sound(p, SoundEvents.TRIDENT_THUNDER, stage * 0.4F, 0.6F);
			sound(p, SoundEvents.DRAGON_FIREBALL_EXPLODE, stage * 0.4F, 0.6F);
			farParticles(level, ParticleTypes.EXPLOSION_EMITTER, p.position().add(0, 1, 0), stage - 4, stage * 0.35, 0);
			farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, p.position().add(0, 0.4, 0), stage * 12, stage * 0.4, 0.06);
		}
		if (stage >= Pace.LAST) {
			sound(p, SoundEvents.TOTEM_USE, 2, 0.7F);
			sound(p, SoundEvents.ENDER_DRAGON_GROWL, 3, 0.7F);
		}
		double reach = Math.min(20, 3 + stage * 2);
		for (Mob mob : mobs(level, p.position(), reach)) push(mob, mob.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(Math.min(3, 0.4 + stage * 0.3)).add(0, 0.3 + stage * 0.1, 0));
	}

	/** Leaves and bushes first, later whole trees. Only what is hard ends the run. */
	private void plough(ServerPlayer p, ServerLevel level, Vec3 v, double speed, int stage) {
		Vec3 dir = v.normalize(), side = new Vec3(-dir.z, 0, dir.x);
		boolean trees = stage >= 3;
		int broken = 0, high = stage >= 6 ? 6 : 4, wide = stage >= 8 ? 2 : 1;
		BlockPos before = null;
		for (double d = 0; d < speed * 3 + 2; d += 0.8) for (int s = -wide; s <= wide; s++) for (int up = 0; up < high; up++) {
			BlockPos pos = BlockPos.containing(p.position().add(dir.scale(d)).add(side.scale(s)).add(0, up + 0.3, 0));
			if (pos.equals(before)) continue;
			before = pos;
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !state.is(BlockTags.LEAVES) && !(trees && state.is(BlockTags.LOGS))) continue;
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
			if (broken++ % 3 == 0 && broken < 40) farParticles(level, dust(state), Vec3.atCenterOf(pos), 14, 0.5, 0.5);
			if (broken == 1) level.levelEvent(2001, pos, Block.getId(state));
		}
	}

	/** Two lines of fire that show where somebody has been. */
	private void burn(ServerLevel level, Vec3 at, Vec3 v) {
		Vec3 dir = v.normalize(), side = new Vec3(-dir.z, 0, dir.x);
		for (double back = 1.5; back < v.length() + 1.5; back++) for (int s = -1; s <= 1; s += 2) {
			BlockPos pos = BlockPos.containing(at.subtract(dir.scale(back)).add(side.scale(s * 0.9)).add(0, 0.2, 0));
			if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) place(level, pos, state("fire"), 60);
		}
	}

	// ------------------------------------------------------------------ crash

	/** The client knows best when it ran into something. */
	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.equals("crash") || number(p) < 12 || dazed(p)) return;
		double speed = Math.clamp(value / 100.0, 0, Pace.SPRINT * 1.15 * Pace.factor(number(p)) + 0.3);
		stop(p, speed);
		ServerLevel level = p.level();
		Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()), at = p.position().add(ahead.scale(0.9)).add(0, 0.9, 0);
		showAll("crash", crash(at, ahead, speed, p));
		if (speed < 0.75) {
			launch(p, ahead.scale(-0.35 - speed * 0.35).add(0, 0.35 + speed * 0.3, 0));
			sound(p, SoundEvents.PLAYER_SMALL_FALL, 1, 0.7F);
			sound(p, SoundEvents.ANVIL_LAND, 0.3F, 0.7F);
			particles(level, ParticleTypes.CLOUD, at, 25, 0.4, 0.1);
			return;
		}
		impact(level, at, ahead, speed, List.of(p));
		thrown(p, ahead.scale(-1), speed);
		if (speed > Pace.from(1)) say(p, "crash", Pace.shown(speed));
	}

	private void stop(ServerPlayer p, double force) {
		number(p, 0);
		still.put(p.getUUID(), 0);
		stages.remove(p.getUUID());
		pace.remove(p.getUUID());
		if (force >= 0.75) crashed.put(p.getUUID(), time);
		multiply(p, Attributes.MOVEMENT_SPEED, 1);
		add(p, Attributes.STEP_HEIGHT, 1);
		softLanding(p, 200);
		featherLanding(p, 200);
	}

	/** Two players on the same line. Both are fast, so what counts is the way between two ticks and not where they are now. */
	private void meet(ServerPlayer a, ServerPlayer b) {
		Vec3 a0 = last.get(a.getUUID()), b0 = last.get(b.getUUID());
		if (a0 == null || b0 == null || a.level() != b.level() || a.isPassenger() || b.isPassenger() || a.isSpectator() || b.isSpectator() || dazed(a) || dazed(b)) return;
		Vec3 a1 = a.position(), b1 = b.position(), va = pace.getOrDefault(a.getUUID(), Vec3.ZERO), vb = pace.getOrDefault(b.getUUID(), Vec3.ZERO);
		// Somebody who was teleported has not run there.
		if (a0.distanceTo(a1) > 40 || b0.distanceTo(b1) > 40) return;
		double together = va.length() + vb.length();
		if (!Pace.headOn(together, va.distanceTo(vb))) return;
		Vec3 from = b0.subtract(a0), way = b1.subtract(b0).subtract(a1.subtract(a0));
		double t = Pace.meet(from.x, from.y, from.z, way.x, way.y, way.z, 1.4 + Math.min(1.2, together * 0.08));
		if (t < 0) return;
		clash(a, b, va, vb, a0.lerp(a1, t).lerp(b0.lerp(b1, t), 0.5).add(0, 0.9, 0), together);
	}

	/** Whoever stood still flies the way the other one came. */
	private void clash(ServerPlayer a, ServerPlayer b, Vec3 va, Vec3 vb, Vec3 at, double force) {
		ServerLevel level = a.level();
		Vec3 awayA = (va.length() > 0.3 ? va.scale(-1) : vb).normalize(), awayB = (vb.length() > 0.3 ? vb.scale(-1) : va).normalize();
		stop(a, force);
		stop(b, force);
		CompoundTag tag = crash(at, awayB, force, a, b);
		tag.putBoolean("clash", true);
		showAll("crash", tag);
		impact(level, at, null, force, List.of(a, b));
		// On their own screens both have already run past each other by now.
		if (va.length() > 0.3) a.teleportTo(at.x + awayA.x * 1.5, a.getY(), at.z + awayA.z * 1.5);
		if (vb.length() > 0.3) b.teleportTo(at.x + awayB.x * 1.5, b.getY(), at.z + awayB.z * 1.5);
		thrown(a, awayA, force);
		thrown(b, awayB, force);
		int kmh = (int) Math.round(force * Pace.KMH);
		say(a, "clash", b.getName(), kmh);
		say(b, "clash", a.getName(), kmh);
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.FLY_INTO_WALL) ? 0 : amount;
	}
}
