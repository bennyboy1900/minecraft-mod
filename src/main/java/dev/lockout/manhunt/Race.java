package dev.lockout.manhunt;

import dev.lockout.core.GameState;
import dev.lockout.game.Match;
import dev.lockout.game.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Bots play the whole game as fast as they can, and if somebody wants that, other bots try to stop them. */
public final class Race extends ShowMode {
	private static final int HUNT = 0, RUN = 1;
	/** What the runner calls a part of the way, and what it is called on the screen. */
	private static final Map<String, String> SPLITS = Map.of("tools", "tools", "iron", "iron", "portal", "portal", "nether", "nether", "rods", "rods", "room", "strong", "end", "end", "dragon", "dragon");

	/** People who do this seriously restart until there is a village next to them. This does the same, only faster. */
	@Override
	public BlockPos start(ServerLevel level, BlockPos chosen) {
		return roll(level, chosen);
	}

	/** Only looks at the map of the world, nothing has to be built for it. A village with trees around, and a stronghold that is not at the other end of the world. */
	static BlockPos roll(ServerLevel level, BlockPos from) {
		return roll(level, from, java.util.Set.of());
	}

	/** @param used where somebody has started already */
	static BlockPos roll(ServerLevel level, BlockPos from, java.util.Set<BlockPos> used) {
		var source = level.getChunkSource();
		var state = source.getGeneratorState();
		var biomes = source.getGenerator().getBiomeSource().createUncachedResolver(source.randomState());
		var sets = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
		if (!(sets.getOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.VILLAGES).value().placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread)) return from;
		List<net.minecraft.world.level.ChunkPos> strong = sets.getOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.STRONGHOLDS).value().placement() instanceof net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement rings ? state.getRingPositionsFor(rings) : null;
		BlockPos best = from;
		double least = 1e9;
		long began = System.nanoTime();
		// All the villages near a stronghold, wherever that is. Only when there are none, those close by.
		java.util.Map<BlockPos, Double> near = new HashMap<>();
		int wide = spread.spacing();
		if (strong != null) for (var c : strong) for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
			BlockPos at = spread.getPotentialStructureChunk(state.getLevelSeed(), c.x() + i * wide, c.z() + j * wide).getMiddleBlockPosition(64);
			near.merge(at, Math.sqrt(c.getMiddleBlockPosition(64).distSqr(at)), Math::min);
		}
		else for (int i = -9; i <= 9; i++) for (int j = -9; j <= 9; j++) near.put(spread.getPotentialStructureChunk(state.getLevelSeed(), (from.getX() >> 4) + i * wide, (from.getZ() >> 4) + j * wide).getMiddleBlockPosition(64), 4000.0);
		for (var e : near.entrySet().stream().sorted(Map.Entry.comparingByValue()).toList()) {
			BlockPos at = e.getKey();
			double far = e.getValue();
			if (best != from && System.nanoTime() - began > 5_000_000_000L) break;
			far = Math.max(far, 250) + Math.sqrt(at.distSqr(from)) * 0.005;
			if (far + 280 >= least || used.stream().anyMatch(u -> u.atY(0).closerThan(at.atY(0), 500))) continue;
			var b = biomes.getNoiseBiome(at.getX() >> 2, 18, at.getZ() >> 2);
			if (!b.is(net.minecraft.tags.BiomeTags.HAS_VILLAGE_PLAINS) && !b.is(net.minecraft.tags.BiomeTags.HAS_VILLAGE_SAVANNA) && !b.is(net.minecraft.tags.BiomeTags.HAS_VILLAGE_TAIGA)) continue;
			int wood = 0, bad = 0;
			for (int x = -96; x <= 96; x += 24) for (int z = -96; z <= 96; z += 24) {
				b = biomes.getNoiseBiome(at.getX() + x >> 2, 18, at.getZ() + z >> 2);
				if (b.is(net.minecraft.tags.BiomeTags.IS_FOREST) || b.is(net.minecraft.tags.BiomeTags.IS_TAIGA) || b.is(net.minecraft.tags.BiomeTags.IS_SAVANNA)) wood++;
				if (b.is(net.minecraft.world.level.biome.Biomes.DESERT) || b.is(net.minecraft.tags.BiomeTags.IS_BADLANDS) || b.is(net.minecraft.tags.BiomeTags.IS_OCEAN)) bad++;
			}
			if (wood < 6 || bad > 16) continue;
			far += fort(level, at) * 3;
			if (far >= least) continue;
			far += rough(level, at);
			if (far >= least || !sure(level, at)) continue;
			least = far;
			best = new BlockPos(at.getX() + 44, 64, at.getZ() + 20);
		}
		dev.lockout.Lockout.LOGGER.info("Speedrun starts at {} with a score of {}, {} from there to the stronghold, {} in the nether, after {} ms", best.toShortString(), (int) least, near.getOrDefault(best.offset(-44, 0, -20), -1.0).intValue(), (int) fort(level, best.offset(-44, 0, -20)), (System.nanoTime() - began) / 1000000);
		return best;
	}

	/** The map says that there should be a fortress. This looks whether there really is one. */
	private static boolean sure(ServerLevel level, BlockPos at) {
		ServerLevel nether = level.getServer().getLevel(Level.NETHER);
		if (nether == null) return true;
		BlockPos in = new BlockPos(at.getX() / 8, 64, at.getZ() / 8), found = Runner.structure(nether, in, net.minecraft.world.level.levelgen.structure.BuiltinStructures.FORTRESS, 2);
		return found != null && Math.sqrt(found.atY(64).distSqr(in)) < 280;
	}

	/** Hills and water around the village cost everybody time, whatever he does there. */
	private static double rough(ServerLevel level, BlockPos at) {
		var source = level.getChunkSource();
		int sea = level.getSeaLevel(), mid = source.getGenerator().getFirstOccupiedHeight(at.getX(), at.getZ(), net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
		double cost = Math.max(0, mid - sea - 16) * 12;
		for (int x = -64; x <= 64; x += 32) for (int z = -64; z <= 64; z += 32) {
			int y = source.getGenerator().getFirstOccupiedHeight(at.getX() + x, at.getZ() + z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
			cost += Math.max(0, Math.abs(y - mid) - 2) * 5 + (y <= sea ? 16 : 0);
		}
		return cost;
	}

	/** How far it is over there from the portal to the next fortress, more or less. */
	private static double fort(ServerLevel level, BlockPos at) {
		ServerLevel nether = level.getServer().getLevel(Level.NETHER);
		if (nether == null) return 0;
		var set = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).getOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.NETHER_COMPLEXES).value();
		if (!(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread)) return 0;
		long seed = nether.getChunkSource().getGeneratorState().getLevelSeed();
		int all = set.structures().stream().mapToInt(net.minecraft.world.level.levelgen.structure.StructureSet.StructureSelectionEntry::weight).sum();
		BlockPos in = new BlockPos(at.getX() / 8, 64, at.getZ() / 8);
		double least = 600;
		BlockPos where = in;
		for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
			var c = spread.getPotentialStructureChunk(seed, (in.getX() >> 4) + i * spread.spacing(), (in.getZ() >> 4) + j * spread.spacing());
			var random = new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(0));
			random.setLargeFeatureSeed(seed, c.x(), c.z());
			int roll = random.nextInt(all);
			for (var e : set.structures()) {
				roll -= e.weight();
				if (roll >= 0) continue;
				if (e.structure().is(net.minecraft.world.level.levelgen.structure.BuiltinStructures.FORTRESS) && Math.sqrt(c.getMiddleBlockPosition(64).distSqr(in)) < least) {
					where = c.getMiddleBlockPosition(64);
					least = Math.sqrt(where.distSqr(in));
				}
				break;
			}
		}
		// And from there to where the endermen live.
		if (least > 260) return least + 420;
		var found = nether.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.WARPED_FOREST), where, 400, 32, 128);
		double blue = found == null ? 420 : Math.sqrt(found.getFirst().atY(64).distSqr(where));
		return Math.max(least, 70) + Math.max(blue, 60) * 0.8;
	}

	/** Whoever is furthest at the moment, in short words for a camera: tick, body, nobody, parts of the way, what he does, what he wants, where, which world, how many times he died, name, health. */
	Agent first() {
		for (Racer r : all) if (r.team == RUN) return r.agent;
		return null;
	}

	public String[] lead(int before) {
		Racer best = null;
		for (Racer r : all) if (r.team == RUN && !r.out && (best == null || r.splits.size() > best.splits.size() || r.id == before && r.splits.size() == best.splits.size())) best = r;
		if (best == null) return null;
		Agent a = best.agent;
		boolean there = a.body != null;
		return new String[]{"" + match.runningTicks(), "" + (there ? a.body.getId() : -1), "-1", "" + best.splits.size(), there ? a instanceof Runner r && r.age - r.bombs < 5 ? "bed" : a.human.doing : "away", a.state(), "" + a.pos.x, "" + a.pos.y, "" + a.pos.z, a.level.dimension().identifier().toString(), "" + best.id, there ? "" + (int) a.body.getHealth() : "0", String.join(",", best.splits.keySet())};
	}

	/** Stops everything for as long as a camera needs to arrive. */
	public void still(boolean on) {
		pace(on ? 0 : 3);
	}

	/** One of them, the way the people who watch see him. */
	private final class Racer implements Star {
		private final int id, team;
		private final Agent agent;
		private final Map<String, Integer> splits = new LinkedHashMap<>();
		private int kills, lives;
		private boolean out;

		Racer(int id, int team, Kind kind, int number, int rank) {
			this.id = id;
			this.team = team;
			ServerLevel w = match.server.overworld();
			Eyes eyes = new Eyes();
			agent = team == RUN ? new Runner(eyes, kind, number, w, Vec3.ZERO) : new Agent(eyes, kind, number, w, Vec3.ZERO);
			agent.rank = rank;
			agent.alias = name();
			if (team == RUN) agent.look = dev.lockout.events.Faces.skin(face());
			String many = match.settings.get("sr_lives");
			lives = team == HUNT || many.equals("endless") ? Integer.MAX_VALUE : Integer.parseInt(many);
		}

		@Override
		public int id() {
			return id;
		}

		@Override
		public int team() {
			return team;
		}

		@Override
		public Component name() {
			return Component.translatable("lockout.show.named", Names.of(id), Component.translatable("lockout.show.role." + role()));
		}

		@Override
		public String face() {
			return team == RUN ? "run_" + id % 5 : "amt_" + agent.kind.id;
		}

		@Override
		public String role() {
			return team == RUN ? "runner" : agent.kind.id;
		}

		@Override
		public String plan() {
			if (team == HUNT) return agent.plan.name().toLowerCase(java.util.Locale.ROOT);
			if (splits.containsKey("dragon")) return "home";
			if (splits.containsKey("end")) return "dragon";
			if (splits.containsKey("rods")) return "strong";
			if (splits.containsKey("nether")) return "rods";
			return splits.containsKey("iron") ? "portal" : "start";
		}

		@Override
		public String state() {
			return out ? "dead" : agent.state();
		}

		@Override
		public int skill() {
			return agent.skill();
		}

		@Override
		public int kills() {
			return kills;
		}

		@Override
		public int deaths() {
			return agent.deaths;
		}

		@Override
		public LivingEntity body() {
			return agent.body;
		}

		@Override
		public ServerLevel world() {
			return agent.level;
		}

		@Override
		public Vec3 at() {
			return agent.pos;
		}

		@Override
		public boolean out() {
			return out;
		}

		@Override
		public List<ItemStack> pockets() {
			return agent.pack.items;
		}

		@Override
		public ItemStack worn(EquipmentSlot slot) {
			return agent.body == null ? ItemStack.EMPTY : agent.body.getItemBySlot(slot);
		}

		@Override
		public Component mark() {
			LivingEntity to = agent instanceof Runner r ? r.foe : agent.prey();
			Star s = to == null ? null : owner(to);
			return s == null ? null : s.name();
		}

		@Override
		public void give(ItemStack stack) {
			agent.gain(stack);
			if (agent.body != null) agent.equip();
		}

		/** What he gets to know, and whom he tells. */
		private final class Eyes implements Agent.Crew {
			@Override
			public List<? extends LivingEntity> runners() {
				return bodies(RUN);
			}

			/** Every step counts, whether somebody looks or not. */
			@Override
			public List<ServerPlayer> watchers() {
				return List.of();
			}

			@Override
			public Vec3 last(LivingEntity runner, Level level) {
				return seen.getOrDefault(runner.getUUID(), Map.of()).get(level.dimension());
			}

			@Override
			public Vec3 entry(LivingEntity runner) {
				Vec3 at = entries.get(runner.getUUID());
				return at == null || worlds.get(runner.getUUID()) != runner.level() ? null : at;
			}

			@Override
			public Vec3 home() {
				return start;
			}

			@Override
			public ServerLevel world() {
				return match.server.overworld();
			}

			@Override
			public int level() {
				return agent == null || agent.rank < 0 ? 1 : agent.rank;
			}

			@Override
			public int wait(Agent a) {
				return Math.max(60, match.settings.getInt("sr_respawn") * 20);
			}

			@Override
			public void say(Agent a, String what) {
			}

			@Override
			public List<Agent> mates() {
				return team == HUNT ? hunters : runners;
			}

			@Override
			public List<? extends LivingEntity> foes(Agent a) {
				return team == RUN ? bodies(HUNT) : List.of();
			}

			@Override
			public void split(Agent a, String name, int ticks) {
				String shown = SPLITS.get(name);
				if (shown == null || splits.putIfAbsent(shown, match.runningTicks() - stopped) != null) return;
				news(icon(shown), "lockout.show.news.split", colored(Racer.this), Component.translatable("lockout.show.split." + shown), dev.lockout.manhunt.Race.time(splits.get(shown)));
				if (shown.equals("end") || shown.equals("dragon")) match.sound(SoundEvents.ENDER_DRAGON_GROWL, 0.6F, shown.equals("end") ? 1 : 0.7F);
				else match.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5F, 1.2F);
				if (shown.equals("dragon")) winner = Racer.this;
			}

			@Override
			public void finished(Agent a) {
				winner = Racer.this;
				split(a, "dragon", 0);
				Race.this.finish(RUN);
			}

			@Override
			public void died(Agent a, LivingEntity by, Component how) {
				news("skeleton_skull", how);
				LivingEntity killer = a.lastBy;
				Racer r = killer == null ? null : (Racer) owner(killer);
				if (r != null && r != Racer.this) r.kills++;
				fate.fallen(Racer.this, r);
				if (--lives > 0) return;
				out = true;
				runners.remove(agent);
				news("barrier", "lockout.show.news.out", colored(Racer.this));
			}
		}
	}

	private final List<Racer> all = new ArrayList<>();
	private final List<Agent> hunters = new ArrayList<>(), runners = new ArrayList<>();
	private final Map<UUID, Map<ResourceKey<Level>, Vec3>> seen = new HashMap<>();
	private final Map<UUID, Vec3> entries = new HashMap<>();
	private final Map<UUID, Level> worlds = new HashMap<>();
	private Vec3 start = Vec3.ZERO;
	private Racer winner;

	public Race(Match match) {
		super(match);
	}

	static String time(int ticks) {
		int s = ticks / 20;
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	private static String icon(String split) {
		return switch (split) {
			case "tools" -> "stone_pickaxe";
			case "iron" -> "iron_ingot";
			case "portal" -> "obsidian";
			case "nether" -> "netherrack";
			case "rods" -> "blaze_rod";
			case "strong" -> "ender_eye";
			case "end" -> "end_portal_frame";
			default -> "dragon_head";
		};
	}

	private List<LivingEntity> bodies(int team) {
		List<LivingEntity> list = new ArrayList<>();
		for (Racer r : all) if (r.team == team && !r.out && r.agent.body != null) list.add(r.agent.body);
		return list;
	}

	// ------------------------------------------------------------------ flow

	@Override
	public String spawnType() {
		return "same";
	}

	@Override
	public int roundTicks() {
		String limit = match.settings.get("sr_limit");
		return limit.equals("off") ? -1 : Integer.parseInt(limit) * 1200;
	}

	@Override
	public void begin() {
		List<Kind> deck = new ArrayList<>();
		for (int i = 1; i <= match.settings.getInt("sr_runners"); i++) recruit(RUN, i, draw(deck, "mixed"));
		deck.clear();
		for (int i = 1; i <= match.settings.getInt("sr_hunters"); i++) recruit(HUNT, i, draw(deck, i > dev.lockout.core.Settings.CUSTOM_BOTS ? "mixed" : match.settings.get("sr_h" + i + "_kind")));
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	private Kind draw(List<Kind> deck, String wanted) {
		if (!wanted.equals("mixed")) return Kind.of(wanted);
		if (deck.isEmpty()) {
			deck.addAll(List.of(Kind.values()));
			Collections.shuffle(deck, random);
		}
		return deck.removeFirst();
	}

	private void recruit(int team, int i, Kind kind) {
		String id = (team == RUN ? "sr_r" : "sr_h") + i, level = i > dev.lockout.core.Settings.CUSTOM_BOTS ? "same" : match.settings.get(id + "_level"), gear = i > dev.lockout.core.Settings.CUSTOM_BOTS ? "none" : match.settings.get(id + "_gear");
		if (level.equals("same")) level = match.settings.get(team == RUN ? "sr_level" : "sr_hlevel");
		int number = 1;
		for (Racer r : all) if (r.team == team && r.agent.kind == kind) number++;
		Racer r = new Racer(all.size(), team, kind, number, List.of("easy", "normal", "hard", "brutal").indexOf(level));
		for (ItemStack s : Outfit.kit(gear)) r.agent.pack.add(s);
		all.add(r);
		(team == HUNT ? hunters : runners).add(r.agent);
	}

	@Override
	public void enter(GameState state) {
		GameRules rules = match.server.getGameRules();
		if (state == GameState.COUNTDOWN) {
			rules.set(GameRules.ALLOW_ENTERING_NETHER_USING_PORTALS, true, match.server);
			rules.set(GameRules.MOB_GRIEFING, true, match.server);
			rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, match.server);
		}
		if (state == GameState.RUNNING) {
			List<ServerPlayer> people = match.participants();
			start = Vec3.atBottomCenterOf(people.isEmpty() ? BlockPos.ZERO : match.spawnOf(people.getFirst()));
			for (Racer r : all) r.agent.arrive(start, r.team == RUN ? 1 : 20 * match.settings.getInt("sr_start") + 20 + hunters.indexOf(r.agent) * 10);
			match.effect("show_go", new CompoundTag());
		}
	}

	@Override
	void play() {
		int now = match.runningTicks();
		for (Racer r : all) {
			if (r.out) continue;
			if (fate.holds(r)) continue;
			try {
				r.agent.tick();
			} catch (RuntimeException e) {
				dev.lockout.Lockout.LOGGER.error("Somebody in the race stumbled", e);
				if (r.agent.human != null) r.agent.human.forget();
			}
			if (r.team == RUN && r.agent.body != null) remember(r.agent.body);
		}
		if (now == 5) for (ServerPlayer p : match.online()) if (!all.isEmpty() && all.getFirst().body() != null) go(p, all.getFirst(), false);
		if (now % 20 != 0 || curtain >= 0) return;
		finale();
		if (all.stream().noneMatch(r -> r.team == RUN && !r.out)) finish(HUNT);
	}

	private void remember(LivingEntity b) {
		Level last = worlds.put(b.getUUID(), b.level());
		if (last != null && last != b.level()) entries.put(b.getUUID(), b.position());
		seen.computeIfAbsent(b.getUUID(), k -> new HashMap<>()).put(b.level().dimension(), b.position());
	}

	/** The dragon only shows up when somebody looks, and nobody should miss this anyhow. */
	private void finale() {
		for (Racer r : all) {
			if (r.team != RUN || r.out || r.agent.body == null || r.agent.level.dimension() != Level.END) continue;
			List<ServerPlayer> people = match.online();
			if (people.stream().anyMatch(p -> p.level() == r.agent.level)) return;
			for (ServerPlayer p : people) go(p, r, false);
			return;
		}
	}

	private void finish(int team) {
		if (curtain >= 0) return;
		Racer best = winner;
		if (best == null) for (Racer r : all) if (r.team == team && (best == null || r.kills > best.kills)) best = r;
		curtain(team, best);
	}

	@Override
	public void dragonDefeated() {
		for (Racer r : all) if (r.team == RUN && r.agent.body != null && r.agent.level.dimension() == Level.END) r.agent.crew.split(r.agent, "dragon", 0);
	}

	@Override
	public void timeUp(GameState state) {
		if (state.isPlaying()) finish(hunters.isEmpty() ? -1 : HUNT);
	}

	@Override
	public float harm(LivingEntity victim, DamageSource source, float amount) {
		Star v = owner(victim), by = owner(source.getEntity());
		if (v == null) return amount;
		if (curtain >= 0) return 0;
		return by != null && by != v && (by.team() == v.team() || fate.truce()) ? 0 : amount;
	}

	@Override
	public void onSetting(String id, String old) {
		if (id.startsWith("sr_")) match.markDirty();
	}

	@Override
	public void end() {
		super.end();
		for (Racer r : all) r.agent.remove();
		all.clear();
		hunters.clear();
		runners.clear();
	}

	// ------------------------------------------------------------------ for the screens

	@Override
	List<Racer> stars() {
		return all;
	}

	/** For the tests. */
	List<Agent> agents() {
		return all.stream().map(r -> r.agent).toList();
	}

	@Override
	void tell(CompoundTag tag) {
		tag.putString("kind", "race");
		if (winner != null && winner.splits.containsKey("dragon")) tag.putInt("time", winner.splits.get("dragon"));
		ListTag runs = new ListTag();
		var ops = match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		for (Racer r : all) {
			if (r.team != RUN) continue;
			CompoundTag t = new CompoundTag(), splits = new CompoundTag();
			t.putInt("id", r.id);
			ComponentSerialization.CODEC.encodeStart(ops, r.name()).result().ifPresent(x -> t.put("name", x));
			t.putString("face", r.face());
			t.putFloat("hp", r.health());
			t.putString("state", r.state());
			t.putBoolean("out", r.out);
			r.splits.forEach(splits::putInt);
			t.put("splits", splits);
			runs.add(t);
		}
		tag.put("runs", runs);
	}
}
