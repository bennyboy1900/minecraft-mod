package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * The world as one sees it from space: biomes and heights of everything around a place, straight from the noise, so that no
 * chunk has to be made for it. In the middle the points are five blocks apart and they get wider towards the edges.
 */
public final class OrbitMap {
	public static final int SIZE = 512;
	/** A point that is u away from the middle, 1 at the edge, is SCALE * sinh(STRETCH * u) blocks away. The shaders know the same numbers. */
	public static final double SCALE = 300, STRETCH = 4.6;
	/** Further away than this from its middle a map is too coarse. */
	static final double GOOD = 700;

	/** Who already has which map. */
	static final class Sheets {
		private record Sheet(ServerLevel level, int x, int z) {
		}

		private final Map<java.util.UUID, Sheet> sent = new HashMap<>();
		private final Run run;

		Sheets(Run run) {
			this.run = run;
		}

		/** Has to be there before the camera is so high up that one needs it. */
		void send(net.minecraft.server.level.ServerPlayer p) {
			send(p, p.blockPosition());
		}

		void send(net.minecraft.server.level.ServerPlayer p, net.minecraft.core.BlockPos at) {
			Sheet before = sent.get(p.getUUID());
			if (before != null && before.level == p.level() && Math.hypot(before.x - at.getX(), before.z - at.getZ()) < GOOD) return;
			sent.put(p.getUUID(), new Sheet(p.level(), at.getX(), at.getZ()));
			draw(p.level(), at.getX(), at.getZ()).thenAcceptAsync(tag -> {
				if (!p.hasDisconnected()) run.show(p, "rail_map", tag);
			}, run.match.server);
		}
	}

	private OrbitMap() {
	}

	/** @param i place on the map this way @param j the other way @return blocks from the middle this way */
	public static double place(int i, int j) {
		double u = (i + 0.5) / SIZE * 2 - 1, r = Math.hypot(u, (j + 0.5) / SIZE * 2 - 1);
		return u / r * SCALE * Math.sinh(STRETCH * r);
	}

	/** Away from the game thread. The tag has everything the client needs. */
	static CompletableFuture<CompoundTag> draw(ServerLevel level, int cx, int cz) {
		var source = level.getChunkSource().getGenerator().getBiomeSource();
		var random = level.getChunkSource().randomState();
		int sea = level.getChunkSource().getGenerator().getSeaLevel(), kind = level.dimension() == Level.NETHER ? 1 : level.dimension() == Level.END ? 2 : 0;
		return CompletableFuture.supplyAsync(() -> {
			long began = Util.getMillis();
			byte[] land = new byte[SIZE * SIZE * 2];
			Map<Biome, Integer> numbers = new HashMap<>();
			StringBuilder names = new StringBuilder();
			// A few at once, but never all of the machine.
			IntStream.range(0, 4).parallel().forEach(part -> {
				Climate.Sampler sampler = random.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
				var other = source.createResolver(sampler);
				for (int j = part; j < SIZE; j += 4) for (int i = 0; i < SIZE; i++) {
					int x = Mth.floor(cx + place(i, j)) >> 2, z = Mth.floor(cz + place(j, i)) >> 2;
					double high = sea + 4;
					net.minecraft.core.Holder<Biome> biome;
					if (source instanceof MultiNoiseBiomeSource noise) {
						Climate.TargetPoint at = sampler.sample(x, 16, z);
						if (kind == 0) high = 64 + Climate.unquantizeCoord(at.depth()) * 128;
						// On the surface, wherever that is
						biome = noise.getNoiseBiome(new Climate.TargetPoint(at.temperature(), at.humidity(), at.continentalness(), at.erosion(), 0, at.weirdness()));
					} else biome = other.getNoiseBiome(x, 16, z);
					int number;
					synchronized (numbers) {
						number = numbers.computeIfAbsent(biome.value(), b -> {
							names.append(names.isEmpty() ? "" : " ").append(biome.unwrapKey().map(k -> k.identifier().toString()).orElse("minecraft:plains"));
							return numbers.size();
						});
					}
					int o = j * SIZE + i;
					land[o] = (byte) number;
					land[SIZE * SIZE + o] = (byte) Math.clamp(Math.round(high / 2) + 128, 0, 255);
				}
			});
			// Neighbours are alike, so only the differences are sent.
			for (int o = land.length - 1; o > 0; o--) land[o] -= land[o - 1];
			CompoundTag tag = new CompoundTag();
			tag.putInt("x", cx);
			tag.putInt("z", cz);
			tag.putInt("kind", kind);
			tag.putString("biomes", names.toString());
			tag.putByteArray("land", squeeze(land));
			Lockout.LOGGER.debug("Map from space took {} ms", Util.getMillis() - began);
			return tag;
		}, Util.backgroundExecutor());
	}

	private static byte[] squeeze(byte[] data) {
		var out = new ByteArrayOutputStream(1 << 17);
		try (var zip = new DeflaterOutputStream(out, new Deflater(6))) {
			zip.write(data);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		return out.toByteArray();
	}
}
