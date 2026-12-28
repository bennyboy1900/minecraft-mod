package dev.lockout.events;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Ducked down in the shell hardly anything gets through, but nobody hits from in there. Outside of it the skin is thin. */
public final class Turtle extends BaseStats {
	private static final double INSIDE = 0.1, OUTSIDE = 1.6;

	private final Set<UUID> hidden = new HashSet<>();

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		boolean in = p.isShiftKeyDown() && !p.isPassenger();
		if (in == hidden.contains(p.getUUID())) return;
		if (in) hidden.add(p.getUUID());
		else hidden.remove(p.getUUID());
		add(p, Attributes.KNOCKBACK_RESISTANCE, in ? 1 : 0);
		sound(p, in ? SoundEvents.ARMOR_EQUIP_TURTLE.value() : SoundEvents.TURTLE_SHAMBLE, 1, in ? 0.8F : 1.3F);
	}

	private boolean in(ServerPlayer p) {
		return hidden.contains(p.getUUID());
	}

	@Override
	double strength(ServerPlayer p) {
		return in(p) ? 0 : 1;
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.IS_DROWNING)) return amount;
		if (!in(p)) return source.getEntity() == null ? amount : (float) (amount * OUTSIDE);
		if (amount > 0 && p.getInvulnerableTime() <= 10) {
			// Teeth on a hard shell.
			sound(p, SoundEvents.SHIELD_BLOCK.value(), 0.8F, 1.25F);
			var tag = at(p.position());
			tag.putInt("entity", p.getId());
			showAll("shell_hit", tag);
			if (source.getDirectEntity() instanceof LivingEntity biter && biter != p) {
				Vec3 away = biter.position().subtract(p.position()).multiply(1, 0, 1);
				push(biter, (away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize()).scale(0.75).add(0, 0.28, 0));
			}
		}
		return (float) (amount * INSIDE);
	}
}
