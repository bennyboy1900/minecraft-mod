package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Places outside of the world where some events happen. Whoever is sent there has a way back, whatever goes wrong. */
public final class Rooms {
	/** Everything between these two numbers on the z axis of the stage belongs to the events. */
	private static final int NEAR = 2000;
	private static final int FAR = 3900;

	private record Way(ResourceKey<Level> level, Vec3 pos, float yaw, float pitch) {
	}

	private final Match match;
	private final Map<UUID, Way> ways = new HashMap<>();

	Rooms(Match match) {
		this.match = match;
	}

	public static boolean inside(Vec3 pos) {
		return pos.z > NEAR && pos.z < FAR;
	}

	static boolean inside(ServerPlayer player) {
		return player.level().dimension() == Lockout.STAGE && inside(player.position());
	}

	ServerLevel level() {
		return match.stage();
	}

	/** The place somebody was taken from. */
	Vec3 origin(ServerPlayer player) {
		Way way = ways.get(player.getUUID());
		return way == null ? null : way.pos;
	}

	void enter(ServerPlayer player, Vec3 to, float yaw, float pitch) {
		if (!inside(player)) ways.put(player.getUUID(), new Way(player.level().dimension(), player.position(), player.getYRot(), player.getXRot()));
		player.closeContainer();
		Match.modifier(player, Attributes.BLOCK_BREAK_SPEED, "event_room", -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		player.stopRiding();
		player.fallDistance = 0;
		player.teleportTo(level(), to.x, to.y, to.z, Set.of(), yaw, pitch, true);
	}

	void back(ServerPlayer player) {
		Way way = ways.remove(player.getUUID());
		Match.modifier(player, Attributes.BLOCK_BREAK_SPEED, "event_room", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		if (!inside(player)) return;
		player.stopRiding();
		player.fallDistance = 0;
		ServerLevel level = way == null ? null : match.server.getLevel(way.level);
		if (level == null) {
			level = match.server.overworld();
			BlockPos spawn = level.getRespawnData().pos();
			player.teleportTo(level, spawn.getX() + 0.5, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ()), spawn.getZ() + 0.5, Set.of(), 0, 0, true);
		} else player.teleportTo(level, way.pos.x, way.pos.y, way.pos.z, Set.of(), way.yaw, way.pitch, true);
		player.setDeltaMovement(Vec3.ZERO);
	}

	/** Nobody stays behind when the event is over or the game was started again in the middle of it. */
	void sweep(boolean open) {
		if (!open) for (ServerPlayer p : match.playing()) if (inside(p) && p.isAlive()) back(p);
	}

	CompoundTag save() {
		CompoundTag all = new CompoundTag();
		ways.forEach((id, w) -> {
			CompoundTag t = new CompoundTag();
			t.putString("level", w.level.identifier().toString());
			t.putDouble("x", w.pos.x);
			t.putDouble("y", w.pos.y);
			t.putDouble("z", w.pos.z);
			t.putFloat("yaw", w.yaw);
			all.put(id.toString(), t);
		});
		return all;
	}

	void load(CompoundTag all) {
		for (String id : all.keySet()) {
			CompoundTag t = all.getCompoundOrEmpty(id);
			ways.put(UUID.fromString(id), new Way(ResourceKey.create(Registries.DIMENSION, Identifier.parse(t.getStringOr("level", "minecraft:overworld"))),
					new Vec3(t.getDoubleOr("x", 0), t.getDoubleOr("y", 100), t.getDoubleOr("z", 0)), t.getFloatOr("yaw", 0), 0));
		}
	}

	// ---- building

	/** Without neighbours noticing, there is nothing here that could fall or flow. */
	static void set(ServerLevel level, int x, int y, int z, BlockState state) {
		BlockPos pos = new BlockPos(x, y, z);
		if (level.getBlockState(pos) != state) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
	}

	static void fill(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
		for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(level, x, y, z, state);
	}
}
