package dev.lockout.game;

import com.google.gson.JsonObject;
import dev.lockout.core.ObjectiveDef;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** Titles of tasks. Simple ones are put together from vanilla names, so that they are translated into every language. */
public final class ObjectiveText {
	private ObjectiveText() {
	}

	public static MutableComponent title(ObjectiveDef task) {
		if (task.named()) return Component.translatable("objective.lockout." + task.id());
		JsonObject trigger = task.trigger();
		String type = trigger.get("type").getAsString();
		boolean many = task.goal() > 1;
		String key = "objective.lockout." + type + (many ? "_n" : "");
		Component subject = switch (type) {
			case "obtain", "craft" -> itemName(trigger.getAsJsonArray("items").get(0).getAsString());
			case "kill" -> BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(trigger.getAsJsonArray("entities").get(0).getAsString())).getDescription();
			default -> Component.literal(task.id());
		};
		return many ? Component.translatable(key, task.goal(), subject) : Component.translatable(key, subject);
	}

	public static Component itemName(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)).getDefaultInstance().getItemName();
	}
}
