package dev.kilabor.play;

import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * All the lanes of a generation are copies of the same world. Making the ground is by far the most work in the whole
 * training, so it is only done once: whoever comes to the same place on another lane gets a copy.
 */
public final class Terrain {
	private record Key(long seed, ResourceKey<Level> kind, long chunk) {
	}

	/** @param flowing where water and lava start to run as soon as the world is ready */
	private record Ground(LevelChunkSection[] sections, ShortList[] flowing) {
	}

	private static final boolean ON = !Boolean.getBoolean("kilabor.alone");
	/** A piece of ground takes about 80 KB. No more than a tenth of what the game may use. */
	private static final int MOST = (int) Math.clamp(Runtime.getRuntime().maxMemory() / 10 / 80_000, 300, 6000);
	private static final Map<Key, CompletableFuture<Ground>> KNOWN = new ConcurrentHashMap<>();
	private static final ConcurrentLinkedQueue<Key> ORDER = new ConcurrentLinkedQueue<>();
	private static final AtomicInteger SIZE = new AtomicInteger();
	/** For the test log. */
	public static final AtomicInteger MADE = new AtomicInteger(), SHARED = new AtomicInteger();

	private Terrain() {
	}

	/** The ground of that piece, from somebody who was there before, or made by this one for everybody else. */
	public static CompletableFuture<ChunkAccess> of(Level level, ChunkAccess chunk, Supplier<CompletableFuture<ChunkAccess>> make) {
		Long seed = ON ? Lane.seed(level.dimension()) : null;
		if (seed == null) return make.get();
		Key key = new Key(seed, Lane.kind(level), chunk.getPos().pack());
		CompletableFuture<Ground> mine = new CompletableFuture<>(), before = KNOWN.putIfAbsent(key, mine);
		if (before == null) {
			MADE.incrementAndGet();
			ORDER.add(key);
			if (SIZE.incrementAndGet() > MOST) {
				Key old = ORDER.poll();
				if (old != null && KNOWN.remove(old) != null) SIZE.decrementAndGet();
			}
			return make.get().whenComplete((done, error) -> {
				if (error == null) mine.complete(new Ground(copy(done.getSections()), flowing(done)));
				else mine.completeExceptionally(error);
			});
		}
		return before.handleAsync((ground, error) -> {
			if (error != null || ground.sections.length != chunk.getSections().length) return null;
			SHARED.incrementAndGet();
			LevelChunkSection[] own = copy(ground.sections);
			System.arraycopy(own, 0, chunk.getSections(), 0, own.length);
			for (int i = 0; i < ground.flowing.length; i++) if (ground.flowing[i] != null) chunk.addPackedPostProcess(ground.flowing[i], i);
			return chunk;
		}, Util.backgroundExecutor()).thenCompose(done -> done == null ? make.get() : CompletableFuture.completedFuture(done));
	}

	private static LevelChunkSection[] copy(LevelChunkSection[] from) {
		LevelChunkSection[] to = new LevelChunkSection[from.length];
		// Not LevelChunkSection.copy(): other mods, Lithium for one, count along in fields of their own. Only the way a world is loaded from disk fills those too.
		for (int i = 0; i < to.length; i++) to[i] = new LevelChunkSection(from[i].getStates().copy(), from[i].getBiomes().copy());
		return to;
	}

	private static ShortList[] flowing(ChunkAccess chunk) {
		ShortList[] all = chunk.getPostProcessing().clone();
		for (int i = 0; i < all.length; i++) if (all[i] != null) all[i] = new ShortArrayList(all[i]);
		return all;
	}

	static void clear() {
		KNOWN.clear();
		ORDER.clear();
		SIZE.set(0);
	}

	/** Nobody starts in that world any more. */
	static void forget(long seed) {
		for (Iterator<Key> all = ORDER.iterator(); all.hasNext(); ) {
			Key k = all.next();
			if (k.seed != seed) continue;
			all.remove();
			if (KNOWN.remove(k) != null) SIZE.decrementAndGet();
		}
	}
}
