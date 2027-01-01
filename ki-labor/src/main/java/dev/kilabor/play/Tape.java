package dev.kilabor.play;

import com.mojang.serialization.JsonOps;
import dev.kilabor.mc.KiLabor;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPOutputStream;

/**
 * Writes down everything somebody could see around one runner: where everybody stands, which blocks change and what
 * there is to hear. {@link Replay} puts it back into a world made from the same seed.
 */
public final class Tape {
	static final byte END = 0, KEY = 1, ADD = 2, POS = 3, DATA = 4, WEAR = 5, SWING = 6, EVENT = 7, HURT = 8, GONE = 9, RIDE = 10, BLOCK = 11, STATE = 12, PACKET = 13, BOOM = 14, ME = 15, TIME = 16, STAGE = 17;
	/** After so many ticks everything is written down once more, so that one can start watching there. */
	static final int EVERY = 200;
	private static final double NEAR = 48, BLOCKS = 110;
	private static final List<Tape> ALL = new CopyOnWriteArrayList<>();

	private static final class Seen {
		Entity entity;
		double x, y, z;
		float yaw, pitch, head;
		byte[] data;
		final byte[][] wears = new byte[EquipmentSlot.values().length][];
		int vehicle = -1;
		boolean swings;
	}

	private final Path file;
	private final Map<Integer, Seen> known = new HashMap<>();
	private final Map<BlockState, Integer> states = new HashMap<>();
	private DataOutputStream out;
	private ServerLevel level;
	private Vec3 at = Vec3.ZERO;
	private int ticks, me = -2;
	private String doing = "";
	private float health = -1;

	/** What has changed in the worlds of this race so far, for everybody who starts there later: as it was first, and as it is. */
	private static final Map<ServerLevel, Map<Long, BlockState[]>> SO_FAR = new HashMap<>();

	static void fresh() {
		SO_FAR.clear();
	}

	Tape(Path file, net.minecraft.server.MinecraftServer server, int lane) {
		this.file = file;
		try {
			Files.createDirectories(file.getParent());
			out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(file), 1 << 14, true), 1 << 16));
			ALL.add(this);
		} catch (IOException e) {
			broken(e);
		}
		for (ResourceKey<Level> kind : List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
			ServerLevel l = Lane.level(server, lane, kind);
			Map<Long, BlockState[]> all = SO_FAR.get(l);
			if (all != null) all.forEach((pos, s) -> {
				if (s[0] != s[1]) put(l, pos, s[0], s[1]);
			});
		}
	}

	private void broken(IOException e) {
		KiLabor.LOGGER.warn("Aufnahme abgebrochen", e);
		out = null;
		ALL.remove(this);
	}

	int ticks() {
		return ticks;
	}

	private interface Write {
		void to(DataOutputStream out) throws IOException;
	}

	private void write(Write w) {
		if (out == null) return;
		try {
			w.to(out);
		} catch (IOException e) {
			broken(e);
		}
	}

	/** One tick of him, after everything has happened. */
	void tick(ServerLevel level, Vec3 at, Entity body, float health, String doing) {
		if (out == null) return;
		boolean key = ticks % EVERY == 0;
		if (level != this.level) {
			for (int id : List.copyOf(known.keySet())) gone(id);
			this.level = level;
			key = true;
		}
		this.at = at;
		if (key) {
			write(o -> {
				o.writeByte(KEY);
				o.writeByte(world(level));
				o.writeByte(TIME);
				o.writeLong(level.getOverworldClockTime());
				o.writeBoolean(level.isRaining());
			});
			for (Seen s : known.values()) {
				s.data = null;
				s.x = Double.NaN;
				s.vehicle = -1;
				Arrays.fill(s.wears, null);
			}
		}
		if (body != null) follow(body, key);
		if (key || ticks % 2 == 0) {
			Set<Integer> here = new HashSet<>();
			if (body != null) here.add(body.getId());
			for (Entity e : level.getEntities((Entity) null, AABB.ofSize(at, NEAR * 2, NEAR * 2, NEAR * 2), e -> e != body && shown(e))) {
				here.add(e.getId());
				follow(e, key);
			}
			if (Lane.kind(level) == Level.END) for (Entity e : level.getAllEntities()) if ((e instanceof EnderDragon || e instanceof EndCrystal) && !here.contains(e.getId())) {
				here.add(e.getId());
				follow(e, key);
			}
			for (int id : List.copyOf(known.keySet())) if (!here.contains(id)) gone(id);
		}
		int id = body == null ? -1 : body.getId();
		if (key || id != me || health != this.health || !doing.equals(this.doing)) {
			me = id;
			this.health = health;
			this.doing = doing;
			write(o -> {
				o.writeByte(ME);
				o.writeInt(id);
				o.writeFloat(health);
				o.writeUTF(doing);
				o.writeFloat((float) at.x);
				o.writeFloat((float) at.y);
				o.writeFloat((float) at.z);
			});
		}
		ticks++;
		boolean save = key;
		write(o -> {
			o.writeByte(END);
			if (save) o.flush();
		});
	}

	void reached(Stage s) {
		write(o -> {
			o.writeByte(STAGE);
			o.writeByte(s.ordinal());
		});
	}

	private static boolean shown(Entity e) {
		return !(e instanceof Player) && e.isAlive() | e instanceof LivingEntity && !(e instanceof net.minecraft.world.entity.Marker);
	}

	private void gone(int id) {
		known.remove(id);
		write(o -> {
			o.writeByte(GONE);
			o.writeInt(id);
		});
	}

	private void follow(Entity e, boolean key) {
		int id = e.getId();
		Seen s = known.get(id);
		if (s == null || key) {
			if (s == null) known.put(id, s = new Seen());
			s.entity = e;
			s.x = Double.NaN;
			write(o -> {
				o.writeByte(ADD);
				o.writeInt(id);
				o.writeUTF(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
			});
		}
		Seen k = s;
		int vehicle = e.getVehicle() == null ? -1 : e.getVehicle().getId();
		float head = e.getYHeadRot();
		if (e.getX() != k.x || e.getY() != k.y || e.getZ() != k.z || e.getYRot() != k.yaw || e.getXRot() != k.pitch || head != k.head) {
			k.x = e.getX();
			k.y = e.getY();
			k.z = e.getZ();
			k.yaw = e.getYRot();
			k.pitch = e.getXRot();
			k.head = head;
			write(o -> {
				o.writeByte(POS);
				o.writeInt(id);
				o.writeFloat((float) k.x);
				o.writeFloat((float) k.y);
				o.writeFloat((float) k.z);
				o.writeShort(turn(k.yaw));
				o.writeShort(turn(k.pitch));
				o.writeShort(turn(head));
			});
		}
		if (vehicle != k.vehicle) {
			k.vehicle = vehicle;
			write(o -> {
				o.writeByte(RIDE);
				o.writeInt(id);
				o.writeInt(vehicle);
			});
		}
		byte[] data = data(e);
		if (!Arrays.equals(data, k.data)) {
			k.data = data;
			write(o -> {
				o.writeByte(DATA);
				o.writeInt(id);
				blob(o, data);
			});
		}
		if (!(e instanceof LivingEntity l)) return;
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack item = l.getItemBySlot(slot);
			byte[] worn = item.isEmpty() ? new byte[0] : bytes(b -> ItemStack.OPTIONAL_STREAM_CODEC.encode(b, item));
			if (Arrays.equals(worn, k.wears[slot.ordinal()]) || worn.length == 0 && k.wears[slot.ordinal()] == null) continue;
			k.wears[slot.ordinal()] = worn;
			write(o -> {
				o.writeByte(WEAR);
				o.writeInt(id);
				o.writeByte(slot.ordinal());
				blob(o, worn);
			});
		}
		boolean swings = l.isSwinging() && l.getSwingAnimation(1) < 0.3F;
		if (swings && !k.swings) write(o -> {
			o.writeByte(SWING);
			o.writeInt(id);
			o.writeBoolean(l.getCurrentSwing() != null && l.getCurrentSwing().hand() == InteractionHand.OFF_HAND);
		});
		k.swings = swings;
	}

	private static short turn(float degrees) {
		return (short) Math.round(net.minecraft.util.Mth.wrapDegrees(degrees) * 182);
	}

	private static void blob(DataOutputStream o, byte[] b) throws IOException {
		o.writeInt(b.length);
		o.write(b);
	}

	private byte[] bytes(java.util.function.Consumer<RegistryFriendlyByteBuf> what) {
		RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
		what.accept(b);
		byte[] all = new byte[b.readableBytes()];
		b.readBytes(all);
		return all;
	}

	private byte[] data(Entity e) {
		return bytes(b -> {
			for (SynchedEntityData.DataItem<?> i : e.getEntityData().itemsById) i.value().write(b);
			b.writeByte(255);
		});
	}

	/** Which of the three worlds. */
	private static int world(Level l) {
		var k = Lane.kind(l);
		return k == Level.NETHER ? 1 : k == Level.END ? 2 : 0;
	}

	private int state(BlockState s) {
		Integer i = states.get(s);
		if (i != null) return i;
		states.put(s, states.size());
		String text = BlockState.CODEC.encodeStart(JsonOps.INSTANCE, s).getOrThrow().toString();
		write(o -> {
			o.writeByte(STATE);
			o.writeUTF(text);
		});
		return states.size() - 1;
	}

	private boolean far(double x, double y, double z, double most) {
		return Lane.kind(level) != Level.END && at.distanceToSqr(x, y, z) > most * most;
	}

	/** A block near him is a different one now. */
	public static void changed(ServerLevel level, BlockPos pos, BlockState old, BlockState now) {
		if (old == now || !level.getServer().isSameThread()) return;
		if (Near.runs(level) && !Lane.still(level)) {
			BlockState[] s = SO_FAR.computeIfAbsent(level, k -> new HashMap<>()).computeIfAbsent(pos.asLong(), k -> new BlockState[]{old, now});
			s[1] = now;
		}
		for (Tape t : ALL) {
			if (t.level != level || t.far(pos.getX(), pos.getY(), pos.getZ(), BLOCKS)) continue;
			t.put(level, pos.asLong(), old, now);
		}
	}

	private void put(ServerLevel level, long at, BlockState old, BlockState now) {
		int a = state(old), b = state(now);
		write(o -> {
			o.writeByte(BLOCK);
			o.writeByte(world(level));
			o.writeLong(at);
			o.writeInt(a);
			o.writeInt(b);
		});
	}

	public static void heard(ResourceKey<Level> dimension, double x, double y, double z, Packet<?> packet) {
		if (ALL.isEmpty()) return;
		int kind = packet instanceof ClientboundLevelEventPacket ? 0 : packet instanceof ClientboundSoundPacket ? 1 : packet instanceof ClientboundBlockDestructionPacket ? 2 : packet instanceof ClientboundBlockEventPacket ? 3 : -1;
		if (kind < 0) return;
		for (Tape t : ALL) {
			if (t.level == null || t.level.dimension() != dimension || !t.level.getServer().isSameThread() || t.far(x, y, z, 40)) continue;
			byte[] b = t.bytes(o -> {
				switch (packet) {
					case ClientboundLevelEventPacket p -> ClientboundLevelEventPacket.STREAM_CODEC.encode(o, p);
					case ClientboundSoundPacket p -> ClientboundSoundPacket.STREAM_CODEC.encode(o, p);
					case ClientboundBlockDestructionPacket p -> ClientboundBlockDestructionPacket.STREAM_CODEC.encode(o, p);
					case ClientboundBlockEventPacket p -> ClientboundBlockEventPacket.STREAM_CODEC.encode(o, p);
					default -> {
					}
				}
			});
			t.write(o -> {
				o.writeByte(PACKET);
				o.writeByte(kind);
				o.writeFloat((float) x);
				o.writeFloat((float) y);
				o.writeFloat((float) z);
				blob(o, b);
			});
		}
	}

	public static void boom(ServerLevel level, double x, double y, double z) {
		for (Tape t : ALL) if (t.level == level && !t.far(x, y, z, 64)) t.write(o -> {
			o.writeByte(BOOM);
			o.writeFloat((float) x);
			o.writeFloat((float) y);
			o.writeFloat((float) z);
		});
	}

	public static void event(Entity e, byte event) {
		for (Tape t : ALL) if (t.level == e.level() && t.known.containsKey(e.getId())) t.write(o -> {
			o.writeByte(EVENT);
			o.writeInt(e.getId());
			o.writeByte(event);
		});
	}

	public static void hurt(Entity e) {
		for (Tape t : ALL) if (t.level == e.level() && t.known.containsKey(e.getId())) t.write(o -> {
			o.writeByte(HURT);
			o.writeInt(e.getId());
		});
	}

	void close() {
		ALL.remove(this);
		write(DataOutputStream::close);
		out = null;
	}
}
