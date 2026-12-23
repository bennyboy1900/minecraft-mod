package dev.lockout.market;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A thrown charge: flies, sticks to the first surface, burns down and eats seven by seven blocks and five deep.
 * The whole flight is known at the throw, so the clients can draw it without an entity.
 */
final class BlastCharge {
	private static final int LONGEST = 60;
	private static final double GRAVITY = 0.045;
	private static final double DRAG = 0.99;
	/** From sticking to exploding. */
	private static final int FUSE = 36;
	/** The hole grows outwards over this many ticks. */
	private static final int SPREAD = 6;
	private static int ids;

	private final Match match;
	private final ServerPlayer player;
	private final ServerLevel level;
	private final int id = ++ids;
	private final BlockPos start;
	private final Direction into;
	private final Vec3 stuck;
	private final int lands;
	private final List<BlockPos> hole = new ArrayList<>();
	private final List<ItemStack> loot = new ArrayList<>();
	private int age;

	static BlastCharge throwFrom(Match match, ServerPlayer player) {
		return new BlastCharge(match, player);
	}

	private BlastCharge(Match match, ServerPlayer player) {
		this.match = match;
		this.player = player;
		level = player.level();
		Vec3 look = player.getLookAngle();
		Vec3 at = player.getEyePosition().add(0, -0.15, 0);
		Vec3 speed = look.scale(1.05).add(0, 0.08, 0);
		Vec3 from = at;
		Vec3 launch = speed;
		BlockHitResult hit = null;
		int tick = 0;
		while (tick < LONGEST && hit == null) {
			tick++;
			BlockHitResult next = level.clip(new ClipContext(at, at.add(speed), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (next.getType() == HitResult.Type.BLOCK) hit = next;
			else at = at.add(speed);
			speed = speed.scale(DRAG).add(0, -GRAVITY, 0);
		}
		lands = tick;
		// Far out over a void it simply goes off in the air.
		start = hit == null ? BlockPos.containing(at) : hit.getBlockPos().immutable();
		Direction face = hit == null ? Direction.UP : hit.getDirection();
		into = face.getOpposite();
		stuck = hit == null ? at : hit.getLocation();

		CompoundTag tag = place(new CompoundTag());
		put(tag, "from", from);
		put(tag, "speed", launch);
		tag.putDouble("gravity", GRAVITY);
		tag.putDouble("drag", DRAG);
		tag.putInt("lands", lands);
		tag.putInt("fuse", FUSE);
		match.effect("charge_throw", tag);
		level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.6F, 1.3F);
	}

	private CompoundTag place(CompoundTag tag) {
		tag.putInt("id", id);
		tag.putString("dimension", level.dimension().identifier().toString());
		tag.putLong("start", start.asLong());
		tag.putInt("face", into.getOpposite().get3DDataValue());
		put(tag, "at", stuck);
		return tag;
	}

	private static void put(CompoundTag tag, String name, Vec3 value) {
		tag.putDouble(name + "x", value.x);
		tag.putDouble(name + "y", value.y);
		tag.putDouble(name + "z", value.z);
	}

	/** @return true once nothing is left to do */
	boolean tick() {
		age++;
		int since = age - lands - FUSE;
		if (since < 0) return false;
		if (since == 0) {
			match.effect("charge_blast", place(new CompoundTag()));
			collect();
		}
		ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
		double reach = 7.2 * (since + 1) / SPREAD;
		while (!hole.isEmpty() && (since >= SPREAD || hole.getLast().distSqr(start) <= reach * reach)) clear(hole.removeLast(), tool);
		if (!hole.isEmpty()) return false;
		Vec3 out = Vec3.atCenterOf(start).add(Vec3.atLowerCornerOf(into.getUnitVec3i()));
		for (ItemStack drop : loot) level.addFreshEntity(new ItemEntity(level, out.x, out.y, out.z, drop));
		return true;
	}

	/** Farthest first, because the list is emptied from its end. */
	private void collect() {
		for (int depth = 0; depth < 5; depth++) {
			for (int a = -3; a <= 3; a++) {
				for (int b = -3; b <= 3; b++) hole.add(at(start, into, depth, a, b));
			}
		}
		hole.sort(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(start)).reversed());
	}

	static BlockPos at(BlockPos start, Direction into, int depth, int a, int b) {
		return switch (into.getAxis()) {
			case X -> start.offset(into.getStepX() * depth, a, b);
			case Y -> start.offset(a, into.getStepY() * depth, b);
			case Z -> start.offset(a, b, into.getStepZ() * depth);
		};
	}

	private void clear(BlockPos pos, ItemStack tool) {
		BlockState state = level.getBlockState(pos);
		float hardness = state.getDestroySpeed(level, pos);
		if (state.isAir() || hardness < 0 || hardness > 30 || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return;
		for (ItemStack drop : Block.getDrops(state, level, pos, null, player, tool)) MarketMode.merge(loot, drop);
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}
}
