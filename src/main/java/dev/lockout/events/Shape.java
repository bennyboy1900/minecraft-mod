package dev.lockout.events;

import dev.lockout.mixin.EntityAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Bodies that are wider or thinner than the game made them. Server and client count alike, so what is drawn is also what fits through a door. */
public final class Shape {
	private static final Map<Integer, Float> SERVER = new ConcurrentHashMap<>();
	private static final Map<Integer, Float> CLIENT = new ConcurrentHashMap<>();

	private Shape() {
	}

	/** How much wider than usual, 1 for almost everybody. */
	public static float width(Entity entity) {
		if (entity.level() == null || !(entity instanceof LivingEntity)) return 1;
		// Salmon, slimes and others measure themselves while they are being created, before they have an id. Nobody can have changed them yet.
		int id = ((EntityAccessor) entity).lockout$rawId();
		float own = id == 0 ? 1 : (entity.level().isClientSide() ? CLIENT : SERVER).getOrDefault(id, 1F);
		return own * (Wide.is(entity) ? Wide.FACTOR : 1);
	}

	/** Changes the body on this side and measures it again. */
	public static void set(Entity entity, float width) {
		Map<Integer, Float> map = entity.level().isClientSide() ? CLIENT : SERVER;
		Float before = Math.abs(width - 1) < 0.01F ? map.remove(entity.getId()) : map.put(entity.getId(), width);
		if (before == null ? width != 1 : before != width) entity.refreshDimensions();
	}

	public static void forget(boolean client) {
		(client ? CLIENT : SERVER).clear();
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
