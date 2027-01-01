package dev.kilabor.play;

import dev.kilabor.mc.KiLabor;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.IntStream;

/**
 * Looks for worlds where the way to the dragon is short. Nobody who runs against the clock plays the first world he gets
 * either. Where things are follows from the seed alone, so no piece of land has to be made for it.
 */
public final class Scout {
	/** How far things are from each other, in blocks, or -1 if there is none near enough. */
	public record Site(long seed, int village, int fortress, int warped, int stronghold, boolean sea) {
		/** About how many minutes of walking that makes. Only good for comparing one world with another. */
		public double minutes() {
			double village = this.village < 0 ? 4 : this.village / 200.0;
			double fortress = this.fortress < 0 ? 14 : this.fortress / 60.0;
			double warped = this.warped < 0 ? 12 : this.warped / 45.0;
			return village + fortress + warped + stronghold / 220.0 + (sea ? 4 : 0);
		}

		public String words() {
			return (village < 0 ? "" : "Dorf " + village + ", ") + (fortress < 0 ? "" : "Festung " + fortress + ", ") + "Stronghold " + stronghold + " Blöcke weit";
		}
	}

	private static final int VILLAGE = 450, FORTRESS = 420, WARPED = 320;

	private Scout() {
	}

	/** One of the worlds, as far as its maths goes. */
	private static final class Side {
		final ResourceKey<Level> kind;
		final ChunkGenerator maker;
		final LevelHeightAccessor high;
		final RandomState random;
		final ChunkGeneratorStructureState state;
		final SamplerContext context = SamplerContext.builder().enableCaches().build();
		final net.minecraft.world.level.biome.Climate.Sampler climate;
		final NoiseBiomeResolver biomes;

		Side(MinecraftServer server, long seed, ResourceKey<Level> kind) {
			this.kind = kind;
			LevelStem stem = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValueOrThrow(ResourceKey.create(Registries.LEVEL_STEM, kind.identifier()));
			maker = stem.generator();
			high = LevelHeightAccessor.create(stem.type().value().minY(), stem.type().value().height());
			random = RandomState.createForGenerator(server.registryAccess().lookupOrThrow(Registries.NOISE), seed, maker, high);
			state = maker.createState(server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET), random, seed);
			climate = random.createClimateSampler(context);
			biomes = maker.getBiomeSource().createResolver(climate);
		}

		Holder<net.minecraft.world.level.biome.Biome> biome(int x, int y, int z) {
			return biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2);
		}
	}

	/** What really gets built there, or null. */
	private static StructureStart start(MinecraftServer server, Side side, Holder<StructureSet> set, ChunkPos at) {
		if (!set.value().placement().isStructureChunk(side.state, at.x(), at.z())) return null;
		return set.value().tryGenerateStartInChunk(side.maker, server.registryAccess(), side.state, at, side.high, server.getStructureTemplateManager(), side.kind, side.climate);
	}

	/** Every place around there where one of them could be, the nearest first. */
	private static List<ChunkPos> places(long seed, Holder<StructureSet> set, int x, int z, int far) {
		List<ChunkPos> all = new ArrayList<>();
		if (!(set.value().placement() instanceof RandomSpreadStructurePlacement p)) return all;
		int step = p.spacing() * 16, wide = far / step + 1;
		for (int i = -wide; i <= wide; i++) for (int k = -wide; k <= wide; k++) {
			ChunkPos c = p.getPotentialStructureChunk(seed, (x >> 4) + i * p.spacing(), (z >> 4) + k * p.spacing());
			if (away(c, x, z) < far && !all.contains(c)) all.add(c);
		}
		all.sort(Comparator.comparingDouble(c -> away(c, x, z)));
		return all;
	}

	private static double away(ChunkPos c, int x, int z) {
		return Math.hypot(c.getMiddleBlockX() - x, c.getMiddleBlockZ() - z);
	}

	/** Where one of the three strongholds of the first ring is meant to be, in chunks from the middle of the world. */
	private record Ring(int x, int z, RandomSource random) {
	}

	private static List<Ring> rings(long seed, ConcentricRingsStructurePlacement p) {
		List<Ring> all = new ArrayList<>();
		RandomSource random = RandomSource.create();
		random.setSeed(seed);
		double a = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < p.spread(); i++) {
			double far = 4 * p.distance() + (random.nextDouble() - 0.5) * p.distance() * 2.5;
			all.add(new Ring((int) Math.round(Math.cos(a) * far), (int) Math.round(Math.sin(a) * far), random.fork()));
			a += Math.PI * 2 / p.spread();
		}
		return all;
	}

	/** A first look that takes no time at all: a fortress round the corner and a stronghold that is not at the end of the world. */
	private static boolean likely(long seed, StructureSet complexes, RandomSpreadStructurePlacement spread, ConcentricRingsStructurePlacement rings) {
		if (rings(seed, rings).stream().noneMatch(r -> Math.hypot(r.x, r.z) < 100)) return false;
		for (int i = -1; i < 1; i++) for (int k = -1; k < 1; k++) {
			ChunkPos c = spread.getPotentialStructureChunk(seed, i * spread.spacing(), k * spread.spacing());
			if (away(c, 0, 0) > 200) continue;
			int sum = 0;
			for (var e : complexes.structures()) sum += e.weight();
			WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0));
			random.setLargeFeatureSeed(seed, c.x(), c.z());
			int pick = random.nextInt(sum);
			for (var e : complexes.structures()) {
				pick -= e.weight();
				if (pick >= 0) continue;
				if (e.structure().is(BuiltinStructures.FORTRESS)) return true;
				break;
			}
		}
		return false;
	}

	/**
	 * @param most nobody needs to know more about a world that takes longer than that
	 * @param exact asks the game itself for the strongholds. It works out all of them, and that takes a while
	 */
	public static Site rate(MinecraftServer server, long seed, double most, boolean exact) {
		var sets = server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
		// The nether decides, and it takes the least time to look at.
		Side nether = new Side(server, seed, Level.NETHER);
		int fortress = -1, fx = 0, fz = 0;
		Holder<StructureSet> complexes = sets.getOrThrow(BuiltinStructureSets.NETHER_COMPLEXES);
		for (ChunkPos c : places(seed, complexes, 0, 0, FORTRESS)) {
			if (fortress >= 0 && away(c, 0, 0) > fortress + 100) break;
			StructureStart s = start(server, nether, complexes, c);
			if (s == null) continue;
			// Without a cage there are no rods.
			for (StructurePiece p : s.getPieces()) if (p instanceof NetherFortressPieces.MonsterThrone) {
				var mid = p.getBoundingBox().getCenter();
				int d = (int) Math.hypot(mid.getX(), mid.getZ());
				if (fortress >= 0 && d >= fortress) continue;
				fortress = d;
				fx = mid.getX();
				fz = mid.getZ();
			}
		}
		int warped = -1;
		if (fortress >= 0) for (int r = 0; r <= WARPED && warped < 0; r += 32) for (int i = 0, n = Math.max(1, r / 6); i < n; i++) {
			double a = Math.PI * 2 * i / n;
			if (!nether.biome(fx + (int) (Math.cos(a) * r), 60, fz + (int) (Math.sin(a) * r)).is(Biomes.WARPED_FOREST)) continue;
			warped = r;
			break;
		}
		Site half = new Site(seed, 0, fortress, warped, 1400, false);
		if (half.minutes() > most) return half;
		Side over = new Side(server, seed, Level.OVERWORLD);
		ChunkPos home = over.maker.getOrigin(over.random);
		int hx = home.getMiddleBlockX(), hz = home.getMiddleBlockZ(), village = -1;
		Holder<StructureSet> villages = sets.getOrThrow(BuiltinStructureSets.VILLAGES);
		for (ChunkPos c : places(seed, villages, hx, hz, VILLAGE)) {
			StructureStart s = start(server, over, villages, c);
			if (s == null) continue;
			village = (int) away(c, hx, hz);
			break;
		}
		half = new Site(seed, village, fortress, warped, 1400, false);
		if (half.minutes() > most) return half;
		int stronghold = 9999;
		boolean sea = false;
		if (sets.getOrThrow(BuiltinStructureSets.STRONGHOLDS).value().placement() instanceof ConcentricRingsStructurePlacement rings) for (Ring one : rings(seed, rings)) {
			int x = home.x() * 16 + one.x * 16 + 8, z = home.z() * 16 + one.z * 16 + 8;
			// They move a little to where there is land.
			var land = over.maker.getBiomeSource().findBiomeHorizontal(x, 0, z, 112, rings.preferredBiomes()::contains, one.random, over.random);
			if (land != null) {
				x = land.getFirst().getX();
				z = land.getFirst().getZ();
			}
			int d = (int) Math.hypot(x - hx, z - hz);
			if (d >= stronghold) continue;
			stronghold = d;
			sea = over.biome(x, 64, z).is(BiomeTags.IS_OCEAN);
		}
		if (exact && sets.getOrThrow(BuiltinStructureSets.STRONGHOLDS).value().placement() instanceof ConcentricRingsStructurePlacement rings) {
			ChunkPos c = over.state.getRingPositionsFor(rings).stream().min(Comparator.comparingDouble(x -> away(x, hx, hz))).orElse(home);
			stronghold = (int) away(c, hx, hz);
			sea = over.biome(c.getMiddleBlockX(), 64, c.getMiddleBlockZ()).is(BiomeTags.IS_OCEAN);
		}
		return new Site(seed, village, fortress, warped, stronghold, sea);
	}

	/** The best ones out of as many as it can look at in that time. */
	public static List<Site> search(MinecraftServer server, int n, int millis) {
		long end = System.nanoTime() + millis * 1_000_000L;
		var sets = server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
		StructureSet complexes = sets.getOrThrow(BuiltinStructureSets.NETHER_COMPLEXES).value();
		// A datapack may have turned all of it upside down. Then every world gets the long look.
		RandomSpreadStructurePlacement spread = complexes.placement() instanceof RandomSpreadStructurePlacement p ? p : null;
		ConcentricRingsStructurePlacement rings = sets.getOrThrow(BuiltinStructureSets.STRONGHOLDS).value().placement() instanceof ConcentricRingsStructurePlacement p ? p : null;
		ConcurrentLinkedQueue<Site> all = new ConcurrentLinkedQueue<>();
		java.util.concurrent.atomic.AtomicInteger seen = new java.util.concurrent.atomic.AtomicInteger();
		IntStream.range(0, Math.max(1, Runtime.getRuntime().availableProcessors() - 1)).parallel().forEach(i -> {
			Random random = new Random();
			while (System.nanoTime() < end || all.size() < n && System.nanoTime() < end + 10_000_000_000L) {
				double most = all.size() < n ? 1e9 : all.stream().mapToDouble(Site::minutes).sorted().skip(n - 1).findFirst().orElse(1e9);
				try {
					long seed = random.nextLong();
					for (int k = 0; k < 5000 && spread != null && rings != null && !likely(seed, complexes, spread, rings); k++) seed = random.nextLong();
					Site s = rate(server, seed, most, false);
					seen.incrementAndGet();
					if (s.minutes() < most) all.add(s);
				} catch (RuntimeException e) {
					KiLabor.LOGGER.warn("Eine Welt ließ sich nicht prüfen", e);
					return;
				}
			}
		});
		List<Site> best = all.stream().sorted(Comparator.comparingDouble(Site::minutes)).limit(n + 3).toList().parallelStream().map(s -> rate(server, s.seed(), 1e9, true)).sorted(Comparator.comparingDouble(Site::minutes)).limit(n).toList();
		KiLabor.LOGGER.info("{} Welten geprüft, genommen: {}", seen, best);
		return best;
	}
}
