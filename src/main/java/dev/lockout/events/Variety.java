package dev.lockout.events;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The same thing twice is boring. Every blow with something else in the hand is harder than the one before, even with a fish. */
public final class Variety extends BaseStats {
	private static final double BORING = 0.3, STEP = 0.5, MOST = 4;
	/** A loaf of bread has to be worth picking up. */
	private static final float LEAST = 4;

	private static final class Hand {
		Item last;
		int row, struck = -100;
		double worth;
	}

	private final Map<UUID, Hand> hands = new HashMap<>();

	private Hand of(ServerPlayer p) {
		return hands.computeIfAbsent(p.getUUID(), id -> new Hand());
	}

	/** Changing hands would cost all the strength otherwise. */
	@Override
	protected void join(ServerPlayer p) {
		add(p, Attributes.ATTACK_SPEED, 1000);
	}

	@Override
	float base(ServerPlayer p, float amount) {
		return Math.max(LEAST, amount);
	}

	@Override
	double strength(ServerPlayer p) {
		Hand h = of(p);
		if (time - h.struck <= 1) return h.worth;
		Item item = p.getMainHandItem().getItem();
		h.struck = time;
		boolean other = item != h.last;
		h.row = other ? h.last == null ? 0 : h.row + 1 : 0;
		h.last = item;
		return h.worth = other ? Math.min(MOST, 1 + STEP * h.row) : BORING;
	}

	@Override
	void landed(ServerPlayer p, LivingEntity victim, double strength) {
		Hand h = of(p);
		CompoundTag tag = at(victim.position().add(0, victim.getBbHeight() * 0.7, 0));
		tag.putInt("entity", p.getId());
		tag.putInt("other", victim.getId());
		tag.putString("item", BuiltInRegistries.ITEM.getKey(h.last).toString());
		tag.putDouble("worth", strength);
		tag.putInt("row", h.row);
		showAll("slap", tag);
		if (strength < 1) {
			sound(victim, SoundEvents.PLAYER_ATTACK_WEAK, 1, 0.8F);
			return;
		}
		double hard = (strength - 1) / (MOST - 1);
		Vec3 way = victim.position().subtract(p.position()).multiply(1, 0, 1);
		push(victim, (way.lengthSqr() < 0.01 ? p.getForward() : way.normalize()).scale(0.1 + hard * 0.6).add(0, hard * 0.2, 0));
		sound(victim, SoundEvents.PLAYER_ATTACK_STRONG, 1, (float) (0.85 + hard * 0.45));
	}
}
