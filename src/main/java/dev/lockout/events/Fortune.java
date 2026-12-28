package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What players have won and lost of themselves: hearts, speed and strength. Stays for the rest of the run. */
public final class Fortune {
	/** Worth as much as items of the same value at the gambling events. */
	public enum Stat {
		HEART("heart", "apple", 20, 2, AttributeModifier.Operation.ADD_VALUE),
		SPEED("speed", "sugar", 12, 0.05, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
		JUMP("jump", "rabbit_foot", 10, 0.06, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
		ATTACK("attack", "iron_sword", 15, 0.08, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
		DIG("dig", "iron_pickaxe", 10, 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

		public final String id, icon;
		public final double value;
		final double step;
		final AttributeModifier.Operation operation;

		Stat(String id, String icon, double value, double step, AttributeModifier.Operation operation) {
			this.id = id;
			this.icon = icon;
			this.value = value;
			this.step = step;
			this.operation = operation;
		}

		Holder<Attribute> attribute() {
			return switch (this) {
				case HEART -> Attributes.MAX_HEALTH;
				case SPEED -> Attributes.MOVEMENT_SPEED;
				case JUMP -> Attributes.JUMP_STRENGTH;
				case ATTACK -> Attributes.ATTACK_DAMAGE;
				case DIG -> Attributes.BLOCK_BREAK_SPEED;
			};
		}

		/** What one piece of it is, for example 5 percent. */
		public int percent() {
			return (int) Math.round(step * 100);
		}
	}

	/** Nobody can gamble away more than this, or everything would be lost at some point. */
	private static final int LOWEST = -4;

	private final Match match;
	private final Map<UUID, int[]> all = new HashMap<>();

	Fortune(Match match) {
		this.match = match;
	}

	private int[] of(UUID id) {
		return all.computeIfAbsent(id, k -> new int[Stat.values().length]);
	}

	/** How much of it the player could still give away. */
	int spare(ServerPlayer player, Stat stat) {
		int left = of(player.getUUID())[stat.ordinal()] - LOWEST;
		// Three hearts always stay.
		if (stat == Stat.HEART) left = Math.min(left, (int) ((player.getMaxHealth() - 6) / 2));
		return Math.max(0, left);
	}

	void add(UUID id, Stat stat, int amount) {
		if (amount == 0) return;
		of(id)[stat.ordinal()] += amount;
		ServerPlayer player = match.server.getPlayerList().getPlayer(id);
		if (player != null) apply(player);
	}

	void apply(ServerPlayer player) {
		int[] mine = all.get(player.getUUID());
		if (mine == null) return;
		for (Stat stat : Stat.values()) Match.modifier(player, stat.attribute(), "fortune_" + stat.id, mine[stat.ordinal()] * stat.step, stat.operation);
		if (player.isAlive() && player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
	}

	void clear() {
		match.online().forEach(this::remove);
		all.clear();
	}

	void remove(ServerPlayer player) {
		for (Stat stat : Stat.values()) Match.modifier(player, stat.attribute(), "fortune_" + stat.id, 0, stat.operation);
	}

	CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		all.forEach((id, list) -> tag.putIntArray(id.toString(), list));
		return tag;
	}

	void load(CompoundTag tag) {
		for (String key : tag.keySet()) tag.getIntArray(key).filter(a -> a.length == Stat.values().length).ifPresent(a -> all.put(UUID.fromString(key), a));
	}
}
