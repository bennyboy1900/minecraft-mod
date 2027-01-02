package dev.lockout.manhunt;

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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** Lets every kind of hunter start with nothing in the real world. gradlew runEventSweep -Ptrial=report.txt writes down how far they get. */
public final class Trial implements ModInitializer {
	private static final int MOST = Integer.getInteger("lockout.trial.ticks", 9000);
	/** 0 to 3, from easy to brutal. */
	private static final int LEVEL = Integer.parseInt(java.util.Objects.requireNonNullElse(System.getenv("LEVEL"), "1"));
	/** TEAM=1: all of them start in the same place and know each other, and every now and then one of them is in trouble. */
	private static final boolean TEAM = System.getenv("TEAM") != null;
	/** GRAVE=1: each of them dies with something else in his pockets. Which of it is worth going back for? */
	private static final boolean GRAVE = System.getenv("GRAVE") != null;
	private final String report = System.getProperty("lockout.trial");
	private final List<One> all = new ArrayList<>();
	private int ticks = -200;
	private long cost, most;

	private final class One implements Agent.Crew {
		private final BlockPos home;
		private Agent agent;
		private final StringBuilder trace = new StringBuilder();
		private String gear = "";
		private final java.util.ArrayDeque<String> recent = new java.util.ArrayDeque<>();
		private int same;
		private String doing = "";
		private final MinecraftServer server;

		One(MinecraftServer server, BlockPos home) {
			this.server = server;
			this.home = home;
		}

		@Override
		public List<ServerPlayer> runners() {
			return List.of();
		}

		@Override
		public List<ServerPlayer> watchers() {
			return List.of();
		}

		@Override
		public Vec3 last(net.minecraft.world.entity.LivingEntity runner, Level level) {
			return null;
		}

		@Override
		public Vec3 entry(net.minecraft.world.entity.LivingEntity runner) {
			return null;
		}

		@Override
		public Vec3 home() {
			return Vec3.atBottomCenterOf(home);
		}

		@Override
		public ServerLevel world() {
			return server.overworld();
		}

		@Override
		public int level() {
			return LEVEL;
		}

		@Override
		public List<Agent> mates() {
			return TEAM ? all.stream().map(o -> o.agent).filter(java.util.Objects::nonNull).toList() : List.of();
		}

		@Override
		public int wait(Agent agent) {
			return 100;
		}

		@Override
		public void say(Agent agent, String what) {
		}

		@Override
		public void died(Agent agent, LivingEntity by, Component how) {
			trace.append("\n    ").append(ticks).append(" DIED ").append(how.getString()).append("\n      ").append(String.join("\n      ", recent)).append("\n");
		}

		private String level(BlockPos p) {
			return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(agent.level.getBlockState(p).getBlock()).getPath();
		}

		void tick() {
			agent.tick();
			if (agent.body == null) return;
			String now = agent.pack.items.stream().filter(s -> s.isDamageableItem() || s.is(net.minecraft.world.item.Items.WATER_BUCKET)).map(s -> s.getItem().toString().replace("minecraft:", "")).sorted().distinct().toList()
					+ " " + Agent.ARMOR.stream().map(s -> agent.body.getItemBySlot(s)).filter(s -> !s.isEmpty()).map(s -> s.getItem().toString().replace("minecraft:", "")).toList() + " " + agent.body.getOffhandItem().getItem().toString().replace("minecraft:", "");
			if (!now.equals(gear)) trace.append("\n    ").append(ticks).append(' ').append(gear = now).append("\n      ");
			if (ticks % 5 == 0) {
				var b = agent.body;
				recent.add(ticks + " " + agent.human.doing + " " + agent.state() + String.format(" %.1f %.1f %.1f", b.getX(), b.getY(), b.getZ()) + " air " + b.getAirSupply() + " hp " + b.getHealth() + " fall " + (int) b.fallDistance + " in " + level(b.blockPosition()) + "/" + level(b.blockPosition().above()) + "/" + level(b.blockPosition().above(2)) + " blocks " + agent.human.blocks + " " + (agent.human.way().length() > 140 ? agent.human.way().substring(0, 140) : agent.human.way()));
				if (recent.size() > 60) recent.removeFirst();
			}
			String only = System.getenv("TRIAL_PATH");
			if (only != null && only.equals(agent.kind.id) && ticks % 10 == 0) Trial.this.say(ticks + " " + agent.human.doing + " " + agent.state() + " " + agent.body.position() + " pitch " + (int) agent.body.getXRot() + " hand " + agent.body.getMainHandItem() + " blocks " + agent.human.blocks + " " + agent.human.way());
			if (ticks % 200 == 0) {
				String here = agent.human.doing + "@" + agent.body.blockPosition().toShortString().replace(" ", "");
				if (here.equals(doing)) trace.append(" STILL(").append(here).append(")\n      ").append(recent.peekLast()).append(" ").append(agent.human.mood()).append("\n      ");
				doing = here;
			}
		}
	}

	@Override
	public void onInitialize() {
		if (report != null && !report.contains("chase") && !report.contains("sprint") && !report.contains("battle")) ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (ticks == -200) {
			server.tickRateManager().requestGameToSprint(1000000);
			var biomes = level.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(level.getChunkSource().randomState());
			for (int i = 0; i < Kind.values().length; i++) {
				BlockPos o = new BlockPos(2000 + (TEAM ? 0 : i * 900), 64, 1000);
				// Dry land, as every round begins.
				for (int t = 0; t < 80; t++, o = o.offset(70, 0, 50)) {
					var b = biomes.getNoiseBiome(o.getX() >> 2, 16, o.getZ() >> 2);
					if (!b.is(BiomeTags.IS_OCEAN) && !b.is(BiomeTags.IS_RIVER) && !b.is(BiomeTags.IS_BEACH)) break;
				}
				One one = new One(server, o);
				one.trace.append(biomes.getNoiseBiome(o.getX() >> 2, 16, o.getZ() >> 2).unwrapKey().map(k -> k.identifier().getPath()).orElse("?"));
				all.add(one);
				level.getChunkSource().addTicketWithRadius(TicketType.FORCED, ChunkPos.containing(o), 5);
			}
		}
		if (ticks == -1 && !all.stream().allMatch(o -> level.isPositionEntityTicking(o.home.offset(40, 0, 40)) && level.isPositionEntityTicking(o.home.offset(-40, 0, -40)))) return;
		if (++ticks < 0) return;
		if (ticks == 0) {
			for (int i = 0; i < all.size(); i++) {
				One one = all.get(i);
				BlockPos p = Agent.place(level, one.home, 6);
				one.agent = new Agent(one, Kind.values()[i], 1, level, p == null ? Vec3.atBottomCenterOf(level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, one.home)) : Vec3.atBottomCenterOf(p));
				one.agent.logger = s -> {
					one.trace.append(' ').append(ticks).append(':').append(s);
				};
			}
		}
		long t = System.nanoTime();
		for (One one : all) one.tick();
		t = System.nanoTime() - t;
		cost += t;
		most = Math.max(most, t);
		if (TEAM) trouble(level);
		if (GRAVE) graves(level);
		if (ticks < MOST) return;
		if (TEAM) for (One one : all) say(one.agent.kind.id + " gave " + one.agent.squad.given + " helped " + one.agent.squad.saved + " covered " + one.agent.squad.covered);
		for (One one : all) say(one.agent.kind.id + " " + one.trace + "\n    PACK " + one.agent.pack.items + " health " + one.agent.health() + " at " + BlockPos.containing(one.agent.pos).toShortString() + " deaths " + one.agent.deaths + "\n");
		say("DONE " + cost / ticks / 1000 + " us a tick for all, longest " + most / 1000000 + " ms");
		ticks = Integer.MIN_VALUE;
		server.halt(false);
	}

	private void graves(ServerLevel level) {
		if (ticks != 60 && ticks != 64 && ticks != 70) return;
		var iron = List.of(net.minecraft.world.item.Items.IRON_CHESTPLATE, net.minecraft.world.item.Items.IRON_LEGGINGS, net.minecraft.world.item.Items.IRON_SWORD, net.minecraft.world.item.Items.IRON_PICKAXE);
		var wood = List.of(net.minecraft.world.item.Items.WOODEN_PICKAXE, net.minecraft.world.item.Items.WOODEN_SWORD, net.minecraft.world.item.Items.STICK);
		var stone = List.of(net.minecraft.world.item.Items.STONE_PICKAXE, net.minecraft.world.item.Items.STONE_SWORD, net.minecraft.world.item.Items.COBBLESTONE);
		var gems = List.of(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE, net.minecraft.world.item.Items.DIAMOND_SWORD);
		List<List<net.minecraft.world.item.Item>> bags = List.of(wood, iron, iron, stone, gems, iron);
		List<String> what = List.of("wood, 50 away", "iron, 50 away", "iron in lava", "stone, 15 away", "diamond, walled in", "iron, but taken away");
		for (int i = 0; i < all.size(); i++) {
			One one = all.get(i);
			if (ticks == 60) {
				BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, one.home.offset(i == 3 ? 15 : 50, 0, 0));
				one.agent.survivor.drop();
				one.agent.body.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
				one.agent.pos = one.agent.body.position();
				one.agent.pack.items.clear();
				for (var item : bags.get(i)) one.agent.pack.add(new net.minecraft.world.item.ItemStack(item));
				one.trace.append("\n  CASE ").append(what.get(i));
				if (i == 2) level.setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState());
			} else if (ticks == 64) one.agent.die();
			else {
				BlockPos at = one.agent.grave == null ? null : one.agent.grave.pos();
				if (at == null) continue;
				if (i == 4) for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, -3, -3), at.offset(3, 4, 3)))
					if (Math.abs(p.getX() - at.getX()) == 3 || Math.abs(p.getZ() - at.getZ()) == 3 || p.getY() == at.getY() - 3 || p.getY() == at.getY() + 4) level.setBlockAndUpdate(p.immutable(), net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState());
				if (i == 5) level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(6)).forEach(net.minecraft.world.entity.Entity::discard);
			}
		}
	}

	private void trouble(ServerLevel level) {
		if (ticks % 600 == 300) {
			One one = all.get(ticks / 600 % all.size());
			if (one.agent.body == null) return;
			one.agent.body.setHealth(12);
			var z = net.minecraft.world.entity.EntityTypes.HUSK.spawn(level, one.agent.body.blockPosition().offset(2, 0, 0), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			if (z != null) z.setTarget(one.agent.body);
			one.trace.append(' ').append(ticks).append(":TROUBLE");
		}
		if (ticks % 600 == 0 && ticks > 0) {
			// One loses everything, one has too much.
			Agent poor = all.get(ticks / 600 % all.size()).agent, rich = all.get((ticks / 600 + 1) % all.size()).agent;
			poor.pack.items.clear();
			for (net.minecraft.world.item.Item i : List.of(net.minecraft.world.item.Items.STONE_PICKAXE, net.minecraft.world.item.Items.STONE_PICKAXE, net.minecraft.world.item.Items.IRON_SWORD, net.minecraft.world.item.Items.DIAMOND_SWORD, net.minecraft.world.item.Items.IRON_BOOTS, net.minecraft.world.item.Items.DIAMOND_BOOTS)) rich.pack.add(new net.minecraft.world.item.ItemStack(i));
			rich.pack.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 12));
			one(poor).trace.append(' ').append(ticks).append(":POOR");
			one(rich).trace.append(' ').append(ticks).append(":RICH");
		}
	}

	private One one(Agent a) {
		return all.stream().filter(o -> o.agent == a).findFirst().orElseThrow();
	}

	private void say(String line) {
		try {
			Files.writeString(Path.of(report), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
