package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Wherever somebody walks, another world grows: the ground, every tree, every plant and the water they pass, and the biome with its
 * sky and its fog. What players have built stays as it is.
 */
final class WorldWalker extends Run {
	enum World {
		NETHER(Biomes.CRIMSON_FOREST), END(Biomes.THE_END), SNOW(Biomes.SNOWY_TAIGA), MUSHROOM(Biomes.MUSHROOM_FIELDS);

		private final ResourceKey<Biome> biome;

		World(ResourceKey<Biome> biome) {
			this.biome = biome;
		}
	}

	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final int REACH = 6, UP = 34, DOWN = 7, MOBS = 6;
	private final World world;
	private final Map<UUID, Vec3> last = new HashMap<>();
	private final Set<Column> done = new HashSet<>();
	/** Columns that are part of the new world, for everything that grows or appears there. */
	private final List<Column> fresh = new ArrayList<>();
	private final Map<ServerLevel, Set<Long>> chunks = new HashMap<>();
	private final Map<UUID, Integer> mobs = new HashMap<>();

	private record Column(ServerLevel level, int x, int y, int z) {
		/** The same place on another floor is another place. */
		private Column floor() {
			return new Column(level, x, Math.floorDiv(y, 12), z);
		}
	}

	WorldWalker(World world) {
		this.world = world;
	}

	@Override
	protected void tick(ServerPlayer p) {
		Vec3 now = p.position(), before = last.getOrDefault(p.getUUID(), now);
		last.put(p.getUUID(), now);
		if (before.distanceToSqr(now) > 60 * 60) before = now;
		// At the very beginning it spreads out from the feet.
		double reach = Math.min(REACH, 1.5 + time * 0.12);
		int steps = Math.max(1, (int) Math.ceil(before.distanceTo(now) / 2));
		int budget = 90;
		for (int s = 1; s <= steps; s++) {
			Vec3 at = before.lerp(now, s / (double) steps);
			int r = (int) Math.ceil(reach);
			for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
				int x = (int) Math.floor(at.x) + dx, z = (int) Math.floor(at.z) + dz;
				// A frayed edge looks grown, a round one looks cut out.
				double edge = reach - 1.6 * noise(x, z, 3);
				if (dx * dx + dz * dz > edge * edge) continue;
				Column column = new Column(p.level(), x, (int) Math.floor(at.y), z);
				if (done.contains(column.floor()) || budget-- <= 0) continue;
				done.add(column.floor());
				turn(column);
			}
		}
		if (every(3) && before.distanceToSqr(now) > 0.001) {
			particles(p.level(), dust(), now.add(0, 0.2, 0), 8, 1.4, 0.03);
			if (every(9)) sound(p, sound(), 0.5F, 0.8F + random.nextFloat() * 0.3F);
		}
		if (every(24)) grow(p);
		if (time > 120 && every(30)) appear(p);
	}

	@Override
	protected void tick() {
		if (every(10)) biomes();
	}

	@Override
	protected void stop() {
		biomes();
	}

	private ParticleOptions dust() {
		return switch (world) {
			case NETHER -> ParticleTypes.CRIMSON_SPORE;
			case END -> ParticleTypes.REVERSE_PORTAL;
			case SNOW -> ParticleTypes.SNOWFLAKE;
			case MUSHROOM -> ParticleTypes.MYCELIUM;
		};
	}

	private SoundEvent sound() {
		return named(switch (world) {
			case NETHER -> "block.nylium.place";
			case END -> "block.chorus_flower.grow";
			case SNOW -> "block.powder_snow.place";
			case MUSHROOM -> "block.fungus.place";
		});
	}

	/** Smooth patches, always the same at the same place. 0 to 1 */
	private static double noise(int x, int z, double wide) {
		return 0.5 + 0.25 * Math.sin(x / wide + 1.7 * Math.sin(z / wide * 0.8)) + 0.25 * Math.cos(z / wide * 1.1 + 1.3 * Math.sin(x / wide * 0.7));
	}

	private static int dice(int x, int y, int z, int sides) {
		long h = x * 3129871L ^ z * 116129781L ^ y * 1294893L;
		h = h * h * 42317861L + h * 11L;
		return (int) Math.floorMod(h >> 16, sides);
	}

	// ------------------------------------------------------------------ the ground and everything on it

	private void turn(Column c) {
		if (!c.level.isLoaded(new BlockPos(c.x, c.y, c.z))) return;
		int top = Math.min(c.y + UP, Math.max(c.level.getHeight(Heightmap.Types.WORLD_SURFACE, c.x, c.z), c.y + 6));
		int surface = Integer.MIN_VALUE;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean open = true;
		for (int y = top; y >= Math.max(c.level.getMinY() + 5, c.y - DOWN); y--) {
			pos.set(c.x, y, c.z);
			BlockState old = c.level.getBlockState(pos);
			if (old.isAir()) {
				open = true;
				continue;
			}
			BlockState fresh = old.hasBlockEntity() || match.temp.contains(c.level, pos) ? old : other(c.level, pos, old, open);
			if (fresh != old) c.level.setBlock(pos, fresh, QUIET);
			boolean solid = !fresh.getCollisionShape(c.level, pos).isEmpty();
			if (open && solid && surface == Integer.MIN_VALUE && !fresh.is(BlockTags.LEAVES) && !fresh.is(BlockTags.LOGS) && !fresh.is(BlockTags.WART_BLOCKS)) surface = y;
			if (world == World.SNOW && open && solid) snow(c.level, pos.above(), fresh, surface == y);
			open = !solid && !fresh.is(BlockTags.LEAVES);
		}
		chunks.computeIfAbsent(c.level, l -> new HashSet<>()).add(net.minecraft.world.level.ChunkPos.pack(c.x >> 4, c.z >> 4));
		if (surface != Integer.MIN_VALUE) {
			fresh.add(new Column(c.level, c.x, surface + 1, c.z));
			if (fresh.size() > 600) fresh.removeFirst();
			if (dice(c.x, surface, c.z, 5) == 0) particles(c.level, dust(), new Vec3(c.x + 0.5, surface + 1.2, c.z + 0.5), 5, 0.4, 0.02);
		}
	}

	private static BlockState on(BlockState like, Block block) {
		BlockState state = block.defaultBlockState();
		return state.hasProperty(BlockStateProperties.AXIS) && like.hasProperty(BlockStateProperties.AXIS) ? state.setValue(BlockStateProperties.AXIS, like.getValue(BlockStateProperties.AXIS)) : state;
	}

	/** What this block is called in the other world. */
	private BlockState other(ServerLevel level, BlockPos pos, BlockState old, boolean open) {
		int x = pos.getX(), y = pos.getY(), z = pos.getZ();
		boolean water = old.is(Blocks.WATER), log = old.is(BlockTags.LOGS), leaves = old.is(BlockTags.LEAVES) || old.is(BlockTags.WART_BLOCKS) || old.is(Blocks.RED_MUSHROOM_BLOCK) || old.is(Blocks.BROWN_MUSHROOM_BLOCK);
		if (old.is(Blocks.MUSHROOM_STEM)) log = true;
		boolean ground = natural(old) || old.is(Blocks.FARMLAND) || old.is(Blocks.DIRT_PATH) || old.is(BlockTags.TERRACOTTA) || old.is(BlockTags.ICE) || old.is(Blocks.MAGMA_BLOCK) || old.is(Blocks.BASALT) || old.is(Blocks.BLACKSTONE);
		boolean plant = !ground && !log && !leaves && !water && old.getCollisionShape(level, pos).isEmpty() && old.getFluidState().is(net.minecraft.world.level.material.Fluids.EMPTY) && old.canBeReplaced()
				|| old.is(BlockTags.FLOWERS) || old.is(BlockTags.SAPLINGS) || old.is(Blocks.SNOW) || old.is(BlockTags.CORAL_PLANTS) || old.is(Blocks.SUGAR_CANE) || old.is(Blocks.CACTUS) || old.is(Blocks.SWEET_BERRY_BUSH) || old.is(Blocks.LEAF_LITTER)
				|| old.is(Blocks.RED_MUSHROOM) || old.is(Blocks.BROWN_MUSHROOM) || old.is(Blocks.CRIMSON_ROOTS) || old.is(Blocks.WARPED_ROOTS) || old.is(Blocks.CRIMSON_FUNGUS) || old.is(Blocks.WARPED_FUNGUS);
		boolean stone = old.is(BlockTags.BASE_STONE_OVERWORLD) || old.is(BlockTags.BASE_STONE_NETHER) || old.is(Blocks.SANDSTONE);
		boolean deepWater = water && level.getFluidState(pos.above()).is(net.minecraft.tags.FluidTags.WATER);
		int roll = dice(x, y, z, 100);
		return switch (world) {
			case NETHER -> {
				boolean warped = noise(x, z, 11) > 0.62;
				if (log) yield on(old, warped ? Blocks.WARPED_STEM : Blocks.CRIMSON_STEM);
				if (leaves) yield (roll < 5 ? Blocks.SHROOMLIGHT : warped ? Blocks.WARPED_WART_BLOCK : Blocks.NETHER_WART_BLOCK).defaultBlockState();
				if (plant) yield (roll < 30 ? warped ? Blocks.WARPED_ROOTS : Blocks.CRIMSON_ROOTS : roll < 38 ? warped ? Blocks.WARPED_FUNGUS : Blocks.CRIMSON_FUNGUS : Blocks.AIR).defaultBlockState();
				if (water) yield deepWater ? Blocks.BASALT.defaultBlockState() : (noise(x, z, 2) > 0.6 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState();
				if (old.is(Blocks.COAL_ORE) || old.is(Blocks.DEEPSLATE_COAL_ORE) || old.is(BlockTags.IRON_ORES) || old.is(BlockTags.COPPER_ORES)) yield Blocks.NETHER_QUARTZ_ORE.defaultBlockState();
				if (old.is(BlockTags.GOLD_ORES)) yield Blocks.NETHER_GOLD_ORE.defaultBlockState();
				if (old.is(BlockTags.SAND)) yield (noise(x, z, 4) > 0.5 ? Blocks.SOUL_SAND : Blocks.SOUL_SOIL).defaultBlockState();
				if (!ground) yield old;
				if (open && !stone) yield (noise(x + 40, z, 5) > 0.8 ? Blocks.NETHERRACK : warped ? Blocks.WARPED_NYLIUM : Blocks.CRIMSON_NYLIUM).defaultBlockState();
				yield (stone && noise(x, z + y * 2, 4) > 0.72 ? Blocks.BLACKSTONE : Blocks.NETHERRACK).defaultBlockState();
			}
			case END -> {
				if (log) yield chorus(level, pos);
				if (leaves) yield near(level, pos) ? chorus(level, pos) : roll < 22 ? Blocks.CHORUS_FLOWER.defaultBlockState() : Blocks.AIR.defaultBlockState();
				if (plant) yield Blocks.AIR.defaultBlockState();
				if (water) yield (roll < 6 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN).defaultBlockState();
				yield ground ? Blocks.END_STONE.defaultBlockState() : old;
			}
			case SNOW -> {
				if (log) yield old.is(Blocks.MUSHROOM_STEM) ? old : on(old, Blocks.SPRUCE_LOG);
				if (leaves) yield old.is(BlockTags.LEAVES) ? Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(BlockStateProperties.DISTANCE, old.hasProperty(BlockStateProperties.DISTANCE) ? old.getValue(BlockStateProperties.DISTANCE) : 1)
						.setValue(BlockStateProperties.PERSISTENT, old.hasProperty(BlockStateProperties.PERSISTENT) && old.getValue(BlockStateProperties.PERSISTENT)) : old;
				if (plant) yield old.is(Blocks.SNOW) ? old : Blocks.AIR.defaultBlockState();
				if (water) yield deepWater ? old : (noise(x, z, 3) > 0.7 ? Blocks.PACKED_ICE : Blocks.ICE).defaultBlockState();
				if (old.is(Blocks.LAVA)) yield Blocks.OBSIDIAN.defaultBlockState();
				if (!ground) yield old;
				if (!open || old.is(BlockTags.ICE)) yield old;
				if (old.hasProperty(BlockStateProperties.SNOWY)) yield old.setValue(BlockStateProperties.SNOWY, true);
				yield (noise(x, z, 4) > 0.75 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState();
			}
			case MUSHROOM -> {
				boolean brown = noise(x, z, 9) > 0.6;
				if (log) yield Blocks.MUSHROOM_STEM.defaultBlockState();
				if (leaves) yield (brown ? Blocks.BROWN_MUSHROOM_BLOCK : Blocks.RED_MUSHROOM_BLOCK).defaultBlockState();
				if (plant) yield (roll < 16 ? Blocks.RED_MUSHROOM : roll < 34 ? Blocks.BROWN_MUSHROOM : Blocks.AIR).defaultBlockState();
				if (!ground || stone) yield old;
				yield (open ? Blocks.MYCELIUM : Blocks.DIRT).defaultBlockState();
			}
		};
	}

	/** Leaves right next to a trunk become the branches of the plant. */
	private static boolean near(ServerLevel level, BlockPos pos) {
		for (Direction d : Direction.values()) {
			BlockState s = level.getBlockState(pos.relative(d));
			if (s.is(BlockTags.LOGS) || d == Direction.DOWN && s.is(Blocks.CHORUS_PLANT)) return true;
		}
		return false;
	}

	private static BlockState chorus(ServerLevel level, BlockPos pos) {
		BlockState state = Blocks.CHORUS_PLANT.defaultBlockState();
		for (Direction d : Direction.values()) {
			BlockState s = level.getBlockState(pos.relative(d));
			boolean holds = s.is(BlockTags.LOGS) || s.is(Blocks.CHORUS_PLANT) || s.is(Blocks.CHORUS_FLOWER) || d == Direction.DOWN && !s.isAir() && !s.is(BlockTags.LEAVES);
			state = state.setValue(ChorusPlantBlock.PROPERTY_BY_DIRECTION.get(d), holds);
		}
		return state;
	}

	private void snow(ServerLevel level, BlockPos pos, BlockState below, boolean ground) {
		if (!level.getBlockState(pos).isAir() || below.is(BlockTags.ICE) || !Blocks.SNOW.defaultBlockState().canSurvive(level, pos)) return;
		int layers = ground ? 1 + (int) (3 * Math.max(0, noise(pos.getX(), pos.getZ(), 2.5) - 0.35) * 1.6) : 1;
		level.setBlock(pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, Math.clamp(layers, 1, 4)), QUIET);
	}

	// ------------------------------------------------------------------ what lives there

	private void biomes() {
		chunks.forEach((level, set) -> {
			if (set.isEmpty()) return;
			Holder<Biome> to = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(world.biome);
			List<ChunkAccess> changed = new ArrayList<>();
			for (long key : set) {
				ChunkAccess chunk = level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(key), net.minecraft.world.level.ChunkPos.getZ(key));
				if (chunk == null) continue;
				boolean[] any = {false};
				chunk.fillBiomes((x, y, z) -> {
					Holder<Biome> old = chunk.getBiome(x, y, z);
					if (old.is(world.biome) || !walked(level, x, y, z)) return old;
					any[0] = true;
					return to;
				});
				if (!any[0]) continue;
				chunk.markUnsaved();
				changed.add(chunk);
			}
			if (!changed.isEmpty()) level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
			set.clear();
		});
	}

	private boolean walked(ServerLevel level, int x, int y, int z) {
		int floor = Math.floorDiv(y, 12);
		// Up to the clouds and a little way down.
		for (int f = floor + 1; f >= floor - 6; f--) for (int d = 0; d < 4; d += 3) if (done.contains(new Column(level, x + d, f, z + d)) || done.contains(new Column(level, x + d, f, z + 3 - d))) return true;
		return false;
	}

	private Column place(ServerPlayer p, double min, double max) {
		for (int i = 0; i < 30 && !fresh.isEmpty(); i++) {
			Column c = fresh.get(random.nextInt(fresh.size()));
			double far = p.position().distanceTo(new Vec3(c.x + 0.5, c.y, c.z + 0.5));
			if (c.level == p.level() && far >= min && far <= max && standable(c.level, new BlockPos(c.x, c.y, c.z))) return c;
		}
		return null;
	}

	/** Even on an empty meadow there is something to see. */
	private void grow(ServerPlayer p) {
		Column c = place(p, 4.5, 14);
		if (c == null) return;
		BlockPos pos = new BlockPos(c.x, c.y, c.z);
		for (int i = 0; i < 9; i++) if (!c.level.getBlockState(pos.above(i)).canBeReplaced()) return;
		boolean warped = noise(c.x, c.z, 11) > 0.62;
		ResourceKey<Feature> what = switch (world) {
			case NETHER -> warped ? TreeFeatures.WARPED_FUNGUS_PLANTED : TreeFeatures.CRIMSON_FUNGUS_PLANTED;
			case END -> null;
			case SNOW -> random.nextInt(3) == 0 ? MiscOverworldFeatures.ICE_SPIKE : null;
			case MUSHROOM -> random.nextBoolean() ? TreeFeatures.HUGE_RED_MUSHROOM : TreeFeatures.HUGE_BROWN_MUSHROOM;
		};
		BlockState foot = c.level.getBlockState(pos.below());
		if (world == World.END) {
			if (!foot.is(Blocks.END_STONE)) return;
			net.minecraft.world.level.block.ChorusFlowerBlock.generatePlant(c.level, pos, random, 6);
		} else if (what != null) {
			if (!natural(foot) && !foot.is(Blocks.MYCELIUM)) return;
			c.level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
			if (world == World.NETHER) c.level.setBlock(pos.below(), (warped ? Blocks.WARPED_NYLIUM : Blocks.CRIMSON_NYLIUM).defaultBlockState(), QUIET);
			if (world == World.SNOW) c.level.setBlock(pos.below(), Blocks.SNOW_BLOCK.defaultBlockState(), QUIET);
			c.level.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(what).value().place(c.level, c.level.getChunkSource().getGenerator(), random, pos);
		} else return;
		sound(c.level, Vec3.atCenterOf(pos), sound(), 1.4F, 0.6F);
		particles(c.level, dust(), Vec3.atCenterOf(pos).add(0, 2, 0), 40, 1, 0.05);
	}

	private void appear(ServerPlayer p) {
		if (mobs.merge(p.getUUID(), 1, Integer::sum) > (world == World.END ? 4 : MOBS)) return;
		Column c = place(p, 7, 22);
		if (c == null) {
			mobs.merge(p.getUUID(), -1, Integer::sum);
			return;
		}
		EntityType<? extends Mob> type = switch (world) {
			case NETHER -> choose(List.of(EntityTypes.HOGLIN, EntityTypes.PIGLIN, EntityTypes.ZOMBIFIED_PIGLIN, EntityTypes.MAGMA_CUBE, EntityTypes.BLAZE, EntityTypes.PIGLIN));
			case END -> EntityTypes.ENDERMAN;
			case SNOW -> random.nextInt(3) == 0 ? EntityTypes.SNOW_GOLEM : EntityTypes.FOX;
			case MUSHROOM -> EntityTypes.MOOSHROOM;
		};
		biomes();
		Vec3 at = new Vec3(c.x + 0.5, c.y, c.z + 0.5);
		Entity mob = release(type, c.level, at, m -> {
			// They would rot in the overworld.
			if (m instanceof Hoglin h) h.setImmuneToZombification(true);
			if (m instanceof AbstractPiglin h) h.setImmuneToZombification(true);
			m.setPersistenceRequired();
		});
		if (mob == null) return;
		particles(c.level, dust(), at.add(0, 1, 0), 40, 0.5, 0.05);
		sound(mob, SoundEvents.CHORUS_FRUIT_TELEPORT, 0.8F, 0.7F);
	}
}
