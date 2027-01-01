package dev.kilabor.play;

import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.JsonOps;
import dev.kilabor.lab.Group;
import dev.kilabor.mc.KiLabor;
import dev.kilabor.mc.Session;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Plays a {@link Tape} in a world made from the same seed. Everything that stands around is a real thing of the game,
 * so one can fly around and look at it from all sides. The world itself holds still, only the tape changes it.
 */
public final class Replay implements Session {
	/** Clients, no neighbours, no drops, nothing that a block would do on its own. */
	private static final int QUIET = 2 | 16 | 32 | 256 | 512;
	private static Replay current;
	private static final String TAG = "kilabor_replay";

	private record Change(int tick, int world, long pos, int old, int now) {
	}

	private final MinecraftServer server;
	public final Run run;
	private final byte[] data;
	private final List<Integer> offsets = new ArrayList<>(), keys = new ArrayList<>();
	private final List<Change> changes = new ArrayList<>();
	private final List<BlockState> states = new ArrayList<>();
	/** What every block looks like now that has ever changed, by world and chunk. */
	@SuppressWarnings("unchecked")
	private final Long2ObjectOpenHashMap<Long2IntOpenHashMap>[] wanted = new Long2ObjectOpenHashMap[]{new Long2ObjectOpenHashMap<>(), new Long2ObjectOpenHashMap<>(), new Long2ObjectOpenHashMap<>()};
	private final List<Pair<ServerLevel, Long>> loaded = new ArrayList<>();
	private final List<Entity> strangers = new ArrayList<>();
	private final Map<Integer, Entity> cast = new HashMap<>();
	private final java.util.Set<Entity> joined = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
	private int now, change;
	private ServerLevel level;
	private Vec3 at = Vec3.ZERO;
	private int star = -1;
	private float health = 20;
	private String doing = "";
	public volatile boolean paused;
	private volatile int jump = -1;
	private int waiting;
	/** How many times as fast as it really was. */
	public volatile float speed = 1;
	private double due;
	/** Nobody can see him yet, so nothing happens until then. */
	public volatile long hold;
	private long clock;

	public static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, fresh) -> {
			if (current != null && current.mine(level)) current.loaded.add(Pair.of(level, chunk.getPos().pack()));
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (current != null && current.mine(level) && !(entity instanceof Player) && !entity.entityTags().contains(TAG)) current.strangers.add(entity);
		});
	}

	private boolean mine(ServerLevel l) {
		return l == worlds[0] || l == worlds[1] || l == worlds[2];
	}

	/** In worlds of its own, so that everything else can go on. */
	private final ServerLevel[] worlds = new ServerLevel[3];
	private final int lane;

	private Replay(MinecraftServer server, Run run, byte[] data) throws IOException {
		this.server = server;
		this.run = run;
		this.data = data;
		scan();
		if (keys.isEmpty()) throw new IOException("leer");
		lane = Lane.open(server, run.seed, true);
		worlds[0] = Lane.level(server, lane, Level.OVERWORLD);
		worlds[1] = Lane.level(server, lane, Level.NETHER);
		worlds[2] = Lane.level(server, lane, Level.END);
		level = worlds[0];
	}

	/** @param from where in the recording to start
	 * @return null if it cannot be read */
	public static Replay of(MinecraftServer server, Run run, int from) {
		try (InputStream in = new GZIPInputStream(School.read(run))) {
			ByteArrayOutputStream all = new ByteArrayOutputStream();
			byte[] part = new byte[1 << 16];
			try {
				for (int n; (n = in.read(part)) > 0; ) all.write(part, 0, n);
			} catch (EOFException e) {
				KiLabor.LOGGER.info("Aufnahme {} endet mittendrin", run.id);
			}
			Replay r = new Replay(server, run, all.toByteArray());
			current = r;
			server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
			r.jump = Math.clamp(from, 0, r.offsets.size() - 1);
			return r;
		} catch (IOException | RuntimeException e) {
			KiLabor.LOGGER.warn("Aufnahme {} nicht lesbar", run.id, e);
			return null;
		}
	}

	private static byte[] blob(DataInputStream in) throws IOException {
		byte[] b = new byte[in.readInt()];
		in.readFully(b);
		return b;
	}

	/** Goes through all of it once: where every tick begins, and which blocks change when. */
	private void scan() throws IOException {
		ByteArrayInputStream bytes = new ByteArrayInputStream(data);
		DataInputStream in = new DataInputStream(bytes);
		int start = 0, tick = 0;
		boolean key = false;
		try {
			while (true) {
				if (bytes.available() == 0) break;
				byte op = in.readByte();
				switch (op) {
					case Tape.END -> {
						if (key) keys.add(tick);
						key = false;
						offsets.add(start);
						start = data.length - bytes.available();
						tick++;
					}
					case Tape.KEY -> {
						in.readByte();
						key = true;
					}
					case Tape.ADD -> {
						in.readInt();
						in.readUTF();
					}
					case Tape.POS -> in.skipNBytes(22);
					case Tape.DATA -> {
						in.readInt();
						blob(in);
					}
					case Tape.WEAR -> {
						in.skipNBytes(5);
						blob(in);
					}
					case Tape.SWING, Tape.EVENT -> in.skipNBytes(5);
					case Tape.HURT, Tape.GONE -> in.skipNBytes(4);
					case Tape.RIDE -> in.skipNBytes(8);
					case Tape.BLOCK -> changes.add(new Change(tick, in.readByte(), in.readLong(), in.readInt(), in.readInt()));
					case Tape.STATE -> states.add(BlockState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(in.readUTF())).result().orElse(Blocks.STONE.defaultBlockState()));
					case Tape.PACKET -> {
						in.skipNBytes(13);
						blob(in);
					}
					case Tape.BOOM -> in.skipNBytes(12);
					case Tape.ME -> {
						in.skipNBytes(8);
						in.readUTF();
						in.skipNBytes(12);
					}
					case Tape.TIME -> in.skipNBytes(9);
					case Tape.STAGE -> in.readByte();
					default -> throw new IOException("unbekannt: " + op);
				}
			}
		} catch (EOFException e) {
			// The game was closed in the middle of it. Everything before that is fine.
		}
	}

	// ------------------------------------------------------------------ for the screens

	public int length() {
		return offsets.size();
	}

	public int now() {
		return now;
	}

	/** Goes to another place in the recording. */
	public void jump(int tick) {
		jump = Math.clamp(tick, 0, offsets.size() - 1);
	}

	/** To the next part of the way, or back to the last one. */
	public void step(int by) {
		int to = by > 0 ? offsets.size() - 1 : 0;
		for (int m : run.mark) {
			if (m < 0) continue;
			int t = before(m);
			if (by > 0 && t > now + 20 && t < to) to = t;
			if (by < 0 && t < now - 100 && t > to) to = t;
		}
		jump(to);
	}

	/** A little earlier than that, to see how it comes to it. */
	public static int before(int mark) {
		return Math.max(0, mark - 20 * 15);
	}

	// ------------------------------------------------------------------ the tape

	@Override
	public void tick() {
		clean();
		if (jump >= 0) {
			int to = jump;
			jump = -1;
			seek(to);
		}
		level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(BlockPos.containing(at)), 4);
		if (!level.isPositionEntityTicking(BlockPos.containing(at)) && waiting++ < 400) return;
		waiting = 0;
		// Real time, no matter how fast the training next door runs.
		long time = System.nanoTime();
		// After a jump the screen needs a moment until the world around him is there. He waits for it.
		if (time < hold) {
			clock = 0;
			due = 0;
			return;
		}
		due += clock == 0 ? 0 : Math.min(0.5, (time - clock) / 1e9) * 20 * speed;
		clock = time;
		if (paused) due = 0;
		// Nobody can see more than that between two pictures.
		for (int i = 0; due >= 1 && i < 60; i++, due--) if (now < offsets.size()) play(now++, true);
		if (due > 2) due = 0;
	}

	private void clean() {
		for (Entity e : List.copyOf(strangers)) if (!e.isRemoved()) e.discard();
		strangers.clear();
		List<Pair<ServerLevel, Long>> all = List.copyOf(loaded);
		loaded.clear();
		for (var p : all) for (int w = 0; w < 3; w++) {
			if (world(w) != p.getFirst()) continue;
			Long2IntOpenHashMap chunk = wanted[w].get((long) p.getSecond());
			if (chunk == null) continue;
			for (var e : chunk.long2IntEntrySet()) put(p.getFirst(), BlockPos.of(e.getLongKey()), e.getIntValue());
		}
	}

	private ServerLevel world(int i) {
		return worlds[i];
	}

	private void put(ServerLevel l, BlockPos pos, int state) {
		if (l.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) return;
		BlockState s = states.get(state);
		if (l.getBlockState(pos) != s) l.setBlock(pos, s, QUIET);
	}

	private void block(Change c, boolean back) {
		int state = back ? c.old : c.now;
		BlockPos pos = BlockPos.of(c.pos);
		wanted[c.world].computeIfAbsent(ChunkPos.containing(pos).pack(), k -> new Long2IntOpenHashMap()).put(c.pos, state);
		put(world(c.world), pos, state);
	}

	/** All blocks as they were before that tick. */
	private void blocks(int tick) {
		while (change < changes.size() && changes.get(change).tick < tick) block(changes.get(change++), false);
		while (change > 0 && changes.get(change - 1).tick >= tick) block(changes.get(--change), true);
	}

	private void seek(int to) {
		int key = 0;
		for (int k : keys) if (k <= to) key = k;
		for (Entity e : cast.values()) e.discard();
		cast.clear();
		star = -1;
		blocks(key);
		for (now = key; now < to; ) play(now++, false);
		play(now++, false);
	}

	private void play(int tick, boolean loud) {
		blocks(tick + 1);
		int from = offsets.get(tick);
		DataInputStream in = new DataInputStream(new ByteArrayInputStream(data, from, data.length - from));
		try {
			for (byte op; (op = in.readByte()) != Tape.END; ) read(op, in, loud);
		} catch (IOException e) {
			KiLabor.LOGGER.warn("Aufnahme beschädigt", e);
			now = offsets.size();
		}
	}

	private RegistryFriendlyByteBuf buffer(byte[] b) {
		return new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(b), server.registryAccess());
	}

	private void read(byte op, DataInputStream in, boolean loud) throws IOException {
		switch (op) {
			case Tape.KEY -> level = world(in.readByte());
			case Tape.TIME -> {
				long time = in.readLong();
				boolean rain = in.readBoolean();
				if (!Near.busy() && Math.abs(server.overworld().getOverworldClockTime() - time) > 60) server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + time);
				if (!Near.busy()) server.overworld().getWeatherData().setRaining(rain);
			}
			case Tape.ADD -> add(in.readInt(), in.readUTF());
			case Tape.POS -> {
				Entity e = cast.get(in.readInt());
				double x = in.readFloat(), y = in.readFloat(), z = in.readFloat();
				float yaw = in.readShort() / 182F, pitch = in.readShort() / 182F, head = in.readShort() / 182F;
				if (e == null) return;
				e.snapTo(x, y, z, yaw, pitch);
				e.setYHeadRot(head);
				if (e instanceof LivingEntity l) l.setYBodyRot(yaw);
				if (joined.add(e)) join(e);
			}
			case Tape.DATA -> {
				Entity e = cast.get(in.readInt());
				byte[] b = blob(in);
				if (e != null) values(e, b);
			}
			case Tape.WEAR -> {
				Entity e = cast.get(in.readInt());
				EquipmentSlot slot = EquipmentSlot.values()[in.readByte()];
				byte[] b = blob(in);
				if (!(e instanceof LivingEntity l)) return;
				ItemStack item = ItemStack.EMPTY;
				try {
					if (b.length > 0) item = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer(b));
				} catch (RuntimeException ignored) {
					// Something this game does not know.
				}
				l.setItemSlot(slot, item);
				level.getChunkSource().sendToTrackingPlayers(e, new ClientboundSetEquipmentPacket(e.getId(), List.of(Pair.of(slot, item.copy()))));
			}
			case Tape.SWING -> {
				Entity e = cast.get(in.readInt());
				boolean off = in.readBoolean();
				if (e instanceof LivingEntity l && loud) level.getChunkSource().sendToTrackingPlayers(e, new net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket(l, off ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT));
			}
			case Tape.EVENT -> {
				Entity e = cast.get(in.readInt());
				byte what = in.readByte();
				if (e != null && loud) level.broadcastEntityEvent(e, what);
			}
			case Tape.HURT -> {
				Entity e = cast.get(in.readInt());
				if (e != null && loud) level.broadcastDamageEvent(e, level.damageSources().generic());
			}
			case Tape.GONE -> {
				Entity e = cast.remove(in.readInt());
				if (e != null) e.discard();
			}
			case Tape.RIDE -> {
				Entity e = cast.get(in.readInt());
				Entity on = cast.get(in.readInt());
				if (e == null) return;
				if (on == null) e.stopRiding();
				else if (joined.contains(on) && joined.contains(e)) e.startRiding(on, true, false);
			}
			case Tape.BLOCK -> in.skipNBytes(17);
			case Tape.STATE -> in.readUTF();
			case Tape.PACKET -> {
				int kind = in.readByte();
				double x = in.readFloat(), y = in.readFloat(), z = in.readFloat();
				byte[] b = blob(in);
				if (!loud) return;
				try {
					RegistryFriendlyByteBuf o = buffer(b);
					Packet<ClientGamePacketListener> p = switch (kind) {
						case 0 -> ClientboundLevelEventPacket.STREAM_CODEC.decode(o);
						case 1 -> ClientboundSoundPacket.STREAM_CODEC.decode(o);
						case 2 -> ClientboundBlockDestructionPacket.STREAM_CODEC.decode(o);
						default -> ClientboundBlockEventPacket.STREAM_CODEC.decode(o);
					};
					server.getPlayerList().broadcast(null, x, y, z, 64, level.dimension(), p);
				} catch (RuntimeException ignored) {
					// A sound more or less.
				}
			}
			case Tape.BOOM -> {
				double x = in.readFloat(), y = in.readFloat(), z = in.readFloat();
				if (!loud) return;
				level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, x, y, z, 1, 0, 0, 0, 0);
				level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 4, 0.8F);
			}
			case Tape.ME -> {
				star = in.readInt();
				health = in.readFloat();
				doing = in.readUTF();
				at = new Vec3(in.readFloat(), in.readFloat(), in.readFloat());
			}
			case Tape.STAGE -> in.readByte();
			default -> throw new IOException("unbekannt: " + op);
		}
	}

	private void add(int id, String type) {
		Entity old = cast.get(id);
		if (old != null && !old.isRemoved() && old.level() == level) return;
		if (old != null) old.discard();
		Entity e = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(type)).create(level, EntitySpawnReason.LOAD);
		if (e == null) {
			cast.remove(id);
			return;
		}
		e.addTag(TAG);
		cast.put(id, e);
	}

	/** Only once it is known where it stands. */
	private void join(Entity e) {
		level.addFreshEntity(e);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private void values(Entity e, byte[] b) {
		try {
			RegistryFriendlyByteBuf o = buffer(b);
			for (int id; (id = o.readUnsignedByte()) != 255; ) {
				SynchedEntityData.DataValue v = SynchedEntityData.DataValue.read(o, id);
				if (id < e.getEntityData().itemsById.length && e.getEntityData().itemsById[id].getAccessor().serializer() == v.serializer()) e.getEntityData().set(new EntityDataAccessor(id, v.serializer()), v.value());
			}
		} catch (RuntimeException ignored) {
			// It looks a bit different then.
		}
	}

	// ------------------------------------------------------------------ what can be seen of it

	@Override
	public void close() {
		for (Entity e : cast.values()) e.discard();
		cast.clear();
		if (current == this) current = null;
		Lane.close(server, lane);
	}

	/** The world is closed. */
	public static void leave() {
		current = null;
		Lane.forget();
	}

	@Override
	public Group group() {
		return null;
	}

	@Override
	public String title() {
		return "Aufnahme: " + run.title();
	}

	@Override
	public List<View> views() {
		Entity e = cast.get(star);
		if (e != null) at = e.position();
		int[] done = new int[Stage.COUNT];
		for (int i = 0; i < done.length; i++) done[i] = run.mark[i] >= 0 && run.mark[i] <= now ? run.at[i] : -1;
		return List.of(new View(0, run.name, e == null || e.isRemoved() ? -1 : e.getId(), health / 20, now >= offsets.size() ? "Ende der Aufnahme" : doing, now / (float) offsets.size(), false, 0, at, null, RunSession.way(done)));
	}

	@Override
	public ServerLevel level() {
		return level;
	}

	@Override
	public Vec3 overview() {
		return at.add(0, 12, -12);
	}
}
