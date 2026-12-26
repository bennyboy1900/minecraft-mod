package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Whatever is hit stands there twice: the old one with its wound and a new one in best health. Works with players too, and all copies go with the event. */
final class Clones extends Run {
	/** So many monsters and so many people at once, after that a hit is just a hit. */
	private static final int MOST_MOBS = 90, MOST_PEOPLE = 40;
	private static final double PERSON_HEALTH = 6;
	/** What may only exist once: places in the world, other creatures on top of it, and things in its pockets. */
	private static final List<String> ONCE = List.of("UUID", "Passengers", "leash", "Brain", "Items", "Inventory", "Tags");

	/** Somebody without a will of his own who slowly walks around. */
	private final class Double {
		final Mannequin body;
		final Bot bot;
		int until;

		Double(Mannequin body) {
			this.body = body;
			bot = new Bot(Clones.this, body);
			bot.speed = 0.055;
		}

		void tick() {
			if (time >= until) {
				until = time + 80 + random.nextInt(80);
				BlockPos aim = random.nextInt(4) == 0 ? null : spot((ServerLevel) body.level(), body.blockPosition(), 2, 8);
				if (aim == null) bot.stay();
				else bot.go(center(aim), 0.8);
			}
			bot.tick();
		}
	}

	private final Set<LivingEntity> hit = new LinkedHashSet<>();
	private final List<Mob> mobs = new ArrayList<>();
	private final List<Double> people = new ArrayList<>();
	private final Map<UUID, Integer> last = new HashMap<>();

	@Override
	protected void harmed(LivingEntity victim, DamageSource source, float taken) {
		if (!(source.getEntity() instanceof ServerPlayer)) return;
		if (victim instanceof Mob mob && !(mob instanceof EnderDragon) && !mob.isNoAi() || people.stream().anyMatch(d -> d.body == victim)) hit.add(victim);
	}

	/** A player counts as hit even if nobody can hurt him. */
	@Override
	protected void struck(ServerPlayer player, Entity target) {
		if (!(target instanceof ServerPlayer other) || !match.playing().contains(other) || !other.isAlive()) return;
		Integer before = last.get(other.getUUID());
		if (before != null && time - before < 8) return;
		last.put(other.getUUID(), time);
		hit.add(other);
	}

	@Override
	protected void tick() {
		// Not in the middle of the hit, the game is not done with the victim then.
		for (LivingEntity victim : List.copyOf(hit)) if (victim.isAlive() && !victim.isRemoved()) {
			if (victim instanceof Mob mob) copy(mob);
			else if (victim instanceof Avatar avatar) copy(avatar);
		}
		hit.clear();
		people.removeIf(d -> d.body.isRemoved() || !d.body.isAlive());
		people.forEach(Double::tick);
	}

	/** Right next to it, as far as there is room. */
	private Vec3 beside(LivingEntity e) {
		double angle = random.nextDouble() * Math.PI * 2, far = e.getBbWidth() * 0.8 + 0.1;
		for (int i = 0; i < 8; i++, angle += Math.PI / 4) {
			Vec3 step = new Vec3(Math.cos(angle) * far, 0, Math.sin(angle) * far);
			if (e.level().noCollision(e, e.getBoundingBox().move(step).deflate(0.01))) return e.position().add(step);
		}
		return e.position();
	}

	private void copy(Mob mob) {
		mobs.removeIf(m -> m.isRemoved() || !m.isAlive());
		if (mobs.size() >= MOST_MOBS) return;
		ServerLevel level = (ServerLevel) mob.level();
		Vec3 at = beside(mob);
		Entity made;
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(mob.problemPath(), Lockout.LOGGER)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, level.registryAccess());
			mob.saveWithoutId(out);
			CompoundTag tag = out.buildResult();
			ONCE.forEach(tag::remove);
			made = mob.getType().create(level, EntitySpawnReason.EVENT);
			if (!(made instanceof Mob)) return;
			made.load(TagValueInput.create(problems, level.registryAccess(), tag));
		}
		Mob twin = (Mob) made;
		twin.snapTo(at.x, at.y, at.z, mob.getYRot(), mob.getXRot());
		twin.setYHeadRot(mob.getYHeadRot());
		twin.setYBodyRot(mob.yBodyRot);
		twin.setHealth(twin.getMaxHealth());
		twin.setPersistenceRequired();
		// What it has picked up or been given must not come out twice.
		for (EquipmentSlot slot : EquipmentSlot.values()) if (mob.getDropChances().byEquipment(slot) >= 1) twin.setDropChance(slot, 0);
		twin.setTarget(mob.getTarget());
		adopt(twin);
		mobs.add(twin);
		level.addFreshEntity(twin);
		apart(mob, twin);
	}

	private void copy(Avatar who) {
		if (people.size() >= MOST_PEOPLE) return;
		ServerLevel level = (ServerLevel) who.level();
		Mannequin twin = spawn(EntityTypes.MANNEQUIN, level, beside(who), m -> {
			ResolvableProfile face = who instanceof ServerPlayer p ? ResolvableProfile.createResolved(p.getGameProfile()) : ((Mannequin) who).getProfile();
			m.setComponent(DataComponents.PROFILE, face);
			m.setCustomName(who instanceof ServerPlayer p ? p.getDisplayName() : who.getCustomName());
			m.setCustomNameVisible(true);
			m.setHideDescription(true);
			m.setMainArm(who.getMainArm());
			m.getEntityData().set(Avatar.DATA_PLAYER_MODE_CUSTOMISATION, who.getEntityData().get(Avatar.DATA_PLAYER_MODE_CUSTOMISATION));
			for (EquipmentSlot slot : EquipmentSlot.values()) if (slot != EquipmentSlot.BODY && slot != EquipmentSlot.SADDLE) m.setItemSlot(slot, who.getItemBySlot(slot).copy());
			var health = m.getAttribute(Attributes.MAX_HEALTH);
			if (health != null) health.setBaseValue(PERSON_HEALTH);
			var size = m.getAttribute(Attributes.SCALE);
			if (size != null) size.setBaseValue(who.getAttributeValue(Attributes.SCALE));
			m.setHealth((float) PERSON_HEALTH);
			m.setYRot(who.getYRot());
			m.setYHeadRot(who.getYHeadRot());
			m.setYBodyRot(who.yBodyRot);
		});
		if (twin == null) return;
		people.add(new Double(twin));
		apart(who, twin);
	}

	private void apart(LivingEntity old, LivingEntity twin) {
		ServerLevel level = (ServerLevel) old.level();
		Vec3 way = twin.position().subtract(old.position()).multiply(1, 0, 1);
		if (way.lengthSqr() > 1e-4) twin.setDeltaMovement(way.normalize().scale(0.18).add(0, 0.22, 0));
		Vec3 middle = twin.position().add(0, twin.getBbHeight() / 2, 0);
		particles(level, ParticleTypes.POOF, middle, 10, twin.getBbWidth() / 3, 0.03);
		particles(level, ParticleTypes.WITCH, middle, 14, twin.getBbWidth() / 2, 0.05);
		sound(level, middle, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.7F, 1.2F + random.nextFloat() * 0.3F);
	}
}
