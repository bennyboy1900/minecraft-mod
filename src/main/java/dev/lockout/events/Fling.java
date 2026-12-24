package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Blocks that leave their place and fly. */
final class Fling {
	private Fling() {
	}

	/** Can this one be torn out? Beds and doors would only come out by half. */
	static boolean loose(ServerLevel level, BlockPos pos, BlockState state, double hardest) {
		float hardness = state.getDestroySpeed(level, pos);
		return !state.isAir() && hardness >= 0 && hardness <= hardest && state.getFluidState().isEmpty() && whole(state);
	}

	static boolean whole(BlockState state) {
		return !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !state.hasProperty(BlockStateProperties.BED_PART) && !state.hasProperty(BlockStateProperties.EXTENDED);
	}

	/** Takes a block out of the world without breaking it. @return what was inside, or null */
	static CompoundTag take(ServerLevel level, BlockPos pos) {
		CompoundTag inside = null;
		var entity = level.getBlockEntity(pos);
		if (entity != null) {
			inside = entity.saveWithFullMetadata(level.registryAccess());
			// Otherwise the chest would spill its contents.
			level.removeBlockEntity(pos);
		}
		level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
		return inside;
	}

	static FallingBlockEntity fly(ServerLevel level, Vec3 at, BlockState state, Vec3 motion, CompoundTag inside) {
		// The game only makes them from a place in the world, so it gets one high up in the air where nothing is.
		FallingBlockEntity block = FallingBlockEntity.fall(level, BlockPos.containing(at).atY(level.getMaxY()), state);
		block.snapTo(at.x, at.y, at.z, 0, 0);
		block.setStartPos(BlockPos.containing(at));
		block.setDeltaMovement(motion);
		block.needsSync = true;
		block.time = 1;
		block.dropItem = inside == null;
		if (inside != null) block.blockData = inside;
		return block;
	}

	/** Tears a block out and throws it. */
	static FallingBlockEntity tear(ServerLevel level, BlockPos pos, Vec3 motion) {
		BlockState state = level.getBlockState(pos);
		return fly(level, Vec3.atBottomCenterOf(pos), state, motion, take(level, pos));
	}

	/** Puts a block with its contents into the nearest free place. */
	static void settle(ServerLevel level, BlockPos near, BlockState state, CompoundTag inside) {
		for (int r = 0; r <= 8; r++) for (BlockPos pos : BlockPos.betweenClosed(near.offset(-r, -r, -r), near.offset(r, r, r))) {
			if (!level.getBlockState(pos).canBeReplaced() || !level.isInWorldBounds(pos)) continue;
			level.setBlock(pos, state, 3);
			var entity = level.getBlockEntity(pos);
			if (entity != null && inside != null) {
				entity.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), inside));
				entity.setChanged();
			}
			return;
		}
	}
}
