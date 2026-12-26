package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everybody gets a sports car for three minutes. Whoever drifts enough gets something for it. */
public final class SportsCars extends Run {
	private static final int GOAL = 4000;
	/** Only the picture on the card of the event. */
	private static final Item ICON = icon();

	private static final class Garage {
		Racer car;
		int since;
	}

	private final Map<UUID, Garage> garages = new HashMap<>();
	private final Map<UUID, Integer> best = new HashMap<>();
	private final Set<UUID> rewarded = new HashSet<>();
	private int given;

	private static Item icon() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id("racer"));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1)));
	}

	public static void init() {
		Racer.init();
	}

	@Override
	protected void start() {
		given = random.nextInt(4);
	}

	@Override
	protected void join(ServerPlayer player) {
		gauge(player, number(player), GOAL);
		deliver(player, garages.computeIfAbsent(player.getUUID(), id -> new Garage()));
	}

	@Override
	protected void leave(ServerPlayer player) {
		Garage g = garages.remove(player.getUUID());
		if (g != null && g.car != null && g.car.getPassengers().size() < 2) g.car.discard();
	}

	/** Out of the sky if there is one, and always with room for the whole car. */
	private void deliver(ServerPlayer player, Garage g) {
		if (player.isPassenger() || g.car != null && !g.car.isRemoved() && g.car.level() == player.level()) return;
		ServerLevel level = player.level();
		for (int pass = 0; pass < 2; pass++) for (double far = 4; far < 13; far += 1.5) for (int side = 0; side < 9; side++) {
			Vec3 at = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + (side % 2 == 0 ? 1 : -1) * (side + 1) / 2 * 22).scale(far));
			BlockPos foot = ground(level, Mth.floor(at.x), Mth.floor(at.z), player.getBlockY(), 4, 5);
			if (foot == null) continue;
			double y = foot.getY(), room = pass == 0 ? 2.1 : 1.1;
			if (!level.noBlockCollision(null, new AABB(at.x - room, y + 0.1, at.z - room, at.x + room, y + 1.4, at.z + room))) continue;
			boolean sky = level.getHeight(Heightmap.Types.MOTION_BLOCKING, foot.getX(), foot.getZ()) <= foot.getY();
			// The first one is always the 911.
			Racer.Car[] all = Racer.Car.values();
			Racer.Car car = all[garages.size() <= 1 && g.since == 0 ? 0 : given++ % all.length];
			float yaw = player.getYRot() + 128;
			int colour = random.nextInt(12);
			double high = sky ? 7 : 0;
			g.car = spawn(Racer.TYPE, level, at.with(net.minecraft.core.Direction.Axis.Y, y + high), r -> {
				r.look(car, colour);
				r.snapTo(at.x, y + high, at.z, yaw, 0);
				r.setGlowingTag(true);
			});
			if (g.car == null) return;
			g.since = time + 1;
			particles(level, ParticleTypes.CLOUD, g.car.position().add(0, 0.7, 0), 40, 1.2, 0.05);
			sound(g.car, SoundEvents.BEACON_ACTIVATE, 0.8F, 1.8F);
			say(player, "enter");
			return;
		}
	}

	@Override
	protected void tick(ServerPlayer player) {
		Garage g = garages.computeIfAbsent(player.getUUID(), id -> new Garage());
		// Left behind, after a respawn for example: a new one comes to the player.
		if (g.car != null && !g.car.isRemoved() && g.car.getPassengers().isEmpty() && (g.car.level() != player.level() || g.car.distanceToSqr(player) > 110 * 110)) g.car.discard();
		if (g.car != null && g.car.isRemoved()) {
			g.car = null;
			g.since = time + 1;
		}
		if (g.car == null && every(20) && time - g.since > 20 && left() > 160) deliver(player, g);
		if (player.getVehicle() instanceof Racer) {
			player.fallDistance = 0;
			if (left() == 100) say(player, "ends");
		}
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.equals("racer_points") || !(player.getVehicle() instanceof Racer r) || r.getControllingPassenger() != player) return;
		int points = Math.clamp(value, 0, GOAL);
		best.merge(player.getUUID(), points, Math::max);
		int all = count(player, points);
		gauge(player, Math.min(all, GOAL), GOAL);
		if (all < GOAL || !rewarded.add(player.getUUID())) return;
		reward(player, 2);
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) featherLanding(p, 100);
		var first = best.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
		if (first == null) return;
		ServerPlayer winner = match.server.getPlayerList().getPlayer(first.getKey());
		if (winner != null) for (ServerPlayer p : match.online()) say(p, "best", winner.getName(), first.getValue());
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("sports_cars", "lockout:racer", "good", 3, 180, 1.5, "", s -> s.anyOutside() && s.players().stream().noneMatch(p -> p.isPassenger() || p.isInWater()), SportsCars::new);
		return g.list;
	}
}
