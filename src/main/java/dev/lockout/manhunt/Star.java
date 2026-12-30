package dev.lockout.manhunt;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** A bot somebody watches: everything the menus of the spectators want to know about him. */
interface Star {
	int id();

	int team();

	Component name();

	/** Texture of his skin, without the folder. */
	String face();

	/** What he is, for the lang files: lockout.show.role.… */
	String role();

	/** What he is up to in the long run: lockout.show.plan.… */
	String plan();

	/** What he is doing right now: lockout.show.state.… */
	String state();

	int skill();

	int kills();

	int deaths();

	/** Null while he is not in the world. */
	LivingEntity body();

	ServerLevel world();

	Vec3 at();

	/** Out for good. */
	boolean out();

	List<ItemStack> pockets();

	ItemStack worn(EquipmentSlot slot);

	void give(ItemStack stack);

	/** Whom he is after, or null. */
	default Component mark() {
		return null;
	}

	/** From 0 to 1. */
	default float health() {
		LivingEntity b = body();
		return b == null || !b.isAlive() ? 0 : b.getHealth() / b.getMaxHealth();
	}

	/** How well equipped he is, from 0 for nothing to 1 for the best there is. */
	default float gear() {
		double sum = 0;
		for (EquipmentSlot s : Agent.ARMOR) sum += Pack.armor(worn(s), s);
		double blade = 0;
		for (ItemStack s : pockets()) blade = Math.max(blade, dev.lockout.events.Human.damage(s));
		return (float) Math.min(1, sum / 30 * 0.75 + blade / 10 * 0.25);
	}
}
