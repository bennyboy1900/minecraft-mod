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
	/** How many ticks a zombie needs to dig itself out of the ground. */
	public static final int RISES = 46;

	private static final Set<Integer> SERVER = ConcurrentHashMap.newKeySet();
	private static final Set<Integer> CLIENT = ConcurrentHashMap.newKeySet();
	/** Asked for every block somebody touches, so nearly always the answer has to be quick. */
	private static volatile boolean any;

	/** Who goes through everything: 1 for walking through walls on a floor that carries, 2 for flying through it all. */
	private static final java.util.Map<Integer, Integer> SERVER_GHOSTS = new ConcurrentHashMap<>(), CLIENT_GHOSTS = new ConcurrentHashMap<>();
	private static volatile boolean ghosts;
	/** Who is small and fast enough to fly right through the leaves. */
	private static final Set<Integer> SERVER_LEAVES = ConcurrentHashMap.newKeySet(), CLIENT_LEAVES = ConcurrentHashMap.newKeySet();
	/** For whom leaves only carry from above, so that no treetop is a ceiling. */
	private static final Set<Integer> SERVER_PERCHES = ConcurrentHashMap.newKeySet(), CLIENT_PERCHES = ConcurrentHashMap.newKeySet();
	private static volatile boolean leaves;

	private Phase() {
	}

	/** @param how 0 for nobody, 1 for walls only, 2 for everything */
	public static void ghost(Entity entity, int how) {
		var map = entity.level().isClientSide() ? CLIENT_GHOSTS : SERVER_GHOSTS;
		if (how == 0) map.remove(entity.getId());
		else map.put(entity.getId(), how);
		ghosts = !CLIENT_GHOSTS.isEmpty() || !SERVER_GHOSTS.isEmpty();
		any = !CLIENT.isEmpty() || !SERVER.isEmpty() || ghosts;
	}

	public static void rustle(Entity entity, boolean on) {
		Set<Integer> set = entity.level().isClientSide() ? CLIENT_LEAVES : SERVER_LEAVES;
		if (on) set.add(entity.getId());
		else set.remove(entity.getId());
		leafy();
	}

	public static void perch(Entity entity, boolean on) {
		Set<Integer> set = entity.level().isClientSide() ? CLIENT_PERCHES : SERVER_PERCHES;
		if (on) set.add(entity.getId());
		else set.remove(entity.getId());
		leafy();
	}

	private static void leafy() {
		leaves = !CLIENT_LEAVES.isEmpty() || !SERVER_LEAVES.isEmpty() || !CLIENT_PERCHES.isEmpty() || !SERVER_PERCHES.isEmpty();
	}

	public static boolean ghosts(Entity entity) {
		return ghosts && (entity.level().isClientSide() ? CLIENT_GHOSTS : SERVER_GHOSTS).containsKey(entity.getId());
	}

	/** Whether this block is only air for somebody. What lies under the feet of a walking ghost still carries. */
	public static boolean through(Entity entity, BlockState state, net.minecraft.core.BlockPos pos) {
		if (ghosts && entity instanceof Player) {
			int how = (entity.level().isClientSide() ? CLIENT_GHOSTS : SERVER_GHOSTS).getOrDefault(entity.getId(), 0);
			if (how == 2) return true;
			if (how == 1) return pos.getY() > entity.getY() - 0.51 && !state.is(Blocks.BEDROCK);
		}
		if (leaves && entity instanceof Player && pos.getY() + 1 > entity.getY() + 0.001 && state.is(BlockTags.LEAVES) && (entity.level().isClientSide() ? CLIENT_PERCHES : SERVER_PERCHES).contains(entity.getId())) return true;
		return through(entity, state);
	}

	public static boolean any() {
		return any || leaves;
	}

	public static boolean through(Entity entity, BlockState state) {
		if (leaves && entity instanceof Player && state.is(BlockTags.LEAVES) && (entity.level().isClientSide() ? CLIENT_LEAVES : SERVER_LEAVES).contains(entity.getId())) return true;
		return entity instanceof Player && any && (entity.level().isClientSide() ? CLIENT : SERVER).contains(entity.getId()) && soft(state);
	}

	public static boolean on(Entity entity) {
		return any && ((entity.level().isClientSide() ? CLIENT : SERVER).contains(entity.getId()) || ghosts(entity));
	}

	public static void set(Entity entity, boolean on) {
		Set<Integer> set = entity.level().isClientSide() ? CLIENT : SERVER;
		if (on) set.add(entity.getId());
		else set.remove(entity.getId());
		any = !CLIENT.isEmpty() || !SERVER.isEmpty() || ghosts;
	}

	public static void clear(boolean client) {
		(client ? CLIENT : SERVER).clear();
		(client ? CLIENT_GHOSTS : SERVER_GHOSTS).clear();
		(client ? CLIENT_LEAVES : SERVER_LEAVES).clear();
		(client ? CLIENT_PERCHES : SERVER_PERCHES).clear();
		leafy();
		ghosts = !CLIENT_GHOSTS.isEmpty() || !SERVER_GHOSTS.isEmpty();
		any = !CLIENT.isEmpty() || !SERVER.isEmpty() || ghosts;
	}

	/** What a silverfish can dig through: the ground itself, never chests, doors or planks. */
	public static boolean soft(BlockState state) {
		return Run.natural(state) || state.is(BlockTags.MINEABLE_WITH_SHOVEL) && !state.hasBlockEntity() || state.is(BlockTags.LEAVES) || state.is(BlockTags.STONE_BRICKS)
				|| state.is(Blocks.COBBLESTONE) || state.is(Blocks.SMOOTH_STONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(BlockTags.TERRACOTTA) || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore");
	}
}
