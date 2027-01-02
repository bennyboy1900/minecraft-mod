package dev.lockout.events;

import dev.lockout.core.Pace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Somebody was far too fast and something was in the way: the crater, the blocks that fly and the way back through the air. */
abstract class Impact extends Run {
	/** What is still to come of an explosion. */
	private final Map<Runnable, Integer> later = new LinkedHashMap<>();

	/** Once per tick: the parts of an explosion that come after the first bang. */
	protected final void aftermath() {
		for (Runnable part : later.entrySet().stream().filter(e -> e.getValue() <= time).map(Map.Entry::getKey).toList()) {
			later.remove(part);
			part.run();
		}
	}

	private void later(int ticks, Runnable part) {
		later.put(part, time + ticks);
	}

	protected static CompoundTag crash(Vec3 at, Vec3 ahead, double force, ServerPlayer... who) {
		CompoundTag tag = at(at);
		tag.putDouble("force", force);
		tag.putDouble("dx", ahead.x);
		tag.putDouble("dz", ahead.z);
		int[] ids = new int[who.length];
		for (int i = 0; i < ids.length; i++) ids[i] = who[i].getId();
		tag.putIntArray("who", ids);
		return tag;
	}

	/** Up into the air and backwards. It hurts, but whatever was in the way gets the worst of it. */
	protected void thrown(ServerPlayer p, Vec3 away, double force) {
		launch(p, away.scale(Pace.back(force)).add(0, Pace.up(force), 0));
		hurtBy(p, p.level().damageSources().flyIntoWall(), Math.min(Math.max(1, p.getHealth() - 2), force * 2.4));
	}

	/** Depth of a crater for its radius. Flat at the bottom, so that one can walk out of it. */
	protected double deep(double force) {
		return 0.63;
	}

	/**
	 * A dent at 80 km/h, a crater at 200, at 400 half the mountain is gone, at 999 all of it, and two players at 999 leave a valley.
	 *
	 * @param ahead the way into the wall, or null if it happened in the open
	 */
	protected void impact(ServerLevel level, Vec3 at, Vec3 ahead, double force, List<ServerPlayer> except) {
		double wide = Pace.wide(force);
		double heavy = Pace.heavy(force), deep = deep(force);
		// Some of the wall flies before the rest of it is gone.
		if (force > 1.8) {
			int most = (int) Math.min(110, heavy * 12), reach = (int) Math.min(7, 1 + heavy);
			List<BlockPos> loose = new ArrayList<>();
			BlockPos middle = BlockPos.containing(ahead == null ? at.add(0, -1, 0) : at.add(ahead.scale(reach * 0.6)));
			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, ahead == null ? -2 : -1, -reach), middle.offset(reach, reach, reach)))
				if (Fling.loose(level, pos, level.getBlockState(pos), 3) && !level.getBlockState(pos).hasBlockEntity()) loose.add(pos.immutable());
			Collections.shuffle(loose);
			for (BlockPos pos : loose.subList(0, Math.min(most, loose.size()))) {
				Vec3 away = Vec3.atCenterOf(pos).subtract(at).normalize().scale(0.3 + random.nextDouble() * heavy * 0.12);
				if (ahead != null) away = away.add(ahead.scale(-0.25));
				var block = Fling.tear(level, pos, away.add(0, 0.5 + random.nextDouble() * (0.3 + heavy * 0.14), 0));
				block.dropItem = false;
				if (random.nextInt(3) == 0) block.igniteForSeconds(6);
			}
		}
		// Then one blast after the other eats its way into the wall, or in a circle around the place where two have met.
		var calm = new ExplosionDamageCalculator() {
			/** Whoever crashed flies back the way they came. Later blasts must not push them anywhere else. */
			@Override
			public float getKnockbackMultiplier(Entity entity) {
				return entity instanceof ServerPlayer p && except.contains(p) ? 0 : super.getKnockbackMultiplier(entity);
			}
		};
		int blasts = force < 2 ? 1 : (int) Math.min(8, 1 + heavy * 0.75);
		for (int i = 0; i < blasts; i++) {
			Vec3 there;
			if (ahead != null) there = at.add(ahead.scale(i * (2.5 + heavy * 0.45) * wide));
			else {
				double angle = Math.PI * 2 * i / Math.max(1, blasts - 1);
				there = i == 0 ? at : at.add(Math.cos(angle) * heavy * 0.8 * wide, 0, Math.sin(angle) * heavy * 0.8 * wide);
			}
			float size = (float) Math.min(11, 1 + force * 1.7 - i * 0.6);
			double hole = force < 1.8 ? 0 : (1 + heavy * 0.95 - (ahead != null ? i * 0.35 : 0)) * wide * (ahead == null && i > 0 ? 0.5 : 1);
			Runnable blast = () -> {
				level.explode(null, null, calm, there.x, there.y, there.z, size, force > 2.2, size > 5 ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.TNT);
				carve(level, there, hole, deep);
			};
			if (i == 0) blast.run();
			else later(i * 2, blast);
		}
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, heavy * 7 * wide, heavy * 5 * wide, heavy * 7 * wide), e -> e.isAlive() && !(e instanceof ServerPlayer p && except.contains(p)))) {
			double far = e.position().distanceTo(at) / (heavy * 3.5 * wide);
			if (far < 1) push(e, e.position().subtract(at).normalize().scale(Math.min(3.4, heavy * 0.35) * (1 - far)).add(0, 0.4 + Math.min(1.6, heavy * 0.12) * (1 - far), 0));
		}
		// The client paints most of it itself. More than this only costs pictures per second.
		double dense = Math.min(heavy, 9);
		farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, (int) Math.min(18, 1 + heavy * 1.6), heavy * 0.7, 0);
		farParticles(level, ParticleTypes.LAVA, at, (int) (dense * 45), 0.6 + heavy * 0.2, 0.4);
		farParticles(level, ParticleTypes.FLAME, at, (int) (dense * 60), 0.5 + heavy * 0.15, 0.1 + heavy * 0.09);
		farParticles(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at, (int) (dense * 22), 0.8 + heavy * 0.35, 0.05 + heavy * 0.012);
		farParticles(level, ParticleTypes.LARGE_SMOKE, at, (int) (dense * 50), 1 + heavy * 0.3, 0.12);
		sound(level, at, SoundEvents.GENERIC_EXPLODE, (float) (3 + heavy), (float) Math.max(0.5, 1.1 - force * 0.13));
		if (force < 2) return;
		sound(level, at, SoundEvents.WARDEN_SONIC_BOOM, (float) (2 + heavy), 0.6F);
		sound(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, (float) (2 + heavy), 0.6F);
		sound(level, at, SoundEvents.WITHER_BREAK_BLOCK, (float) (1 + heavy * 0.5), 0.5F);
		if (force > Pace.from(4)) sound(level, at, SoundEvents.DRAGON_FIREBALL_EXPLODE, 9, 0.5F);
		if (force < Pace.from(6)) return;
		sound(level, at, SoundEvents.TRIDENT_THUNDER, 12, 0.5F);
		sound(level, at, SoundEvents.END_PORTAL_SPAWN, 3, 0.6F);
		later(14, () -> glow(level, at, heavy * wide, deep));
		// The echo, and what goes up in flames late.
		for (int i = 1; i <= Math.min(7, 1 + heavy / 2.5); i++) {
			float quiet = (float) (heavy * (1 - i * 0.11));
			later(6 + i * 7, () -> {
				Vec3 there = at.add(random.nextGaussian() * heavy, random.nextDouble() * heavy * 0.5, random.nextGaussian() * heavy);
				farParticles(level, ParticleTypes.EXPLOSION_EMITTER, there, 2, 1.5, 0);
				farParticles(level, ParticleTypes.LAVA, there, 40, 1, 0.3);
				sound(level, there, SoundEvents.GENERIC_EXPLODE, quiet, 0.5F + random.nextFloat() * 0.25F);
			});
		}
	}

	/**
	 * The game's own explosions hardly scratch stone, so the big ones get a real hole. Chests and bedrock stay. It opens from
	 * the inside to the outside, which looks better and does not hold up the server.
	 */
	private void carve(ServerLevel level, Vec3 middle, double radius, double deep) {
		for (int part = 0; part * 5 < radius; part++) {
			double from = part * 5, to = Math.min(radius, from + 5);
			if (part == 0) carve(level, middle, from, to, deep, to >= radius);
			else later(part, () -> carve(level, middle, from, to, deep, to >= radius));
		}
	}

	private void carve(ServerLevel level, Vec3 middle, double from, double to, double deep, boolean edge) {
		int r = (int) Math.ceil(to) + 1, down = (int) Math.ceil(to * deep) + 1;
		BlockPos center = BlockPos.containing(middle);
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -down, -r), center.offset(r, r, r))) {
			// Stretched or pressed flat below the middle, and ragged at the edges.
			double x = pos.getX() - center.getX(), y = pos.getY() - center.getY(), z = pos.getZ() - center.getZ();
			if (y < 0) y /= deep;
			double far = Math.sqrt(x * x + y * y + z * z);
			if (far > to || far < from - 1.5 || edge && far + random.nextDouble() * 1.3 > to) continue;
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || state.getBlock().getExplosionResistance() > 100 || !state.getFluidState().isEmpty()) continue;
			if (random.nextInt(90) == 0) farParticles(level, dust(state), Vec3.atCenterOf(pos), 12, 0.6, 0.4);
			if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore")) level.destroyBlock(pos, true);
			else level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
		}
	}

	/** The bottom of a really big crater stays red hot for a while. */
	private void glow(ServerLevel level, Vec3 at, double heavy, double deep) {
		for (int i = 0; i < heavy * 14; i++) {
			double angle = random.nextDouble() * Math.PI * 2, far = Math.sqrt(random.nextDouble()) * heavy;
			BlockPos pos = BlockPos.containing(at.x + Math.cos(angle) * far, at.y + 1, at.z + Math.sin(angle) * far);
			for (int down = 0; down < heavy * Math.max(1, deep) + 6 && level.getBlockState(pos).isAir(); down++) pos = pos.below();
			if (!natural(level.getBlockState(pos)) || !level.getBlockState(pos.above()).isAir()) continue;
			int ticks = 100 + random.nextInt(120);
			place(level, pos, state("magma_block"), ticks);
			if (random.nextInt(3) == 0) place(level, pos.above(), state("fire"), ticks - 10);
		}
	}
}
