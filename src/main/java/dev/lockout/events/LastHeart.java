package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The fewer hearts, the stronger and faster. Nobody heals by themselves, so it is a choice: eat, or stay dangerous. */
public final class LastHeart extends BaseStats {
	private static final double MOST = 8;
	private final Map<UUID, Double> known = new HashMap<>();

	/** 0 with all hearts, 1 with nearly none. The last three hearts are worth as much as all the others together. */
	public static float danger(LivingEntity e) {
		double gone = 1 - Math.clamp((e.getHealth() - 1) / Math.max(1, e.getMaxHealth() - 1), 0, 1);
		return (float) Math.pow(gone, 1.8);
	}

	@Override
	double strength(ServerPlayer p) {
		return 1 + (MOST - 1) * danger(p);
	}

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		double danger = Math.round(danger(p) * 40) / 40.0;
		Double before = known.put(p.getUUID(), danger);
		if (before != null && before == danger) return;
		multiply(p, Attributes.MOVEMENT_SPEED, 1 + 0.55 * danger);
		multiply(p, Attributes.ATTACK_SPEED, 1 + 0.7 * danger);
		multiply(p, Attributes.BLOCK_BREAK_SPEED, 1 + 2 * danger);
	}

	/** A new body after dying knows nothing of all this. */
	@Override
	protected void join(ServerPlayer p) {
		known.remove(p.getUUID());
	}

	@Override
	protected float healing(ServerPlayer player, float amount) {
		return 0;
	}

	/** One heart for each drumstick of the food. */
	@Override
	protected void eat(ServerPlayer p, ItemStack food) {
		FoodProperties value = food.get(DataComponents.FOOD);
		if (value == null || value.nutrition() <= 0) return;
		p.heal(value.nutrition());
		particles(p.level(), ParticleTypes.HEART, p.position().add(0, 1.3, 0), 3 + value.nutrition() / 2, 0.35, 0.05);
	}

	@Override
	void landed(ServerPlayer p, LivingEntity victim, double strength) {
		if (strength < 2.5) return;
		Vec3 way = victim.position().subtract(p.position()).multiply(1, 0, 1);
		way = way.lengthSqr() < 0.01 ? p.getForward() : way.normalize();
		double hard = (strength - 1) / (MOST - 1);
		push(victim, way.scale(0.25 + hard * 0.75).add(0, 0.08 + hard * 0.2, 0));
		Vec3 at = victim.position().add(0, victim.getBbHeight() * 0.6, 0);
		particles(p.level(), ParticleTypes.DAMAGE_INDICATOR, at, (int) (2 + hard * 4), 0.25, 0.2);
		particles(p.level(), ParticleTypes.CRIT, at, (int) (6 + hard * 18), 0.2, 0.5);
		sound(victim, SoundEvents.PLAYER_ATTACK_CRIT, 1, (float) (0.95 - hard * 0.3));
		if (hard > 0.6) sound(victim, SoundEvents.MACE_SMASH_AIR, (float) hard * 0.8F, 0.85F);
	}
}
