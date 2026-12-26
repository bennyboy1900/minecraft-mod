package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Who is standing on their shield right now. Both sides have to know, otherwise the server would not believe the client how it moves. */
public final class Board {
	/** What a rider tells the server and the server tells everybody else. */
	public static final int OFF = 0, ON = 1, KICK = 2, JUMP = 3;
	/** With enough momentum a single block is only a bump. */
	public static final float BUMP = 1.05F;
	private static final Set<Integer> SERVER = ConcurrentHashMap.newKeySet(), CLIENT = ConcurrentHashMap.newKeySet();
	/** Whether the own rider has enough momentum for a bump. Only counts on the client, the server is generous. */
	public static boolean climbs;

	private Board() {
	}

	public static boolean on(Entity entity) {
		return entity instanceof Player && entity.level() != null && (entity.level().isClientSide() ? CLIENT : SERVER).contains(entity.getId());
	}

	public static void set(Entity entity, boolean on) {
		Set<Integer> riders = entity.level().isClientSide() ? CLIENT : SERVER;
		if (on) riders.add(entity.getId());
		else riders.remove(entity.getId());
	}

	public static void clear(boolean client) {
		(client ? CLIENT : SERVER).clear();
	}

	/** The hand with a shield that can be surfed on, or null. */
	public static InteractionHand hand(LivingEntity entity) {
		for (InteractionHand hand : InteractionHand.values()) if (entity.getItemInHand(hand).has(Marks.SURF)) return hand;
		return null;
	}

	public static ItemStack shield(LivingEntity entity) {
		InteractionHand hand = hand(entity);
		return hand == null ? ItemStack.EMPTY : entity.getItemInHand(hand);
	}

	public static float step(LivingEntity entity, float usual) {
		return on(entity) && (climbs || !entity.level().isClientSide()) ? Math.max(usual, BUMP) : usual;
	}
}
