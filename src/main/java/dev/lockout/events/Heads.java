package dev.lockout.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
	/** Creatures without a head of their own, or where it is part of the body. They are not drawn bigger either. */
	private static final Set<String> NONE = Set.of("slime", "magma_cube", "ghast", "happy_ghast", "silverfish", "endermite", "bee", "guardian", "elder_guardian", "shulker", "phantom", "ender_dragon", "wither",
			"cod", "salmon", "tropical_fish", "pufferfish", "squid", "glow_squid", "tadpole", "axolotl", "dolphin", "horse", "donkey", "mule", "zombie_horse", "skeleton_horse", "camel", "camel_husk", "llama", "trader_llama",
			"armor_stand", "ravager", "warden", "sniffer", "turtle", "frog", "vex", "allay", "bat", "breeze", "creaking", "sulfur_cube", "nautilus", "zombie_nautilus");
	private static volatile boolean server, client;

	private Heads() {
	}

	public static void set(boolean onClient, boolean on) {
		if (onClient) client = on;
		else server = on;
	}

	/** Does this one have a head that can grow? */
	public static boolean has(Entity entity) {
		return entity instanceof LivingEntity && !NONE.contains(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath());
	}

	/** Where the big head is, or null if there is none. */
	public static AABB of(Entity entity) {
		if (!(entity.level().isClientSide() ? client : server) || !(entity instanceof LivingEntity e) || Shape.body(e) != null) return null;
		if (!has(e)) return null;
		double w = e.getBbWidth() / Shape.width(e), s = e.getScale();
		double half = Math.min(0.25 * s, w * 0.4) * SIZE;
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
		if (!(source.level().isClientSide() ? client : server)) return found;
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
		if (!(source.level().isClientSide() ? client : server)) return;
		for (Entity e : source.level().getEntities(source, box.inflate(3), matching)) {
			AABB head = of(e);
			if (head == null || own(source, e) || found.stream().anyMatch(hit -> hit.getEntity() == e)) continue;
			head = head.inflate(margin);
			Vec3 at = head.contains(from) ? from : head.clip(from, to).orElse(null);
			if (at != null) found.add(new EntityHitResult(e, at));
		}
	}
}
