package dev.lockout.tutorial;

import dev.lockout.core.Settings;
import dev.lockout.quiz.Show;
import dev.lockout.quiz.Studio;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A place where trailers are filmed. Scenes may change a part of it, every new scene finds it as it was. */
public abstract class FilmSet {
	protected static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	protected static final int CHUNKS = 5;
	private static final int RADIUS = 64;
	/** The part scenes may change. */
	private static final int REACH = 42;

	protected final ServerLevel level;
	private final BlockPos origin;
	private final int low;
	private final int high;
	private boolean ticket;
	private BlockState[] clean;

	protected FilmSet(ServerLevel level, BlockPos origin, int low, int high) {
		this.level = level;
		this.origin = origin;
		this.low = low;
		this.high = high;
	}

	/** Everything in a script is relative to this point. */
	public static Vec3 middle(Settings settings) {
		return switch (Scripts.trailer(settings)) {
			case "pillars" -> Heights.MIDDLE;
			case "quiz" -> Studio.C;
			case "mole" -> Vec3.atBottomCenterOf(dev.lockout.mole.Town.ORIGIN);
			default -> Landscape.MIDDLE;
		};
	}

	/** The show on this set, or null where there is none. */
	public Show show() {
		return null;
	}

	/** Every tick, after the scene. */
	public void tick() {
	}

	/** What the viewers have to know about the set. */
	public void write(CompoundTag tag, ServerPlayer viewer) {
	}

	/** Somebody has been brought to the set. */
	public void arrived(ServerPlayer player) {
	}

	/** Ticks after which the round starts without a trailer when the set is still not there. */
	public int patience() {
		return 20 * 30;
	}

	public ServerLevel level() {
		return level;
	}

	public BlockPos origin() {
		return origin;
	}

	/** Called every tick until the set stands. */
	public abstract boolean ready();

	/** Where feet stand, relative to the origin. */
	public abstract double ground(int x, int z);

	/** Keeps the chunks of the set loaded. */
	public void hold(boolean on) {
		if (ticket == on) return;
		ticket = on;
		if (on) level.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(origin), CHUNKS + 1);
		else level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, ChunkPos.containing(origin), CHUNKS + 1);
	}

	public boolean loaded() {
		ChunkPos centre = ChunkPos.containing(origin);
		for (int x = -CHUNKS; x <= CHUNKS; x++) {
			for (int z = -CHUNKS; z <= CHUNKS; z++) if (level.getChunkSource().getChunkNow(centre.x() + x, centre.z() + z) == null) return false;
		}
		return true;
	}

	/** Remembers how the set looks, so that every scene can leave it as it was. */
	public void remember() {
		int side = REACH * 2 + 1;
		clean = new BlockState[side * side * (high - low + 1)];
		int i = 0;
		for (BlockPos p : area()) clean[i++] = level.getBlockState(p);
	}

	private Iterable<BlockPos> area() {
		return BlockPos.betweenClosed(origin.offset(-REACH, low, -REACH), origin.offset(REACH, high, REACH));
	}

	/** Puts back every block and removes everything that is not a player. */
	public void restore() {
		for (Entity e : level.getEntities((Entity) null, new AABB(origin).inflate(RADIUS + 20, 60, RADIUS + 20), e -> !(e instanceof Player))) e.discard();
		if (clean == null) return;
		int i = 0;
		for (BlockPos p : area()) {
			BlockState before = clean[i++];
			if (level.getBlockState(p) != before) level.setBlock(p, before, FLAGS);
		}
	}
}
