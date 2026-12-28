package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Every level is one more heart and a harder fist. A hit knocks experience out, and it does not lie around for long. */
public final class LevelUp extends BaseStats {
	/** Orbs that have been knocked out of somebody. They come to nobody by themselves. Known on both sides. */
	public static final Set<UUID> LOOSE = ConcurrentHashMap.newKeySet();
	private static final int MOST = 20, RICH = 4, LIES = 110;

	private record Lost(ExperienceOrb orb, int since) {
	}

	private final Map<UUID, Integer> levels = new HashMap<>();
	private final Map<UUID, Integer> spilled = new HashMap<>();
	private final List<Lost> lost = new ArrayList<>();

	public static int hearts(int level) {
		return Math.min(MOST, level);
	}

	@Override
	double strength(ServerPlayer p) {
		return 1 + 0.12 * hearts(p.experienceLevel);
	}

	@Override
	protected void join(ServerPlayer p) {
		levels.put(p.getUUID(), p.experienceLevel);
		add(p, Attributes.MAX_HEALTH, 2 * hearts(p.experienceLevel));
	}

	@Override
	protected int experience(ServerPlayer player, int amount) {
		return amount * RICH;
	}

	@Override
	protected void tick(ServerPlayer p) {
		super.tick(p);
		int level = p.experienceLevel, before = levels.getOrDefault(p.getUUID(), level);
		if (level == before) return;
		levels.put(p.getUUID(), level);
		add(p, Attributes.MAX_HEALTH, 2 * hearts(level));
		if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putInt("level", level);
		tag.putInt("more", level - before);
		showAll("level", tag);
		if (level < before) return;
		// The new heart is a full one.
		p.heal(2 * Math.max(1, hearts(level) - hearts(before)));
		sound(p, SoundEvents.PLAYER_LEVELUP, 0.8F, (float) Math.min(1.7, 0.8 + level * 0.04));
		sound(p, SoundEvents.TOTEM_USE, 0.22F, 1.8F);
	}

	/** Loses up to a level, the harder the hit the more. */
	@Override
	protected void hurt(ServerPlayer p, DamageSource source, float amount) {
		if (amount < 0.5 || p.isDeadOrDying() || time - spilled.getOrDefault(p.getUUID(), -100) < 10) return;
		int have = points(p), whole = Math.min(have, Math.round(p.getXpNeededForNextLevel() * Math.clamp(0.35F + amount * 0.09F, 0, 1)));
		int orbs = whole / RICH;
		if (orbs < 1) return;
		spilled.put(p.getUUID(), time);
		p.giveExperiencePoints(-orbs * RICH);
		ServerLevel level = p.level();
		int pieces = Math.min(12, orbs);
		double turn = random.nextDouble() * Math.PI * 2;
		CompoundTag tag = at(p.position());
		var ids = new net.minecraft.nbt.ListTag();
		for (int i = 0; i < pieces; i++) {
			int value = orbs / pieces + (i < orbs % pieces ? 1 : 0);
			ExperienceOrb orb = new ExperienceOrb(level, p.getX(), p.getY() + 0.9, p.getZ(), value);
			double a = turn + Math.PI * 2 * i / pieces, far = 0.17 + random.nextDouble() * 0.13;
			orb.setDeltaMovement(Math.sin(a) * far, 0.3 + random.nextDouble() * 0.14, Math.cos(a) * far);
			LOOSE.add(orb.getUUID());
			ids.add(net.minecraft.nbt.StringTag.valueOf(orb.getUUID().toString()));
			lost.add(new Lost(orb, time));
			level.addFreshEntity(orb);
		}
		p.takeXpDelay = 14;
		tag.put("orbs", ids);
		tag.putInt("entity", p.getId());
		tag.putInt("ticks", LIES);
		showAll("spill", tag);
		sound(p, named("block.amethyst_block.break"), 1, 1.5F);
		sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 0.55F);
	}

	/** What the level and the bar are worth together. */
	private static int points(ServerPlayer p) {
		int l = p.experienceLevel;
		double sum = l <= 16 ? l * l + 6 * l : l <= 31 ? 2.5 * l * l - 40.5 * l + 360 : 4.5 * l * l - 162.5 * l + 2220;
		return (int) sum + Math.round(p.experienceProgress * p.getXpNeededForNextLevel());
	}

	@Override
	protected void tick() {
		super.tick();
		lost.removeIf(l -> {
			if (!l.orb.isRemoved() && time - l.since < LIES) return false;
			if (!l.orb.isRemoved()) {
				particles((ServerLevel) l.orb.level(), ParticleTypes.POOF, l.orb.position().add(0, 0.2, 0), 3, 0.08, 0.01);
				l.orb.discard();
			}
			LOOSE.remove(l.orb.getUUID());
			return true;
		});
	}

	/** Whatever still lies around comes back like any other orb. The levels stay, the hearts go. */
	@Override
	protected void stop() {
		lost.forEach(l -> LOOSE.remove(l.orb.getUUID()));
		lost.clear();
		for (ServerPlayer p : match.online()) if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
	}
}
