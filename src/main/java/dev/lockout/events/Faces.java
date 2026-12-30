package dev.lockout.events;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.lockout.Lockout;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.component.ResolvableProfile;

/** Skins that come with the mod. */
public final class Faces {
	static final ResolvableProfile HUNTER = skin("hunter");

	private Faces() {
	}

	public static ResolvableProfile skin(String name) {
		// With a name and a number nobody asks the servers of the game who that is.
		JsonObject json = new JsonObject();
		json.addProperty("name", Character.toUpperCase(name.charAt(0)) + name.substring(1));
		json.add("id", UUIDUtil.CODEC.encodeStart(JsonOps.INSTANCE, UUIDUtil.createOfflinePlayerUUID("lockout:" + name)).getOrThrow());
		json.addProperty("texture", Lockout.id("entity/" + name).toString());
		json.addProperty("model", "wide");
		return ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
	}
}
