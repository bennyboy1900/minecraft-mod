package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.mixin.EntityAccessor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Everybody goes on all fours and is less than a block high, monsters too. */
public final class Crawl {
	/** A little less than a block, so that nobody gets stuck. */
	private static final float LOW = 0.92F;
	/** Whoever is bigger than this stays as big. A ghast in a tunnel helps nobody. */
	private static final float MOST = 3.6F;
	private static MinecraftServer server;
	private static boolean client;
	/** Creatures that were in a low tunnel when it ended. They get up as soon as there is room. */
	private static final Set<Integer> SERVER_STUCK = ConcurrentHashMap.newKeySet(), CLIENT_STUCK = ConcurrentHashMap.newKeySet();

	private Crawl() {
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("body");
		g.add("all_fours", "leather_boots", "mixed", 3, 45, 1.2, "body size mobs", s -> true, Everybody::new);
		return g.list;
	}

	private static Set<Integer> stuck(boolean onClient) {
		return onClient ? CLIENT_STUCK : SERVER_STUCK;
	}

	public static boolean is(Entity entity) {
		Level level = entity.level();
		if (level == null || !client && server == null && CLIENT_STUCK.isEmpty() && SERVER_STUCK.isEmpty()) return false;
		if (!(entity instanceof LivingEntity) || entity instanceof EnderDragon || entity instanceof ArmorStand || entity.isPassenger()) return false;
		if (level.isClientSide() ? !client : server == null || level.getServer() != server) {
			Set<Integer> stuck = stuck(level.isClientSide());
			// Some measure themselves while they are being created, before they have a number.
			return !stuck.isEmpty() && stuck.contains(((EntityAccessor) entity).lockout$rawId());
		}
		// The rooms of other events are built for people of the usual size.
		return !level.dimension().identifier().getNamespace().equals(Lockout.MOD_ID);
	}

	/** Real swimming looks and works as always. */
	public static boolean crawls(Player player) {
		return is(player) && !player.isSwimming() && !player.isFallFlying() && !player.isSleeping() && !player.isAutoSpinAttack() && !player.isSpectator() && !player.getAbilities().flying;
	}

	public static Pose pose(Player player, Pose wanted) {
		return (wanted == Pose.STANDING || wanted == Pose.CROUCHING) && crawls(player) ? Pose.SWIMMING : wanted;
	}

	static EntityDimensions measure(LivingEntity entity, Pose pose, EntityDimensions usual) {
		if (pose == Pose.SLEEPING || pose == Pose.DYING || !is(entity)) return usual;
		// High enough to see something, low enough for every tunnel.
		if (entity instanceof Player player) return pose == Pose.SWIMMING && crawls(player) ? usual.scale(1, 1.5F) : usual;
		return usual.height() <= LOW || usual.height() > MOST ? usual : usual.scale(1, LOW / usual.height());
	}

	/** How much of its usual height somebody still has. */
	public static float share(LivingEntity entity) {
		if (!is(entity) || entity instanceof Player) return 1;
		float now = entity.getDimensions(entity.getPose()).height();
		return now >= LOW - 0.01F && now <= LOW + 0.01F ? LOW / Math.max(LOW, usual(entity)) : 1;
	}

	private static float usual(LivingEntity entity) {
		ASKING.set(true);
		try {
			return entity.getDimensions(entity.getPose()).height();
		} finally {
			ASKING.set(false);
		}
	}

	private static final ThreadLocal<Boolean> ASKING = ThreadLocal.withInitial(() -> false);

	static EntityDimensions apply(LivingEntity entity, Pose pose, EntityDimensions usual) {
		if (server == null && !client && SERVER_STUCK.isEmpty() && CLIENT_STUCK.isEmpty() || ASKING.get()) return usual;
		return measure(entity, pose, usual);
	}

	/** Measures everybody again who has the wrong size for what is going on. */
	private static void measure(Iterable<Entity> all) {
		for (Entity e : all) if (e instanceof LivingEntity living && Math.abs(e.getBbHeight() - living.getDimensions(e.getPose()).height()) > 0.01F) e.refreshDimensions();
	}

	/** Back to the usual size, except for those with a ceiling right above them. */
	private static void rise(Iterable<Entity> all, Set<Integer> stuck) {
		for (Entity e : all) {
			if (!(e instanceof LivingEntity living) || e instanceof Player) continue;
			EntityDimensions usual = living.getDimensions(e.getPose());
			if (usual.height() <= e.getBbHeight() + 0.01F) continue;
			if (e.level().noBlockCollision(e, usual.makeBoundingBox(e.position()).deflate(0.05, 0.01, 0.05))) e.refreshDimensions();
			else stuck.add(e.getId());
		}
	}

	private static void free(Level level, Set<Integer> stuck) {
		// A copy, because those who still do not fit are put back.
		for (int id : List.copyOf(stuck)) {
			Entity e = level.getEntity(id);
			if (e == null) continue;
			stuck.remove(id);
			rise(List.of(e), stuck);
		}
	}

	/** Once per tick on the client. */
	public static void client(Level level, Iterable<Entity> all, boolean on) {
		boolean before = client;
		client = on;
		if (on) {
			CLIENT_STUCK.clear();
			measure(all);
		} else if (before) {
			rise(all, CLIENT_STUCK);
			measure(all);
		} else if (!CLIENT_STUCK.isEmpty()) {
			free(level, CLIENT_STUCK);
			CLIENT_STUCK.removeIf(id -> level.getEntity(id) == null);
		}
	}

	public static void forget() {
		client = false;
		CLIENT_STUCK.clear();
	}

	/** Once per tick on the server, also long after the event. */
	static void tick(MinecraftServer now) {
		if (SERVER_STUCK.isEmpty() || server != null || now.getTickCount() % 5 != 0) return;
		for (ServerLevel level : now.getAllLevels()) free(level, SERVER_STUCK);
		SERVER_STUCK.removeIf(id -> {
			for (ServerLevel level : now.getAllLevels()) if (level.getEntity(id) != null) return false;
			return true;
		});
	}

	static final class Everybody extends Run {
		@Override
		protected void start() {
			SERVER_STUCK.clear();
			server = match.server;
			for (ServerLevel level : match.server.getAllLevels()) measure(level.getAllEntities());
			each(p -> sound(p, named("entity.spider.ambient"), 0.8F, 1.5F));
		}

		@Override
		protected void tick() {
			// Whoever is new here, or has just got off something.
			if (every(5)) for (ServerLevel level : match.server.getAllLevels()) measure(level.getAllEntities());
		}

		@Override
		protected void tick(ServerPlayer p) {
			// The patter of hands and feet.
			if (every(4) && p.onGround() && p.getKnownMovement().horizontalDistanceSqr() > 0.004) sound(p, named("entity.spider.step"), 0.25F, 1.2F + random.nextFloat() * 0.5F);
		}

		@Override
		protected void stop() {
			server = null;
			for (ServerLevel level : match.server.getAllLevels()) {
				rise(level.getAllEntities(), SERVER_STUCK);
				for (ServerPlayer p : level.players()) p.refreshDimensions();
			}
		}
	}
}
