package dev.lockout.events;

import dev.lockout.game.Abilities;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Powers that events have left on tools. They work long after the event is over. */
final class Forever {
	private static final int FALL = 30;
	private final Match match;
	private final List<Trunk> falling = new ArrayList<>();
	private boolean felling;

	/** A tree on its way down. The clients show it, here only what drops out of it is kept. */
	private static final class Trunk {
		ServerLevel level;
		ServerPlayer owner;
		Vec3 foot;
		Vec3 way;
		double height;
		final List<ItemStack> loot = new ArrayList<>();
		BlockState wood;
		int left = FALL;
	}

	Forever(Match match) {
		this.match = match;
	}

	static List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		if (!tool.has(Marks.SMELTING) || drops.isEmpty() || !dev.lockout.game.Tracker.isOre(state)) return drops;
		// With Silk Touch somebody wants the ore itself.
		if (drops.stream().anyMatch(s -> s.is(state.getBlock().asItem()))) return drops;
		List<ItemStack> done = Abilities.smelt(player.level(), drops);
		Vec3 at = Vec3.atCenterOf(pos);
		player.level().sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 14, 0.28, 0.28, 0.28, 0.02);
		player.level().sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 3, 0.2, 0.2, 0.2, 0);
		player.level().playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.35F, 1.5F);
		return done;
	}

	void broken(ServerPlayer player, BlockPos pos, BlockState state) {
		ItemStack axe = player.getMainHandItem();
		if (felling || player.isShiftKeyDown() || !axe.has(Marks.FELLING) || !state.is(BlockTags.LOGS)) return;
		ServerLevel level = player.level();
		Set<BlockPos> logs = new HashSet<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(pos));
		while (!next.isEmpty() && logs.size() < 220) {
			BlockPos at = next.poll();
			for (BlockPos n : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) {
				if (n.getY() < pos.getY() || Math.abs(n.getX() - pos.getX()) > 9 || Math.abs(n.getZ() - pos.getZ()) > 9 || !level.getBlockState(n).is(BlockTags.LOGS)) continue;
				BlockPos log = n.immutable();
				if (!log.equals(pos) && logs.add(log)) next.add(log);
			}
		}
		// A wall of a log house has no leaves. Trees have plenty.
		Set<BlockPos> leaves = new HashSet<>();
		ArrayDeque<BlockPos> crown = new ArrayDeque<>(logs);
		crown.add(pos);
		java.util.Map<BlockPos, Integer> depth = new java.util.HashMap<>();
		while (!crown.isEmpty() && leaves.size() < 420) {
			BlockPos at = crown.poll();
			int d = depth.getOrDefault(at, 0);
			if (d >= 5) continue;
			for (var side : net.minecraft.core.Direction.values()) {
				BlockPos n = at.relative(side);
				BlockState s = level.getBlockState(n);
				boolean crownBlock = s.is(BlockTags.LEAVES) && !(s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT)) || s.is(Blocks.NETHER_WART_BLOCK) || s.is(Blocks.WARPED_WART_BLOCK) || s.is(Blocks.SHROOMLIGHT);
				if (!crownBlock || n.getY() < pos.getY() - 1 || !leaves.add(n)) continue;
				// Leaves that hold on to another tree stay there.
				if (s.hasProperty(LeavesBlock.DISTANCE) && s.getValue(LeavesBlock.DISTANCE) <= d) {
					leaves.remove(n);
					continue;
				}
				depth.put(n, d + 1);
				crown.add(n);
			}
		}
		if (leaves.size() < 5 || logs.isEmpty() && leaves.size() < 12) return;
		felling = true;
		try {
			fell(player, axe, pos, state, logs, leaves);
		} finally {
			felling = false;
		}
	}

	private void fell(ServerPlayer player, ItemStack axe, BlockPos foot, BlockState wood, Set<BlockPos> logs, Set<BlockPos> leaves) {
		ServerLevel level = player.level();
		Trunk t = new Trunk();
		t.level = level;
		t.owner = player;
		t.wood = wood;
		t.foot = Vec3.atBottomCenterOf(foot);
		Vec3 look = player.getLookAngle().multiply(1, 0, 1);
		t.way = look.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : look.normalize();
		List<Integer> spots = new ArrayList<>(), states = new ArrayList<>();
		List<BlockPos> all = new ArrayList<>(logs);
		all.addAll(leaves);
		for (BlockPos p : all) {
			BlockState s = level.getBlockState(p);
			t.loot.addAll(Block.getDrops(s, level, p, null, player, axe));
			t.height = Math.max(t.height, p.getY() - foot.getY() + 1);
			boolean hidden = leaves.contains(p);
			for (var side : net.minecraft.core.Direction.values()) hidden &= leaves.contains(p.relative(side));
			if (!hidden && spots.size() < 420) {
				spots.add((p.getX() - foot.getX() + 32) | (p.getY() - foot.getY() + 4) << 6 | (p.getZ() - foot.getZ() + 32) << 13);
				states.add(Block.getId(s));
			}
		}
		for (BlockPos p : all) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		for (BlockPos p : logs) level.updateNeighborsAt(p, wood.getBlock());
		axe.hurtAndBreak(Math.max(1, logs.size() / 3), player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
		falling.add(t);
		CompoundTag tag = Run.at(t.foot);
		tag.putString("id", "lumberjack");
		tag.putString("what", "tree");
		tag.putDouble("wx", t.way.x);
		tag.putDouble("wz", t.way.z);
		tag.putInt("ticks", FALL);
		tag.putIntArray("spots", spots.stream().mapToInt(i -> i).toArray());
		tag.putIntArray("states", states.stream().mapToInt(i -> i).toArray());
		match.online().stream().filter(p -> p.level() == level && p.distanceToSqr(t.foot) < 96 * 96).forEach(p -> match.effect(p, "event", tag.copy()));
		level.playSound(null, foot, Run.named("block.hanging_sign.break"), SoundSource.BLOCKS, 1.4F, 0.5F);
		level.playSound(null, foot, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 0.7F, 0.6F);
	}

	void tick() {
		falling.removeIf(t -> {
			if (t.left == 18) t.level.playSound(null, t.foot.x, t.foot.y, t.foot.z, Run.named("block.wooden_door.open"), SoundSource.BLOCKS, 1.6F, 0.5F);
			if (--t.left > 0) return false;
			land(t);
			return true;
		});
	}

	/** Lies on the ground, breaks into its pieces, and whoever stood below had bad luck. */
	private void land(Trunk t) {
		var random = t.level.getRandom();
		Vec3 end = t.foot.add(t.way.scale(t.height));
		for (double d = 1; d <= t.height; d++) {
			Vec3 at = t.foot.add(t.way.scale(d));
			t.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, t.wood), at.x, at.y + 0.4, at.z, 14, 0.5, 0.2, 0.5, 0.1);
			t.level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 3, 0.7, 0.1, 0.7, 0.04);
		}
		t.level.playSound(null, end.x, end.y, end.z, SoundEvents.GENERIC_BIG_FALL, SoundSource.BLOCKS, 1.5F, 0.5F);
		t.level.playSound(null, t.foot.x, t.foot.y, t.foot.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.BLOCKS, 0.7F, 0.8F);
		for (LivingEntity e : t.level.getEntitiesOfClass(LivingEntity.class, new AABB(t.foot, end).inflate(1.2, 2, 1.2), e -> !(e instanceof Player))) {
			e.hurtServer(t.level, t.level.damageSources().fallingBlock(t.owner), 12);
		}
		List<ItemStack> packed = new ArrayList<>();
		for (ItemStack s : t.loot) {
			for (ItemStack p : packed) {
				if (!ItemStack.isSameItemSameComponents(p, s) || p.getCount() >= p.getMaxStackSize()) continue;
				int move = Math.min(s.getCount(), p.getMaxStackSize() - p.getCount());
				p.grow(move);
				s.shrink(move);
			}
			if (!s.isEmpty()) packed.add(s);
		}
		// In handfuls along the trunk, that looks like more than one big pile.
		for (ItemStack s : packed) while (!s.isEmpty()) {
			Vec3 at = t.foot.add(t.way.scale(0.5 + random.nextDouble() * Math.min(5, t.height)));
			BlockPos pos = BlockPos.containing(at.add(0, 0.6, 0));
			if (!t.level.getBlockState(pos).getCollisionShape(t.level, pos).isEmpty()) at = t.foot;
			Run.drop(t.level, at.add(0, 0.7, 0), s.split(Math.min(s.getCount(), 8)));
		}
	}

	/** Food that was only food for a minute. Also finds what was in a chest or on the ground when the event ended. */
	static void clean(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) clean(inv.getItem(i));
	}

	static void clean(ItemStack stack) {
		if (!stack.has(Marks.EDIBLE)) return;
		stack.remove(Marks.EDIBLE);
		stack.remove(DataComponents.FOOD);
		stack.remove(DataComponents.CONSUMABLE);
		var lines = stack.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY).lines();
		// The last line was ours.
		if (!lines.isEmpty()) stack.set(DataComponents.LORE, lines.size() == 1 ? net.minecraft.world.item.component.ItemLore.EMPTY : new net.minecraft.world.item.component.ItemLore(lines.subList(0, lines.size() - 1)));
	}
}
