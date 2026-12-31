package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.core.Spoken;
import dev.lockout.world.Chunks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

/**
 * Everything you say goes away. First everybody only gets asked for their microphone, and nobody knows what for. Then
 * whoever says the name of a block, in English or German, deletes it around every player: block by block in
 * the chunk they stand in, and chunk by chunk as far as {@link #RADIUS}.
 */
final class SayGone extends Parlour {
	static final String ID = "say_gone";
	private static final int SECONDS = 150, SHOW = 50;
	/** Nobody loses anything to what they were still saying when it was revealed. */
	private static final int GRACE = 50;
	/** Between the word and the first block that goes, and how long the wave takes from there. */
	private static final int BREATH = 8, WAVE = 30;
	private static final int MOST_PER_TICK = 5000;
	/** So many chunks in every direction, as a circle. */
	private static final int RADIUS = 9;
	/** Ticks from one ring of chunks to the next, and how long the server may work on them in one tick. */
	private static final int RING = 5;
	private static final long MOST_NANOS = 14_000_000;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
	/** The way to the dragon stays open. */
	private static final Set<Block> NEVER = Set.of(Blocks.END_PORTAL_FRAME, Blocks.END_PORTAL, Blocks.END_GATEWAY);
	private static Spoken spoken;

	private record Spot(BlockPos pos, double order) {
	}

	/** One word on its way through one chunk. */
	private static final class Wave {
		final ServerLevel level;
		final ServerPlayer player;
		final Set<Block> blocks;
		final List<Spot> spots;
		final int begin;
		int done;

		Wave(ServerPlayer player, Set<Block> blocks, List<Spot> spots, int begin) {
			this.level = player.level();
			this.player = player;
			this.blocks = blocks;
			this.spots = spots;
			this.begin = begin;
		}
	}

	/** A chunk further away, which goes all at once. */
	private record Far(ServerLevel level, ChunkPos pos, Set<Block> blocks, int due) {
	}

	private final List<Wave> waves = new ArrayList<>();
	private final PriorityQueue<Far> far = new PriorityQueue<>(Comparator.comparingInt(Far::due));
	private final Map<UUID, Integer> last = new HashMap<>();
	private final Map<UUID, Integer> gone = new LinkedHashMap<>();
	private final Map<UUID, String> names = new HashMap<>();

	SayGone() {
		// Until everybody is ready it goes by another name.
		data.putInt("variant", 0);
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("rules");
		g.add(ID, "goat_horn", "bad", 3, 120, 1.3, "blocks place chunks ground", s -> s.players().stream().noneMatch(p -> p.level().dimension() == Lockout.STAGE), SayGone::new);
		return g.list;
	}

	private static Spoken spoken() {
		if (spoken == null) spoken = new Spoken(BuiltInRegistries.BLOCK.keySet().stream().filter(id -> id.getNamespace().equals("minecraft")).map(id -> id.getPath()).sorted().toList());
		return spoken;
	}

	// ------------------------------------------------------------------ the microphone

	@Override
	protected void start() {
		open(SECONDS);
	}

	@Override
	protected int decide() {
		return SHOW;
	}

	/** Now they may know. */
	@Override
	protected void closed() {
		data.remove("variant");
		each(p -> {
			sound(p, SoundEvents.WARDEN_SONIC_CHARGE, 1, 1.2F);
			names.put(p.getUUID(), p.getGameProfile().name());
		});
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		CompoundTag menu = menu();
		if (menu == null) return;
		if (isDone(viewer)) menu.putBoolean("done", true);
		tag.put("menu", menu);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		// Without a microphone one only sits and watches what the others say.
		if (what.equals("mic_ready") || what.equals("mic_pass")) {
			if (asking() && player.isAlive()) done(player, true);
		} else if (what.startsWith("say ") && !halts() && time >= GRACE && left() > BREATH && player.isAlive()) say(player, what.substring(4));
	}

	// ------------------------------------------------------------------ words

	private void say(ServerPlayer player, String packed) {
		Integer before = last.put(player.getUUID(), time);
		if (before != null && time - before < 4) return;
		List<List<List<Integer>>> options = spoken().unpack(packed);
		if (options.isEmpty()) return;
		Map<ChunkPos, ServerPlayer> places = new LinkedHashMap<>();
		for (ServerPlayer p : players()) if (p.level().dimension() != Lockout.STAGE) places.putIfAbsent(p.chunkPosition(), p);
		// What the ears are not sure about is decided by what is there.
		for (List<List<Integer>> option : options) {
			boolean any = false;
			for (List<Integer> phrase : option) any |= remove(player, phrase, places.values());
			if (any) return;
		}
	}

	private boolean remove(ServerPlayer player, List<Integer> phrase, Collection<ServerPlayer> places) {
		Set<Block> blocks = new HashSet<>();
		for (String id : spoken().blocks(phrase)) blocks.add(block(id));
		blocks.removeAll(NEVER);
		Map<Block, Integer> counts = new HashMap<>();
		List<Wave> found = new ArrayList<>();
		List<Far> around = new ArrayList<>();
		for (ServerPlayer p : places) {
			List<Spot> spots = search(p, blocks, counts);
			if (!spots.isEmpty()) found.add(new Wave(p, blocks, spots, time + BREATH));
		}
		int count = found.stream().mapToInt(w -> w.spots.size()).sum() + around(places, blocks, counts, around);
		if (count == 0) return false;
		waves.addAll(found);
		far.addAll(around);
		// Whoever does not save themselves dies, unless the host wants it calm.
		if (match.settings.get("event_intensity").equals("calm")) each(p -> softLanding(p, 300));
		// With nothing in their own chunk it still has to crack.
		for (ServerPlayer p : places) if (found.stream().noneMatch(w -> w.player == p)) hit(p, counts.keySet().iterator().next());
		gone.merge(player.getUUID(), count, Integer::sum);
		names.put(player.getUUID(), player.getGameProfile().name());
		CompoundTag tag = person(player);
		tag.remove("id");
		tag.putString("who", player.getUUID().toString());
		tag.putString("word", spoken().shown(phrase));
		tag.putInt("count", count);
		counts.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(e -> tag.putString("block", picture(e.getKey())));
		for (ServerPlayer p : match.online()) show(p, "say_word", tag.copy());
		return true;
	}

	/** The chunks around everybody, each of them once and as soon as the nearest player gets it. */
	private int around(Collection<ServerPlayer> places, Set<Block> blocks, Map<Block, Integer> counts, List<Far> around) {
		int count = 0;
		for (ServerLevel level : places.stream().map(ServerPlayer::level).distinct().toList()) {
			Map<ChunkPos, Integer> rings = new HashMap<>();
			for (ServerPlayer p : places) {
				if (p.level() != level) continue;
				ChunkPos middle = p.chunkPosition();
				for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) {
					double away = Math.sqrt(x * x + z * z);
					if (away < RADIUS + 0.5) rings.merge(new ChunkPos(middle.x() + x, middle.z() + z), (int) (away * RING), Math::min);
				}
			}
			// The chunks they stand in go block by block.
			for (ServerPlayer p : places) if (p.level() == level) rings.remove(p.chunkPosition());
			for (var ring : rings.entrySet()) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(ring.getKey().x(), ring.getKey().z());
				int here = chunk == null ? 0 : Chunks.count(chunk, s -> fits(s, blocks), counts);
				if (here > 0) around.add(new Far(level, ring.getKey(), blocks, time + BREATH + ring.getValue()));
				count += here;
			}
		}
		return count;
	}

	/** The item that shows a block. Not every block has one. */
	private static String picture(Block block) {
		if (block == Blocks.WATER || block == Blocks.BUBBLE_COLUMN) return "water_bucket";
		if (block == Blocks.LAVA) return "lava_bucket";
		var item = block.asItem();
		return item == net.minecraft.world.item.Items.AIR ? "goat_horn" : BuiltInRegistries.ITEM.getKey(item).getPath();
	}

	private static boolean fits(BlockState state, Set<Block> blocks) {
		if (blocks.contains(state.getBlock())) return true;
		// Seaweed and everything else that stands in water has some in it.
		return blocks.contains(Blocks.WATER) && state.getFluidState().is(FluidTags.WATER) || blocks.contains(Blocks.LAVA) && state.getFluidState().is(FluidTags.LAVA);
	}

	/** Everything in the chunk of a player, in the order in which it goes: from the feet outwards. */
	private static List<Spot> search(ServerPlayer player, Set<Block> blocks, Map<Block, Integer> counts) {
		ServerLevel level = player.level();
		LevelChunk chunk = level.getChunk(player.chunkPosition().x(), player.chunkPosition().z());
		List<Spot> spots = new ArrayList<>();
		Vec3 middle = player.position().add(0, -0.5, 0);
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			if (sections[i].hasOnlyAir() || !sections[i].maybeHas(s -> fits(s, blocks))) continue;
			int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
			for (int k = 0; k < 4096; k++) {
				BlockState state = sections[i].getBlockState(k & 15, k >> 8, k >> 4 & 15);
				if (!fits(state, blocks)) continue;
				BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + (k & 15), bottom + (k >> 8), chunk.getPos().getMinBlockZ() + (k >> 4 & 15));
				// Far above and below it goes faster, otherwise the mountain would take forever.
				double flat = Math.hypot(pos.getX() + 0.5 - middle.x, pos.getZ() + 0.5 - middle.z), high = Math.abs(pos.getY() + 0.5 - middle.y);
				spots.add(new Spot(pos, flat + Math.min(high, 6) + Math.max(0, high - 6) * 0.25));
				counts.merge(state.getBlock(), 1, Integer::sum);
			}
		}
		spots.sort(Comparator.comparingDouble(Spot::order));
		return spots;
	}

	// ------------------------------------------------------------------ blocks

	@Override
	protected void tick() {
		if (time == GRACE) showAll("say_go", new CompoundTag());
		int budget = MOST_PER_TICK;
		for (Iterator<Wave> it = waves.iterator(); it.hasNext(); ) {
			Wave wave = it.next();
			if (time < wave.begin) continue;
			budget -= advance(wave, Math.max(200, budget));
			if (wave.done >= wave.spots.size()) it.remove();
		}
		sweep();
	}

	/** One crack for the whole word, not one for every block. */
	private void hit(ServerPlayer player, Block block) {
		show(player, "shake", new CompoundTag());
		block.defaultBlockState().getSounds(player.level()).breakSound().ifPresent(s -> sound(player, s, 1, 0.8F));
	}

	private void sweep() {
		long end = System.nanoTime() + MOST_NANOS;
		while (!far.isEmpty() && far.peek().due <= time && System.nanoTime() < end) {
			Far next = far.poll();
			LevelChunk chunk = next.level.getChunkSource().getChunkNow(next.pos.x(), next.pos.z());
			if (chunk != null) Chunks.strip(next.level, chunk, s -> fits(s, next.blocks), s -> left(s, next.blocks));
		}
	}

	private int advance(Wave wave, int most) {
		if (time == wave.begin) {
			hit(wave.player, wave.level.getBlockState(wave.spots.getFirst().pos).getBlock());
		}
		double reach = wave.spots.getFirst().order + (time - wave.begin + 1) * 28.0 / WAVE;
		int from = wave.done, end = Math.min(wave.spots.size(), from + most);
		// The last stretch goes at once.
		while (wave.done < end && (wave.spots.get(wave.done).order <= reach || time - wave.begin > WAVE)) remove(wave, wave.spots.get(wave.done++).pos);
		int gone = wave.done - from;
		if (gone > 0) dress(wave, from, gone);
		return gone;
	}

	/** What is there afterwards. */
	private static BlockState left(BlockState state, Set<Block> blocks) {
		boolean named = blocks.contains(state.getBlock());
		// Only its water was named: a fence stays and is dry, seaweed is nothing without it.
		if (!named && state.hasProperty(BlockStateProperties.WATERLOGGED)) return state.setValue(BlockStateProperties.WATERLOGGED, false);
		// The block was named and not the water it stood in.
		if (named && !state.getFluidState().isEmpty() && !(state.getBlock() instanceof LiquidBlock) && !blocks.contains(Blocks.WATER)) return state.getFluidState().createLegacyBlock();
		return Blocks.AIR.defaultBlockState();
	}

	private void remove(Wave wave, BlockPos pos) {
		BlockState state = wave.level.getBlockState(pos);
		if (!fits(state, wave.blocks)) return;
		BlockState left = left(state, wave.blocks);
		// The rest of a sea stands there like a wall. And both halves of a door know that they go together.
		boolean still = state.getBlock() instanceof LiquidBlock || !state.isCollisionShapeFullBlock(wave.level, pos);
		if (state.hasProperty(BlockStateProperties.BED_PART)) {
			BlockPos other = pos.relative(BedBlock.getConnectedDirection(state));
			if (wave.level.getBlockState(other).is(state.getBlock())) wave.level.setBlock(other, Blocks.AIR.defaultBlockState(), QUIET | Block.UPDATE_KNOWN_SHAPE, Block.UPDATE_LIMIT);
		}
		wave.level.setBlock(pos, left, QUIET | Block.UPDATE_KNOWN_SHAPE, Block.UPDATE_LIMIT);
		if (!still) {
			for (Direction side : Direction.values()) lonely(wave.level, pos.relative(side), 0);
			left.updateNeighbourShapes(wave.level, pos, QUIET, Block.UPDATE_LIMIT);
		}
		List<Dust> dust = dirty.computeIfAbsent(wave, w -> new ArrayList<>());
		if (dust.size() < 64) dust.add(new Dust(pos, state));
	}

	/** Flowers and torches that have lost their hold go silently. Otherwise each of them would crack by itself. */
	private static void lonely(ServerLevel level, BlockPos pos, int depth) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.getBlock() instanceof LiquidBlock || depth > 32 || state.canSurvive(level, pos)) return;
		level.setBlock(pos, state.getFluidState().createLegacyBlock(), QUIET | Block.UPDATE_KNOWN_SHAPE, Block.UPDATE_LIMIT);
		for (Direction side : Direction.values()) lonely(level, pos.relative(side), depth + 1);
	}

	private record Dust(BlockPos pos, BlockState state) {
	}

	/** What has just gone, for the crumbs. */
	private final Map<Wave, List<Dust>> dirty = new HashMap<>();

	private void dress(Wave wave, int from, int count) {
		List<Dust> dust = dirty.remove(wave);
		if (dust == null) return;
		for (int i = 0; i < Math.min(10, dust.size()); i++) {
			Dust d = dust.get(random.nextInt(dust.size()));
			Vec3 at = Vec3.atCenterOf(d.pos);
			if (!(d.state.getBlock() instanceof LiquidBlock)) particles(wave.level, dust(d.state), at, 14, 0.3, 0.12);
			particles(wave.level, net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, at, 3, 0.3, 0.03);
		}
	}

	// ------------------------------------------------------------------ the end

	@Override
	protected void stop() {
		waves.clear();
		far.clear();
		if (gone.isEmpty()) return;
		ListTag list = new ListTag();
		gone.entrySet().stream().sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed()).limit(3).forEach(e -> {
			CompoundTag t = new CompoundTag();
			t.putString("id", e.getKey().toString());
			t.putString("name", names.getOrDefault(e.getKey(), ""));
			t.putInt("count", e.getValue());
			list.add(t);
		});
		CompoundTag tag = new CompoundTag();
		tag.put("best", list);
		showAll("say_end", tag);
	}
}
