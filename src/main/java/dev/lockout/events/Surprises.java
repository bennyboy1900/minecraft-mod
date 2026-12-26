package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** With every hit a mob turns into another one. The last hit counts: it drops what it was at that moment. */
final class Surprises extends Run {
	/** Every hit takes at least this share of the health along, otherwise nobody would ever be through with a warden. */
	private static final float LEAST = 0.12F;
	private static final Set<EntityType<?>> NEVER = Set.of(EntityTypes.ENDER_DRAGON, EntityTypes.WITHER, EntityTypes.GIANT);
	/** Not counted among the creatures by the game, but they are. */
	private static final Set<EntityType<?>> ALSO = Set.of(EntityTypes.VILLAGER, EntityTypes.IRON_GOLEM, EntityTypes.SNOW_GOLEM, EntityTypes.COPPER_GOLEM);
	private static final Set<EntityType<?>> SWIMMERS = Set.of(EntityTypes.GUARDIAN, EntityTypes.ELDER_GUARDIAN, EntityTypes.NAUTILUS, EntityTypes.ZOMBIE_NAUTILUS);

	private final Map<Mob, ServerPlayer> hit = new LinkedHashMap<>();
	/** Share of health that was left after the last hit. */
	private final Map<UUID, Float> left = new HashMap<>();

	@Override
	protected void harmed(LivingEntity victim, DamageSource source, float taken) {
		if (!(source.getEntity() instanceof ServerPlayer player) || !(victim instanceof Mob mob) || mob instanceof EnderDragon || mob instanceof WitherBoss) return;
		// Pets stay pets, and what another event needs stays as it is.
		if (mob.entityTags().contains(TAG) || mob instanceof OwnableEntity pet && pet.getOwnerReference() != null) return;
		hit.put(mob, player);
	}

	@Override
	protected void tick() {
		// Not in the middle of the hit, the game is not done with the victim then.
		Map<Mob, ServerPlayer> now = new LinkedHashMap<>(hit);
		hit.clear();
		now.forEach((mob, player) -> {
			if (mob.isAlive() && !mob.isRemoved()) turn(mob, player);
		});
	}

	private static boolean swims(EntityType<?> type) {
		return SWIMMERS.contains(type) || switch (type.getCategory()) {
			case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> true;
			default -> false;
		};
	}

	private List<EntityType<?>> choices(Mob old) {
		ServerLevel level = (ServerLevel) old.level();
		List<EntityType<?>> list = new ArrayList<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (type == old.getType() || NEVER.contains(type) || type.getCategory() == MobCategory.MISC && !ALSO.contains(type)) continue;
			if (!DefaultAttributes.hasSupplier(type) || !type.canSummon() || !type.isEnabled(level.enabledFeatures()) || swims(type) && !old.isInWater()) continue;
			if (!type.isAllowedInPeaceful() && level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) continue;
			// No ghast in a cave of two blocks.
			if (level.noCollision(old, type.getDimensions().makeBoundingBox(old.position()).deflate(0.05))) list.add(type);
		}
		Collections.shuffle(list, new java.util.Random(random.nextLong()));
		return list;
	}

	private void turn(Mob old, ServerPlayer player) {
		ServerLevel level = (ServerLevel) old.level();
		float share = Math.clamp(Math.min(old.getHealth() / old.getMaxHealth(), left.getOrDefault(old.getUUID(), 1F) - LEAST), 0.01F, 1);
		Vec3 at = old.position(), motion = old.getDeltaMovement();
		for (EntityType<?> type : choices(old)) {
			Entity made = release(type, level, at, e -> {
				e.setYRot(old.getYRot());
				if (old.hasCustomName()) e.setCustomName(old.getCustomName());
				if (e instanceof Mob mob) {
					mob.setHealth(Math.max(1, mob.getMaxHealth() * share));
					if (old.isPersistenceRequired()) mob.setPersistenceRequired();
				}
			});
			if (!(made instanceof Mob mob)) continue;
			old.ejectPassengers();
			old.stopRiding();
			old.dropLeash();
			old.discard();
			left.remove(old.getUUID());
			left.put(mob.getUUID(), share);
			mob.setDeltaMovement(motion);
			mob.needsSync = true;
			// The same pause between two hits as before, otherwise one swing would count twice.
			mob.setInvulnerableTime(10);
			if (mob instanceof Enemy) mob.setTarget(player);
			Vec3 middle = at.add(0, mob.getBbHeight() / 2, 0);
			particles(level, ParticleTypes.POOF, middle, 24, mob.getBbWidth() / 2, 0.05);
			particles(level, ParticleTypes.WITCH, middle, 24, mob.getBbWidth() / 2, 0.1);
			sound(level, middle, SoundEvents.ILLUSIONER_CAST_SPELL, 0.8F, 1.3F + random.nextFloat() * 0.3F);
			mob.playAmbientSound();
			return;
		}
	}
}
