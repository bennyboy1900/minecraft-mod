package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Walks into a mountain as if it was a curtain. The blocks in front jump out of the way, hang along the walls of the tunnel while
 * somebody passes and go back to exactly where they were. Ores do not hide: they move into the wall, where one can reach them.
 */
final class MountainWalk extends Run {
	private static final int LONG = 100000;
	private static final double WIDE = 1.75, CLOSE = 4.6;

	/** One block that has made room. */
	private static final class Away {
		final ServerLevel level;
		final BlockPos home;
		final Lump lump;
		final Vec3 rest;
		int since;
		int back = -1;

		Away(ServerLevel level, BlockPos home, Lump lump, Vec3 rest) {
			this.level = level;
			this.home = home;
			this.lump = lump;
			this.rest = rest;
		}
	}

	private final Map<BlockPos, Away> away = new HashMap<>();
	/** How long somebody still counts as being inside. */
	private final Map<UUID, Integer> inside = new HashMap<>();
	private final Set<UUID> told = new HashSet<>();
	/** Who can see in the dark because of this event. */
	private final Set<UUID> lit = new HashSet<>();

	private static boolean ore(BlockState state) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore") || state.is(Blocks.ANCIENT_DEBRIS);
	}

	/** What caves are lined with: sulfur caves, geodes, dripstone. Potent sulfur remembers nothing worth keeping. */
	private static boolean cave(BlockState state) {
		return state.is(Blocks.SULFUR) || state.is(Blocks.CINNABAR) || state.is(Blocks.POTENT_SULFUR) || state.is(BlockTags.SPELEOTHEMS) || state.is(Blocks.DRIPSTONE_BLOCK)
				|| state.is(Blocks.CALCITE) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.BUDDING_AMETHYST);
	}

	private boolean gives(ServerLevel level, BlockPos pos, BlockState state) {
		return !state.isAir() && (Phase.soft(state) && !state.hasBlockEntity() || cave(state)) && !match.temp.contains(level, pos);
	}

	@Override
	protected void join(ServerPlayer p) {
		featherLanding(p, length);
	}

	@Override
	protected void tick(ServerPlayer p) {
		ServerLevel level = p.level();
		Input keys = p.getLastClientInput();
		boolean ahead = keys.forward();
		Vec3 body = p.position().add(0, 0.95, 0), look = p.getLookAngle();
		boolean steep = Math.abs(p.getXRot()) > 24;
		Vec3 way = steep ? look : Vec3.directionFromRotation(0, p.getYRot());
		int moved = 0;
		if (ahead) for (double d = 0; d <= 3.4 && moved < 40; d += 0.6) moved += open(p, level, body.add(way.scale(d)), body, way, steep);
		if (moved > 0) {
			inside.put(p.getUUID(), 14);
			if (every(2)) sound(p, named("block.stone.break"), 0.7F, 0.6F + random.nextFloat() * 0.3F);
			if (every(3)) sound(p, named("block.gravel.place"), 0.8F, 0.6F + random.nextFloat() * 0.4F);
		}
		int left = inside.getOrDefault(p.getUUID(), 0);
		boolean deep = left > 0 || !away.isEmpty() && away.values().stream().anyMatch(a -> a.level == level && a.back < 0 && a.home.distToCenterSqr(body) < 9);
		if (left > 0) inside.put(p.getUUID(), left - 1);
		if (deep != told.contains(p.getUUID())) {
			if (deep) told.add(p.getUUID());
			else told.remove(p.getUUID());
			see(p, deep);
			CompoundTag tag = new CompoundTag();
			tag.putBoolean("on", deep);
			show(p, "tunnel", tag);
		}
		p.resetFallDistance();
	}

	/** There are no torches inside a mountain. */
	private void see(ServerPlayer p, boolean on) {
		if (on && !p.hasEffect(MobEffects.NIGHT_VISION) && lit.add(p.getUUID())) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, left() + 260, 0, true, false, false));
		if (!on && lit.remove(p.getUUID())) p.removeEffect(MobEffects.NIGHT_VISION);
	}

	private int open(ServerPlayer p, ServerLevel level, Vec3 middle, Vec3 body, Vec3 way, boolean steep) {
		int moved = 0;
		int floor = (int) Math.floor(p.getY() + 0.01);
		for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(middle.subtract(2, 2, 2)), BlockPos.containing(middle.add(2, 2, 2)))) {
			// Whoever goes straight on keeps the ground under the feet.
			if (!steep && at.getY() < floor) continue;
			Vec3 center = Vec3.atCenterOf(at);
			if (center.distanceTo(middle) > WIDE) continue;
			BlockState state = level.getBlockState(at);
			if (!gives(level, at, state)) continue;
			BlockPos pos = at.immutable();
			Vec3 out = center.subtract(body);
			out = out.subtract(way.scale(out.dot(way)));
			out = out.lengthSqr() < 0.02 ? new Vec3(0, 1, 0) : out.normalize();
			if (ore(state)) {
				BlockPos wall = BlockPos.containing(center.subtract(way.scale(center.subtract(body).dot(way) - 0)).add(out.scale(2.4)).add(way.scale(center.subtract(body).dot(way))));
				BlockState there = level.getBlockState(wall);
				if (!wall.equals(pos) && gives(level, wall, there) && !ore(there)) {
					// They swap for good, so nothing is lost and nothing is doubled.
					level.setBlock(wall, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					level.setBlock(pos, there, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					particles(level, net.minecraft.core.particles.ParticleTypes.WAX_ON, Vec3.atCenterOf(wall), 10, 0.5, 0.4);
					sound(level, Vec3.atCenterOf(wall), named("block.amethyst_block.chime"), 1.2F, 1 + random.nextFloat() * 0.4F);
					state = there;
				}
			}
			if (!match.temp.put(level, pos, Blocks.AIR.defaultBlockState(), LONG)) continue;
			moved++;
			Vec3 axis = body.add(way.scale(center.subtract(body).dot(way)));
			Lump lump = away.size() < 260 ? new Lump(this, level, center, state, 1) : null;
			Away a = new Away(level, pos, lump, axis.add(out.scale(1.55 + random.nextDouble() * 0.35)));
			a.since = time;
			away.put(pos, a);
			if (random.nextInt(3) == 0) particles(level, dust(state), center, 4, 0.35, 0.05);
		}
		return moved;
	}

	@Override
	protected void tick() {
		List<ServerPlayer> all = players();
		List<BlockPos> over = new ArrayList<>();
		for (Away a : away.values()) {
			int age = time - a.since;
			if (a.lump != null && age == 1) {
				// Out of the way with a spin, small enough for the gap at the wall.
				a.lump.size = 0.42F;
				a.lump.to(a.rest, random.nextFloat() * 3 - 1.5F, random.nextFloat() * 3 - 1.5F, random.nextFloat() - 0.5F, 5);
			} else if (a.lump != null && a.back < 0 && age > 6 && (age + a.home.getX()) % 4 == 0) {
				a.lump.to(a.rest.add(0, 0.06 * Math.sin(age * 0.2 + a.home.getZ()), 0), 0.12F, 0.18F, 0, 4);
			}
			if (a.back < 0) {
				Vec3 center = Vec3.atCenterOf(a.home);
				boolean needed = age < 8 || all.stream().anyMatch(p -> p.level() == a.level && p.position().add(0, 0.95, 0).distanceTo(center) < CLOSE - 1.2 * behind(p, center));
				if (!needed) {
					a.back = time;
					if (a.lump != null) {
						a.lump.size = 1;
						a.lump.turn.identity();
						a.lump.at = center;
						a.lump.display.setPosRotInterpolationDuration(6);
						a.lump.display.setPos(center);
						a.lump.reshape(6);
					}
				}
			} else if (time - a.back >= 6) {
				if (a.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(a.home).deflate(0.05)).isEmpty()) over.add(a.home);
			}
		}
		for (BlockPos pos : over) close(away.remove(pos), true);
	}

	/** 1 straight behind the back, -1 in front of the face: what lies behind closes sooner. */
	private static double behind(ServerPlayer p, Vec3 at) {
		Vec3 to = at.subtract(p.position().add(0, 0.95, 0));
		return to.lengthSqr() < 0.1 ? 0 : -to.normalize().dot(p.getLookAngle());
	}

	private void close(Away a, boolean loud) {
		match.temp.back(a.level, a.home);
		if (a.lump != null) a.lump.remove();
		if (loud && random.nextInt(5) == 0) sound(a.level, Vec3.atCenterOf(a.home), named("block.stone.place"), 0.8F, 0.6F + random.nextFloat() * 0.3F);
	}

	@Override
	protected void stop() {
		// Whoever is still inside keeps a little cave instead of being walled in.
		for (Away a : away.values()) {
			Vec3 center = Vec3.atCenterOf(a.home);
			boolean cave = match.online().stream().anyMatch(p -> p.level() == a.level && p.position().add(0, 0.95, 0).distanceTo(center) < 2.3);
			if (cave) match.temp.forget(a.level, a.home);
			if (cave && a.lump != null) a.lump.remove();
			if (!cave) close(a, false);
		}
		away.clear();
		for (ServerPlayer p : match.online()) {
			CompoundTag tag = new CompoundTag();
			tag.putBoolean("on", false);
			show(p, "tunnel", tag);
			see(p, false);
			featherLanding(p, 200);
		}
	}
}
