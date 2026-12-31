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
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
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
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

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

	/** Counts what a rule would change in a chunk, without touching anything. */
	public static int count(LevelChunk chunk, Predicate<BlockState> rule, Map<Block, Integer> counts) {
		int[] sum = new int[1];
		for (LevelChunkSection section : chunk.getSections()) {
			if (section.hasOnlyAir() || !section.maybeHas(rule)) continue;
			section.getStates().count((state, n) -> {
				if (!rule.test(state)) return;
				counts.merge(state.getBlock(), n, Integer::sum);
				sum[0] += n;
			});
		}
		return sum[0];
	}

	/** Changes every block of a chunk that fits. What loses its hold goes too, but nothing starts to fall or flow. */
	public static void strip(ServerLevel level, LevelChunk chunk, Predicate<BlockState> rule, UnaryOperator<BlockState> becomes) {
		ChunkPos pos = chunk.getPos();
		LevelChunkSection[] sections = chunk.getSections();
		boolean changed = false;
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(rule)) continue;
			for (int k = 0; k < 4096; k++) {
				BlockState state = section.getBlockState(k & 15, k >> 8, k >> 4 & 15);
				if (!rule.test(state)) continue;
				swap(chunk, i, k, state, becomes.apply(state));
				changed = true;
			}
		}
		if (!changed) return;
		// Upwards for what stands on something, downwards for what hangs.
		loose(level, chunk, true);
		loose(level, chunk, false);
		LevelLightEngine light = level.getLightEngine();
		for (int i = 0; i < sections.length; i++) {
			SectionPos at = SectionPos.of(pos, chunk.getSectionYFromSectionIndex(i));
			level.getPoiManager().checkConsistencyWithBlocks(at, sections[i]);
			light.updateSectionStatus(at, sections[i].hasOnlyAir());
		}
		Heightmap.primeHeightmaps(chunk, HEIGHTMAPS);
		// What the sky reaches from straight above is filled in here, the light engine takes it from there to the sides.
		chunk.initializeLightSources();
		int[] open = new int[256];
		int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
		for (int k = 0; k < 256; k++) {
			open[k] = chunk.getSkyLightSources().getLowestSourceY(k & 15, k >> 4);
			lowest = Math.min(lowest, open[k]);
			highest = Math.max(highest, open[k]);
		}
		for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
			SectionPos at = SectionPos.of(pos, y);
			light.queueSectionData(LightLayer.BLOCK, at, new DataLayer(0));
			if (!level.dimensionType().hasSkyLight()) continue;
			int bottom = y << 4;
			DataLayer sky = new DataLayer(bottom >= highest ? 15 : 0);
			if (bottom < highest && bottom + 15 >= lowest) for (int k = 0; k < 256; k++) for (int j = Math.max(open[k], bottom) - bottom; j < 16; j++) sky.set(k & 15, j, k >> 4, 15);
			light.queueSectionData(LightLayer.SKY, at, sky);
		}
		chunk.markUnsaved();
		// First that has to be in place. In one go it would wipe out again what has spread.
		ThreadedLevelLightEngine engine = level.getChunkSource().getLightEngine();
		engine.waitForPendingTasks(pos.x(), pos.z()).thenRunAsync(() -> {
			engine.lightChunk(chunk, false);
			send(level, pos);
		}, level.getServer());
	}

	private static void swap(LevelChunk chunk, int section, int k, BlockState from, BlockState to) {
		chunk.getSections()[section].setBlockState(k & 15, k >> 8, k >> 4 & 15, to, false);
		if (from.hasBlockEntity() && !to.is(from.getBlock())) chunk.removeBlockEntity(at(chunk, section, k));
	}

	private static BlockPos at(LevelChunk chunk, int section, int k) {
		return new BlockPos(chunk.getPos().getMinBlockX() + (k & 15), SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(section)) + (k >> 8), chunk.getPos().getMinBlockZ() + (k >> 4 & 15));
	}

	private static void loose(ServerLevel level, LevelChunk chunk, boolean up) {
		LevelChunkSection[] sections = chunk.getSections();
		int cx = chunk.getPos().x(), cz = chunk.getPos().z();
		// To look over the edge must not load a chunk.
		boolean edge = level.getChunkSource().getChunkNow(cx - 1, cz) != null && level.getChunkSource().getChunkNow(cx + 1, cz) != null && level.getChunkSource().getChunkNow(cx, cz - 1) != null && level.getChunkSource().getChunkNow(cx, cz + 1) != null;
		for (int n = 0; n < sections.length; n++) {
			int i = up ? n : sections.length - 1 - n;
			if (sections[i].hasOnlyAir() || !sections[i].maybeHas(Chunks::needsHold)) continue;
			for (int m = 0; m < 4096; m++) {
				int k = up ? m : 4095 - m, x = k & 15, z = k >> 4 & 15;
				BlockState state = sections[i].getBlockState(x, k >> 8, z);
				if (!needsHold(state) || !edge && (x == 0 || x == 15 || z == 0 || z == 15) || state.canSurvive(level, at(chunk, i, k))) continue;
				swap(chunk, i, k, state, state.getFluidState().createLegacyBlock());
			}
		}
	}

	private static boolean needsHold(BlockState state) {
		return !state.isAir() && !state.canOcclude() && !(state.getBlock() instanceof LiquidBlock);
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
