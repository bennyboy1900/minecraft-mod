package dev.lockout.quiz;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.lockout.Lockout;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Things and animals on the stage. What stands on the platform in the middle travels with it: down into the shaft,
 * and up again with something new. Heights are given for the platform when it is up.
 */
public final class Props {
	private static final class Thing {
		private final Entity entity;
		private final Vec3 at;
		private final float yaw;
		private double spin;

		private Thing(Entity entity, Vec3 at, float yaw) {
			this.entity = entity;
			this.at = at;
			this.yaw = yaw;
		}
	}

	private final ServerLevel level;
	private final List<Thing> things = new ArrayList<>();
	private double from, to;
	private int clock, since, ticks = 1;
	private boolean dirty;

	Props(ServerLevel level) {
		this.level = level;
	}

	// ---- the lift

	public void down(int ticks) {
		travel(-Studio.PIT, ticks);
	}

	public void up(int ticks) {
		travel(0, ticks);
	}

	private void travel(double goal, int ticks) {
		from = height();
		to = goal;
		since = clock;
		this.ticks = Math.max(1, ticks);
		dirty = true;
	}

	/** How far the platform is below the stage right now, 0 or less. */
	public double height() {
		double t = Math.clamp((clock - since) / (double) ticks, 0, 1);
		return from + (to - from) * t * t * (3 - 2 * t);
	}

	public boolean moving() {
		return clock - since < ticks;
	}

	CompoundTag lift() {
		return Tags.of("from", from, "to", to, "ago", clock - since, "ticks", ticks);
	}

	boolean takeDirty() {
		boolean was = dirty;
		dirty = false;
		return was;
	}

	void tick() {
		clock++;
		things.removeIf(t -> t.entity.isRemoved());
		for (Thing t : things) {
			if (!moving() && clock - since > ticks + 3 && t.spin == 0) continue;
			place(t);
		}
	}

	private void place(Thing t) {
		float yaw = (float) (t.yaw + clock * t.spin);
		t.entity.snapTo(t.at.x, t.at.y + height(), t.at.z, yaw, t.entity.getXRot());
		if (t.entity instanceof LivingEntity) {
			t.entity.setYHeadRot(yaw);
			t.entity.setYBodyRot(yaw);
		}
	}

	public void clear() {
		things.forEach(t -> t.entity.discard());
		things.clear();
	}

	// ---- things on the platform, relative to its middle

	private <T extends Entity> T stand(T entity, double x, double y, double z, float yaw) {
		Thing t = new Thing(entity, Studio.C.add(x, 1 + y, z), yaw);
		things.add(t);
		place(t);
		return entity;
	}

	/** Lets something turn, in degrees per tick. */
	public void spin(Entity entity, double speed) {
		for (Thing t : things) if (t.entity == entity) t.spin = speed;
	}

	public Entity item(String id, double x, double y, double z, double size) {
		return stand(itemDisplay(level, id, Studio.C, size), x, y, z, 0);
	}

	/** A block of any size. The point is the middle of its lower side. */
	public Entity block(String state, double x, double y, double z, double sx, double sy, double sz) {
		return stand(blockDisplay(level, state, Studio.C, sx, sy, sz), x, y, z, 0);
	}

	public Entity text(String text, double x, double y, double z, double size, int color) {
		return stand(textDisplay(level, text, Studio.C, size, color), x, y, z, 0);
	}

	/** An animal or monster that only stands there. */
	public <T extends Mob> T mob(EntityType<? extends T> type, double x, double y, double z, float yaw) {
		T mob = spawn(level, type, Studio.C, yaw);
		mob.setNoAi(true);
		mob.setNoGravity(true);
		mob.setSilent(true);
		mob.setPermanentlyInvulnerable(true);
		return stand(mob, x, y, z, yaw);
	}

	public Entity figure(String nbt, double x, double y, double z, float yaw) {
		return stand(load(level, nbt, Studio.C, yaw), x, y, z, yaw);
	}

	// ---- used by the arenas as well

	public static EntityType<?> type(String id) {
		return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id));
	}

	@SuppressWarnings("unchecked")
	public static EntityType<? extends Mob> mobType(String id) {
		return (EntityType<? extends Mob>) type(id);
	}

	public static <T extends Mob> T spawn(ServerLevel level, EntityType<? extends T> type, Vec3 at, float yaw) {
		T mob = type.create(level, EntitySpawnReason.EVENT);
		mob.setPersistenceRequired();
		mob.snapTo(at.x, at.y, at.z, yaw, 0);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
		// Without this it digs itself in at once and is gone.
		if (mob instanceof net.minecraft.world.entity.monster.warden.Warden) mob.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.DIG_COOLDOWN, net.minecraft.util.Unit.INSTANCE);
		level.addFreshEntity(mob);
		return mob;
	}

	public static Entity load(ServerLevel level, String nbt, Vec3 at, float yaw) {
		return load(level, parse(nbt), at, yaw);
	}

	public static Entity load(ServerLevel level, CompoundTag tag, Vec3 at, float yaw) {
		Entity entity = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.COMMAND, false), e -> {
			e.snapTo(at.x, at.y, at.z, yaw, 0);
			e.setYHeadRot(yaw);
			e.setYBodyRot(yaw);
			return e;
		});
		level.addFreshEntityWithPassengers(entity);
		return entity;
	}

	public static CompoundTag parse(String text) {
		try {
			return TagParser.parseCompoundFully(text);
		} catch (CommandSyntaxException e) {
			throw new IllegalArgumentException(text, e);
		}
	}

	public static String transformation(double x, double y, double z, double sx, double sy, double sz, boolean turned) {
		return "transformation:{translation:[" + x + "f," + y + "f," + z + "f],left_rotation:" + (turned ? "[0f,1f,0f,0f]" : "[0f,0f,0f,1f]") + ",right_rotation:[0f,0f,0f,1f],scale:[" + sx + "f," + sy + "f," + sz + "f]}";
	}

	public static Entity itemDisplay(ServerLevel level, String id, Vec3 at, double size) {
		return itemDisplay(level, id, at, size, true);
	}

	/** @param bright always as light as by day, otherwise it takes the light of its place */
	public static Entity itemDisplay(ServerLevel level, String id, Vec3 at, double size, boolean bright) {
		return load(level, "{id:\"minecraft:item_display\",item:{id:\"" + id + "\",count:1},item_display:\"fixed\",teleport_duration:2," + (bright ? "brightness:{sky:15,block:15}," : "") + "view_range:2f,"
				+ transformation(0, 0, 0, size, size, size, true) + "}", at, 0);
	}

	public static Entity blockDisplay(ServerLevel level, String state, Vec3 at, double sx, double sy, double sz) {
		String name = state, props = "";
		int bracket = state.indexOf('[');
		if (bracket > 0) {
			name = state.substring(0, bracket);
			StringBuilder all = new StringBuilder();
			for (String pair : state.substring(bracket + 1, state.length() - 1).split(",")) {
				String[] p = pair.split("=");
				all.append(all.isEmpty() ? "" : ",").append(p[0]).append(":\"").append(p[1]).append('"');
			}
			props = ",properties:{" + all + "}";
		}
		return load(level, "{id:\"minecraft:block_display\",block_state:{id:\"minecraft:" + name + "\"" + props + "},teleport_duration:2,brightness:{sky:15,block:15},view_range:2f,"
				+ transformation(-sx / 2, 0, -sz / 2, sx, sy, sz, false) + "}", at, 0);
	}

	public static Entity textDisplay(ServerLevel level, String text, Vec3 at, double size, int color) {
		CompoundTag tag = parse("{id:\"minecraft:text_display\",billboard:\"center\",background:0,shadow:1b,teleport_duration:2,brightness:{sky:15,block:15},view_range:2f,"
				+ transformation(0, 0, 0, size, size, size, false) + "}");
		tag.put("text", ComponentSerialization.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), QuizText.of(text).copy().withColor(color)).getOrThrow());
		return load(level, tag, at, 0);
	}

	/** A test person without a will of its own. */
	public static LivingEntity dummy(ServerLevel level, String face, Vec3 at, float yaw) {
		return (LivingEntity) load(level, "{id:\"minecraft:mannequin\",hide_description:1b,profile:{texture:\"" + face + "\"}}", at, yaw);
	}

	public static ItemStack stack(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)).getDefaultInstance();
	}

	public static ItemStack stack(String id, int count) {
		ItemStack stack = stack(id);
		stack.setCount(count);
		return stack;
	}

	public static void sound(ServerLevel level, Vec3 at, String name, double volume, double pitch) {
		SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(name));
		if (sound == null) Lockout.LOGGER.warn("No sound called {}", name);
		else level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, (float) volume, (float) pitch);
	}

	public static void puff(ServerLevel level, ParticleOptions kind, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(kind, true, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}
}
