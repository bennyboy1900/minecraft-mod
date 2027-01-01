package dev.kilabor.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.kilabor.play.Terrain;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Worlds that are copies of each other share their ground. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class NoiseBasedChunkGeneratorMixin {
	@WrapMethod(method = "buildTerrain(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/server/level/WorldGenRegion;Ljava/util/Set;)Ljava/util/concurrent/CompletableFuture;")
	private CompletableFuture<ChunkAccess> kilabor$share(ChunkAccess chunk, Blender blender, RandomState state, StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes, Operation<CompletableFuture<ChunkAccess>> original) {
		if (region == null) return original.call(chunk, blender, state, structures, region, biomes);
		return Terrain.of(region.getLevel(), chunk, () -> original.call(chunk, blender, state, structures, region, biomes));
	}
}
