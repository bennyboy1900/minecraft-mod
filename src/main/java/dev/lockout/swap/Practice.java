package dev.lockout.swap;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * For somebody who plays Death Swap alone: Herobrine is the opponent, and at every swap one of his traps is waiting.
 * All traps are made of blocks that disappear again, and all of them can be survived with a clear head.
 */
final class Practice {
	private static final int LASTS = 20 * 40;
	private static final int TRAPS = 6;
	private final Match match;
	private int lastTrap = -1;

	Practice(Match match) {
		this.match = match;
	}

	void trap(ServerPlayer player) {
		ServerLevel level = player.level();
		var random = player.getRandom();
		int kind = random.nextInt(TRAPS);
		if (kind == lastTrap) kind = (kind + 1) % TRAPS;
		lastTrap = kind;
		double angle = random.nextDouble() * Math.PI * 2;
		int distance = 24 + random.nextInt(24);
		int x = player.getBlockX() + (int) (Math.cos(angle) * distance);
		int z = player.getBlockZ() + (int) (Math.sin(angle) * distance);
		boolean roof = level.dimensionType().hasCeiling();
		int ground = roof ? player.getBlockY() : level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
		BlockPos at = new BlockPos(x, Math.clamp(ground, level.getMinY() + 8, level.getMaxY() - 40), z);
		// Under a ceiling there is no open sky to fall from.
		if (roof && kind == 0) kind = 1;
		Vec3 stand = switch (kind) {
			case 0 -> Vec3.atBottomCenterOf(at.above(18));
			case 1 -> island(level, at.above(3));
			case 2 -> buried(level, at.above(2));
			case 3 -> tank(level, at.above(2));
			case 4 -> pit(level, at.above(2));
			default -> fuse(level, at);
		};
		player.teleportTo(level, stand.x, stand.y, stand.z, Set.of(), player.getYRot(), 0, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0;
	}

	private void put(ServerLevel level, BlockPos pos, Block block) {
		match.temp.put(level, pos, block.defaultBlockState(), LASTS);
	}

	/** Hollow box with the given walls, returns nothing but air inside. */
	private void box(ServerLevel level, BlockPos center, int radius, int height, Block wall, Block floor, Block inside) {
		List<BlockPos> last = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(center.offset(-radius - 1, -1, -radius - 1), center.offset(radius + 1, height, radius + 1))) {
			boolean side = Math.abs(p.getX() - center.getX()) > radius || Math.abs(p.getZ() - center.getZ()) > radius;
			boolean bottom = p.getY() < center.getY();
			if (side || p.getY() == center.getY() + height) put(level, p, wall);
			else if (bottom) put(level, p, floor);
			else last.add(p.immutable());
		}
		// Liquids come last, when the walls already hold them.
		last.forEach(p -> put(level, p, inside));
	}

	/** A single block in the middle of lava. */
	private Vec3 island(ServerLevel level, BlockPos at) {
		box(level, at, 3, 5, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.AIR);
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, 0, -3), at.offset(3, 0, 3))) put(level, p, p.equals(at) ? Blocks.OBSIDIAN : Blocks.LAVA);
		return Vec3.atBottomCenterOf(at.above());
	}

	/** Under gravel that only hands or a shovel get rid of. */
	private Vec3 buried(ServerLevel level, BlockPos at) {
		box(level, at, 1, 5, Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.GRAVEL);
		return Vec3.atBottomCenterOf(at);
	}

	private Vec3 tank(ServerLevel level, BlockPos at) {
		box(level, at, 2, 6, Blocks.GLASS, Blocks.GLASS, Blocks.WATER);
		return Vec3.atBottomCenterOf(at);
	}

	/** Cobwebs and bad company. */
	private Vec3 pit(ServerLevel level, BlockPos at) {
		box(level, at, 3, 4, Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.AIR);
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) if (!p.equals(at)) put(level, p, Blocks.COBWEB);
		put(level, at.above(4), Blocks.GLOWSTONE);
		for (EntityType<?> type : List.of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.CAVE_SPIDER)) {
			type.spawn(level, at.offset(level.getRandom().nextBoolean() ? 3 : -3, 0, level.getRandom().nextBoolean() ? 3 : -3), EntitySpawnReason.EVENT);
		}
		return Vec3.atBottomCenterOf(at);
	}

	/** Four sticks of trouble, already burning. */
	private Vec3 fuse(ServerLevel level, BlockPos at) {
		for (int i = 0; i < 4; i++) {
			PrimedTnt tnt = new PrimedTnt(level, at.getX() + 0.5 + (i % 2 * 2 - 1) * 2.5, at.getY() + 0.5, at.getZ() + 0.5 + (i / 2 * 2 - 1) * 2.5, null);
			tnt.setFuse(70);
			level.addFreshEntity(tnt);
		}
		return Vec3.atBottomCenterOf(at);
	}
}
