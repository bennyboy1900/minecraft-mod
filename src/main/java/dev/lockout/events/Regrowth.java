package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Whatever is destroyed while the event runs is back after three seconds: mined, blown up, or lava that water has turned to stone.
 * What is still missing when the event ends grows back in its own time.
 */
public final class Regrowth {
	private static final int AFTER = 60;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
	/** Set while the event runs. Asked for every block that changes anywhere, so it has to be quick. */
	private static volatile Regrowth live;
	/** Inside of something that destroys blocks. Only ever touched by the server itself. */
	private static int destroying;

	private static final class Gone {
		final BlockState state;
		/** Signs, spawners and the like remember who they are. */
		final CompoundTag data;
		int due;

		Gone(BlockState state, CompoundTag data, int due) {
			this.state = state;
			this.data = data;
			this.due = due;
		}
	}

	private final Match match;
	private final Map<GlobalPos, Gone> gone = new HashMap<>();
	private int time;

	Regrowth(Match match) {
		this.match = match;
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add("regrow", "bone_meal", "good", 3, 45, 1.2, "blocks drops ground", s -> true, Event::new);
		return g.list;
	}

	private static final class Event extends Run {
		@Override
		protected void start() {
			live = mode.regrowth();
		}

		@Override
		protected void stop() {
			if (live == mode.regrowth()) live = null;
		}
	}

	// ------------------------------------------------------------------ what the game tells

	public static boolean on() {
		return live != null;
	}

	/** From here until {@link #destroyed()} everything that vanishes is meant. Can be nested. */
	public static void destroys() {
		destroying++;
	}

	public static void destroyed() {
		destroying--;
	}

	/** Right before a block changes. */
	public static void changes(ServerLevel level, BlockPos pos, BlockState next) {
		Regrowth r = live;
		if (r == null || destroying == 0 || !next.isAir() && !(next.getBlock() instanceof LiquidBlock)) return;
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.is(BlockTags.FIRE)) return;
		r.remember(level, pos, state);
	}

	/** Right before a liquid turns to stone. */
	public static void hardens(ServerLevel level, BlockPos pos) {
		Regrowth r = live;
		if (r != null) r.remember(level, pos, level.getBlockState(pos));
	}

	/** Sand or gravel starts to fall. If that is because the block below was taken, it belongs to the hole. */
	public static void falls(ServerLevel level, BlockPos pos, BlockState state) {
		Regrowth r = live;
		if (r != null && r.gone.containsKey(GlobalPos.of(level.dimension(), pos.below()))) r.remember(level, pos, state);
	}

	private void remember(ServerLevel level, BlockPos pos, BlockState state) {
		// Blocks of another event go back by themselves.
		if (!level.getServer().isSameThread() || match.temp.contains(level, pos)) return;
		GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
		if (gone.containsKey(key)) return;
		BlockEntity entity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
		// What was inside has fallen out. It must not be there a second time.
		boolean keeps = entity != null && !(entity instanceof Clearable) && !(entity instanceof BeehiveBlockEntity);
		gone.put(key, new Gone(state, keeps ? entity.saveWithoutMetadata(level.registryAccess()) : null, time + AFTER));
	}

	// ------------------------------------------------------------------ growing back

	void tick() {
		time++;
		if (gone.isEmpty()) return;
		List<GlobalPos> due = new ArrayList<>();
		gone.forEach((pos, g) -> {
			if (g.due > time) return;
			ServerLevel level = match.server.getLevel(pos.dimension());
			if (level != null && level.isLoaded(pos.pos()) && !occupied(level, pos.pos(), g.state, LivingEntity.class)) due.add(pos);
			else g.due = time + 5;
		});
		grow(due, true);
	}

	/** The round is over. Everything goes back at once. */
	void clear() {
		if (live == this) live = null;
		List<GlobalPos> all = new ArrayList<>(gone.keySet());
		all.removeIf(pos -> {
			ServerLevel level = match.server.getLevel(pos.dimension());
			return level == null || occupied(level, pos.pos(), gone.get(pos).state, Player.class);
		});
		grow(all, false);
		gone.clear();
	}

	/** Nobody is walled in. The block waits until there is room. */
	private static boolean occupied(ServerLevel level, BlockPos pos, BlockState state, Class<? extends LivingEntity> who) {
		var shape = state.getCollisionShape(level, pos);
		if (shape.isEmpty()) return false;
		AABB box = shape.bounds().move(pos).deflate(0.01);
		return !level.getEntitiesOfClass(who, box, e -> e.isAlive() && !e.isSpectator()).isEmpty();
	}

	private void grow(List<GlobalPos> list, boolean show) {
		if (list.isEmpty()) return;
		// From below, so that sand has something to lie on.
		list.sort(Comparator.comparingInt(p -> p.pos().getY()));
		List<GlobalPos> back = new ArrayList<>();
		for (GlobalPos key : list) {
			Gone g = gone.remove(key);
			ServerLevel level = match.server.getLevel(key.dimension());
			BlockPos pos = key.pos();
			BlockState now = level.getBlockState(pos);
			// Somebody has built something else here in the meantime. That stays.
			if (now == g.state || !gives(now, g.state)) continue;
			level.setBlock(pos, g.state, QUIET);
			if (g.data != null && level.getBlockEntity(pos) instanceof BlockEntity entity) {
				entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), g.data));
				entity.setChanged();
				level.sendBlockUpdated(pos, g.state, g.state, Block.UPDATE_CLIENTS);
			}
			back.add(key);
			if (g.state.is(Blocks.LAVA)) dry(level, pos, back);
		}
		int loud = 0;
		for (GlobalPos key : back) {
			ServerLevel level = match.server.getLevel(key.dimension());
			connect(level, key.pos());
			if (!show) continue;
			var at = Vec3.atCenterOf(key.pos());
			if (back.size() < 80 || level.getRandom().nextInt(back.size()) < 80) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 4, 0.4, 0.4, 0.4, 0);
			if (loud++ < 5) level.playSound(null, key.pos(), SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.8F, 0.9F + 0.1F * loud);
		}
	}

	/** Lava only comes back for good if the water that has reached it goes. Whatever flowed on from there runs back by itself. */
	private static void dry(ServerLevel level, BlockPos lava, List<GlobalPos> changed) {
		for (Direction d : Direction.values()) {
			BlockPos pos = lava.relative(d);
			if (d == Direction.DOWN || !level.isLoaded(pos) || !level.getBlockState(pos).is(Blocks.WATER)) continue;
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
			changed.add(GlobalPos.of(level.dimension(), pos));
		}
	}

	private static boolean gives(BlockState now, BlockState before) {
		if (now.isAir() || now.getBlock() instanceof LiquidBlock || now.canBeReplaced() || now.is(BlockTags.FIRE)) return true;
		// What has slid down into the hole goes back up.
		if (now.getBlock() instanceof FallingBlock) return true;
		return before.getBlock() instanceof LiquidBlock && (now.is(Blocks.OBSIDIAN) || now.is(Blocks.COBBLESTONE) || now.is(Blocks.STONE) || now.is(Blocks.BASALT) || now.is(Blocks.BRITTLE_ICE));
	}

	/** Fences, chests and water around it notice that it is there again. Nothing breaks because of that. */
	private static void connect(ServerLevel level, BlockPos pos) {
		FluidState own = level.getFluidState(pos);
		if (!own.isEmpty()) level.scheduleTick(pos, own.getType(), own.getType().getTickDelay(level));
		for (Direction d : Direction.values()) {
			BlockPos next = pos.relative(d);
			if (!level.isLoaded(next)) continue;
			BlockState before = level.getBlockState(next);
			if (before.isAir()) continue;
			BlockState after = Block.updateFromNeighbourShapes(before, level, next);
			if (after != before && after.is(before.getBlock())) level.setBlock(next, after, QUIET);
			FluidState fluid = after.getFluidState();
			if (!fluid.isEmpty() && !fluid.isSource()) level.scheduleTick(next, fluid.getType(), fluid.getType().getTickDelay(level));
		}
	}
}
