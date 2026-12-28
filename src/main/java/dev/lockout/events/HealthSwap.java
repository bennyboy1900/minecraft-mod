package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;

/** With every hit both swap what is left of their hearts. Being hit can be the best that happens to you. */
final class HealthSwap extends Swaps {
	/** Nobody gets the hearts of a warden. */
	private static final float MOST = 100;

	@Override
	boolean able(LivingEntity e) {
		return plays(e) || e instanceof Mob && !(e instanceof EnderDragon) && !(e instanceof WitherBoss) && e.getMaxHealth() <= MOST;
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (time % 100 == 10 && left() > 120) reinforce(p, 9, time < 20 ? 5 : 3);
	}

	@Override
	void swap(LivingEntity from, LivingEntity to) {
		float a = from.getHealth(), b = to.getHealth();
		from.setHealth(Math.min(from.getMaxHealth(), b));
		to.setHealth(Math.min(to.getMaxHealth(), a));
		ServerLevel level = (ServerLevel) from.level();
		CompoundTag tag = new CompoundTag();
		tag.putInt("from", from.getId());
		tag.putInt("to", to.getId());
		tag.putInt("a", Math.round(a));
		tag.putInt("b", Math.round(b));
		showAll("swap_hearts", tag);
		sound(level, to.position(), SoundEvents.WARDEN_HEARTBEAT, 1.2F, 1.5F);
		for (LivingEntity e : new LivingEntity[]{from, to}) if (e instanceof ServerPlayer p) {
			boolean better = (p == from ? b : a) >= (p == from ? a : b);
			sound(p, better ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 0.7F, better ? 1.4F : 0.8F);
		}
	}
}
