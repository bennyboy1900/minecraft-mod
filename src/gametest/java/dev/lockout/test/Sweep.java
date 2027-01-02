package dev.lockout.test;

import com.mojang.authlib.GameProfile;
import dev.lockout.Lockout;
import dev.lockout.core.GameState;
import dev.lockout.events.EventsMode;
import dev.lockout.events.Run;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import dev.lockout.net.ActionPayload;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Runs through every random event on a dedicated server, as fast as it can, with a few players that press everything at random.
 * After each event it looks whether anything was left behind. See docs/bauen.md for how to start it.
 */
public final class Sweep implements ModInitializer {
	private static final int SETTLE = 60, MOST_TICKS = 5000;
	private static final long MOST_MILLIS = 60_000;
	/** What the client may send during an event. */
	private static final String[] ACTIONS = {"mic_ready", "say", "say 0:12 50:3", "say 1:1", "say 41:20", "say 87:2", "say 88:1", "say 89:2", "say 90:30", "say 91:10 92:10", "air", "bet_back", "bet_pass", "bet_place", "bomb", "chair_pick", "crash", "defend", "dig", "doener", "flap", "gene", "gene", "gene_no",
			"hero_belt", "legs", "mime", "mixer0", "mixer3", "mog", "mog", "mog_pick", "mog_skip", "out", "point", "portal", "ray", "scooter_bell", "skill", "slice", "slot", "steal", "tempo", "vote", "wall", "hands 20.0 -10.0",
			"swing", "sneak", "sneak", "jump", "answer", "g_bet", "g_out", "ban", "up", "down", "drift", "horn", "charge", "beam", "ulti", "shotgun 20.0 80.0", "shotgun x y", "prism", "prism", "rail 0.0 40.0", "rail x y", "sniper 20.0 -20.0", "sniper x y", "sniper_load", "glock 20.0 10.0", "glock x y", "nonsense",
			"nano_task", "nano_task", "nano_task", "nano_groups", "nano_look", "nano_find:minecraft:diamond", "nano_find:minecraft:porkchop", "nano_find:nonsense"};

	record Bot(String name, EmbeddedChannel channel, Connection connection, ServerPlayer[] first, float[] walk, double[] fall) {
		ServerPlayer player() {
			return connection.getPacketListener() instanceof net.minecraft.server.network.ServerGamePacketListenerImpl game ? game.player : first[0];
		}
	}

	private final Path report = Path.of(System.getProperty("lockout.sweep", "sweep.txt"));
	private final String place = System.getProperty("lockout.sweep.place", "surface");
	private final boolean chaos = Boolean.getBoolean("lockout.sweep.chaos");
	private final int part = Integer.getInteger("lockout.sweep.part", 0), parts = Integer.getInteger("lockout.sweep.parts", 1), count = Integer.getInteger("lockout.sweep.players", 3);
	private final String only = System.getProperty("lockout.sweep.only", "");
	/** After so many ticks of the event itself it is cut off like in the review, and nothing may be left a moment later. */
	private final int cut = Integer.getInteger("lockout.sweep.cut", 0);
	private final RandomSource random = RandomSource.create(Long.getLong("lockout.sweep.seed", 1));
	private final List<Bot> bots = new ArrayList<>();
	private final java.util.Set<ServerPlayer> dead = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
	private List<String> ids;
	private int index = -1, ticks, wait, deaths;
	private boolean closing;
	private long began, tickStart, longest, total;
	private Map<String, String> rules;
	private Map<String, Integer> pockets;
	private BlockPos home;
	private String ran = "";

	@Override
	public void onInitialize() {
		if (System.getProperty("lockout.sweep") == null) return;
		ServerTickEvents.START_SERVER_TICK.register(s -> tickStart = System.nanoTime());
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		long took = System.nanoTime() - tickStart;
		longest = Math.max(longest, took);
		total += took;
		// Without the pause between two ticks.
		write(server, "nextTickTimeNanos", Util.getNanos());
		Match match = Match.of(server);
		if (match == null) return;
		if (ids == null) {
			for (int i = 0; i < count; i++) bots.add(join(server, "Bot" + i));
			ids = EventsMode.ids().stream().sorted().toList();
			ids = !only.isEmpty() ? Arrays.asList(only.split(",")) : java.util.stream.IntStream.range(0, ids.size()).filter(i -> i % parts == part % parts).mapToObj(ids::get).toList();
			String before = Files.exists(report) ? reported() : "";
			ids = ids.stream().filter(id -> !before.contains(" " + id + " (")).toList();
			begin(match);
			return;
		}
		if (match.state() != GameState.RUNNING) {
			for (Bot bot : bots) bot.channel.releaseOutbound();
			if (match.state() == GameState.LOBBY && ++wait > 100) begin(match);
			return;
		}
		for (Bot bot : List.copyOf(bots)) {
			try {
				act(match, bot);
			} catch (RuntimeException e) {
				say("  EXCEPTION in " + current() + " by " + bot.name + ": " + e);
				Lockout.LOGGER.error("Sweep: {} failed for {}", current(), bot.name, e);
			}
			bot.channel.releaseOutbound();
		}
		EventsMode mode = (EventsMode) match.mode();
		ticks++;
		if (wait > 0) {
			if (--wait > 0) return;
			if (index >= 0) check(server, match);
			next(server, match, mode);
			return;
		}
		boolean over = !active(mode).contains(current());
		if (cut > 0 && (over || ticks > cut + dev.lockout.events.Catalog.ALL.get(current()).warning() * 20)) {
			ran = ticks + " ticks" + (over ? "" : ", cut off");
			wipe(mode);
			wait = 4;
			return;
		}
		if (over || closing || ticks > MOST_TICKS || Util.getMillis() - began > MOST_MILLIS) {
			ran = ticks + " ticks" + (over ? "" : ", cut short");
			mode.trigger("none");
			wait = SETTLE;
			return;
		}
		if (chaos) disturb(server, match);
	}

	private void begin(Match match) {
		wait = 0;
		match.settings.set("mode", "events");
		match.settings.set("tutorial", "off");
		match.settings.set("event_interval", "180");
		match.settings.set("event_goal", "endless");
		match.settings.set("event_specials", "off");
		match.settings.set("event_camera", "off");
		dev.lockout.core.Settings.EVENT_CATEGORIES.stream().filter(c -> !List.of("camera", "special").contains(c)).forEach(c -> match.settings.set("ev_" + c, "off"));
		if (cut > 0) match.startReview(bots.getFirst().player());
		else match.onAction(bots.getFirst().player(), new ActionPayload("start", "", 0));
		say("# start " + place + (chaos ? " with chaos, " : ", ") + ids.size() + " events, state " + match.state());
		wait = 20;
	}

	/** What "next" does in the review, without the next event. */
	private static void wipe(EventsMode mode) {
		try {
			Field held = EventsMode.class.getDeclaredField("review");
			held.setAccessible(true);
			Object review = held.get(mode);
			var clear = review.getClass().getDeclaredMethod("clear");
			clear.setAccessible(true);
			clear.invoke(review);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private String current() {
		return index < 0 || index >= ids.size() ? "nothing" : ids.get(index);
	}

	private void next(MinecraftServer server, Match match, EventsMode mode) {
		if (++index >= ids.size()) {
			say("# done");
			server.halt(false);
			index = ids.size();
			wait = 1000;
			return;
		}
		// Whoever had left when the last event ended is back for the next one.
		for (int i = 0; i < bots.size(); i++) if (server.getPlayerList().getPlayer(bots.get(i).player().getUUID()) == null) bots.set(i, join(server, bots.get(i).name));
		if (index % 12 == 0 || home == null) home = choose(server);
		for (Bot bot : bots) {
			// Healing a dead body would give a player whom nothing can hurt any more.
			if (!bot.player().isAlive()) bot.player().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			ServerPlayer player = bot.player();
			player.closeContainer();
			player.getInventory().clearContent();
			for (ItemStack stack : List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.COOKED_BEEF, 20), new ItemStack(Items.COBBLESTONE, 64),
					new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 32), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.EMERALD, 30), new ItemStack(Items.IRON_INGOT, 12),
					new ItemStack(Items.TORCH, 16), new ItemStack(Items.ENDER_PEARL, 4), new ItemStack(Items.OAK_PLANKS, 40))) player.getInventory().add(stack);
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(20);
			player.removeAllEffects();
			player.clearFire();
			toHome(server, player);
		}
		if (cut > 0) {
			// The review itself would go on by itself.
			Object review = read(mode, "review");
			write(review, "searching", -1);
			try {
				field(review.getClass(), "done").setBoolean(review, true);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
		rules = rules(server);
		pockets = pockets();
		deaths = 0;
		ticks = 0;
		longest = total = 0;
		closing = false;
		began = Util.getMillis();
		Lockout.LOGGER.info("SWEEP {}", current());
		if (!mode.trigger(current())) say("  NOT STARTED " + current());
	}

	private void toHome(MinecraftServer server, ServerPlayer player) {
		player.stopRiding();
		player.teleportTo(level(server), home.getX() + 0.5 + random.nextInt(3), home.getY(), home.getZ() + 0.5 + random.nextInt(3), java.util.Set.of(), random.nextInt(360), 0, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.fallDistance = 0;
	}

	private ServerLevel level(MinecraftServer server) {
		return server.getLevel(place.equals("nether") ? Level.NETHER : place.equals("end") ? Level.END : Level.OVERWORLD);
	}

	private BlockPos choose(MinecraftServer server) {
		ServerLevel level = level(server);
		int x = 300 + random.nextInt(600), z = 300 + random.nextInt(600);
		if (place.equals("end")) x = z = 20 + random.nextInt(10);
		level.getChunk(x >> 4, z >> 4);
		int y = switch (place) {
			case "cave" -> -20;
			case "nether" -> 60;
			default -> level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		};
		if (place.equals("cave") || place.equals("nether")) {
			for (BlockPos pos : BlockPos.betweenClosed(x - 5, y, z - 5, x + 7, y + 4, z + 7)) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(x - 5, y - 1, z - 5, x + 7, y - 1, z + 7)) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
		}
		return new BlockPos(x, y, z);
	}

	/** Dies, leaves, comes back and goes elsewhere while the event runs. */
	private void disturb(MinecraftServer server, Match match) {
		switch (ticks) {
			case 260 -> bots.get(1).player().kill(bots.get(1).player().level());
			case 300 -> {
				Bot bot = bots.get(2);
				bot.player().connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(Component.literal("gone")));
				bot.channel.releaseOutbound();
			}
			case 340 -> bots.set(2, join(server, "Bot2"));
			case 380 -> {
				ServerLevel other = server.getLevel(place.equals("nether") ? Level.OVERWORLD : Level.NETHER);
				ServerPlayer player = bots.getFirst().player();
				if (player.isAlive()) player.teleportTo(other, 100.5, 100, 100.5, java.util.Set.of(), 0, 0, true);
			}
			case 440 -> {
				if (bots.getFirst().player().isAlive()) toHome(server, bots.getFirst().player());
			}
			case 500 -> bots.forEach(b -> b.player().kill(b.player().level()));
			case 640 -> closing = true;
			default -> {
			}
		}
	}

	// ---- what is left behind

	private void check(MinecraftServer server, Match match) {
		String problems = "";
		for (Bot bot : bots) {
			ServerPlayer p = bot.player();
			if (!p.isAlive()) {
				if (match.online().contains(p)) problems += " [" + bot.name + "] still dead " + p.deathTime;
				continue;
			}
			String who = " [" + bot.name + "] ";
			var attributes = new ArrayList<String>();
			BuiltInRegistries.ATTRIBUTE.listElements().forEach(a -> {
				var instance = p.getAttribute(a);
				if (instance == null) return;
				instance.getModifiers().stream().filter(m -> m.id().getNamespace().equals("lockout") && !m.id().getPath().endsWith("_hearts")).forEach(m -> attributes.add(a.getRegisteredName() + "/" + m.id().getPath() + "=" + m.amount()));
			});
			if (!attributes.isEmpty()) problems += who + "attributes " + attributes;
			if (p.gameMode() != GameType.SURVIVAL) problems += who + "game mode " + p.gameMode();
			if (p.isNoGravity()) problems += who + "no gravity";
			if (p.noPhysics) problems += who + "no physics";
			if (p.isInvisible()) problems += who + "invisible";
			if (p.isInvulnerable()) problems += who + "invulnerable";
			if (p.getAbilities().mayfly || p.getAbilities().flying || p.getAbilities().invulnerable) problems += who + "abilities";
			if (Math.abs(p.getAttributeValue(Attributes.SCALE) - 1) > 1e-4) problems += who + "scale " + p.getAttributeValue(Attributes.SCALE);
			if (p.isPassenger()) problems += who + "rides " + p.getVehicle();
			if (p.containerMenu != p.inventoryMenu) problems += who + "menu " + p.containerMenu.getClass().getSimpleName();
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (Marks.borrowed(p.getInventory().getItem(i))) problems += who + "borrowed " + p.getInventory().getItem(i);
			if (!Double.isFinite(p.getX() + p.getY() + p.getZ()) || p.getY() < p.level().getMinY() - 10) problems += who + "at " + p.position();
		}
		for (ServerLevel level : server.getAllLevels()) {
			Map<String, Integer> left = new TreeMap<>();
			Vec3 where = null;
			for (Entity e : level.getAllEntities()) if (e.entityTags().contains(Run.TAG)) {
				left.merge(e.getType().toShortString() + (Run.orphan(e) ? "" : " still alive"), 1, Integer::sum);
				where = e.position();
			}
			if (!left.isEmpty()) problems += " entities in " + level.dimension().identifier() + " " + left + ", the last at " + where;
		}
		if (server.tickRateManager().tickrate() != 20 || server.tickRateManager().isFrozen()) problems += " clock " + server.tickRateManager().tickrate() + " frozen " + server.tickRateManager().isFrozen();
		// Some take their time on purpose, the longest is the roller coaster.
		int clock = (int) read(match.temp, "time");
		long temp = ((Map<?, ?>) read(match.temp, "placed")).values().stream().filter(e -> (int) read(e, "until") > clock + 1300).count();
		if (temp > 0) problems += " temporary blocks " + temp;
		Map<String, String> now = rules(server);
		for (String rule : now.keySet()) if (!now.get(rule).equals(rules.get(rule))) problems += " rule " + rule + "=" + now.get(rule);
		String lost = "";
		if (deaths == 0 && !chaos) {
			Map<String, Integer> after = pockets();
			for (String item : List.of("iron_sword", "diamond_pickaxe", "bow", "iron_ingot")) {
				int less = pockets.getOrDefault(item, 0) - after.getOrDefault(item, 0);
				if (less > 0) lost += " " + item + "-" + less;
			}
		}
		say((problems.isEmpty() ? "ok   " : "LEFT ") + current() + " (" + ran + ", " + deaths + " deaths, tick " + total / Math.max(1, ticks) / 1000 + " us, longest " + longest / 1_000_000 + " ms)" + problems + (lost.isEmpty() ? "" : " lost" + lost));
		// The next one starts clean.
		if (match.state() == GameState.RUNNING && server.tickRateManager().isFrozen()) server.tickRateManager().setFrozen(false);
		server.tickRateManager().setTickRate(20);
	}

	private Map<String, String> rules(MinecraftServer server) {
		Map<String, String> all = new TreeMap<>();
		server.getGameRules().availableRules().forEach(r -> all.put(r.id(), server.getGameRules().getAsString(r)));
		return all;
	}

	private Map<String, Integer> pockets() {
		Map<String, Integer> all = new TreeMap<>();
		for (Bot bot : bots) for (int i = 0; i < bot.player().getInventory().getContainerSize(); i++) {
			ItemStack stack = bot.player().getInventory().getItem(i);
			if (!stack.isEmpty()) all.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), stack.getCount(), Integer::sum);
		}
		return all;
	}

	private static List<String> active(EventsMode mode) {
		List<String> list = new ArrayList<>();
		for (Object a : (List<?>) read(mode, "active")) list.add(((dev.lockout.events.EventDef) read(a, "def")).id());
		return list;
	}

	// ---- players

	static Bot join(MinecraftServer server, String name) {
		UUID id = UUIDUtil.createOfflinePlayerUUID(name);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(id, name), false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		EmbeddedChannel channel = new EmbeddedChannel(new ChannelHandler[]{connection});
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		return new Bot(name, channel, connection, new ServerPlayer[]{player}, new float[2], new double[1]);
	}

	/** Players for the console who only stand around, fall and come back to life. */
	public static void company(MinecraftServer server, int count) {
		List<Bot> all = new ArrayList<>();
		for (int i = 0; i < count; i++) all.add(join(server, List.of("Alex", "Steve", "Efe", "Kai", "Zuri", "Noor", "Sunny").get(i % 7)));
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			for (Bot bot : all) {
				bot.channel.releaseOutbound();
				ServerPlayer p = bot.player();
				if (s != server || !p.connection.isAcceptingMessages()) continue;
				write(p.connection, "clientLoadedTimeoutTimer", 0);
				p.hasChangedDimension();
				p.doTick();
				if (p.isAlive()) move(bot, p);
				else if (p.deathTime >= 15) p.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			}
		});
	}

	private void act(Match match, Bot bot) {
		ServerPlayer p = bot.player();
		if (!p.connection.isAcceptingMessages()) return;
		// Nobody can be hurt until their game has loaded the world, and nobody here will ever say so.
		write(p.connection, "clientLoadedTimeoutTimer", 0);
		p.hasChangedDimension();
		if (!p.isAlive()) {
			if (dead.add(p)) deaths++;
			p.doTick();
			if (p.deathTime >= 15) p.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			return;
		}
		p.doTick();
		if (!p.isAlive() || match.halted()) {
			if (match.halted() && random.nextInt(10) == 0) send(match, p);
			return;
		}
		move(bot, p);
		if (wait > 0) return;
		int what = random.nextInt(120);
		if (what < 6) {
			p.setYRot(random.nextInt(360));
			p.setYHeadRot(p.getYRot());
			p.setXRot(random.nextInt(140) - 70);
			bot.walk[0] = random.nextInt(3) == 0 ? 0 : 0.2F;
			p.setSprinting(random.nextInt(3) == 0);
		} else if (what < 9) {
			p.setShiftKeyDown(!p.isShiftKeyDown());
		} else if (what < 14 && p.onGround()) {
			bot.fall[0] = 0.42;
		} else if (what < 24) {
			p.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
			List<Entity> near = p.level().getEntities(p, p.getBoundingBox().inflate(3), e -> e instanceof LivingEntity && e.isAlive());
			if (!near.isEmpty()) p.attack(near.get(random.nextInt(near.size())));
		} else if (what < 34) {
			p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
		} else if (what < 40) {
			BlockPos at = p.blockPosition().relative(p.getDirection(), 1 + random.nextInt(2)).above(random.nextInt(3) - 1);
			p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
		} else if (what < 44) {
			p.gameMode.destroyBlock(p.blockPosition().relative(p.getDirection(), 1).above(random.nextInt(3) - 1));
		} else if (what < 50) {
			p.getInventory().setSelectedSlot(random.nextInt(9));
		} else if (what < 54) {
			List<Entity> near = p.level().getEntities(p, p.getBoundingBox().inflate(4), Entity::isAlive);
			if (!near.isEmpty()) {
				Entity e = near.get(random.nextInt(near.size()));
				p.interactOn(e, InteractionHand.MAIN_HAND, e.position());
			}
		} else if (what < 60 && p.containerMenu != p.inventoryMenu) {
			p.containerMenu.clicked(random.nextInt(p.containerMenu.slots.size()), random.nextInt(2), random.nextBoolean() ? ContainerInput.PICKUP : ContainerInput.QUICK_MOVE, p);
			if (random.nextInt(10) == 0) p.closeContainer();
		} else if (what < 74) {
			send(match, p);
		}
	}

	private void send(Match match, ServerPlayer p) {
		// This one needs somebody to jump at.
		var enemies = p.level().getEntities(p, p.getBoundingBox().inflate(20), dev.lockout.events.ChainStrike::target);
		if (!enemies.isEmpty() && random.nextInt(4) == 0) match.onAction(p, new ActionPayload("event", "chain", enemies.get(random.nextInt(enemies.size())).getId()));
		String action = ACTIONS[random.nextInt(ACTIONS.length)];
		int value = random.nextInt(8) - 2;
		// Any block that has a name.
		if (action.equals("say")) action += " " + random.nextInt(400);
		// Every spell should have its turn.
		if (current().equals("spells") && !match.halted()) action = "say " + random.nextInt(dev.lockout.core.Spell.values().length);
		// Group, task and what to hunt in one number.
		if (action.equals("nano_task")) value = random.nextInt(256);
		if (action.equals("mog")) {
			// Means nothing without somebody who stands close enough.
			var near = p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(8), e -> e != p);
			if (!near.isEmpty()) value = near.get(random.nextInt(near.size())).getId();
		}
		match.onAction(p, new ActionPayload("event", action, value));
	}

	/** Players move themselves in their own game. Here a plain walk with gravity does. */
	private static void move(Bot bot, ServerPlayer p) {
		if (p.isPassenger() || p.isSpectator() || match(p) != null && match(p).data(p).team < 0) return;
		double angle = Math.toRadians(-p.getYRot());
		bot.fall[0] = p.isNoGravity() ? 0 : p.isInWater() ? 0.05 : Math.max(-3, (bot.fall[0] - p.getAttributeValue(Attributes.GRAVITY)) * 0.98);
		Vec3 before = p.position();
		p.move(MoverType.SELF, new Vec3(Math.sin(angle) * bot.walk[0], bot.fall[0], Math.cos(angle) * bot.walk[0]));
		Vec3 moved = p.position().subtract(before);
		p.updateFallDistanceAndCheckFallDamageForClientControlledEntity(moved, p.onGround());
		if (p.onGround() || p.verticalCollision) bot.fall[0] = 0;
		if (p.onGround() && p.horizontalCollision) bot.fall[0] = 0.42;
		p.level().getChunkSource().move(p);
		p.connection.resetPosition();
	}

	private static Match match(ServerPlayer p) {
		return Match.of(p);
	}

	// ---- helpers

	private void say(String line) {
		try {
			Files.writeString(report, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** What an earlier run with the same report has already done is left out. */
	private String reported() {
		try {
			return Files.readString(report);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Field field(Class<?> type, String name) {
		for (Class<?> c = type; c != null; c = c.getSuperclass()) {
			for (Field f : c.getDeclaredFields()) {
				if (!f.getName().equals(name)) continue;
				f.setAccessible(true);
				return f;
			}
		}
		throw new IllegalArgumentException(type + " has no " + name);
	}

	private static Object read(Object of, String name) {
		try {
			return field(of.getClass(), name).get(of);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void write(Object of, String name, long value) {
		try {
			Field field = field(of.getClass(), name);
			if (field.getType() == int.class) field.setInt(of, (int) value);
			else field.setLong(of, value);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}
}
