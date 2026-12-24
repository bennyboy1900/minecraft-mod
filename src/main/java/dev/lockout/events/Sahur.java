package dev.lockout.events;

import dev.lockout.Lockout;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A log with legs, a grin and a baseball bat. */
public final class Sahur extends Avatar {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("sahur"));
	public static final EntityType<Sahur> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Sahur>of(Sahur::new, MobCategory.MISC)
			.sized(0.6F, 1.8F).eyeHeight(1.5F).noSummon().noSave().noLootTable().clientTrackingRange(16).updateInterval(2).build(KEY));

	public Sahur(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(TYPE, LivingEntity.createLivingAttributes());
	}

	@Override
	public ResolvableProfile getProfile() {
		return Mannequin.DEFAULT_PROFILE;
	}

	@Override
	protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
		playSound(BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("block.bamboo_wood.hit")), 0.9F, 0.7F + random.nextFloat() * 0.2F);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	/** One of him for everybody. Catches each player at most once. */
	static final class Hunt extends Run {
		/** How long everybody has to look at him before he starts to run. */
		private static final int STARE = 64;
		private static final double REACH = 2.9;

		private final Set<UUID> caught = new HashSet<>();
		private Sahur sahur;
		private Bot bot;
		private ServerPlayer target;
		private int hit = -1;
		private int rest;
		private int lost;
		private int wet;

		@Override
		protected void start() {
			target = pick();
			if (target != null) appear(target);
			if (sahur == null) endNow();
		}

		private void appear(ServerPlayer near) {
			BlockPos spot = spot(near, 13, 19);
			if (spot == null) spot = spot(near.level(), near.blockPosition(), 4, 14);
			if (spot == null) spot = near.blockPosition();
			Vec3 at = center(spot);
			sahur = spawn(TYPE, near.level(), at, s -> {
				s.setPermanentlyInvulnerable(true);
				s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Stuff.BAT));
				Vec3 d = near.position().subtract(at);
				float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
				s.setYRot(yaw);
				s.setYHeadRot(yaw);
				s.setYBodyRot(yaw);
			});
			if (sahur == null) return;
			bot = new Bot(this, sahur);
			bot.dig = true;
			bot.material = Blocks.SPRUCE_PLANKS.defaultBlockState();
			bot.drop = 40;
			bot.digging = 5;
			match.markDirty();
		}

		/** The closest one who still has it coming. Prefers whom he is already after. */
		private ServerPlayer pick() {
			ServerPlayer best = null;
			double least = Double.MAX_VALUE;
			for (ServerPlayer p : players()) {
				if (caught.contains(p.getUUID()) || p.isCreative() || Rooms.inside(p)) continue;
				double d = sahur == null ? random.nextDouble() : p.level() != sahur.level() ? 1e6 : p.distanceTo(sahur) * (p == target ? 0.6 : 1);
				if (d >= least) continue;
				least = d;
				best = p;
			}
			return best;
		}

		@Override
		protected void tick() {
			if (sahur == null || sahur.isRemoved()) {
				target = pick();
				if (target == null) endNow();
				else appear(target);
				return;
			}
			ServerLevel level = (ServerLevel) sahur.level();
			sahur.fallDistance = 0;
			sahur.setAirSupply(300);
			if (time < STARE) {
				bot.stay();
				if (target != null) bot.look(target.getEyePosition());
				bot.tick();
				// Tung. Tung. Tung.
				if (time == 14 || time == 26 || time == 38) each(p -> {
					sound(p, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 2, 0.55F);
					sound(p, named("block.bamboo_wood.place"), 2, 0.5F);
				});
				if (time == 52) each(p -> {
					sound(p, named("block.bamboo_wood.break"), 2, 0.5F);
					sound(p, SoundEvents.WARDEN_ROAR, 0.7F, 1.5F);
				});
				return;
			}
			if (every(20) || target == null || !target.isAlive()) {
				ServerPlayer before = target;
				target = pick();
				if (target == null) {
					if (players().stream().allMatch(p -> caught.contains(p.getUUID()))) endNow();
					bot.stay();
					bot.tick();
					return;
				}
				if (before != target) match.markDirty();
			}
			if (target.level() != level || target.distanceTo(sahur) > 90) {
				// Out of the world. He takes a moment and comes out of the ground somewhere else.
				if (++lost > 60) {
					lost = 0;
					sahur.discard();
				}
				return;
			}
			lost = 0;
			Vec3 to = target.position();
			double far = to.distanceTo(sahur.position());
			// A little slower than somebody who sprints. He gets impatient over time.
			bot.speed = 0.121 + 0.012 * time / length + (far > 26 ? 0.03 : 0);
			if (sahur.isOnFire() || sahur.isInLava()) {
				sahur.clearFire();
				bot.quench(sahur.blockPosition());
				bot.quench(sahur.blockPosition().below());
				if (time > wet) {
					// Carries a bucket, like everybody who has burned once.
					wet = time + 60;
					BlockPos feet = sahur.blockPosition();
					bot.swing();
					sound(sahur, SoundEvents.BUCKET_EMPTY, 1, 1);
					sound(sahur, SoundEvents.FIRE_EXTINGUISH, 0.8F, 1.3F);
					particles(level, ParticleTypes.SPLASH, sahur.position().add(0, 0.8, 0), 40, 0.4, 0.2);
					particles(level, ParticleTypes.CLOUD, sahur.position().add(0, 1, 0), 12, 0.3, 0.04);
					if (level.getBlockState(feet).isAir() && level.dimension() != Level.NETHER) place(level, feet, Blocks.WATER.defaultBlockState(), 14);
				}
			}
			bot.go(to, 1.5);
			if (far < 9 && bot.sees(target)) bot.look(target.getEyePosition());
			bot.tick();
			strike(level, far);
			if (every(4)) particles(level, dust(Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState()), sahur.position().add(0, 0.2, 0), 2, 0.2, 0);
			int beat = far < 12 ? 24 : 40;
			if (time % beat < 13 && time % beat % 4 == 0) sound(sahur, SoundEvents.NOTE_BLOCK_BASEDRUM, 1.6F, time % beat == 12 ? 0.8F : 0.6F);
		}

		private void strike(ServerLevel level, double far) {
			if (rest > 0) rest--;
			if (hit < 0 && rest == 0 && far < REACH - 0.3 && bot.sees(target)) {
				hit = 6;
				sahur.swing(InteractionHand.MAIN_HAND, new SwingAnimation(SwingAnimationType.WHACK, 14), true);
				sound(sahur, SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.6F);
			}
			if (hit < 0 || --hit > 0) return;
			hit = -1;
			rest = 20;
			if (far > REACH + 0.35 || !target.isAlive()) return;
			Vec3 away = target.position().subtract(sahur.position()).multiply(1, 0, 1).normalize();
			sound(target, SoundEvents.MACE_SMASH_GROUND, 0.9F, 1.4F);
			sound(target, named("block.bamboo_wood.break"), 1.4F, 0.7F);
			particles(level, ParticleTypes.CRIT, target.position().add(0, 1.2, 0), 26, 0.3, 0.5);
			particles(level, ParticleTypes.SWEEP_ATTACK, target.position().add(0, 1.1, 0), 1, 0, 0);
			ServerPlayer victim = target;
			hurtBy(victim, sahur.damageSources().mobAttack(sahur), 8.5 * Math.min(1.25, power));
			show(victim, "bonk", new CompoundTag());
			if (victim.isAlive()) launch(victim, away.scale(1.25).add(0, 0.55, 0));
			else {
				caught.add(victim.getUUID());
				sound(sahur, SoundEvents.WITCH_CELEBRATE, 1.4F, 0.6F);
				rest = 50;
			}
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			if (sahur != null) tag.putInt("sahur", sahur.getId());
			if (sahur != null) tag.put("from", at(sahur.position()));
			tag.putBoolean("you", target == viewer);
			tag.putBoolean("caught", caught.contains(viewer.getUUID()));
			if (target != null) tag.putString("target", target.getGameProfile().name());
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			// Nobody can defend themselves while he has their eyes.
			return time < STARE && source.getEntity() != null ? 0 : amount;
		}

		@Override
		protected void stop() {
			if (time < length && caught.isEmpty()) return;
			each(p -> {
				if (!caught.contains(p.getUUID())) reward(p, 3);
			});
		}
	}
}
