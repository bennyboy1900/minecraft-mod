package dev.lockout.world;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Whole chunks at once. Block by block this would take the server seconds, so the sections themselves change hands. */
public final class Chunks {
	private static final Set<Heightmap.Types> HEIGHTMAPS = EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE);

	/** Everything that belongs to a chunk and can be put somewhere else. */
	private record Content(ChunkPos from, LevelChunkSection[] sections, Map<BlockPos, CompoundTag> blockEntities, List<DataLayer> sky, List<DataLayer> block, List<Entity> entities) {
	}

	private Chunks() {
	}

	/** The way to the dragon has to stay open: no frame moves, and the room around it stays in one piece. */
	public static boolean precious(LevelChunk chunk) {
		for (LevelChunkSection section : chunk.getSections()) {
			if (section.maybeHas(s -> s.is(Blocks.END_PORTAL_FRAME) || s.is(Blocks.END_PORTAL))) return true;
		}
		return chunk.getLevel() instanceof ServerLevel level && portalRoom(level, chunk.getPos());
	}

	private static boolean portalRoom(ServerLevel level, ChunkPos pos) {
		for (StructureStart start : level.structureManager().startsForStructure(pos.x(), pos.z(), s -> s instanceof StrongholdStructure)) {
			for (StructurePiece piece : start.getPieces()) {
				if (piece instanceof StrongholdPieces.PortalRoom && piece.getBoundingBox().intersects(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ())) return true;
			}
		}
		return false;
	}

	/** Puts the content of from.get(i) into to.get(i). Both lists hold the same chunks. */
	public static void move(ServerLevel level, List<ChunkPos> from, List<ChunkPos> to) {
		List<Content> contents = from.stream().map(c -> take(level, c)).toList();
		for (int i = 0; i < to.size(); i++) put(level, to.get(i), contents.get(i));
		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) keepBed(level, player, from, to);
		for (ChunkPos pos : to) send(level, pos);
	}

	/** Whoever sleeps in a bed or at an anchor that went along still wakes up there. A forced position is no bed and stays. */
	private static void keepBed(ServerLevel level, ServerPlayer player, List<ChunkPos> from, List<ChunkPos> to) {
		ServerPlayer.RespawnConfig config = player.getRespawnConfig();
		if (config == null || config.forced() || config.respawnData().dimension() != level.dimension()) return;
		BlockPos bed = config.respawnData().pos();
		int i = from.indexOf(ChunkPos.containing(bed));
		if (i < 0) return;
		BlockPos now = bed.offset((to.get(i).x() - from.get(i).x()) * 16, 0, (to.get(i).z() - from.get(i).z()) * 16);
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), now, config.respawnData().yaw(), config.respawnData().pitch()), false), false);
	}

	/** Leaves nothing, not even bedrock. */
	public static void erase(ServerLevel level, ChunkPos pos) {
		LevelChunk chunk = level.getChunk(pos.x(), pos.z());
		chunk.clearAllBlockEntities();
		LevelChunkSection[] sections = chunk.getSections();
		LevelLightEngine light = level.getLightEngine();
		for (int i = 0; i < sections.length; i++) {
			sections[i] = new LevelChunkSection(level.palettedContainerFactory().createForBlockStates(), sections[i].getBiomes());
			sections[i].recalcBlockCounts();
			SectionPos at = SectionPos.of(pos, chunk.getSectionYFromSectionIndex(i));
			level.getPoiManager().checkConsistencyWithBlocks(at, sections[i]);
			light.updateSectionStatus(at, true);
		}
		for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
			SectionPos at = SectionPos.of(pos, y);
			if (level.dimensionType().hasSkyLight()) light.queueSectionData(LightLayer.SKY, at, new DataLayer(15));
			light.queueSectionData(LightLayer.BLOCK, at, new DataLayer(0));
		}
		Heightmap.primeHeightmaps(chunk, HEIGHTMAPS);
		chunk.markUnsaved();
		send(level, pos);
	}

	/** Sky, fog, light and floating particles of a place come from its biome. */
	public static void biome(LevelChunk chunk, String name) {
		Holder<Biome> holder = chunk.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(ResourceKey.create(Registries.BIOME, Lockout.id(name)));
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			int y = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
			sections[i].fillBiome((x, by, z) -> holder, chunk.getPos().getMinBlockX(), y, chunk.getPos().getMinBlockZ());
		}
		chunk.markUnsaved();
	}

	/** Another biome below a height than above it. */
	public static void biome(LevelChunk chunk, String below, String above, int border) {
		var biomes = chunk.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
		Holder<Biome> low = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, Lockout.id(below))), high = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, Lockout.id(above)));
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
			sections[i].fillBiome((x, y, z) -> y * 4 < border ? low : high, chunk.getPos().getMinBlockX() >> 2, bottom >> 2, chunk.getPos().getMinBlockZ() >> 2);
		}
		chunk.markUnsaved();
	}

	/** What stands in one chunk from the bottom of the world up, with what is inside of the chests. */
	public record Column(BlockState[][] layers, Map<BlockPos, CompoundTag> inside) {
	}

	/** Reads a chunk, layer by layer. */
	public static Column read(ServerLevel level, ChunkPos pos) {
		LevelChunk chunk = level.getChunk(pos.x(), pos.z());
		LevelChunkSection[] sections = chunk.getSections();
		BlockState[][] layers = new BlockState[sections.length * 16][256];
		for (int y = 0; y < layers.length; y++) for (int i = 0; i < 256; i++) layers[y][i] = sections[y >> 4].getBlockState(i & 15, y & 15, i >> 4);
		Map<BlockPos, CompoundTag> inside = new HashMap<>();
		chunk.getBlockEntities().forEach((at, entity) -> inside.put(at.immutable(), entity.saveWithFullMetadata(level.registryAccess())));
		return new Column(layers, inside);
	}

	/** Writes a whole chunk at once. Open sky lies on top of it, inside it is dark but for what shines by itself. */
	public static void write(ServerLevel level, ChunkPos pos, Column column) {
		LevelChunk chunk = level.getChunk(pos.x(), pos.z());
		chunk.clearAllBlockEntities();
		LevelChunkSection[] sections = chunk.getSections();
		LevelLightEngine light = level.getLightEngine();
		int[] top = new int[256];
		List<BlockPos> shining = new ArrayList<>();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = new LevelChunkSection(level.palettedContainerFactory().createForBlockStates(), sections[i].getBiomes());
			for (int y = 0; y < 16; y++) for (int k = 0; k < 256; k++) {
				BlockState state = column.layers[i * 16 + y][k];
				if (state.isAir()) continue;
				section.setBlockState(k & 15, y, k >> 4, state, false);
				top[k] = i * 16 + y + 1;
				if (state.getLightEmission() > 0) shining.add(new BlockPos(pos.getMinBlockX() + (k & 15), level.getMinY() + i * 16 + y, pos.getMinBlockZ() + (k >> 4)));
			}
			section.recalcBlockCounts();
			sections[i] = section;
			SectionPos at = SectionPos.of(pos, chunk.getSectionYFromSectionIndex(i));
			level.getPoiManager().checkConsistencyWithBlocks(at, section);
			light.updateSectionStatus(at, section.hasOnlyAir());
		}
		for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
			SectionPos at = SectionPos.of(pos, y);
			int from = (y << 4) - level.getMinY();
			DataLayer sky = new DataLayer();
			for (int k = 0; k < 256; k++) for (int j = 0; j < 16; j++) if (from + j >= top[k]) sky.set(k & 15, j, k >> 4, 15);
			if (level.dimensionType().hasSkyLight()) light.queueSectionData(LightLayer.SKY, at, sky);
			light.queueSectionData(LightLayer.BLOCK, at, new DataLayer(0));
		}
		Heightmap.primeHeightmaps(chunk, HEIGHTMAPS);
		column.inside.forEach((at, tag) -> {
			BlockEntity entity = BlockEntity.loadStatic(at, chunk.getBlockState(at), tag, level.registryAccess());
			if (entity != null) chunk.addAndRegisterBlockEntity(entity);
		});
		shining.forEach(light::checkBlock);
		chunk.markUnsaved();
		send(level, pos);
	}

	private static Content take(ServerLevel level, ChunkPos pos) {
		LevelChunk chunk = level.getChunk(pos.x(), pos.z());
		Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();
		chunk.getBlockEntities().forEach((at, entity) -> blockEntities.put(at.immutable(), entity.saveWithFullMetadata(level.registryAccess())));
		LevelLightEngine light = level.getLightEngine();
		List<DataLayer> sky = new ArrayList<>();
		List<DataLayer> block = new ArrayList<>();
		for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
			sky.add(copy(light.getLayerListener(LightLayer.SKY).getDataLayerData(SectionPos.of(pos, y))));
			block.add(copy(light.getLayerListener(LightLayer.BLOCK).getDataLayerData(SectionPos.of(pos, y))));
		}
		AABB column = new AABB(pos.getMinBlockX(), level.getMinY() - 64, pos.getMinBlockZ(), pos.getMinBlockX() + 16, level.getMaxY() + 128, pos.getMinBlockZ() + 16);
		List<Entity> entities = level.getEntities((Entity) null, column, e -> column.contains(e.position()) && !e.isPassenger());
		chunk.clearAllBlockEntities();
		return new Content(pos, chunk.getSections().clone(), blockEntities, sky, block, entities);
	}

	private static DataLayer copy(DataLayer layer) {
		return layer == null ? null : layer.copy();
	}

	private static void put(ServerLevel level, ChunkPos pos, Content content) {
		LevelChunk chunk = level.getChunk(pos.x(), pos.z());
		int dx = (pos.x() - content.from.x()) * 16;
		int dz = (pos.z() - content.from.z()) * 16;
		LevelLightEngine light = level.getLightEngine();
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			sections[i] = content.sections[i];
			SectionPos at = SectionPos.of(pos, chunk.getSectionYFromSectionIndex(i));
			level.getPoiManager().checkConsistencyWithBlocks(at, sections[i]);
			light.updateSectionStatus(at, sections[i].hasOnlyAir());
		}
		for (int i = 0; i < content.sky.size(); i++) {
			SectionPos at = SectionPos.of(pos, light.getMinLightSection() + i);
			if (content.sky.get(i) != null) light.queueSectionData(LightLayer.SKY, at, content.sky.get(i));
			if (content.block.get(i) != null) light.queueSectionData(LightLayer.BLOCK, at, content.block.get(i));
		}
		Heightmap.primeHeightmaps(chunk, HEIGHTMAPS);
		content.blockEntities.forEach((old, tag) -> {
			BlockPos at = old.offset(dx, 0, dz);
			BlockEntity entity = BlockEntity.loadStatic(at, chunk.getBlockState(at), tag, level.registryAccess());
			if (entity != null) chunk.addAndRegisterBlockEntity(entity);
		});
		for (Entity entity : content.entities) {
			if (entity.isRemoved()) continue;
			Vec3 to = entity.position().add(dx, 0, dz);
			if (entity instanceof ServerPlayer player) player.teleportTo(level, to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot(), true);
			else entity.teleportTo(to.x, to.y, to.z);
		}
		chunk.markUnsaved();
	}

	/** The light engine works on its own thread, so the picture goes out when it is done. */
	private static void send(ServerLevel level, ChunkPos pos) {
		level.getChunkSource().getLightEngine().waitForPendingTasks(pos.x(), pos.z()).thenRunAsync(() -> {
			LevelChunk chunk = level.getChunk(pos.x(), pos.z());
			var packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
			level.getChunkSource().chunkMap.getPlayers(pos, false).forEach(p -> p.connection.send(packet));
		}, level.getServer());
	}
}
