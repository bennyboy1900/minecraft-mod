package dev.lockout.manhunt;

import dev.lockout.test.Sweep;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Lets somebody play the whole game. gradlew runEventSweep -Ptrial=sprint.txt, LEVELS=0,3 for how good they are and
 * STAGE=melee, fresh, portal, nether, tall, strong or end for where they begin.
 */
public final class Sprint implements ModInitializer {
	private static final int MOST = Integer.getInteger("lockout.trial.ticks", 24000);
	private static final String STAGE = Objects.requireNonNullElse(System.getenv("STAGE"), "fresh");
	/** FINE=100,200: every tick of that part goes into the log. */
	private static final int[] FINE = System.getenv("FINE") == null ? null : java.util.Arrays.stream(System.getenv("FINE").split(",")).mapToInt(Integer::parseInt).toArray();
	private static final int TEAM = Integer.parseInt(Objects.requireNonNullElse(System.getenv("TEAM"), "1"));
	private static final int SHIFT = Integer.parseInt(Objects.requireNonNullElse(System.getenv("SHIFT"), "0"));
	private final String report = System.getProperty("lockout.trial");
	private final List<One> all = new ArrayList<>();
	/** With POOL=40 WIDTH=4 four of them run at the same time, each in his own corner of the world, until forty have. UNTIL=nether is where they stop. */
	private static final int POOL = Integer.parseInt(Objects.requireNonNullElse(System.getenv("POOL"), "0")), WIDTH = Integer.parseInt(Objects.requireNonNullElse(System.getenv("WIDTH"), "4"));
	private static final String UNTIL = Objects.requireNonNullElse(System.getenv("UNTIL"), "done");
	private final List<One> over = new ArrayList<>();
	private int next;
	private int ticks = -200;
	private long cost;

	private final class One implements Agent.Crew {
		final MinecraftServer server;
		final BlockPos home;
		final int rank;
		Runner agent;
		/** TEAM=3: so many of them play together. */
		final List<Agent> team = new ArrayList<>();
		boolean done;
		final java.util.Map<String, Integer> busy = new java.util.TreeMap<>();
		final StringBuilder trace = new StringBuilder(), splits = new StringBuilder();
		final ArrayDeque<String> recent = new ArrayDeque<>();

		One(MinecraftServer server, BlockPos home, int rank) {
			this.server = server;
			this.home = home;
			this.rank = rank;
		}

		public List<ServerPlayer> runners() {
			return List.of();
		}

		public List<ServerPlayer> watchers() {
			return List.of();
		}

		public Vec3 last(LivingEntity p, Level level) {
			return null;
		}

		public Vec3 entry(LivingEntity p) {
			return null;
		}

		public Vec3 home() {
			return Vec3.atBottomCenterOf(home);
		}

		public ServerLevel world() {
			return server.overworld();
		}

		public int level() {
			return rank;
		}

		public int wait(Agent a) {
			return 100;
		}

		public void say(Agent a, String what) {
		}

		public List<Agent> mates() {
			return team;
		}

		public void split(Agent a, String name, int t) {
			if (a != agent && !splits.toString().contains(name)) trace.append(" MATE").append(team.indexOf(a)).append(' ').append(name).append(' ').append(t);
			if (name.equals(UNTIL)) done = true;
			splits.append(name).append(' ').append(String.format("%d:%02d", t / 1200, t / 20 % 60)).append("  ");
		}

		public void finished(Agent a) {
			done = true;
		}

		public void died(Agent a, LivingEntity by, Component how) {
			splits.append("(died) ");
			trace.append("\n    ").append(ticks).append(" DIED ").append(how.getString()).append("\n      ").append(String.join("\n      ", recent)).append('\n');
		}

		void begin() {
			// Everybody starts in the morning.
			if (WIDTH == 1) server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + Objects.requireNonNullElse(System.getenv("CLOCK"), "1000"));
			Start start = start(server, home, STAGE);
			if (start.level.dimension() == Level.END) {
				start.level.getChunk(0, 0);
				for (int x = -5; x < 5; x++) for (int z = -5; z < 5; z++) start.level.getChunk(x, z);
				fresh(start.level);
			}
			agent = new Runner(this, Kind.values()[rank], 1, start.level, start.at);
			agent.logger = s -> {
				trace.append(' ').append(ticks).append(':').append(s);
				if (STAGE.equals("golem") && s.startsWith("golem down")) done = true;
			};
			if (STAGE.equals("golem")) {
				for (ItemStack s : List.of(new ItemStack(Items.WOODEN_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.STONE_SHOVEL), new ItemStack(Items.OAK_BOAT), new ItemStack(Items.COBBLESTONE, 40), new ItemStack(Items.BREAD, 8))) agent.pack.add(s);
				net.minecraft.world.entity.EntityTypes.IRON_GOLEM.spawn(start.level, start.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.offset(12, 0, 6)), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				return;
			}
			if (STAGE.equals("pour")) {
				// Everything in his bag, only the portal is missing. BUCKETS=1 or 2.
				for (ItemStack s : List.of(new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.WOODEN_PICKAXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.OAK_BOAT, 1), new ItemStack(Items.OAK_BOAT, 1), new ItemStack(Items.COBBLESTONE, 48), new ItemStack(Items.BREAD, 16), new ItemStack(Items.OAK_LOG, 10), new ItemStack(Items.FLINT_AND_STEEL), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.SHIELD), bed(), bed(), bed(), bed(), bed())) agent.pack.add(s);
				if (System.getenv("SPARK") != null) agent.pack.take(s -> s.is(Items.FLINT_AND_STEEL), 1);
				if (!"1".equals(System.getenv("BUCKETS"))) agent.pack.add(new ItemStack(Items.BUCKET));
				return;
			}
			team.add(agent);
			for (int i = 1; i < TEAM; i++) {
				Runner more = new Runner(this, Kind.values()[(rank + i) % Kind.values().length], i + 1, start.level, start.at);
				int n = i;
				more.logger = s -> trace.append(" M").append(n).append(' ').append(ticks).append(':').append(s);
				team.add(more);
				if (!STAGE.equals("fresh")) kit(more, STAGE);
			}
			if (STAGE.equals("fresh")) return;
			kit(agent, STAGE);
		}

		private static final String[] ROUNDS = {"wither_skeleton wither_skeleton wither_skeleton", "blaze blaze blaze", "blaze blaze blaze wither_skeleton wither_skeleton", "blaze blaze blaze blaze blaze"};
		private final List<net.minecraft.world.entity.Mob> foes = new ArrayList<>();
		private final java.util.Map<String, double[]> scores = new java.util.LinkedHashMap<>();
		private int round = -1, since, born, number;
		private BlockPos room;

		/** STAGE=melee: one fight after the other in a closed room, and how much of him is left afterwards. */
		void ring() {
			if (done) return;
			ServerLevel nether = server.getLevel(Level.NETHER);
			if (room == null) {
				room = new BlockPos(home.getX(), 60, home.getZ());
				for (int x = -1; x < 2; x++) for (int z = -1; z < 2; z++) nether.getChunk((room.getX() >> 4) + x, (room.getZ() >> 4) + z);
				nether.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(room), 3);
				for (BlockPos p : BlockPos.betweenClosed(room.offset(-7, -1, -7), room.offset(7, 6, 7))) {
					boolean wall = Math.abs(p.getX() - room.getX()) == 7 || Math.abs(p.getZ() - room.getZ()) == 7 || p.getY() == room.getY() - 1 || p.getY() == room.getY() + 6;
					nether.setBlock(p, (wall ? net.minecraft.world.level.block.Blocks.BEDROCK : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState(), 2);
				}
			}
			if (!nether.isPositionEntityTicking(room)) return;
			foes.removeIf(m -> !m.isAlive());
			boolean dead = round >= 0 && ticks - since > 20 && (agent.body == null || !agent.body.isAlive());
			if (round < 0 || foes.isEmpty() && agent.body != null || dead || ticks - since > 2400) {
				if (round >= 0) {
					double[] s = scores.computeIfAbsent(ROUNDS[round % ROUNDS.length], k -> new double[4]);
					s[0]++;
					if (dead) s[1]++;
					else s[2] += 20 - agent.body.getHealth();
					s[3] += ticks - since;
					trace.append('\n').append(ticks).append(' ').append(ROUNDS[round % ROUNDS.length]).append(dead ? " DEAD" : foes.isEmpty() ? " ok " + agent.body.getHealth() : " TIME").append(" after ").append(ticks - since);
					if (dead || !foes.isEmpty() || agent.body.getHealth() < 8) trace.append("\n   ").append(String.join("\n   ", recent));
				}
				recent.clear();
				foes.forEach(net.minecraft.world.entity.Entity::discard);
				foes.clear();
				round++;
				since = ticks;
				for (BlockPos p : BlockPos.betweenClosed(room.offset(-6, 0, -6), room.offset(6, 5, 6))) if (!nether.getBlockState(p).isAir()) nether.removeBlock(p, false);
				nether.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(room).inflate(8), e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
				if (agent.body != null) agent.body.discard();
				agent.body = null;
				agent.human = null;
				agent.pack.items.clear();
				agent.survivor.drop();
				agent.level = nether;
				agent.arrive(Vec3.atBottomCenterOf(room), 1);
				kit(agent, "fort");
				agent.pack.add(new ItemStack(Items.IRON_HELMET));
				agent.pack.add(new ItemStack(Items.IRON_BOOTS));
				int i = 0;
				for (String kind : ROUNDS[round % ROUNDS.length].split(" ")) {
					var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(kind));
					BlockPos at = room.offset(5 - 5 * (i % 3), 0, i++ % 2 == 0 ? 5 : -5);
					if (type.spawn(nether, at, net.minecraft.world.entity.EntitySpawnReason.SPAWNER) instanceof net.minecraft.world.entity.Mob m) {
						m.setPersistenceRequired();
						foes.add(m);
					}
				}
			}
			agent.tick();
			if (agent.body == null) return;
			for (var m : foes) if (m.getTarget() == null) m.setTarget(agent.body);
			if (ticks % 5 != 0) return;
			StringBuilder who = new StringBuilder();
			for (var m : foes) who.append(String.format(" %s %.1f/%.0f", m.getType().toShortString(), m.distanceTo(agent.body), m.getHealth()));
			recent.add(ticks - since + " " + agent.human.doing + " " + agent.state() + " hp " + (int) agent.body.getHealth() + who);
			if (recent.size() > 40) recent.removeFirst();
		}

		String card() {
			StringBuilder out = new StringBuilder();
			scores.forEach((k, s) -> out.append(String.format("CARD %-50s rounds %3.0f dead %3.0f lost %.1f ticks %.0f%n", k, s[0], s[1], s[2] / Math.max(1, s[0] - s[1]), s[3] / s[0])));
			return out.toString();
		}

		void tick() {
			if (done) return;
			agent.tick();
			for (Agent a : team) if (a != agent) {
				a.tick();
				if (a.body != null && ticks % 400 == 0) trace.append("\n      M").append(team.indexOf(a)).append(' ').append(a.human.doing).append(' ').append(a.state()).append(' ').append(a.body.blockPosition().toShortString()).append(" hp ").append((int) a.health()).append(" gave ").append(a.squad.given).append(" saved ").append(a.squad.saved).append("\n      ");
			}
			if (agent.body == null) return;
			if (agent.level.dimension() == Level.END) {
				// She only shows up when somebody looks.
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				if (p.gameMode() != GameType.SPECTATOR) p.setGameMode(GameType.SPECTATOR);
				if (p.level() != agent.level || p.distanceTo(agent.body) > 30) p.teleportTo(agent.level, agent.pos.x, agent.pos.y + 12, agent.pos.z, Set.<Relative>of(), 0, 0, true);
			}
			busy.merge(agent.human.doing, 1, Integer::sum);
			if (FINE != null && ticks - born >= FINE[0] && ticks - born < FINE[1]) {
				var b = agent.body;
				String way = agent.human.way(), mood = agent.human.mood();
				if (agent.human.digging() && mood.contains("breaks")) way = mood.substring(mood.indexOf("breaks") + 7) + " with " + b.getMainHandItem().getItem();
				trace.append(String.format("%n F%d %s %s %.2f %.2f %.2f v %.2f %.2f %.2f %s %s | %s", ticks - born, agent.human.doing, agent.state(), b.getX(), b.getY(), b.getZ(), b.getDeltaMovement().x, b.getDeltaMovement().y, b.getDeltaMovement().z, b.onGround() ? "g" : "a", b.horizontalCollision ? "c" : "-", way.replaceAll("Step\\[pos=BlockPos\\{|x=|y=|z=|\\}|move=| ", "").substring(0, Math.min(90, way.replaceAll("Step\\[pos=BlockPos\\{|x=|y=|z=|\\}|move=| ", "").length()))));
			}
			if (ticks % 40 == 0 && agent.level.dimension() == Level.NETHER && (STAGE.equals("tall") || splits.indexOf("heap") >= 0) && agent.body != null) {
				var me = agent.body;
				int near = 0, seen = 0, mad = 0, low = 0;
				double least = 99;
				for (var e : agent.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Enderman.class, me.getBoundingBox().inflate(44, 20, 44))) {
					near++;
					if (agent.human.sees(e)) seen++;
					if (e.getTarget() == me) mad++;
					if (Math.abs(e.getY() - me.getY()) < 4) low++;
					least = Math.min(least, e.distanceTo(me));
				}
				trace.append(String.format("%n TALL %d %s/%s pearls %d hp %.0f bl %d near %d seen %d mad %d level %d least %.0f at %s", ticks, agent.human.doing, agent.state(), agent.pack.count(net.minecraft.world.item.Items.ENDER_PEARL), me.getHealth(), agent.human.blocks, near, seen, mad, low, least, me.blockPosition().toShortString()));
			}
			if (ticks % 5 != 0) return;
			var b = agent.body;
			String way = agent.human.way();
			recent.add(ticks + " " + agent.human.doing + " " + agent.state() + String.format(" %.1f %.1f %.1f", b.getX(), b.getY(), b.getZ()) + " hp " + (int) b.getHealth() + " meals " + agent.survivor.meals() + " blocks " + agent.human.blocks + " " + (way.length() > 120 ? way.substring(0, 120) : way));
			if (recent.size() > 24) recent.removeFirst();
			if (ticks % 400 == 0) trace.append("\n      ").append(recent.peekLast()).append(' ').append(agent.human.mood()).append("\n      BUSY ").append(busy).append("\n      ");
			if (ticks % 400 == 0) busy.clear();
		}
	}

	private record Start(ServerLevel level, Vec3 at) {
	}

	/** Everybody gets a dragon and ten crystals of his own. */
	private static void fresh(ServerLevel end) {
		try {
			end.getEntitiesOfClass(net.minecraft.world.entity.boss.enderdragon.EndCrystal.class, new net.minecraft.world.phys.AABB(-80, 0, -80, 80, 200, 80)).forEach(net.minecraft.world.entity.Entity::discard);
			for (var s : net.minecraft.world.level.levelgen.feature.EndSpikeFeature.getSpikesForLevel(end)) {
				var c = new net.minecraft.world.entity.boss.enderdragon.EndCrystal(end, s.getCenterX() + 0.5, s.getHeight() + 1, s.getCenterZ() + 0.5);
				end.addFreshEntity(c);
			}
			for (BlockPos p : BlockPos.betweenClosed(-3, 55, -3, 3, 75, 3)) if (end.getBlockState(p).is(net.minecraft.world.level.block.Blocks.END_PORTAL)) end.removeBlock(p, false);
			var d = end.getDragons().stream().filter(LivingEntity::isAlive).findFirst().orElse(null);
			if (d != null) {
				d.setHealth(200);
				return;
			}
			var fight = end.getDragonFight();
			if (fight == null || end.getServer().getTickCount() < 400 && !fight.hasPreviouslyKilledDragon()) return;
			var make = fight.getClass().getDeclaredMethod("createNewDragon");
			make.setAccessible(true);
			make.invoke(fight);
			var killed = fight.getClass().getDeclaredField("dragonKilled");
			killed.setAccessible(true);
			killed.set(fight, false);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	/** Where somebody begins who wants to run only that part of it. */
	private static Start start(MinecraftServer server, BlockPos home, String stage) {
		ServerLevel w = server.overworld();
		BlockPos p = Agent.place(w, home, 6);
		Vec3 at = Vec3.atBottomCenterOf(p == null ? w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, home) : p);
		if (stage.equals("nether") || stage.equals("fort") || stage.equals("tall") || stage.equals("end") || stage.equals("bare") || stage.equals("bow")) {
			w = server.getLevel(stage.equals("end") || stage.equals("bare") || stage.equals("bow") ? Level.END : Level.NETHER);
			at = stage.equals("end") || stage.equals("bare") || stage.equals("bow") ? new Vec3(100.5, 49, 0.5) : new Vec3(home.getX() / 8, 70, home.getZ() / 8);
		}
		if (stage.equals("fort")) {
			BlockPos f = Runner.structure(w, BlockPos.containing(at), net.minecraft.world.level.levelgen.structure.BuiltinStructures.FORTRESS, 20);
			w.getChunk(f);
			for (var piece : Runner.pieces(w, net.minecraft.world.level.levelgen.structure.BuiltinStructures.FORTRESS, f)) if (piece instanceof net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces.MonsterThrone) {
				BlockPos c = piece.getBoundingBox().getCenter();
				for (int x = -2; x < 3; x++) for (int z = -2; z < 3; z++) w.getChunk((c.getX() >> 4) + x, (c.getZ() >> 4) + z);
				for (BlockPos q : BlockPos.betweenClosed(c.offset(-4, -5, -4), c.offset(4, 5, 4))) if (w.getBlockState(q).is(net.minecraft.world.level.block.Blocks.SPAWNER)) {
					for (BlockPos o : BlockPos.betweenClosed(q.offset(-3, -2, -3), q.offset(3, 0, 3))) if (w.getBlockState(o).isAir() && w.getBlockState(o.above()).isAir() && w.getBlockState(o.below()).isSolidRender()) at = Vec3.atBottomCenterOf(o);
				}
			}
		} else if (w.dimension() == Level.NETHER) {
			// Somewhere with ground.
			BlockPos o = BlockPos.containing(at);
			if (stage.equals("tall")) {
				var blue = w.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.WARPED_FOREST), o, 1600, 32, 64);
				if (blue != null) o = blue.getFirst();
			}
			for (int i = 0; i < 400; i++) {
				BlockPos q = o.offset(w.getRandom().nextInt(120) - 60, w.getRandom().nextInt(50) - 25, w.getRandom().nextInt(120) - 60);
				w.getChunk(q);
				if (!w.getBlockState(q).isAir() || !w.getBlockState(q.above()).isAir() || !w.getBlockState(q.below()).isSolidRender()) continue;
				at = Vec3.atBottomCenterOf(q);
				break;
			}
		}
		return new Start(w, at);
	}

	/** And what he would have in his bag by then. */
	private static void kit(Agent agent, String part) {
		// bare: the end without a single bed.
		String stage = part.equals("bare") || part.equals("bow") ? "end" : part;
		for (ItemStack s : List.of(new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.STONE_AXE), new ItemStack(Items.SHIELD), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.BUCKET), new ItemStack(Items.FLINT_AND_STEEL), new ItemStack(Items.OAK_BOAT), new ItemStack(Items.OAK_BOAT),
				new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 12), bed(), bed(), bed(), bed(), bed(), bed(), bed(), bed())) agent.pack.add(s);
		if (stage.equals("end")) for (int i = 0; i < 2; i++) agent.pack.add(new ItemStack(Items.COBBLESTONE, 48));
		if (part.equals("bow")) {
			agent.pack.add(new ItemStack(Items.BOW));
			agent.pack.add(new ItemStack(Items.ARROW, 48));
		}
		int beds = Integer.parseInt(Objects.requireNonNullElse(System.getenv("BUNKS"), "8"));
		for (int i = 0, n = 0; i < agent.pack.items.size(); i++) if (agent.pack.items.get(i).is(net.minecraft.tags.ItemTags.BEDS) && ++n > beds) agent.pack.items.remove(i--);
		if (System.getenv("NOBOAT") != null) agent.pack.items.removeIf(i -> i.is(net.minecraft.tags.ItemTags.BOATS));
		if (part.equals("bare")) agent.pack.items.removeIf(i -> i.is(net.minecraft.tags.ItemTags.BEDS));
		if (stage.equals("tall") || stage.equals("strong")) agent.pack.add(new ItemStack(Items.BLAZE_ROD, 7));
		if (stage.equals("strong")) agent.pack.add(new ItemStack(Items.ENDER_PEARL, 14));
	}

	/** For films: puts whoever is in front in the running race where that part begins. */
	public static void leg(MinecraftServer server, String stage) {
		if (!(dev.lockout.game.Match.of(server).mode() instanceof Race race)) return;
		Agent a = race.first();
		BlockPos home = BlockPos.containing(a.pos);
		if (a.level.dimension() != Level.OVERWORLD) home = new BlockPos(home.getX() * 8, 64, home.getZ() * 8);
		Start start = start(server, home, stage);
		if (a.body != null) a.body.discard();
		a.body = null;
		a.human = null;
		a.pack.items.clear();
		a.survivor.drop();
		a.level = start.level;
		a.arrive(start.at, 4);
		kit(a, stage);
	}

	private static ItemStack bed() {
		return new ItemStack(Survivor.block("minecraft:red_bed"));
	}

	private final java.util.Set<BlockPos> used = new java.util.HashSet<>();

	/** Somewhere nobody has been yet, far away from all the others. */
	private void fresh(MinecraftServer server) {
		int n = next++ + SHIFT, ring = (int) Math.ceil((Math.sqrt(n + 1) - 1) / 2), side = Math.max(1, 2 * ring), at = n - (2 * ring - 1) * (2 * ring - 1), x = 0, z = 0;
		if (ring > 0) {
			int leg = at / side, along = at % side - ring + 1;
			x = leg == 0 ? ring : leg == 1 ? -along : leg == 2 ? -ring : along;
			z = leg == 0 ? along : leg == 1 ? ring : leg == 2 ? -along : -ring;
		}
		BlockPos o = new BlockPos(x * 5600 + 300, 64, z * 5600 + 200);
		if (List.of("fresh", "nether", "fort", "tall", "strong").contains(STAGE)) {
			// Every run in a village of its own, or the second one finds empty chests and no golem.
			BlockPos from = o;
			for (int i = 0; i < 12; i++) {
				o = Race.roll(server.overworld(), from.offset(i * 1900 * (i % 2 == 0 ? 1 : -1), 0, i * 2300 * (i % 4 < 2 ? 1 : -1)), used);
				if (used.add(o)) break;
			}
		}
		int[] ranks = java.util.Arrays.stream(Objects.requireNonNullElse(System.getenv("LEVELS"), "3").split(",")).mapToInt(Integer::parseInt).toArray();
		One one = new One(server, o, ranks[n % ranks.length]);
		one.number = n;
		one.born = -1;
		all.add(one);
		server.overworld().getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(o), 5);
	}

	private static final java.util.Map<net.minecraft.world.level.Level, List<net.minecraft.world.phys.Vec3>> near = new java.util.HashMap<>();

	/** Mobs far away from every runner of a pool. The dragon and what flies through the air go on. */
	public static boolean rests(net.minecraft.world.entity.Entity e) {
		if (near.isEmpty() || !(e instanceof net.minecraft.world.entity.Mob) || e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon || e.level().dimension() == net.minecraft.world.level.Level.END) return false;
		// Cows do nothing for him until he stands next to them, and what sits in some cave deep below him does not either.
		double far = e instanceof net.minecraft.world.entity.animal.Animal ? 18 : e.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER && e.level().dimension() == net.minecraft.world.level.Level.OVERWORLD && !(e instanceof net.minecraft.world.entity.monster.Enderman) ? 26 : 48;
		for (var at : near.getOrDefault(e.level(), List.of())) if (at.distanceToSqr(e.position()) < far * far) return false;
		return true;
	}

	private void pool(MinecraftServer server) {
		near.clear();
		for (One one : all) {
			if (one.agent == null || one.agent.pos == null || one.agent.level == null) continue;
			near.computeIfAbsent(one.agent.level, k -> new ArrayList<>()).add(one.agent.pos);
			for (Agent a : one.team) near.computeIfAbsent(a.level, k -> new ArrayList<>()).add(a.pos);
		}
		for (One one : List.copyOf(all)) {
			if (one.born < 0) {
				if (!server.overworld().isPositionEntityTicking(one.home)) continue;
				one.born = ticks;
				one.begin();
				server.overworld().getChunkSource().removeTicketWithRadius(TicketType.FORCED, ChunkPos.containing(one.home), 5);
				continue;
			}
			one.tick();
			if (!one.done && ticks - one.born < MOST) continue;
			all.remove(one);
			over.add(one);
			server.overworld().getChunkSource().removeTicketWithRadius(TicketType.FORCED, ChunkPos.containing(one.home), 5);
			for (Agent a : one.team) if (a.body != null) a.body.discard();
			if (one.agent.body != null) one.agent.body.discard();
			StringBuilder line = new StringBuilder("RUN " + one.number + " level " + one.rank + (one.done ? " done " : " LATE ") + (ticks - one.born) + " deaths " + one.agent.deaths + " team deaths " + one.team.stream().mapToInt(a -> a.deaths).sum() + " gifts " + one.team.stream().mapToInt(a -> a.squad.given).sum() + " helped " + one.team.stream().mapToInt(a -> a.squad.saved).sum() + " | ");
			((Runner) one.agent).splits().forEach((k, v) -> line.append(k).append(' ').append(v).append(' '));
			try {
				Files.writeString(Path.of(report), line + "\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
				Files.writeString(Path.of(report.replace(".txt", "-" + one.number + ".log")), line + "\n  " + one.trace);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		while (all.size() < WIDTH && next < POOL) fresh(server);
		if (!all.isEmpty()) return;
		ticks = Integer.MIN_VALUE;
		server.halt(false);
	}

	@Override
	public void onInitialize() {
		if (report != null && report.contains("sprint")) ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (ticks == -200) {
			server.tickRateManager().requestGameToSprint(1000000);
			var biomes = level.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(level.getChunkSource().randomState());
			String[] levels = Objects.requireNonNullElse(System.getenv("LEVELS"), "3").split(",");
			for (int i = 0; i < levels.length && POOL == 0; i++) {
				BlockPos o = new BlockPos(200 + (i + SHIFT) * 500, 64, 300 - (i + SHIFT) * 250);
				for (int t = 0; t < 80; t++, o = o.offset(40, 0, 30)) {
					var b = biomes.getNoiseBiome(o.getX() >> 2, 16, o.getZ() >> 2);
					if (!b.is(BiomeTags.IS_OCEAN) && !b.is(BiomeTags.IS_RIVER) && !b.is(BiomeTags.IS_BEACH)) break;
				}
				if (STAGE.equals("fresh")) o = Race.roll(level, o);
				all.add(new One(server, o, Integer.parseInt(levels[i])));
				level.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(o), 5);
			}
			Sweep.company(server, 1);
		}
		if (ticks == -1 && !all.stream().allMatch(o -> level.isPositionEntityTicking(o.home))) return;
		if (++ticks < 0) {
			server.getPlayerList().getPlayers().forEach(p -> p.setHealth(20));
			return;
		}
		if (POOL > 0) {
			pool(server);
			return;
		}
		if (ticks == 0) for (One one : all) one.begin();
		long t = System.nanoTime();
		for (One one : all) if (STAGE.equals("melee")) one.ring();
		else one.tick();
		cost += System.nanoTime() - t;
		boolean end = ticks >= MOST || all.stream().allMatch(o -> o.done);
		if (ticks % 1000 != 0 && !end) return;
		StringBuilder out = new StringBuilder();
		for (One one : all) out.append("== level ").append(one.rank).append(" from ").append(one.home.toShortString()).append(one.done ? " FINISHED " : " ").append(one.splits).append(" deaths ").append(one.agent.deaths).append(" at ").append(BlockPos.containing(one.agent.pos).toShortString()).append(' ').append(one.agent.level.dimension().identifier().getPath()).append(' ').append(one.agent.pack.items).append("\n").append(one.card()).append("  ").append(one.trace).append('\n');
		out.append("TICKS ").append(ticks).append(' ').append(cost / Math.max(1, ticks) / 1000).append(" us a tick\n");
		try {
			Files.writeString(Path.of(report), out);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		if (!end) return;
		ticks = Integer.MIN_VALUE;
		server.halt(false);
	}
}
