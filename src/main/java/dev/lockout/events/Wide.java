package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Everybody is twice as wide and just as tall. Not only to look at: whoever is that wide does not fit through a door. */
public final class Wide {
	public static final float FACTOR = 2;

	private static MinecraftServer server;
	private static boolean client;

	private Wide() {
	}

	/** The rooms of other events are built for people of the usual size. */
	public static boolean is(Entity entity) {
		Level level = entity.level();
		if (level == null || !(entity instanceof LivingEntity) || entity instanceof EnderDragon) return false;
		if (level.isClientSide() ? !client : server == null || level.getServer() != server) return false;
		return !level.dimension().identifier().getNamespace().equals(Lockout.MOD_ID);
	}

	/** @return whether something changed, then everybody needs to be measured again */
	public static boolean client(boolean on) {
		boolean changed = client != on;
		client = on;
		return changed;
	}

	static final class Everybody extends Run {
		private final Set<UUID> measured = new HashSet<>();

		@Override
		protected void start() {
			server = match.server;
			measure();
		}

		@Override
		protected void tick() {
			// Whoever is new here, or came back from another world.
			if (every(5)) measure();
		}

		private void measure() {
			for (ServerLevel level : match.server.getAllLevels()) for (Entity e : level.getAllEntities()) {
				if (e instanceof LivingEntity && is(e) && e.getBbWidth() < e.getDimensions(e.getPose()).width() - 0.01F) {
					e.refreshDimensions();
					if (measured.add(e.getUUID()) && random.nextInt(3) == 0) sound(e, named("entity.puffer_fish.blow_up"), 0.8F, 0.6F + random.nextFloat() * 0.3F);
				}
			}
		}

		@Override
		protected void stop() {
			server = null;
			for (ServerLevel level : match.server.getAllLevels()) for (Entity e : level.getAllEntities()) if (e instanceof LivingEntity) e.refreshDimensions();
			for (var p : players()) sound(p, named("entity.puffer_fish.blow_out"), 1, 0.8F);
		}
	}
}
