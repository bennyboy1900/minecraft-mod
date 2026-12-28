package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Every hit leaves a wound that goes on hurting. Whoever ducks for a moment can bandage one after the other. */
public final class Bleeding extends BaseStats {
	public static final int MOST = 5;
	private static final int DROP = 70, BANDAGE = 22;

	private static final class Wounds {
		int open, closed, hold, drip;
	}

	private final Map<UUID, Wounds> wounds = new HashMap<>();
	private boolean bleeds;

	private Wounds of(ServerPlayer p) {
		return wounds.computeIfAbsent(p.getUUID(), id -> new Wounds());
	}

	private void tell(ServerPlayer p, Wounds w, String how) {
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putInt("open", w.open);
		tag.putInt("closed", w.closed);
		tag.putString("how", how);
		showAll("wounds", tag);
	}

	@Override
	protected void join(ServerPlayer p) {
		tell(p, of(p), "same");
	}

	@Override
	protected void hurt(ServerPlayer p, DamageSource source, float amount) {
		if (bleeds || amount <= 0 || !p.isAlive()) return;
		// Hunger, poison and a full lung of water leave no hole.
		if (source.getEntity() == null && !source.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) && !source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE) && !source.is(net.minecraft.world.damagesource.DamageTypes.CACTUS)) return;
		Wounds w = of(p);
		w.hold = 0;
		if (w.open >= MOST) return;
		w.open++;
		if (w.open + w.closed > MOST) w.closed--;
		if (w.open == 1) w.drip = 0;
		tell(p, w, "hit");
	}

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		Wounds w = of(p);
		if (w.open == 0) {
			w.hold = 0;
			return;
		}
		if (p.isShiftKeyDown()) {
			if (++w.hold < BANDAGE) return;
			w.hold = 0;
			w.open--;
			w.closed = Math.min(MOST, w.closed + 1);
			sound(p, SoundEvents.ARMOR_EQUIP_LEATHER, 1, 1.2F + 0.08F * w.closed);
			tell(p, w, "bandage");
			return;
		}
		w.hold = 0;
		w.drip += w.open;
		if (w.drip < DROP) return;
		w.drip -= DROP;
		// A drop must not protect from the next bite.
		int safe = p.getInvulnerableTime();
		p.setInvulnerableTime(0);
		bleeds = true;
		hurtBy(p, p.damageSources().generic(), power);
		bleeds = false;
		p.setInvulnerableTime(safe);
		tell(p, w, "drip");
	}

	/** Whoever comes back does so with a new skin. */
	@Override
	protected void leave(ServerPlayer p) {
		wounds.remove(p.getUUID());
	}
}
