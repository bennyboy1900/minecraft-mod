package dev.lockout.events;

import dev.lockout.mixin.EntityAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Bodies that are wider or thinner than the game made them. Server and client count alike, so what is drawn is also what fits through a door. */
public final class Shape {
	private static final Map<Integer, Float> SERVER = new ConcurrentHashMap<>();
	private static final Map<Integer, Float> CLIENT = new ConcurrentHashMap<>();

	/** Another body altogether, in blocks and before any scaling. */
	public record Body(float width, float height, float eyes) {
	}

	/** The bodies as they are drawn, measured on the picture. Whoever is missing here is as big as a player. */
	private static final Map<String, Body> KINDS = Map.ofEntries(
			Map.entry("enderman", new Body(0.6F, 2.4F, 2.1F)),
			Map.entry("ghast", new Body(1.7F, 2.4F, 1.55F)),
			Map.entry("warden", new Body(0.95F, 2.35F, 1.95F)),
			Map.entry("ball", new Body(2.4F, 2.5F, 1.35F)),
			Map.entry("slime", new Body(1.6F, 1.65F, 1.15F)),
			Map.entry("silverfish", new Body(0.95F, 0.75F, 0.55F)),
			Map.entry("blaze", new Body(0.85F, 1.8F, 1.5F)),
			Map.entry("wither", new Body(1.7F, 2.2F, 1.75F)),
			Map.entry("sulfur", new Body(1.4F, 1.45F, 0.95F)),
			Map.entry("drone", new Body(0.6F, 0.45F, 0.26F)),
			// A skeleton that is still missing something.
			Map.entry("skull", new Body(0.5F, 0.5F, 0.27F)),
			Map.entry("bones", new Body(0.6F, 1.1F, 0.85F)));
	private static final Map<Integer, Body> SERVER_BODIES = new ConcurrentHashMap<>();
	private static final Map<Integer, Body> CLIENT_BODIES = new ConcurrentHashMap<>();

	private Shape() {
	}

	public static Body body(Entity entity) {
		if (entity.level() == null || !(entity instanceof net.minecraft.world.entity.player.Player)) return null;
		Map<Integer, Body> map = entity.level().isClientSide() ? CLIENT_BODIES : SERVER_BODIES;
		return map.isEmpty() ? null : map.get(((EntityAccessor) entity).lockout$rawId());
	}

	/** Gives somebody the measurements of a monster, or their own ones back. */
	public static void become(Entity entity, String kind) {
		Map<Integer, Body> map = entity.level().isClientSide() ? CLIENT_BODIES : SERVER_BODIES;
		Body body = kind == null ? null : KINDS.get(kind);
		Body before = body == null ? map.remove(entity.getId()) : map.put(entity.getId(), body);
		if (before != body) entity.refreshDimensions();
	}

	/** What the game should count with. Where a big body does not fit, it squeezes itself as small as a player instead of getting stuck. */
	public static EntityDimensions measure(LivingEntity entity, Pose pose, EntityDimensions original) {
		Body body = body(entity);
		if (body != null && pose != Pose.SLEEPING && pose != Pose.DYING) {
			boolean squeezed = pose == Pose.SWIMMING || pose == Pose.FALL_FLYING || pose == Pose.SPIN_ATTACK;
			float width = squeezed ? Math.min(0.6F, body.width) : body.width, height = squeezed ? Math.min(SQUEEZED, body.height) : body.height;
			original = EntityDimensions.scalable(width, height).withEyeHeight(body.eyes * height / body.height).scale(entity.getScale());
		}
		float wide = width(entity);
		return Ragdoll.measure(entity, pose, Crawl.apply(entity, pose, wide == 1 ? original : original.scale(wide, 1)));
	}

	/** Somebody big in front of a gap that only a player fits through. Then it is time to duck. */
	public static boolean gap(net.minecraft.world.entity.player.Player p) {
		Body body = body(p);
		if (body == null || body.height <= SQUEEZED && body.width <= 0.6F) return false;
		AABB big = p.getDimensions(Pose.STANDING).makeBoundingBox(p.position()).deflate(1e-3), small = p.getDimensions(Pose.SWIMMING).makeBoundingBox(p.position()).deflate(1e-3);
		Vec3 look = Vec3.directionFromRotation(0, p.getYRot()), way = p.getKnownMovement().multiply(1, 0, 1);
		if (way.lengthSqr() > 1e-4) look = way.normalize();
		for (double ahead = 0.35; ahead < 1.2; ahead += 0.4) {
			Vec3 step = look.scale(ahead);
			// With a bit of room for a step up.
			for (double up = 0; up < 0.7; up += 0.6) if (!p.level().noBlockCollision(p, big.move(step.add(0, up, 0))) && through(p, small.move(0, up, 0), look, ahead, (big.getXsize() - small.getXsize()) / 2 + 0.35)) {
				return p.level().noBlockCollision(p, small);
			}
		}
		return false;
	}

	/**
	 * The biggest size in which a soft body fits between the blocks around it. Whoever goes somewhere gets as small as the way ahead needs it,
	 * but not in front of a plain wall.
	 *
	 * @param most the size it would like to have
	 */
	public static double squeeze(net.minecraft.world.entity.player.Player p, double most, boolean ahead) {
		Body body = body(p);
		if (body == null) return most;
		double here = SMALLEST;
		for (double s = most; s > SMALLEST; s *= 0.9) if (p.level().noBlockCollision(p, box(p, body, s).deflate(0.02, 0, 0.02))) {
			here = s;
			break;
		}
		if (!ahead) return here;
		Vec3 look = Vec3.directionFromRotation(0, p.getYRot()), way = p.getKnownMovement().multiply(1, 0, 1);
		if (way.lengthSqr() > 0.01) look = way.normalize();
		double reach = p.getBbWidth() / 2 + 0.45;
		for (double s = here; s > SMALLEST; s *= 0.9) {
			// With a little room on both sides, nobody hits a hole in the wall exactly in the middle.
			AABB small = box(p, body, s).inflate(0.1, 0, 0.1);
			for (double up = 0; up < 0.7; up += 0.6) {
				boolean free = true;
				for (double far = reach; far > 0 && free; far -= 0.35) free = p.level().noBlockCollision(p, small.move(look.scale(far).add(0, up, 0)));
				if (free) return s;
			}
		}
		return here;
	}

	private static final double SMALLEST = 0.3;

	private static AABB box(Entity p, Body body, double scale) {
		double half = body.width * scale / 2;
		return new AABB(p.getX() - half, p.getY() + 0.02, p.getZ() - half, p.getX() + half, p.getY() + body.height * scale + 0.02, p.getZ() + half);
	}

	/** A big body meets a plain wall earlier than a small one. It is only a gap if the small one also gets past the place where the big one stops. */
	private static boolean through(net.minecraft.world.entity.player.Player p, AABB small, Vec3 look, double from, double further) {
		for (double more = 0; ; more = Math.min(further, more + 0.3)) {
			if (!p.level().noBlockCollision(p, small.move(look.scale(from + more)))) return false;
			if (more >= further) return true;
		}
	}

	/** How high somebody is who had to duck. */
	public static final float SQUEEZED = 1.8F;

	/** How much wider than usual, 1 for almost everybody. */
	public static float width(Entity entity) {
		if (entity.level() == null || !(entity instanceof LivingEntity)) return 1;
		// Salmon, slimes and others measure themselves while they are being created, before they have an id. Nobody can have changed them yet.
		int id = ((EntityAccessor) entity).lockout$rawId();
		float own = id == 0 ? 1 : (entity.level().isClientSide() ? CLIENT : SERVER).getOrDefault(id, 1F);
		return own * (Wide.is(entity) ? Wide.FACTOR : 1) * Fat.width(entity);
	}

	/** Changes the body on this side and measures it again. */
	public static void set(Entity entity, float width) {
		Map<Integer, Float> map = entity.level().isClientSide() ? CLIENT : SERVER;
		Float before = Math.abs(width - 1) < 0.01F ? map.remove(entity.getId()) : map.put(entity.getId(), width);
		if (before == null ? width != 1 : before != width) entity.refreshDimensions();
	}

	/**
	 * The game only measures a body again when it is told to. If that gets lost, the picture has the right size again, but the hitbox and the
	 * name above it stay where they were. So everybody who is not as big as they should be is measured once more.
	 */
	public static void check(Iterable<? extends Entity> all) {
		for (Entity e : all) {
			if (!(e instanceof LivingEntity living) || e.isRemoved()) continue;
			EntityDimensions right = living.getDimensions(e.getPose());
			if (off(e.getBbWidth(), right.width()) || off(e.getBbHeight(), right.height()) || off(e.getEyeHeight(), right.eyeHeight())) e.refreshDimensions();
		}
	}

	private static boolean off(float now, float right) {
		return Math.abs(now - right) > 1e-3F;
	}

	public static void forget(boolean client) {
		(client ? CLIENT : SERVER).clear();
		(client ? CLIENT_BODIES : SERVER_BODIES).clear();
		Heads.set(client, false);
	}

	/** For the clients: which body, and what it should look like from now on. */
	static CompoundTag tag(Entity entity, double width, double height, double head) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", entity.getId());
		tag.putFloat("w", (float) width);
		tag.putFloat("h", (float) height);
		tag.putFloat("head", (float) head);
		return tag;
	}
}
