package dev.lockout.events;

import dev.lockout.world.Chunks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The ground under the feet is not what it was. */
public final class GroundEvents {
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private GroundEvents() {
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("world");
		g.add("chunk_flip", "grass_block", "mixed", 4, 12, 1, "ground", s -> s.outside() && s.grounded() && ChunkEvents.possible(s), Flip::new);
		g.add("chunk_fly", "feather", "good", 4, 30, 1.1, "ground body", s -> s.outside() && s.grounded() && ChunkEvents.possible(s), Fly::new);
		g.add("replace_ground", "bricks", "mixed", 3, 60, 1, "ground", Scene::grounded, Replace::new);
		g.add("rift", "deepslate_diamond_ore", "bad", 4, 24, 1.1, "ground", s -> s.outside() && s.grounded() && ChunkEvents.possible(s), Rift::new);
		g.add("block_virus", "purple_concrete", "mixed", 3, 75, 1.1, "ground", s -> s.grounded(), Virus::new);
		return g.list;
	}

	/** An ore that fits to the stone it sits in, better ones further down. */
	private static BlockState ore(ServerLevel level, BlockPos pos, BlockState stone, net.minecraft.util.RandomSource random) {
		if (stone.is(Blocks.NETHERRACK)) return (random.nextInt(9) == 0 ? Blocks.ANCIENT_DEBRIS : random.nextBoolean() ? Blocks.NETHER_GOLD_ORE : Blocks.NETHER_QUARTZ_ORE).defaultBlockState();
		boolean deep = stone.is(Blocks.DEEPSLATE);
		if (!deep && !stone.is(BlockTags.BASE_STONE_OVERWORLD)) return null;
		int n = random.nextInt(100);
		String kind = n < 28 ? "coal" : n < 56 ? "iron" : n < 68 ? "copper" : n < 79 ? "gold" : n < 88 ? "redstone" : n < 94 ? "lapis" : "diamond";
		return Run.state((deep ? "deepslate_" : "") + kind + "_ore");
	}

	private static CompoundTag chunk(ChunkPos pos) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("x", pos.x());
		tag.putInt("z", pos.z());
		return tag;
	}

	/** Ground level of a chunk: the middle of all heights, trees do not count. */
	private static int height(ServerLevel level, ChunkPos pos) {
		List<Integer> all = new ArrayList<>();
		for (int x = 0; x < 16; x += 3) for (int z = 0; z < 16; z += 3) all.add(ground(level, pos.getMinBlockX() + x, pos.getMinBlockZ() + z));
		all.sort(null);
		return all.get(all.size() / 2);
	}

	/** The highest block that belongs to the ground. */
	private static int ground(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, Run.surface(level, x, z), z);
		while (pos.getY() > level.getMinY() + 1) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.getCollisionShape(level, pos).isEmpty()) break;
			pos.move(Direction.DOWN);
		}
		return pos.getY();
	}

	/** Events that need whole chunks: red walls show them before it begins. */
	private abstract static class Whole extends Run {
		final Map<ChunkPos, ServerLevel> chosen = new LinkedHashMap<>();

		@Override
		protected void warn(int left) {
			if (chosen.isEmpty()) {
				ListTag list = new ListTag();
				each(p -> {
					if (!Chunks.precious(p.level().getChunk(p.chunkPosition().x(), p.chunkPosition().z())) && chosen.putIfAbsent(p.chunkPosition(), p.level()) == null) list.add(chunk(p.chunkPosition()));
				});
				data.put("chunks", list);
				match.markDirty();
			}
			if (left % 6 == 0) {
				each(p -> sound(p, named("block.gravel.break"), 1.4F, 0.5F));
				CompoundTag tag = new CompoundTag();
				tag.putFloat("hard", 0.25F + (80 - Math.min(80, left)) / 160F);
				each(p -> {
					tag.putDouble("x", p.getX());
					tag.putDouble("y", p.getY());
					tag.putDouble("z", p.getZ());
					show(p, "quake", tag.copy());
				});
			}
		}

		static boolean on(Entity e, ChunkPos pos) {
			return e.getBlockX() >> 4 == pos.x() && e.getBlockZ() >> 4 == pos.z();
		}
	}

	// ------------------------------------------------------------------ upside down

	/** The chunk jumps out of the ground, turns over in the air and falls back in, with the grass at the very bottom. */
	static final class Flip extends Whole {
		/** Layers at both ends that the picture in the air shows. */
		public static final int SHOWN = 12, UP = 20, TURN = 34, DOWN = 12;
		private final Map<ChunkPos, Chunks.Column> before = new HashMap<>();
		private final Map<ChunkPos, Integer> tops = new HashMap<>();

		@Override
		protected void start() {
			chosen.forEach((pos, level) -> {
				int top = height(level, pos);
				tops.put(pos, top);
				before.put(pos, Chunks.read(level, pos));
				CompoundTag tag = chunk(pos);
				tag.putString("kind", "flip");
				tag.putInt("top", top);
				tag.putInt("bottom", level.getMinY());
				showAll("slab", tag);
				// Nobody stands on it when it turns.
				Vec3 middle = new Vec3(pos.getMinBlockX() + 8, 0, pos.getMinBlockZ() + 8);
				for (Entity e : level.getEntities((Entity) null, new AABB(pos.getMinBlockX(), top - 8, pos.getMinBlockZ(), pos.getMinBlockX() + 16, top + 40, pos.getMinBlockZ() + 16), e -> !e.isSpectator())) {
					Vec3 out = e.position().subtract(middle).multiply(1, 0, 1);
					double far = out.length();
					out = far < 0.5 ? e.getLookAngle().multiply(1, 0, 1).normalize() : out.normalize();
					// Just far enough to land next to the hole.
					Vec3 motion = out.scale(0.42 + (16 - Math.min(12, far)) * 0.075).add(0, 1.05, 0);
					if (e instanceof ServerPlayer p) {
						launch(p, motion);
						featherLanding(p, 200);
					} else if (e instanceof LivingEntity) push(e, motion);
				}
				farParticles(level, ParticleTypes.EXPLOSION_EMITTER, middle.add(0, top, 0), 3, 5, 0);
				sound(level, middle.add(0, top, 0), SoundEvents.GENERIC_EXPLODE.value(), 4, 0.5F);
				sound(level, middle.add(0, top, 0), SoundEvents.MACE_SMASH_GROUND_HEAVY, 4, 0.5F);
			});
			data.remove("chunks");
			match.markDirty();
		}

		@Override
		protected void tick() {
			if (time == 3) chosen.forEach((pos, level) -> {
				// What flies through the air is missing in the ground for now.
				int top = tops.get(pos);
				for (int y = top + 34; y > top - SHOWN; y--) for (int i = 0; i < 256; i++) {
					BlockPos at = new BlockPos(pos.getMinBlockX() + (i & 15), y, pos.getMinBlockZ() + (i >> 4));
					if (!level.isInWorldBounds(at) || level.getBlockState(at).isAir()) continue;
					level.removeBlockEntity(at);
					level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET);
				}
			});
			if (time > 6 && time < UP + TURN && every(5)) chosen.forEach((pos, level) -> sound(level, new Vec3(pos.getMinBlockX() + 8, tops.get(pos) + 12, pos.getMinBlockZ() + 8), SoundEvents.ELYTRA_FLYING, 1.4F, 0.6F));
			if (time == UP + TURN + DOWN) chosen.forEach(this::land);
			if (time == UP + TURN + DOWN + 40) endNow();
		}

		private void land(ChunkPos pos, ServerLevel level) {
			Chunks.Column old = before.remove(pos);
			if (old == null) return;
			int min = level.getMinY(), top = tops.get(pos) - min;
			BlockState[][] now = new BlockState[old.layers().length][256];
			BlockState air = Blocks.AIR.defaultBlockState();
			for (int y = 0; y < now.length; y++) for (int i = 0; i < 256; i++) {
				// It has turned over its side, so north is south now.
				BlockState state = y > top ? air : old.layers()[top - y][i & 15 | 15 - (i >> 4) << 4];
				now[y][i] = y == 0 && level.dimension() == net.minecraft.world.level.Level.OVERWORLD ? Blocks.BEDROCK.defaultBlockState() : turned(state);
			}
			Map<BlockPos, CompoundTag> inside = new HashMap<>();
			old.inside().forEach((at, tag) -> {
				int y = top - (at.getY() - min);
				if (y > 0) inside.put(new BlockPos(at.getX(), y + min, pos.getMinBlockZ() + 15 - (at.getZ() & 15)), tag);
			});
			Chunks.write(level, pos, new Chunks.Column(now, inside));
			Vec3 middle = new Vec3(pos.getMinBlockX() + 8, tops.get(pos) + 1, pos.getMinBlockZ() + 8);
			for (Entity e : level.getEntities((Entity) null, new AABB(pos.getMinBlockX(), min, pos.getMinBlockZ(), pos.getMinBlockX() + 16, tops.get(pos) + 6, pos.getMinBlockZ() + 16), e -> !e.isSpectator() && !(e instanceof net.minecraft.world.entity.Display))) {
				if (e instanceof ServerPlayer p) {
					// Whoever has jumped back into the hole sits on top now.
					p.teleportTo(level, p.getX(), tops.get(pos) + 1.1, p.getZ(), Set.of(), p.getYRot(), p.getXRot(), true);
					hurtBy(p, level.damageSources().generic(), 6);
				} else e.setPos(e.getX(), tops.get(pos) + 1.1, e.getZ());
			}
			for (int i = 0; i < 64; i++) {
				double along = random.nextDouble() * 17 - 0.5;
				Vec3 edge = new Vec3(pos.getMinBlockX(), tops.get(pos) + 1, pos.getMinBlockZ()).add(i % 4 == 0 ? 0 : i % 4 == 1 ? 16 : along, 0, i % 4 == 2 ? 0 : i % 4 == 3 ? 16 : along);
				farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, edge, 2, 0.3, 0.05);
				farParticles(level, dust(Blocks.DEEPSLATE.defaultBlockState()), edge, 6, 0.5, 0.2);
			}
			farParticles(level, ParticleTypes.EXPLOSION, middle, 14, 6, 0);
			sound(level, middle, SoundEvents.GENERIC_EXPLODE.value(), 4, 0.6F);
			sound(level, middle, SoundEvents.MACE_SMASH_GROUND_HEAVY, 4, 0.6F);
			CompoundTag tag = at(middle);
			tag.putFloat("hard", 2);
			showAll("quake", tag);
		}

		@Override
		protected void stop() {
			// Never leaves half of a chunk behind.
			Map.copyOf(chosen).forEach((pos, level) -> {
				if (before.containsKey(pos)) land(pos, level);
			});
		}
	}

	/** Nobody wants a sheet of bedrock or a sea of lava on top. */
	public static BlockState turned(BlockState state) {
		if (state.is(Blocks.BEDROCK)) return Blocks.DEEPSLATE.defaultBlockState();
		if (state.is(Blocks.LAVA)) return Blocks.MAGMA_BLOCK.defaultBlockState();
		if (!state.getFluidState().isEmpty()) return Blocks.PACKED_ICE.defaultBlockState();
		return state;
	}

	// ------------------------------------------------------------------ into the sky

	/** How far down the island reaches at this place: a cone with a rough skin. Both sides know this sum. */
	public static int depth(int x, int z) {
		double dx = (x - 7.5) / 8, dz = (z - 7.5) / 8, r = Math.max(Math.abs(dx), Math.abs(dz)) * 0.7 + Math.sqrt(dx * dx + dz * dz) * 0.3;
		double rough = Math.sin(x * 1.7 + z * 0.6) * 1.6 + Math.sin(z * 2.3 - x * 0.9) * 1.4;
		return Math.max(4, (int) Math.round(7 + 23 * (1 - Math.min(1, r * r)) + rough));
	}

	public static final int RISE = 150;

	/** Share of the way up, soft at both ends. */
	public static double lifted(double t) {
		double k = Math.clamp(t / RISE, 0, 1);
		return k * k * k * (k * (k * 6 - 15) + 10);
	}

	static final class Fly extends Whole {
		private static final int TREES = 30, HOLE = 40;

		private static final class Island {
			ServerLevel level;
			int high;
			int[] tops;
			final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
			final Map<BlockPos, CompoundTag> inside = new HashMap<>();
			final Map<Entity, Double> riders = new HashMap<>();
			boolean down;
		}

		private final Map<ChunkPos, Island> islands = new LinkedHashMap<>();

		@Override
		protected void warn(int left) {
			super.warn(left);
			// The skin of the island and of the hole gets its ores before anybody can see it.
			if (left == 10) chosen.forEach((pos, level) -> {
				for (int x = -1; x <= 16; x++) for (int z = -1; z <= 16; z++) {
					boolean outside = x < 0 || z < 0 || x > 15 || z > 15;
					int wx = pos.getMinBlockX() + x, wz = pos.getMinBlockZ() + z, top = GroundEvents.ground(level, wx, wz), deep = outside ? 0 : depth(x, z);
					for (int d = 2; d < HOLE; d++) {
						if (!outside && Math.abs(d - deep) > 1 && !((x == 0 || z == 0 || x == 15 || z == 15) && d < deep)) continue;
						if (random.nextInt(outside ? 13 : 8) != 0) continue;
						BlockPos at = new BlockPos(wx, top - d, wz);
						BlockState ore = level.isInWorldBounds(at) ? ore(level, at, level.getBlockState(at), random) : null;
						if (ore != null) level.setBlock(at, ore, QUIET);
					}
				}
			});
		}

		@Override
		protected void start() {
			chosen.forEach((pos, level) -> {
				Island i = new Island();
				i.level = level;
				int highest = level.getMinY();
				for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) highest = Math.max(highest, Run.surface(level, pos.getMinBlockX() + x, pos.getMinBlockZ() + z));
				i.high = Math.clamp(level.getMaxY() - highest - 34, 8, 72);
				CompoundTag tag = chunk(pos);
				tag.putString("kind", "fly");
				tag.putInt("high", i.high);
				int[] tops = new int[256];
				for (int k = 0; k < 256; k++) tops[k] = GroundEvents.ground(level, pos.getMinBlockX() + (k & 15), pos.getMinBlockZ() + (k >> 4));
				i.tops = tops;
				tag.putIntArray("tops", tops);
				showAll("slab", tag);
				for (int k = 0; k < 256; k++) for (int y = tops[k] - depth(k & 15, k >> 4); y <= tops[k] + TREES; y++) {
					BlockPos at = new BlockPos(pos.getMinBlockX() + (k & 15), y, pos.getMinBlockZ() + (k >> 4));
					BlockState state = level.getBlockState(at);
					if (state.isAir() || state.is(Blocks.BEDROCK) || match.temp.contains(level, at)) continue;
					i.blocks.put(at, state);
					var entity = level.getBlockEntity(at);
					if (entity != null) i.inside.put(at, entity.saveWithFullMetadata(level.registryAccess()));
				}
				for (Entity e : level.getEntities((Entity) null, new AABB(pos.getMinBlockX(), highest - 40, pos.getMinBlockZ(), pos.getMinBlockX() + 16, highest + 20, pos.getMinBlockZ() + 16), e -> !e.isSpectator() && !e.isPassenger())) {
					if (e.getY() < tops[(e.getBlockX() & 15) + (e.getBlockZ() & 15) * 16] - 2) continue;
					i.riders.put(e, e.getY());
				}
				islands.put(pos, i);
				Vec3 middle = new Vec3(pos.getMinBlockX() + 8, highest, pos.getMinBlockZ() + 8);
				sound(level, middle, SoundEvents.GENERIC_EXPLODE.value(), 4, 0.5F);
				sound(level, middle, SoundEvents.WARDEN_EMERGE, 3, 0.7F);
			});
			data.remove("chunks");
			match.markDirty();
		}

		@Override
		protected void tick() {
			islands.forEach((pos, i) -> {
				if (i.down) return;
				// The screens have taken their picture of it by now.
				if (time == 3) dig(pos, i);
				double up = lifted(time) * i.high, step = up - lifted(time - 1) * i.high;
				i.riders.keySet().removeIf(e -> e.isRemoved() || !e.isAlive() || !on(e, pos) || e.level() != i.level);
				i.riders.forEach((e, y) -> {
					e.resetFallDistance();
					if (e instanceof ServerPlayer p) {
						featherLanding(p, 100);
						return;
					}
					e.setPos(e.getX(), y + up + 0.05, e.getZ());
					e.setDeltaMovement(0, step, 0);
				});
				Vec3 middle = new Vec3(pos.getMinBlockX() + 8, 0, pos.getMinBlockZ() + 8);
				if (every(4)) for (int k = 0; k < 5; k++) {
					int x = random.nextInt(16), z = random.nextInt(16), top = i.tops[x + z * 16];
					farParticles(i.level, dust(random.nextBoolean() ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState()), new Vec3(pos.getMinBlockX() + x + 0.5, top - depth(x, z) + up, pos.getMinBlockZ() + z + 0.5), 8, 0.4, 0);
				}
				if (time < 60 && every(5)) {
					CompoundTag tag = new CompoundTag();
					each(p -> {
						if (p.position().multiply(1, 0, 1).distanceTo(middle) > 40) return;
						tag.putDouble("x", p.getX());
						tag.putDouble("y", p.getY());
						tag.putDouble("z", p.getZ());
						tag.putFloat("hard", 0.7F * (1 - time / 60F));
						show(p, "quake", tag.copy());
						sound(p, named("block.gravel.break"), 1.2F, 0.5F);
					});
				}
				if (time == RISE) arrive(pos, i);
			});
			if (time == RISE + 60) endNow();
		}

		/** Everything out at once, and the hole goes deeper than the island was. */
		private void dig(ChunkPos pos, Island i) {
			// From the top down, plants first.
			List<BlockPos> all = new ArrayList<>(i.blocks.keySet());
			all.sort(java.util.Comparator.comparingInt(b -> -b.getY()));
			for (BlockPos at : all) {
				i.level.removeBlockEntity(at);
				i.level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET);
			}
			Set<BlockPos> wet = new HashSet<>();
			for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
				int wx = pos.getMinBlockX() + x, wz = pos.getMinBlockZ() + z, y = GroundEvents.ground(i.level, wx, wz);
				double edge = Math.min(Math.min(x, 15 - x), Math.min(z, 15 - z));
				// Steep walls that come together a little at the bottom.
				int down = (int) (Math.min(4, edge) * 4 + random.nextInt(3));
				for (int d = 0; d < down; d++) {
					BlockPos at = new BlockPos(wx, y - d, wz);
					BlockState state = i.level.getBlockState(at);
					if (state.getDestroySpeed(i.level, at) < 0 || state.hasBlockEntity() || at.getY() <= i.level.getMinY() + 6) break;
					i.level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET);
				}
				if (edge == 0) for (Direction dir : Direction.Plane.HORIZONTAL) for (int d = 0; d < HOLE; d++) {
					BlockPos side = new BlockPos(wx, y + d, wz).relative(dir);
					if (!i.level.getFluidState(side).isEmpty()) wet.add(side);
				}
			}
			// A lake next to it runs in, the way water does.
			wet.forEach(at -> i.level.scheduleTick(at, i.level.getFluidState(at).getType(), 5));
		}

		private void arrive(ChunkPos pos, Island i) {
			i.down = true;
			List<BlockPos> all = new ArrayList<>(i.blocks.keySet());
			all.sort(java.util.Comparator.comparingInt(BlockPos::getY));
			for (BlockPos at : all) {
				BlockPos to = at.above(i.high);
				if (!i.level.isInWorldBounds(to) || !i.level.getBlockState(to).canBeReplaced()) continue;
				i.level.setBlock(to, i.blocks.get(at), QUIET);
				var entity = i.level.getBlockEntity(to);
				if (entity != null && i.inside.containsKey(at)) entity.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, i.level.registryAccess(), i.inside.get(at)));
			}
			i.riders.forEach((e, y) -> {
				if (e.isRemoved() || !on(e, pos)) return;
				if (e instanceof ServerPlayer p) {
					featherLanding(p, 1200);
					// Never inside of the ground, even if the screen was a little behind.
					for (int k = 0; k < 6 && !i.level.noCollision(p, p.getBoundingBox()); k++) {
						p.teleportTo(p.getX(), Math.floor(p.getY()) + 1.02, p.getZ());
					}
				} else e.setPos(e.getX(), y + i.high + 0.1, e.getZ());
			});
			Vec3 middle = new Vec3(pos.getMinBlockX() + 8, 0, pos.getMinBlockZ() + 8);
			each(p -> {
				if (p.position().multiply(1, 0, 1).distanceTo(middle) < 40) sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1);
			});
		}

		@Override
		protected void stop() {
			islands.forEach((pos, i) -> {
				if (i.down) return;
				if (time < 3) return;
				arrive(pos, i);
				for (ServerPlayer p : match.online()) {
					if (p.level() != i.level || !on(p, pos)) continue;
					BlockPos top = i.level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.blockPosition());
					p.teleportTo(p.getX(), top.getY() + 0.1, p.getZ());
				}
			});
		}
	}

	// ------------------------------------------------------------------ other ground

	/** Wherever somebody walks the ground becomes something else, and every few seconds something else again. It stays. */
	static final class Replace extends Run {
		private static final List<String> COMMON = List.of("bricks", "hay_block", "melon", "pumpkin", "slime_block", "honey_block", "oak_planks", "cherry_planks", "bookshelf", "white_wool", "red_wool", "yellow_wool", "blue_wool", "lime_concrete", "orange_concrete", "pink_concrete",
				"glowstone", "sea_lantern", "packed_ice", "snow_block", "sandstone", "quartz_block", "purpur_block", "nether_bricks", "soul_sand", "magma_block", "dried_kelp_block", "moss_block", "mud", "sponge", "copper_block", "coal_block", "redstone_block", "prismarine", "smooth_basalt",
				"crimson_planks", "warped_planks", "target", "note_block", "jack_o_lantern", "terracotta", "end_stone", "amethyst_block", "bone_block", "oak_log", "glass", "coal_ore", "iron_ore", "tuff");
		private static final List<String> RARE = List.of("iron_block", "gold_block", "lapis_block", "diamond_ore", "obsidian", "gold_ore", "emerald_ore", "ancient_debris");
		private static final int EVERY = 160;

		private record Wave(ServerPlayer by, BlockPos middle, BlockState state, int since) {
		}

		private final Map<UUID, BlockState> now = new HashMap<>();
		private final List<Wave> waves = new ArrayList<>();
		private final Set<BlockPos> rare = new HashSet<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (time % EVERY == 1 || !now.containsKey(p.getUUID())) {
				boolean good = random.nextInt(9) == 0;
				BlockState next;
				do next = state(choose(good ? RARE : COMMON)); while (next == now.get(p.getUUID()));
				now.put(p.getUUID(), next);
				waves.add(new Wave(p, under(p), next, time));
				sound(p, SoundEvents.EVOKER_CAST_SPELL, 1, 1.3F);
				sound(p, SoundEvents.PLAYER_LEVELUP, 0.4F, 1.8F);
				p.sendOverlayMessage(next.getBlock().getName().withColor(good ? 0xFFC83D : 0xFFFFFF));
			}
			if (!p.onGround()) return;
			BlockPos under = under(p);
			boolean good = RARE.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(now.get(p.getUUID()).getBlock()).getPath());
			int wide = good ? 0 : 1, deep = good ? 1 : 3;
			for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) for (int d = 0; d < deep; d++) turn(p.level(), under.offset(x, -d, z), now.get(p.getUUID()));
		}

		private void turn(ServerLevel level, BlockPos pos, BlockState to) {
			BlockState state = level.getBlockState(pos);
			if (state == to || state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !state.isCollisionShapeFullBlock(level, pos) && !state.is(Blocks.DIRT_PATH) && !state.is(Blocks.FARMLAND) || match.temp.contains(level, pos)) return;
			// What is on top of it goes with a pop, a bed of flowers on slime would look odd anyway.
			BlockState above = level.getBlockState(pos.above());
			if (!above.isAir() && above.getFluidState().isEmpty() && above.getCollisionShape(level, pos.above()).isEmpty()) level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), QUIET);
			level.setBlock(pos, to, Block.UPDATE_CLIENTS);
			if (above.isAir() && random.nextInt(3) == 0) particles(level, dust(to), Vec3.atCenterOf(pos).add(0, 0.6, 0), 4, 0.3, 0.05);
			if (random.nextInt(4) == 0) to.getSounds(level).placeSound().ifPresent(s -> sound(level, Vec3.atCenterOf(pos), s, 0.6F, 0.9F + random.nextFloat() * 0.3F));
		}

		@Override
		protected void tick() {
			waves.removeIf(w -> {
				int r = time - w.since;
				if (!w.by.isAlive()) return true;
				boolean good = RARE.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(w.state.getBlock()).getPath());
				int far = good ? 2 : 6;
				ServerLevel level = w.by.level();
				for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
					double d = Math.sqrt(x * x + z * z);
					if (d > r || d <= r - 1) continue;
					BlockPos top = ground(level, w.middle.getX() + x, w.middle.getZ() + z, w.middle.getY(), 4, 5);
					if (top == null) continue;
					turn(level, top.below(), w.state);
					if (!good) turn(level, top.below(2), w.state);
				}
				return r >= far;
			});
		}
	}

	// ------------------------------------------------------------------ rift

	/** The ground tears open and the gorge comes running. */
	static final class Rift extends Run {
		private static final int DEEP = 30;

		private record Step(BlockPos middle, double wide, int deep) {
		}

		private static final class Crack {
			ServerLevel level;
			Vec3 side, along;
			final List<Step> steps = new ArrayList<>();
			int open;
		}

		private final List<Crack> cracks = new ArrayList<>();

		private void plan() {
			for (ServerPlayer p : players()) {
				if (cracks.stream().anyMatch(c -> c.level == p.level() && c.steps.stream().anyMatch(s -> s.middle.distToCenterSqr(p.position()) < 24 * 24))) continue;
				Crack c = new Crack();
				c.level = p.level();
				// From the front, so that one sees it coming.
				Vec3 look = Vec3.directionFromRotation(0, p.getYRot() + (random.nextFloat() - 0.5F) * 50);
				c.along = look.scale(-1);
				c.side = new Vec3(-c.along.z, 0, c.along.x);
				double before = 44, after = 30, wave = random.nextDouble() * 6, y = p.getY();
				for (double d = 0; d <= before + after; d += 1) {
					double bend = Math.sin(d * 0.13 + wave) * 3.2 + Math.sin(d * 0.37 + wave * 2) * 1.2 - Math.sin(before * 0.13 + wave) * 3.2 - Math.sin(before * 0.37 + wave * 2) * 1.2;
					Vec3 at = p.position().add(look.scale(before - d)).add(c.side.scale(bend));
					int bx = (int) Math.floor(at.x), bz = (int) Math.floor(at.z);
					if (!c.level.hasChunk(bx >> 4, bz >> 4)) continue;
					// It stops before chests and spawners and goes on behind them.
					if (Chunks.precious(c.level.getChunk(bx >> 4, bz >> 4))) continue;
					double ends = Math.min(1, Math.min(d + 2, before + after - d + 2) / 16);
					c.steps.add(new Step(new BlockPos(bx, GroundEvents.ground(c.level, bx, bz), bz), (1.2 + 2.3 * ends) * (0.85 + random.nextDouble() * 0.3), (int) (5 + (DEEP - 5) * ends)));
				}
				if (!c.steps.isEmpty()) cracks.add(c);
			}
		}

		@Override
		protected void warn(int left) {
			if (cracks.isEmpty()) plan();
			for (Crack c : cracks) {
				for (int i = 0; i < 14; i++) {
					Step s = c.steps.get(random.nextInt(c.steps.size()));
					farParticles(c.level, dust(c.level.getBlockState(s.middle)), Vec3.atBottomCenterOf(s.middle.above()), 5, 0.3, 0.15);
				}
			}
			if (left % 8 == 0) each(p -> {
				sound(p, SoundEvents.WARDEN_DIG, 0.7F, 0.5F);
				CompoundTag tag = at(p.position());
				tag.putFloat("hard", 0.35F);
				show(p, "quake", tag);
			});
		}

		@Override
		protected void start() {
			if (cracks.isEmpty()) plan();
		}

		@Override
		protected void tick() {
			boolean busy = false;
			for (Crack c : cracks) {
				if (c.open >= c.steps.size()) continue;
				busy = true;
				if (every(4) || time % 4 == 1 || time % 4 == 2) open(c, c.steps.get(c.open++));
			}
			if (!busy && time > 60) endNow();
		}

		private void open(Crack c, Step s) {
			Set<BlockPos> gone = new LinkedHashSet<>();
			int out = (int) Math.ceil(s.wide) + 1;
			for (int x = -out; x <= out; x++) for (int z = -out; z <= out; z++) {
				double across = Math.abs(x * c.side.x + z * c.side.z), forth = Math.abs(x * c.along.x + z * c.along.z);
				if (across > s.wide || forth > 1.1) continue;
				int wx = s.middle.getX() + x, wz = s.middle.getZ() + z, top = GroundEvents.ground(c.level, wx, wz);
				if (Math.abs(top - s.middle.getY()) > 12) top = s.middle.getY();
				// Straight walls at first, narrower towards the bottom.
				int deep = (int) (s.deep * (1 - Math.pow(across / (s.wide + 0.4), 3) * 0.75)), low = s.middle.getY() - deep;
				for (int y = top + 12; y >= Math.max(low, c.level.getMinY() + 6); y--) {
					BlockPos at = new BlockPos(wx, y, wz);
					BlockState state = c.level.getBlockState(at);
					if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(c.level, at) < 0 || match.temp.contains(c.level, at)) continue;
					gone.add(at);
				}
			}
			int flying = 0;
			for (BlockPos at : gone) {
				BlockState state = c.level.getBlockState(at);
				boolean top = at.getY() >= s.middle.getY() - 1;
				c.level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET);
				if (top && flying < 3 && state.isCollisionShapeFullBlock(c.level, at) && random.nextInt(4) == 0) {
					flying++;
					Vec3 aside = c.side.scale(random.nextBoolean() ? 0.25 : -0.25);
					Fling.fly(c.level, Vec3.atBottomCenterOf(at.above()), state, aside.add(0, 0.45 + random.nextDouble() * 0.3, 0), null);
				}
			}
			for (BlockPos at : gone) for (Direction d : Direction.values()) {
				BlockPos wall = at.relative(d);
				if (gone.contains(wall)) continue;
				BlockState state = c.level.getBlockState(wall);
				if (!state.getFluidState().isEmpty()) {
					c.level.scheduleTick(wall, state.getFluidState().getType(), 5);
					continue;
				}
				if (random.nextInt(d == Direction.DOWN ? 22 : 15) == 0) {
					BlockState ore = ore(c.level, wall, state, random);
					if (ore != null) c.level.setBlock(wall, ore, QUIET);
				}
				// Something glows at the very bottom.
				if (d == Direction.DOWN && wall.getY() < s.middle.getY() - 20 && random.nextInt(4) == 0 && state.isCollisionShapeFullBlock(c.level, wall)) c.level.setBlock(wall, (random.nextBoolean() ? Blocks.MAGMA_BLOCK : Blocks.LAVA).defaultBlockState(), QUIET);
			}
			Vec3 at = Vec3.atBottomCenterOf(s.middle.above());
			farParticles(c.level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 3, s.wide * 0.6, 0.03);
			farParticles(c.level, ParticleTypes.LAVA, at.subtract(0, 6, 0), 2, 1, 0);
			if (c.open % 2 == 0) sound(c.level, at, named("block.deepslate.break"), 2.4F, 0.5F);
			if (c.open % 5 == 0) sound(c.level, at, SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.5F);
			if (c.open % 3 == 0) {
				CompoundTag tag = at(at);
				tag.putFloat("hard", 1.1F);
				showAll("quake", tag);
			}
		}

		@Override
		protected void join(ServerPlayer p) {
			hardLanding(p);
		}
	}

	// ------------------------------------------------------------------ virus

	/** One block falls ill and infects whatever touches it, faster and faster. */
	static final class Virus extends Run {
		private static final int MOST = 7000;
		private static final BlockState ILL = state("purple_concrete");
		private static final List<String> CURED = List.of("oak_log", "birch_log", "cherry_log", "iron_ore", "coal_ore", "copper_ore", "gold_ore", "lapis_ore", "redstone_ore", "obsidian", "glowstone", "hay_block", "bookshelf", "bricks", "white_wool", "quartz_block", "melon", "sand", "clay", "copper_block", "slime_block");

		private static final class Core {
			ServerLevel level;
			BlockPos pos;
			final Set<BlockPos> ill = new LinkedHashSet<>();
			final List<BlockPos> edge = new ArrayList<>();
			double pace = 0.25;
			double owed;
			/** Counts up while the wave of the cure runs through it. */
			int cured = -1;
			UUID by;
		}

		private final List<Core> cores = new ArrayList<>();

		@Override
		protected void start() {
			for (ServerPlayer p : players()) {
				if (cores.stream().anyMatch(c -> c.level == p.level() && c.pos.distToCenterSqr(p.position()) < 48 * 48)) continue;
				BlockPos spot = null;
				for (int i = 0; i < 12 && spot == null; i++) {
					spot = spot(p, 10, 17);
					if (spot != null && !host(p.level(), spot.below())) spot = null;
				}
				if (spot == null) continue;
				Core c = new Core();
				c.level = p.level();
				c.pos = spot.below();
				cores.add(c);
				c.level.setBlock(c.pos, Blocks.BUDDING_AMETHYST.defaultBlockState(), QUIET);
				c.edge.add(c.pos);
				sound(c.level, Vec3.atCenterOf(c.pos), SoundEvents.WARDEN_EMERGE, 1.5F, 1.4F);
				sound(c.level, Vec3.atCenterOf(c.pos), SoundEvents.SCULK_CATALYST_BLOOM, 2, 0.6F);
			}
			tell();
		}

		private void tell() {
			ListTag list = new ListTag();
			for (Core c : cores) if (c.cured < 0) list.add(at(Vec3.atCenterOf(c.pos)));
			data.put("cores", list);
			match.markDirty();
		}

		private boolean host(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return !state.isAir() && state.getFluidState().isEmpty() && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0 && (state.isCollisionShapeFullBlock(level, pos) || state.is(BlockTags.LEAVES) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND)) && !match.temp.contains(level, pos) && !state.is(ILL.getBlock()) && !state.is(Blocks.BUDDING_AMETHYST) && !state.is(Blocks.OBSIDIAN);
		}

		@Override
		protected void tick() {
			for (Core c : cores) {
				if (c.cured >= 0) {
					heal(c);
					continue;
				}
				spread(c);
				if (every(20)) {
					sound(c.level, Vec3.atCenterOf(c.pos), SoundEvents.WARDEN_HEARTBEAT, 3, (float) Math.min(1.7, 0.8 + time * 0.0007));
				}
				if (every(2) && !c.level.getBlockState(c.pos).is(Blocks.BUDDING_AMETHYST)) cure(c, null);
			}
			if (!cores.isEmpty() && cores.stream().allMatch(c -> c.cured > 0 && c.ill.isEmpty())) endNow();
		}

		private void spread(Core c) {
			c.pace = Math.min(26 * Math.max(0.7, power), c.pace * 1.0045 + 0.0009);
			c.owed += c.pace;
			ListTag fresh = new ListTag();
			for (int tries = 0; c.owed >= 1 && tries < 120 && !c.edge.isEmpty() && c.ill.size() < MOST; tries++) {
				int n = random.nextInt(c.edge.size());
				BlockPos from = c.edge.get(n);
				List<BlockPos> open = new ArrayList<>();
				for (Direction d : Direction.values()) if (host(c.level, from.relative(d))) open.add(from.relative(d));
				if (open.isEmpty()) {
					// Diagonal jumps get it across steps and gaps.
					BlockPos jump = from.offset(random.nextInt(3) - 1, random.nextInt(3) - 1, random.nextInt(3) - 1);
					if (host(c.level, jump) && random.nextInt(3) == 0) open.add(jump);
					else {
						c.edge.set(n, c.edge.getLast());
						c.edge.removeLast();
						continue;
					}
				}
				// It likes the open air more than the dark.
				BlockPos to = open.get(random.nextInt(open.size()));
				if (!c.level.getBlockState(to.above()).canBeReplaced() && random.nextInt(5) != 0) continue;
				infect(c, to);
				if (fresh.size() < 24) fresh.add(at(Vec3.atCenterOf(to)));
				c.owed--;
			}
			c.owed = Math.min(c.owed, 30);
			if (fresh.isEmpty()) return;
			CompoundTag tag = new CompoundTag();
			tag.put("at", fresh);
			showAll("ill", tag);
		}

		private void infect(Core c, BlockPos pos) {
			BlockState above = c.level.getBlockState(pos.above());
			if (!above.isAir() && above.getFluidState().isEmpty() && above.getCollisionShape(c.level, pos.above()).isEmpty()) c.level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), QUIET);
			c.level.setBlock(pos, ILL, QUIET);
			c.ill.add(pos.immutable());
			c.edge.add(pos.immutable());
			if (random.nextInt(3) == 0) {
				sound(c.level, Vec3.atCenterOf(pos), named("block.sculk.spread"), 0.7F, 0.6F + random.nextFloat() * 0.5F);
				particles(c.level, ParticleTypes.WITCH, Vec3.atCenterOf(pos).add(0, 0.6, 0), 3, 0.3, 0.02);
			}
		}

		@Override
		protected void broken(ServerPlayer p, BlockPos pos, BlockState state) {
			for (Core c : cores) if (c.cured < 0 && c.level == p.level() && c.pos.equals(pos)) cure(c, p);
		}

		private void cure(Core c, ServerPlayer p) {
			c.cured = 0;
			tell();
			Vec3 at = Vec3.atCenterOf(c.pos);
			sound(c.level, at, SoundEvents.WARDEN_DEATH, 2, 1.3F);
			sound(c.level, at, SoundEvents.BEACON_DEACTIVATE, 2, 1.2F);
			farParticles(c.level, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
			CompoundTag tag = at(at);
			tag.putFloat("hard", 1.2F);
			showAll("quake", tag);
			if (p != null) reward(p, 2);
		}

		/** From the core outwards everything becomes something useful, in patches. */
		private void heal(Core c) {
			c.cured++;
			double r = c.cured * 0.9;
			for (var it = c.ill.iterator(); it.hasNext(); ) {
				BlockPos pos = it.next();
				if (pos.distToCenterSqr(Vec3.atCenterOf(c.pos)) > r * r) continue;
				it.remove();
				if (!c.level.getBlockState(pos).is(ILL.getBlock())) continue;
				long patch = (pos.getX() >> 2) * 73856093L ^ (pos.getY() >> 2) * 19349663L ^ (pos.getZ() >> 2) * 83492791L ^ def.id().hashCode() ^ c.pos.asLong();
				BlockState state = state(CURED.get(new java.util.Random(patch).nextInt(CURED.size())));
				c.level.setBlock(pos, state, Block.UPDATE_CLIENTS);
				if (random.nextInt(4) == 0) particles(c.level, ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(pos).add(0, 0.6, 0), 2, 0.3, 0);
				if (random.nextInt(20) == 0) sound(c.level, Vec3.atCenterOf(pos), named("block.amethyst_block.chime"), 1, 0.8F + random.nextFloat() * 0.8F);
			}
		}

		@Override
		protected void tick(ServerPlayer p) {
			int n = cores.stream().filter(c -> c.level == p.level() && c.cured < 0).mapToInt(c -> c.ill.size()).sum();
			if (every(10) && n > 0) p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("event.lockout.block_virus.count", n).withColor(0xD08CFF));
		}

		@Override
		protected void stop() {
			for (Core c : cores) {
				if (c.cured >= 0) {
					c.cured = 1000;
					heal(c);
					continue;
				}
				// Nobody has stopped it.
				c.ill.add(c.pos);
				for (BlockPos pos : c.ill) {
					BlockState state = c.level.getBlockState(pos);
					if (state.is(ILL.getBlock()) || state.is(Blocks.BUDDING_AMETHYST)) c.level.setBlock(pos, state("purple_stained_glass"), QUIET);
				}
				sound(c.level, Vec3.atCenterOf(c.pos), named("block.glass.break"), 3, 0.5F);
			}
		}
	}
}
