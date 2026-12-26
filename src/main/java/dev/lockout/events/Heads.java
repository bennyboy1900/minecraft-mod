package dev.lockout.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/** Heads as big as barrels can be hit wherever they are seen. The game knows one box for each creature, this is the second one. */
public final class Heads {
	/** How much bigger than usual. The picture uses the same number. */
	public static final float SIZE = 2.7F;
	/** Nothing but head, or no head at all: the whole creature grows. */
	private static final Set<String> WHOLE = Set.of("slime", "magma_cube", "sulfur_cube", "ghast", "happy_ghast", "silverfish", "endermite", "bee", "guardian", "elder_guardian", "strider",
			"tropical_fish", "pufferfish", "squid", "glow_squid", "tadpole", "nautilus", "zombie_nautilus");
	/** Where a long neck belongs to the head, or three heads sit next to each other. */
	private static final Set<String> LONG = Set.of("camel", "camel_husk", "llama", "trader_llama", "wither", "ender_dragon", "shulker", "ravager", "sniffer", "warden");
	/** How much the heads have grown on this side, 1 for not at all, and whether those of the players have too. */
	private record Growth(float factor, boolean players) {
	}

	private static final Growth NONE = new Growth(1, false);
	private static volatile Growth server = NONE, client = NONE;

	private Heads() {
	}

	public static void set(boolean onClient, boolean on) {
		grow(onClient, on ? SIZE : 1, on);
	}

	/** Any other size, also smaller than usual. */
	public static void grow(boolean onClient, float factor, boolean players) {
		Growth growth = factor == 1 ? NONE : new Growth(factor, players);
		if (onClient) client = growth;
		else server = growth;
	}

	private static Growth growth(Entity entity) {
		return entity.level().isClientSide() ? client : server;
	}

	/** A small head is still inside of the body, so only big ones need a box of their own. */
	private static boolean big(Entity entity) {
		return growth(entity).factor > 1;
	}

	/** Does this one have a head that can grow? */
	public static boolean has(Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand);
	}

	private static String kind(Entity entity) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
	}

	public static boolean whole(Entity entity) {
		return WHOLE.contains(kind(entity));
	}

	public static float size(Entity entity) {
		return size(entity, SIZE);
	}

	/** @param factor how much an ordinary head grows; long necks and whole creatures get less of it */
	public static float size(Entity entity, float factor) {
		String kind = kind(entity);
		return factor <= 1 ? factor : 1 + (factor - 1) / (SIZE - 1) * ((WHOLE.contains(kind) ? 1.8F : LONG.contains(kind) ? 2 : SIZE) - 1);
	}

	/** Where the big head is, or null if there is none. */
	public static AABB of(Entity entity) {
		if (!big(entity) || entity instanceof net.minecraft.world.entity.player.Player && !growth(entity).players) return null;
		float factor = growth(entity).factor;
		if (entity instanceof EnderDragonPart part) return part == part.parentMob.head ? part.getBoundingBox().inflate(part.getBbWidth() / 2 * (size(part.parentMob, factor) - 1)) : null;
		if (!(entity instanceof LivingEntity e) || Shape.body(e) != null || !has(e)) return null;
		AABB measured = HeadBoxes.of(e);
		if (measured != null) {
			// Measured at the usual size. It hangs on the neck, so its lower edge stays about where it is.
			double r = size(e, factor) / size(e), x = measured.getXsize() / 2 * r, y = measured.getYsize() * r, z = measured.getZsize() / 2 * r;
			Vec3 middle = measured.getCenter();
			return new AABB(middle.x - x, measured.minY, middle.z - z, middle.x + x, measured.minY + y, middle.z + z);
		}
		double w = e.getBbWidth() / Shape.width(e), s = e.getScale();
		double half = Math.min(0.25 * s, w * 0.4) * factor;
		if (e.getBbHeight() > w * 1.7) {
			// Upright: the head grows out of the neck.
			Vec3 neck = new Vec3(e.getX(), e.getEyeY() - Math.min(0.22 * s, e.getBbHeight() * 0.12), e.getZ());
			return new AABB(neck.x - half, neck.y, neck.z - half, neck.x + half, neck.y + half * 2, neck.z + half);
		}
		// On four legs: it hangs in front of the body.
		Vec3 body = Vec3.directionFromRotation(0, e.yBodyRot), look = Vec3.directionFromRotation(e.getXRot(), e.getYHeadRot());
		Vec3 middle = new Vec3(e.getX(), e.getEyeY() - 0.05 * s, e.getZ()).add(body.scale(w * 0.45)).add(look.scale(half * 0.85));
		return new AABB(middle.x - half, middle.y - half, middle.z - half, middle.x + half, middle.y + half, middle.z + half);
	}

	private static boolean own(Entity source, Entity target) {
		return source instanceof Projectile shot && shot.getOwner() == target;
	}

	/** @return the head in the way if it is closer than what the game has found, otherwise what the game has found */
	public static EntityHitResult closer(EntityHitResult found, Entity source, Vec3 from, Vec3 to, AABB box, Predicate<Entity> matching, double most, double margin) {
		if (!big(source)) return found;
		double nearest = found == null ? most : Math.min(most, from.distanceToSqr(found.getLocation()));
		for (Entity e : source.level().getEntities(source, box.inflate(3), matching)) {
			AABB head = of(e);
			if (head == null || own(source, e) || e.getRootVehicle() == source.getRootVehicle()) continue;
			head = head.inflate(margin);
			Optional<Vec3> hit = head.contains(from) ? Optional.of(from) : head.clip(from, to);
			if (hit.isEmpty() || from.distanceToSqr(hit.get()) >= nearest) continue;
			nearest = from.distanceToSqr(hit.get());
			found = new EntityHitResult(e, hit.get());
		}
		return found;
	}

	/** The same for things that hit several creatures at once, such as spears and arrows that go through. */
	public static void more(Collection<EntityHitResult> found, Entity source, Vec3 from, Vec3 to, AABB box, Predicate<Entity> matching, double margin) {
		if (!big(source)) return;
		for (Entity e : source.level().getEntities(source, box.inflate(3), matching)) {
			AABB head = of(e);
			if (head == null || own(source, e) || found.stream().anyMatch(hit -> hit.getEntity() == e)) continue;
			head = head.inflate(margin);
			Vec3 at = head.contains(from) ? from : head.clip(from, to).orElse(null);
			if (at != null) found.add(new EntityHitResult(e, at));
		}
	}
}
