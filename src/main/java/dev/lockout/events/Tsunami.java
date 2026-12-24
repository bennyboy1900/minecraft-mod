package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A wave of the water of the game. Every column of the land gets real water blocks up to the height the wave has there,
 * so one swims in it, drowns in it and rides over it in a boat. Leaves, grass and everything else that is light is
 * torn off and floats on top until the wave lets go of it.
 */
final class Tsunami extends Run {
	private static final int HALF = 28, FROM = 44, LONG = 20;
	private static final double PACE = 0.42;
	private static final int MOST = 90;

	private ServerLevel level;
	private Vec3 middle;
	private int cx, cz;
	private Direction dir, side;
	/** Height of the water in eighths of a block for each column, and the smoothed ground below it. */
	private int[][] water, ground;
	private double[][] base;
	private final List<Lump> floating = new ArrayList<>();
	private final Set<UUID> done = new HashSet<>();

	private int rows() {
		return 2 * FROM + 1;
	}

	private int columns() {
		return 2 * HALF + 1;
	}

	private int x(int row, int column) {
		return cx + dir.getStepX() * (row - FROM) + side.getStepX() * (column - HALF);
	}

	private int z(int row, int column) {
		return cz + dir.getStepZ() * (row - FROM) + side.getStepZ() * (column - HALF);
	}

	@Override
	protected void warn(int left) {
		if (middle == null) prepare();
		if (left % 30 == 0) each(p -> sound(p, SoundEvents.BELL_BLOCK, 1.5F, 0.7F));
		if (left % 12 == 0) sound(level, middle.subtract(Vec3.atLowerCornerOf(dir.getUnitVec3i()).scale(30)), SoundEvents.WEATHER_RAIN, 3, 0.5F);
	}

	private void prepare() {
		ServerPlayer p = players().getFirst();
		level = p.level();
		middle = p.position();
		cx = p.getBlockX();
		cz = p.getBlockZ();
		dir = Direction.from2DDataValue(random.nextInt(4));
		side = dir.getClockWise();
		water = new int[rows()][columns()];
		ground = new int[rows()][columns()];
		base = new double[rows()][columns()];
		int y = p.getBlockY();
		for (int r = 0; r < rows(); r++) for (int c = 0; c < columns(); c++) {
			water[r][c] = Integer.MIN_VALUE;
			int x = x(r, c), z = z(r, c);
			ground[r][c] = level.isLoaded(new BlockPos(x, y, z)) ? Math.clamp(level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), y - 16, y + 14) : Integer.MIN_VALUE;
		}
		// The wave climbs hills and falls into valleys, but slowly: it runs over the smoothed land.
		int reach = 5;
		double[][] once = new double[rows()][columns()];
		for (int pass = 0; pass < 2; pass++) for (int r = 0; r < rows(); r++) for (int c = 0; c < columns(); c++) {
			double sum = 0;
			int n = 0;
			for (int i = -reach; i <= reach; i++) {
				int a = pass == 0 ? r + i : r, b = pass == 0 ? c : c + i;
				if (a < 0 || b < 0 || a >= rows() || b >= columns()) continue;
				double v = pass == 0 ? Math.max(ground[a][b], y - 16) : once[a][b];
				sum += v;
				n++;
			}
			(pass == 0 ? once : base)[r][c] = sum / n;
		}
	}

	/** Height of the wave above the land, so many blocks behind its front. */
	private static double shape(double behind) {
		if (behind < 0 || behind > LONG) return -99;
		if (behind < 4) return 1 + 8 * Math.sin(behind / 4 * Math.PI / 2);
		double t = (behind - 4) / (LONG - 4);
		return 9 * (1 - t) * (1 - t * 0.4) + 0.1;
	}

	private double front() {
		return time * PACE;
	}

	@Override
	protected void tick() {
		if (middle == null) prepare();
		double front = front();
		// It rises out of the ground at the far end and dies away at the other.
		double strong = Math.min(1, Math.min((front + 4) / 14, (2 * FROM + LONG - front) / 16));
		for (int r = Math.max(0, (int) front - LONG - 4); r <= Math.min(rows() - 1, (int) front + 3); r++) for (int c = 0; c < columns(); c++) {
			if (ground[r][c] == Integer.MIN_VALUE) continue;
			double edge = Math.min(1, (HALF + 1 - Math.abs(c - HALF)) / 7.0);
			// The front is not a straight line, and it changes while it runs.
			double wobble = Math.sin(c * 0.45 + time * 0.05) + 0.7 * Math.sin(c * 0.19 - time * 0.03 + 2) - (1 - edge) * 5;
			double high = shape(front - r + wobble) * strong * (0.4 + 0.6 * edge);
			fill(r, c, high <= 0.05 ? Integer.MIN_VALUE : (int) Math.round((base[r][c] + high) * 8));
		}
		if (every(2)) carry(front);
		sweep(front);
		if (every(5)) sound(level, on(front, 0), SoundEvents.WEATHER_RAIN, 5, 0.5F);
		if (every(7)) sound(level, on(front, random.nextInt(20) - 10), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 3, 0.5F + random.nextFloat() * 0.2F);
		for (int i = 0; i < 5; i++) {
			Vec3 foam = on(front - 3, random.nextInt(2 * HALF) - HALF);
			farParticles(level, i % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, foam, i % 2 == 0 ? 2 : 12, 0.8, 0.08);
		}
		if (front > rows() + LONG) endNow();
	}

	/** A point on the surface of the wave. */
	private Vec3 on(double row, int across) {
		int r = Math.clamp(Math.round((float) row), 0, rows() - 1), c = Math.clamp(across + HALF, 0, columns() - 1);
		double y = water[r][c] == Integer.MIN_VALUE ? base[r][c] + 1 : water[r][c] / 8.0;
		return new Vec3(cx + 0.5 + dir.getStepX() * (row - FROM) + side.getStepX() * (c - HALF), y, cz + 0.5 + dir.getStepZ() * (row - FROM) + side.getStepZ() * (c - HALF));
	}

	private void fill(int r, int c, int to) {
		int was = water[r][c];
		if (was == to) return;
		water[r][c] = to;
		int x = x(r, c), z = z(r, c), floor = ground[r][c];
		int top = to == Integer.MIN_VALUE ? floor - 1 : Math.ceilDiv(to, 8) - 1, before = was == Integer.MIN_VALUE ? floor - 1 : Math.ceilDiv(was, 8) - 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = before; y > top && y >= floor; y--) match.temp.back(level, pos.setY(y));
		// The cell that was the top one is full now, so it is written again.
		for (int y = Math.max(floor, Math.min(before, top)); y <= top; y++) {
			pos.setY(y);
			BlockState there = level.getBlockState(pos);
			if (!match.temp.contains(level, pos)) {
				if (there.getFluidState().isSource()) continue;
				if (light(there)) take(pos.immutable(), there);
				else if (!there.isAir() && !there.canBeReplaced()) continue;
			}
			int part = y == top ? to - top * 8 : 8;
			match.temp.put(level, pos, part >= 8 ? Blocks.WATER.defaultBlockState() : Fluids.WATER.getFlowing(Math.max(1, part)).createLegacyBlock(), 600);
		}
	}

	/** What water can tear off. Anything a player has to craft comes back when the wave is gone. */
	private static boolean light(BlockState state) {
		if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
		return state.is(BlockTags.LEAVES) || state.canBeReplaced() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.CROPS) || state.is(BlockTags.SNOW)
				|| state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.WOOL_CARPETS) || state.is(Blocks.HAY_BLOCK) || state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN) || state.is(Blocks.SUGAR_CANE)
				|| state.is(Blocks.CACTUS) || state.is(Blocks.BAMBOO);
	}

	private void take(BlockPos pos, BlockState state) {
		boolean built = state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.WOOL_CARPETS) || state.is(Blocks.HAY_BLOCK) || state.is(BlockTags.CROPS);
		if (!built) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
		boolean small = !state.isCollisionShapeFullBlock(level, pos) && !state.is(BlockTags.LEAVES);
		if (floating.size() >= MOST || random.nextFloat() > (small ? 0.12F : 0.3F)) return;
		Lump lump = new Lump(this, level, Vec3.atCenterOf(pos), state, 0.98F);
		lump.since = time;
		floating.add(lump);
	}

	/** They bob up and down on the crest, turn over and slowly fall behind. */
	private void carry(double front) {
		Vec3 ahead = Vec3.atLowerCornerOf(dir.getUnitVec3i()), across = Vec3.atLowerCornerOf(side.getUnitVec3i());
		floating.removeIf(Lump::gone);
		for (int i = 0; i < floating.size(); i++) {
			Lump l = floating.get(i);
			Vec3 from = l.at.subtract(cx + 0.5, 0, cz + 0.5);
			double row = from.dot(ahead) + FROM, column = from.dot(across);
			double goal = front - 2.5 - i % 9 * 0.9;
			row += Math.clamp((goal - row) * 0.25, -0.2, PACE * 2 + 0.5);
			column += Math.sin(time * 0.06 + i) * 0.12;
			Vec3 to = on(row, (int) Math.round(column));
			double y = l.at.y + Math.clamp(to.y + Math.sin(time * 0.2 + i * 1.7) * 0.3 - l.at.y, -0.9, 0.9);
			Vec3 flat = new Vec3(cx + 0.5, 0, cz + 0.5).add(ahead.scale(row - FROM)).add(across.scale(column));
			l.to(new Vec3(flat.x, y, flat.z), 0.09F * (i % 3 - 1), 0.07F, 0.08F * (i % 2 == 0 ? 1 : -1), 2);
		}
	}

	private void sweep(double front) {
		Vec3 ahead = Vec3.atLowerCornerOf(dir.getUnitVec3i());
		for (ServerPlayer p : players()) {
			if (p.level() != level || !p.isAlive()) continue;
			double row = p.position().subtract(cx + 0.5, 0, cz + 0.5).dot(ahead) + FROM;
			double behind = front - row;
			boolean boat = p.getVehicle() instanceof AbstractBoat;
			if (!done.contains(p.getUUID()) && behind > 1.5 && behind < 8 && Math.abs(p.position().subtract(middle).dot(Vec3.atLowerCornerOf(side.getUnitVec3i()))) < HALF) {
				if (p.isInWater() && !boat) {
					done.add(p.getUUID());
					launch(p, ahead.scale(1.3).add(0, 0.55, 0));
					sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5F, 0.6F);
					deadly(p, 22);
				} else if (behind > 6) {
					done.add(p.getUUID());
					sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1, 0.8F);
					win(p, 2);
				}
			}
			if (every(3) && p.isInWater() && !boat && behind > 0 && behind < LONG) push(p, ahead.scale(0.16).add(0, 0.03, 0));
		}
		if (!every(2)) return;
		Vec3 at = on(front - 4, 0);
		for (Entity e : level.getEntities((Entity) null, new AABB(at, at).inflate(HALF + 4, 14, HALF + 4), e -> e.isInWater() && !(e instanceof ServerPlayer))) {
			double behind = front - (e.position().subtract(cx + 0.5, 0, cz + 0.5).dot(ahead) + FROM);
			if (behind < 0 || behind > 9) continue;
			// A boat rides on the front as fast as the wave.
			double speed = e.getDeltaMovement().dot(ahead);
			if (speed < PACE) push(e, ahead.scale(Math.min(0.2, PACE - speed)).add(0, e instanceof AbstractBoat ? 0 : 0.04, 0));
		}
	}

	@Override
	protected void stop() {
		if (level == null) return;
		for (int r = 0; r < rows(); r++) for (int c = 0; c < columns(); c++) fill(r, c, Integer.MIN_VALUE);
		// What it carried lies where the wave has ended.
		for (Lump l : floating) {
			BlockPos pos = BlockPos.containing(l.at);
			if (l.gone() || !level.getBlockState(pos).isAir() || !l.state.is(BlockTags.LEAVES) && !l.state.isCollisionShapeFullBlock(level, pos)) continue;
			FallingBlockEntity f = FallingBlockEntity.fall(level, pos, l.state.is(BlockTags.LEAVES) ? l.state.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, false) : l.state);
			f.dropItem = false;
		}
	}
}
