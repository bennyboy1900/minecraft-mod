package dev.lockout.events;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/** Things that only stand there, described the way commands describe them. */
final class Props {
	private Props() {
	}

	static Entity load(ServerLevel level, String nbt, Vec3 at, float yaw) {
		return load(level, parse(nbt), at, yaw);
	}

	static Entity load(ServerLevel level, CompoundTag tag, Vec3 at, float yaw) {
		Entity entity = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.COMMAND, false), e -> {
			e.snapTo(at.x, at.y, at.z, yaw, 0);
			e.setYHeadRot(yaw);
			e.setYBodyRot(yaw);
			return e;
		});
		level.addFreshEntityWithPassengers(entity);
		return entity;
	}

	static CompoundTag parse(String text) {
		try {
			return TagParser.parseCompoundFully(text);
		} catch (CommandSyntaxException e) {
			throw new IllegalArgumentException(text, e);
		}
	}

	static String transformation(double x, double y, double z, double sx, double sy, double sz, boolean turned) {
		return "transformation:{translation:[" + x + "f," + y + "f," + z + "f],left_rotation:" + (turned ? "[0f,1f,0f,0f]" : "[0f,0f,0f,1f]") + ",right_rotation:[0f,0f,0f,1f],scale:[" + sx + "f," + sy + "f," + sz + "f]}";
	}

	static Entity itemDisplay(ServerLevel level, String id, Vec3 at, double size) {
		return itemDisplay(level, id, at, size, true);
	}

	/** @param bright always as light as by day, otherwise it takes the light of its place */
	static Entity itemDisplay(ServerLevel level, String id, Vec3 at, double size, boolean bright) {
		return load(level, "{id:\"minecraft:item_display\",item:{id:\"" + id + "\",count:1},item_display:\"fixed\",teleport_duration:2," + (bright ? "brightness:{sky:15,block:15}," : "") + "view_range:2f,"
				+ transformation(0, 0, 0, size, size, size, true) + "}", at, 0);
	}
}
