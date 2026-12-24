package dev.lockout.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Who may swim through the ground at the moment. Client and server both keep a list, because both check where a player fits. */
public final class Phase {
	private static final Set<Integer> SERVER = ConcurrentHashMap.newKeySet();
	private static final Set<Integer> CLIENT = ConcurrentHashMap.newKeySet();
	/** Asked for every block somebody touches, so nearly always the answer has to be quick. */
	private static volatile boolean any;

	private Phase() {
	}

	public static boolean any() {
		return any;
	}

	public static boolean through(Entity entity, BlockState state) {
		return entity instanceof Player && on(entity) && soft(state);
	}

	public static boolean on(Entity entity) {
		return any && (entity.level().isClientSide() ? CLIENT : SERVER).contains(entity.getId());
	}

	public static void set(Entity entity, boolean on) {
		Set<Integer> set = entity.level().isClientSide() ? CLIENT : SERVER;
		if (on) set.add(entity.getId());
		else set.remove(entity.getId());
		any = !CLIENT.isEmpty() || !SERVER.isEmpty();
	}

	public static void clear(boolean client) {
		(client ? CLIENT : SERVER).clear();
		any = !CLIENT.isEmpty() || !SERVER.isEmpty();
	}

	/** What a silverfish can dig through: the ground itself, never chests, doors or planks. */
	public static boolean soft(BlockState state) {
		return Run.natural(state) || state.is(BlockTags.MINEABLE_WITH_SHOVEL) && !state.hasBlockEntity() || state.is(BlockTags.LEAVES) || state.is(BlockTags.STONE_BRICKS)
				|| state.is(Blocks.COBBLESTONE) || state.is(Blocks.SMOOTH_STONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(BlockTags.TERRACOTTA) || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore");
	}
}
