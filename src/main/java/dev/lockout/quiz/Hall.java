package dev.lockout.quiz;

import dev.lockout.world.Chunks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Builds the studio once and then one set after the other in the hall behind it. Belongs to the server, not to a round. */
public final class Hall {
	private static final long BUSY = 30_000_000L, QUIET = 7_000_000L;
	private final ServerLevel level;
	private final Site studio;
	private Site site;
	private Stagecraft set;
	private boolean loaded;
	/** More sets next to the studio, only there while the trailer is running. */
	private final List<Site> side = new ArrayList<>();
	private final Set<ChunkPos> sideChunks = new HashSet<>();

	public Hall(ServerLevel level) {
		this.level = level;
		studio = new Site(level, Studio.ORIGIN, 5);
		site = new Site(level, Studio.HALL, 1);
	}

	private static List<ChunkPos> chunks(int x0, int z0, int x1, int z1) {
		List<ChunkPos> list = new ArrayList<>();
		for (int x = x0 >> 4; x <= x1 >> 4; x++) for (int z = z0 >> 4; z <= z1 >> 4; z++) list.add(new ChunkPos(x, z));
		return list;
	}

	/** Keeps everything loaded while a show runs, also when all players stand at one end. */
	public void open() {
		if (loaded) return;
		force(true);
		sweep();
		if (!Studio.standing(level) && studio.idle()) Studio.build(studio);
	}

	private void force(boolean on) {
		loaded = on;
		int r = Studio.HALL_REACH;
		for (ChunkPos pos : chunks(-41, Studio.HALL.getZ() - r - 1, 41, Studio.Z + 41)) level.setChunkForced(pos.x(), pos.z(), on);
	}

	public boolean standing() {
		return studio.idle() && Studio.standing(level);
	}

	public float progress() {
		return studio.progress();
	}

	/** Clears the hall and starts with something new. Whoever calls this knows that the gates are shut. */
	public void prepare(Stagecraft next) {
		if (set != null && next != null && set.key().equals(next.key())) return;
		set = next;
		sweepHall();
		site = new Site(level, Studio.HALL, next == null ? 1 : next.key().hashCode());
		int r = Studio.HALL_REACH;
		for (ChunkPos pos : chunks(-r, Studio.HALL.getZ() - r, r - 1, Studio.HALL.getZ() + r - 1)) site.step(() -> Chunks.erase(level, pos));
		if (next != null) next.build(site);
	}

	/** After a round that left traces the same set has to be built again. */
	public void used() {
		set = null;
	}

	public boolean ready(Stagecraft wanted) {
		return wanted == null || set != null && set.key().equals(wanted.key()) && site.idle();
	}

	public Site site() {
		return site;
	}

	String title() {
		return set == null ? "" : set.title();
	}

	void tick(boolean hurry) {
		if (!studio.idle()) studio.work(BUSY);
		else if (!site.idle()) site.work(hurry ? BUSY : QUIET);
		else for (Site s : side) if (!s.idle()) {
			s.work(hurry ? BUSY : QUIET);
			return;
		}
	}

	/** Builds a set of its own beside the studio, at this distance from its middle. Both have to be whole chunks. */
	void beside(int x, int z, Stagecraft set) {
		BlockPos origin = Studio.ORIGIN.offset(x, 0, z);
		int r = Studio.HALL_REACH;
		Site s = new Site(level, origin, set.key().hashCode());
		for (ChunkPos pos : chunks(origin.getX() - r, origin.getZ() - r, origin.getX() + r - 1, origin.getZ() + r - 1)) {
			if (sideChunks.add(pos)) level.setChunkForced(pos.x(), pos.z(), true);
			s.step(() -> Chunks.erase(level, pos));
		}
		set.build(s);
		side.add(s);
	}

	boolean sideReady() {
		return side.stream().allMatch(Site::idle);
	}

	/** Takes the sets beside the studio away again, bit by bit while something else is going on. */
	void strike() {
		if (sideChunks.isEmpty()) return;
		side.clear();
		Site s = new Site(level, Studio.ORIGIN, 1);
		for (ChunkPos pos : sideChunks) s.step(() -> {
			Chunks.erase(level, pos);
			level.setChunkForced(pos.x(), pos.z(), false);
		});
		sideChunks.clear();
		side.add(s);
	}

	public void sweepHall() {
		for (Entity entity : all()) if (Studio.hall(entity.position())) entity.discard();
	}

	void sweep() {
		for (Entity entity : all()) if (Studio.inside(entity.position())) entity.discard();
	}

	private List<Entity> all() {
		List<Entity> all = new ArrayList<>();
		level.getAllEntities().forEach(e -> {
			if (!(e instanceof ServerPlayer)) all.add(e);
		});
		return all;
	}

	/** The show is over. */
	public void close() {
		if (!loaded) return;
		sweep();
		prepare(null);
		site.finish();
		strike();
		side.forEach(Site::finish);
		side.clear();
		if (loaded) force(false);
	}

	public static Vec3 at(double x, double y, double z) {
		return new Vec3(0.5 + x, Studio.HALL.getY() + y, Studio.HALL.getZ() + 0.5 + z);
	}
}
