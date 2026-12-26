package dev.lockout.events;

import dev.lockout.core.Toss;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lift a friend over the head, hit the green part up to six times, throw. The screens calculate the way through the air
 * themselves from the same numbers, the server only clears it.
 */
public final class ThrowHomies extends Run {
	/** Feet of the one who sits on the hands above the feet of the one below. */
	public static final double SEAT = 1.32;
	/** How far somebody can reach for a friend. */
	private static final double ARM = 4;
	/** After this long the arms get tired. */
	private static final int TIRED = 20 * 20;

	private static final class Carry {
		final ServerPlayer below, above;
		final int since;
		int stage, clicked, windup = -1;

		Carry(ServerPlayer below, ServerPlayer above, int since) {
			this.below = below;
			this.above = above;
			this.since = clicked = since;
		}
	}

	private static final class Flight {
		final ServerPlayer who, by;
		final Vec3 from, dir;
		final int stage;
		/** Blocks until the end, and whether something was in the way there. */
		final double stop;
		final boolean wall;
		final Set<UUID> hit = new HashSet<>();
		int age;
		double cleared;
		boolean inside;

		Flight(ServerPlayer who, ServerPlayer by, Vec3 from, Vec3 dir, int stage, double stop, boolean wall) {
			this.who = who;
			this.by = by;
			this.from = from;
			this.dir = dir;
			this.stage = stage;
			this.stop = stop;
			this.wall = wall;
		}
	}

	private final List<Carry> carries = new ArrayList<>();
	private final List<Flight> flights = new ArrayList<>();
	private final Map<UUID, Integer> rests = new HashMap<>();

	// ------------------------------------------------------------------ the way through the air, for both sides

	/** Feet of the one in the air after so many blocks. */
	public static Vec3 way(Vec3 from, Vec3 dir, int stage, double distance) {
		return from.add(dir.scale(distance)).add(0, Toss.rise(stage, distance, dir.horizontalDistance()), 0);
	}

	/** How high somebody can be held here. */
	public static double seat(Entity below, float partial) {
		Vec3 feet = below.getPosition(partial);
		var hit = below.level().clip(new ClipContext(feet.add(0, 1, 0), feet.add(0, SEAT + 1.85, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, below));
		return hit.getType() == HitResult.Type.MISS ? SEAT : Math.clamp(hit.getLocation().y - feet.y - 1.85, 0.05, SEAT);
	}

	// ------------------------------------------------------------------ who holds whom

	private Carry carry(ServerPlayer p) {
		for (Carry c : carries) if (c.below == p || c.above == p) return c;
		return null;
	}

	private boolean held(ServerPlayer p) {
		Carry c = carry(p);
		return c != null && c.above == p;
	}

	private boolean flies(ServerPlayer p) {
		for (Flight f : flights) if (f.who == p) return true;
		return false;
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!p.isAlive() || p.isSpectator()) return;
		Carry c = carry(p);
		switch (what) {
			case "lift" -> {
				if (c == null) lift(p);
			}
			case "toss_hit" -> {
				// The needle runs on the screen of the one who clicks, so nobody loses because of a slow line.
				if (c == null || c.below != p || c.windup >= 0 || value != c.stage + 1 || value > Toss.MOST || time - c.clicked < 4) return;
				c.stage = value;
				c.clicked = time;
				match.markDirty();
				float high = 0.8F + value * 0.2F;
				sound(p, SoundEvents.NOTE_BLOCK_PLING, 1, high);
				sound(p, SoundEvents.NOTE_BLOCK_BIT, 0.7F, high);
				if (value >= 4) sound(p, SoundEvents.TRIDENT_RIPTIDE_1, 0.4F, 0.6F + value * 0.12F);
				farParticles(p.level(), value >= 5 ? ParticleTypes.FLAME : ParticleTypes.CRIT, p.position().add(0, 1.9, 0), 8 + value * 5, 0.4, 0.06 + value * 0.02);
				load(p, value);
			}
			case "toss_go" -> {
				if (c != null && c.below == p && c.windup < 0 && time - c.since > 4) wind(c);
			}
			default -> {
			}
		}
	}

	private void lift(ServerPlayer p) {
		if (flies(p) || left() < 60 || rests.getOrDefault(p.getUUID(), 0) > time) return;
		ServerPlayer o = CrewEvents.seen(p, players(), ARM, 0.3);
		if (o == null || carry(o) != null || flies(o) || rests.getOrDefault(o.getUUID(), 0) > time) return;
		p.stopRiding();
		o.stopRiding();
		o.closeContainer();
		carries.add(new Carry(p, o, time));
		Phase.ghost(o, 2);
		sound(p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8F, 0.7F);
		sound(p, SoundEvents.ARMOR_EQUIP_LEATHER, 1, 0.8F);
		say(o, "held", p.getDisplayName());
		match.markDirty();
	}

	/** The world on the way should be there before somebody comes flying. */
	private static void load(ServerPlayer p, int stage) {
		if (stage < 3) return;
		Vec3 look = p.getLookAngle();
		for (double d = 0; d <= Toss.reach(stage) + 16; d += 16)
			p.level().getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(BlockPos.containing(p.position().add(look.scale(d)))), 2);
	}

	/** Swings back first. The stronger the throw, the longer it takes. */
	private void wind(Carry c) {
		c.windup = time;
		load(c.below, c.stage);
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", c.below.getId());
		tag.putInt("stage", c.stage);
		showAll("toss_wind", tag);
		match.markDirty();
		if (c.stage >= 5) sound(c.below, SoundEvents.TRIDENT_RIPTIDE_2, 1, 0.7F);
		else if (c.stage > 0) sound(c.below, SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.6F);
	}

	// ------------------------------------------------------------------ every tick

	@Override
	protected void tick() {
		boolean changed = false;
		for (Carry c : List.copyOf(carries)) {
			if (gone(c.below) || gone(c.above) || c.below.isSpectator()) {
				carries.remove(c);
				free(c.above, c.below);
				changed = true;
				continue;
			}
			if (c.above.level() != c.below.level() || every(20) && c.above.distanceTo(c.below) > 7)
				c.above.teleportTo(c.below.level(), c.below.getX(), c.below.getY() + seat(c.below, 1), c.below.getZ(), Set.of(), c.above.getYRot(), c.above.getXRot(), true);
			Phase.ghost(c.above, 2);
			c.above.resetFallDistance();
			if (c.windup < 0 && (c.stage == Toss.MOST && time - c.clicked > 6 || time - c.since > TIRED || left() < 45)) wind(c);
			if (c.windup >= 0 && c.stage >= 5 && every(2)) farParticles(c.below.level(), ParticleTypes.CLOUD, c.below.position().add(0, 0.2, 0), 6, 0.7, 0.05);
			if (c.windup >= 0 && time - c.windup >= Toss.windup(c.stage)) {
				carries.remove(c);
				toss(c);
				changed = true;
			}
		}
		for (Flight f : List.copyOf(flights)) fly(f);
		// Nobody is left hanging in a wall because the time is over.
		if (!flights.isEmpty() && left() < 5) {
			length = time + 5;
			changed = true;
		}
		if (changed) match.markDirty();
	}

	private static boolean gone(ServerPlayer p) {
		return !p.isAlive() || p.hasDisconnected() || p.isRemoved();
	}

	private void free(ServerPlayer p, ServerPlayer near) {
		Phase.ghost(p, 0);
		if (gone(p)) return;
		softLanding(p, 80);
		p.resetFallDistance();
		if (!p.level().noCollision(p) && near != null && near.level() == p.level()) p.teleportTo(near.getX(), near.getY(), near.getZ());
	}

	private void toss(Carry c) {
		ServerPlayer p = c.above, by = c.below;
		ServerLevel level = by.level();
		Vec3 from = by.position().add(0, seat(by, 1), 0), dir = by.getLookAngle();
		rests.put(by.getUUID(), time + 10);
		load(by, c.stage);
		double stop = Toss.reach(c.stage), wall = 0;
		boolean blocked = false;
		for (double d = 0.25; d < Toss.reach(c.stage); d += 0.25) {
			Vec3 at = way(from, dir, c.stage, d);
			BlockPos pos = BlockPos.containing(at.x, at.y + 0.9, at.z);
			boolean end = !level.hasChunkAt(pos) || !level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || hard(level, pos);
			if (!end && !level.noCollision(p, body(at, c.stage))) wall += 0.25;
			if (!end && wall <= Toss.wall(c.stage)) continue;
			stop = Math.max(0, d - 0.4);
			blocked = true;
			break;
		}
		Flight f = new Flight(p, by, from, dir, c.stage, stop, blocked);
		flights.add(f);
		CompoundTag tag = at(from);
		tag.putDouble("dx", dir.x);
		tag.putDouble("dy", dir.y);
		tag.putDouble("dz", dir.z);
		tag.putInt("entity", p.getId());
		tag.putInt("by", by.getId());
		tag.putInt("stage", c.stage);
		tag.putDouble("stop", stop);
		tag.putBoolean("wall", blocked);
		showAll("toss", tag);
		clear(f, 0, ahead(f));
		softLanding(p, 200);
		featherLanding(p, 200);
		if (dir.y < -0.3 && c.stage > 1) {
			// Whoever throws a friend through the floor usually follows.
			softLanding(by, 200);
			featherLanding(by, 200);
		}
		sound(by, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.7F);
		if (c.stage == 0) {
			sound(by, SoundEvents.VILLAGER_NO, 1, 1.2F);
			say(by, "slipped");
			return;
		}
		say(by, "thrown", p.getDisplayName(), c.stage);
		sound(by, SoundEvents.BREEZE_SHOOT, 0.8F + c.stage * 0.3F, 1.3F - c.stage * 0.1F);
		if (c.stage >= 4) sound(by, SoundEvents.GENERIC_EXPLODE, c.stage * 0.4F, 1.1F - c.stage * 0.08F);
		if (c.stage >= 3) ring(f, from, c.stage - 2);
		if (c.stage == Toss.MOST) sound(by, SoundEvents.WARDEN_SONIC_BOOM, 3, 0.9F);
		farParticles(level, dust(level.getBlockState(under(by))), by.position().add(0, 0.1, 0), c.stage * 14, 0.5, 0.2);
	}

	private void ring(Flight f, Vec3 feet, int strong) {
		CompoundTag tag = at(feet.add(0, 0.9, 0));
		tag.putDouble("dx", f.dir.x);
		tag.putDouble("dz", f.dir.z);
		tag.putInt("stage", strong);
		showAll("boom", tag);
	}

	/** What has to fit through. A weak throw must not end at the tip of a blade of grass, but at everything a body would hit. */
	private static AABB body(Vec3 feet, int stage) {
		double wide = stage < 2 ? 0.28 : 0.2;
		return new AABB(feet.x - wide, feet.y + (stage < 2 ? 0.15 : 0.5), feet.z - wide, feet.x + wide, feet.y + (stage < 2 ? 1.7 : 1.4), feet.z + wide);
	}

	private static boolean hard(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return !state.isAir() && state.getDestroySpeed(level, pos) < 0;
	}

	/** Cleared a little earlier than needed, because everybody else sees the holes later. */
	private static double ahead(Flight f) {
		return Math.min(f.stop, Toss.along(f.stage, f.age + 5));
	}

	private void fly(Flight f) {
		if (gone(f.who)) {
			flights.remove(f);
			free(f.who, null);
			return;
		}
		ServerPlayer p = f.who;
		ServerLevel level = p.level();
		Phase.ghost(p, 2);
		p.resetFallDistance();
		double before = Math.min(f.stop, Toss.along(f.stage, f.age));
		f.age++;
		double now = Math.min(f.stop, Toss.along(f.stage, f.age));
		clear(f, f.cleared, ahead(f));
		Vec3 a = way(f.from, f.dir, f.stage, before), b = way(f.from, f.dir, f.stage, now);
		if (f.stage > 0) mow(f, level, a, b);
		if (f.stage >= 3) farParticles(level, f.stage >= 5 ? ParticleTypes.FLAME : ParticleTypes.CLOUD, b.add(0, 0.8, 0), f.stage * 2, 0.3, 0.03);
		if (f.stage == Toss.MOST && f.age % 9 == 0) ring(f, b, 3);
		if (f.age % 5 == 1 && f.stage > 1) sound(level, b, SoundEvents.ELYTRA_FLYING, 0.6F, 1.6F);
		if (now < f.stop && f.age < Toss.flight(f.stage)) return;
		flights.remove(f);
		land(f, level, b);
	}

	private void land(Flight f, ServerLevel level, Vec3 at) {
		ServerPlayer p = f.who;
		Phase.ghost(p, 0);
		p.resetFallDistance();
		rests.put(p.getUUID(), time + 20);
		softLanding(p, 200);
		featherLanding(p, 200);
		// A hole through a mountain can end next to a lake of lava.
		if (f.stage > 1) p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0, false, false));
		if (p.position().distanceTo(at) > 9) p.teleportTo(at.x, at.y, at.z);
		if (!f.wall || f.stage == 0) return;
		Vec3 middle = at.add(f.dir.scale(0.6)).add(0, 0.9, 0);
		sound(level, middle, SoundEvents.PLAYER_BIG_FALL, 1.2F, 0.8F);
		sound(level, middle, SoundEvents.MACE_SMASH_GROUND, 0.5F + f.stage * 0.2F, 1);
		BlockState wall = level.getBlockState(BlockPos.containing(middle.add(f.dir.scale(0.5))));
		if (!wall.isAir()) farParticles(level, dust(wall), middle, 20 + f.stage * 15, 0.5, 0.3);
		particles(level, f.stage >= 4 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, middle, 1, 0, 0);
	}

	/** Whoever stands in the way goes along. */
	private void mow(Flight f, ServerLevel level, Vec3 a, Vec3 b) {
		double wide = 0.7 + Toss.hole(f.stage) * 0.5;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).expandTowards(0, 1.6, 0).inflate(wide), LivingEntity::isAlive)) {
			if (e == f.who || e == f.by || e.isSpectator() || e instanceof ServerPlayer o && (held(o) || flies(o)) || !f.hit.add(e.getUUID())) continue;
			Vec3 to = f.dir.scale(0.5 + f.stage * 0.3).add(0, 0.35 + f.stage * 0.07, 0);
			push(e, to);
			if (e instanceof ServerPlayer o) softLanding(o, 100);
			else e.hurtServer(level, f.who.damageSources().playerAttack(f.by), 2 + f.stage * 3);
			sound(e, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
			particles(level, ParticleTypes.EXPLOSION, e.position().add(0, 0.8, 0), 1, 0, 0);
		}
	}

	// ------------------------------------------------------------------ holes

	private void clear(Flight f, double from, double to) {
		f.cleared = Math.max(f.cleared, to);
		double hole = Toss.hole(f.stage);
		if (hole <= 0 || to <= from) return;
		ServerLevel level = f.who.level();
		boolean steep = Math.abs(f.dir.y) > 0.5;
		int r = (int) Math.ceil(hole) + 1, torn = 0;
		Set<BlockPos> seen = new HashSet<>();
		BlockState first = null;
		Vec3 where = null;
		for (double d = from; d <= to; d += 0.8) {
			Vec3 feet = way(f.from, f.dir, f.stage, d), middle = feet.add(0, 0.9, 0);
			for (BlockPos near : BlockPos.betweenClosed(BlockPos.containing(middle).offset(-r, -r, -r), BlockPos.containing(middle).offset(r, r, r))) {
				// On a level way the floor stays, only walls get a hole.
				if (!steep && near.getY() < floor(feet.y)) continue;
				double far = Vec3.atCenterOf(near).distanceTo(middle);
				// The body itself always fits, and the edges are ragged.
				boolean core = near.getX() == floor(middle.x) && near.getZ() == floor(middle.z) && near.getY() >= floor(feet.y) && near.getY() <= floor(feet.y + 1.7);
				if (!core && far > hole - 0.35 + ragged(near) * 0.8) continue;
				BlockPos pos = near.immutable();
				if (!seen.add(pos)) continue;
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !state.getFluidState().isEmpty() || match.temp.contains(level, pos)) continue;
				boolean solid = !state.getCollisionShape(level, pos).isEmpty();
				if (solid && first == null) {
					first = state;
					where = Vec3.atCenterOf(pos);
				}
				if (solid && torn < 1 + f.stage && random.nextInt(9) == 0 && Fling.loose(level, pos, state, 60)) {
					torn++;
					var block = Fling.tear(level, pos, f.dir.scale(0.5 + random.nextDouble() * 0.25 * f.stage).add(random.nextGaussian() * 0.15, 0.25 + random.nextDouble() * 0.3, random.nextGaussian() * 0.15));
					block.dropItem = false;
					continue;
				}
				if (solid && random.nextInt(14) == 0) farParticles(level, dust(state), Vec3.atCenterOf(pos), 12, 0.5, 0.3);
				if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore")) level.destroyBlock(pos, true);
				else level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
			}
		}
		if (first == null) {
			f.inside = false;
			return;
		}
		level.levelEvent(2001, BlockPos.containing(where), Block.getId(first));
		if (!f.inside) {
			sound(level, where, SoundEvents.GENERIC_EXPLODE, 0.5F + f.stage * 0.35F, 1.3F - f.stage * 0.1F);
			farParticles(level, f.stage >= 5 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, where, f.stage >= 5 ? 2 : f.stage, hole * 0.4, 0);
			farParticles(level, dust(first), where, 25 * f.stage, hole * 0.5, 0.4);
		}
		f.inside = true;
	}

	private static int floor(double v) {
		return net.minecraft.util.Mth.floor(v);
	}

	/** The same for a block every time it is asked. */
	private static double ragged(BlockPos pos) {
		return ((pos.asLong() * 0x9E3779B97F4A7C15L) >>> 40 & 0xFFFF) / 65536.0;
	}

	// ------------------------------------------------------------------ rules

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ListTag list = new ListTag();
		for (Carry c : carries) {
			CompoundTag one = new CompoundTag();
			one.putInt("below", c.below.getId());
			one.putInt("above", c.above.getId());
			one.putInt("since", c.since);
			one.putInt("stage", c.stage);
			one.putBoolean("wind", c.windup >= 0);
			list.add(one);
		}
		tag.put("pairs", list);
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return held(p) || flies(p) ? 0 : amount;
	}

	@Override
	protected double visibility(ServerPlayer p) {
		return held(p) || flies(p) ? 0 : 1;
	}

	@Override
	protected boolean allowUse(ServerPlayer p, ItemStack stack) {
		return carry(p) == null && !flies(p);
	}

	@Override
	protected boolean allowBreak(ServerPlayer p) {
		return carry(p) == null && !flies(p);
	}

	@Override
	protected void leave(ServerPlayer p) {
		Phase.ghost(p, 0);
	}

	@Override
	protected void stop() {
		for (Carry c : carries) free(c.above, c.below);
		for (Flight f : flights) free(f.who, null);
		carries.clear();
		flights.clear();
	}
}
