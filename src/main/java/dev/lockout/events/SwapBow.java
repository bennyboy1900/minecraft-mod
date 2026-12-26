package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Whoever is hit by an arrow stands where the shooter was, and the other way round. Bow and arrows stay. */
public final class SwapBow extends Run {
	private static SwapBow live;

	private final Set<UUID> given = new HashSet<>();

	/** For everybody else it is an ordinary arrow, also for the save file. */
	private static final class SwapArrow extends Arrow {
		SwapArrow(Level level, LivingEntity shooter, ItemStack ammo, ItemStack bow) {
			super(level, shooter, ammo.copyWithCount(1), bow);
		}

		@Override
		public void tick() {
			super.tick();
			if (!isRemoved() && !isInGround() && level() instanceof ServerLevel level) farParticles(level, ParticleTypes.REVERSE_PORTAL, position(), 3, 0.05, 0.01);
		}

		/** Friends count too, also where players can't hurt each other. */
		@Override
		protected boolean canHitEntity(Entity entity) {
			return running(getOwner()) == null ? super.canHitEntity(entity) : entity != getOwner() && entity.canBeHitByProjectile() && (!(entity instanceof ServerPlayer p) || !p.isSpectator());
		}

		@Override
		protected void onHitEntity(EntityHitResult hit) {
			SwapBow event = running(getOwner());
			if (event == null || !(hit.getEntity() instanceof LivingEntity victim) || !event.swap((ServerPlayer) getOwner(), victim)) {
				super.onHitEntity(hit);
				return;
			}
			discard();
		}
	}

	private static SwapBow running(Entity shooter) {
		return live != null && shooter instanceof ServerPlayer p && live.match.isPlaying(p) ? live : null;
	}

	/** Called for every bow that is shot. Null for all that are none of ours. */
	public static Arrow shoot(Level level, LivingEntity shooter, ItemStack bow, ItemStack ammo, boolean crit) {
		if (!bow.has(Marks.SWAPPING) || !(level instanceof ServerLevel)) return null;
		if (running(shooter) == null) {
			MagicBow.fade(bow, Marks.SWAPPING);
			return null;
		}
		sound(shooter, SoundEvents.ENDER_PEARL_THROW, 0.8F, 1.5F);
		SwapArrow arrow = new SwapArrow(level, shooter, ammo, bow);
		arrow.setCritArrow(crit);
		return arrow;
	}

	/** @return false if the two cannot trade places, then the arrow is like any other */
	private boolean swap(ServerPlayer shooter, LivingEntity victim) {
		if (!shooter.isAlive() || !victim.isAlive() || shooter.level() != victim.level() || victim.is(EntityTypes.ENDER_DRAGON)) return false;
		ServerLevel level = shooter.level();
		shooter.stopRiding();
		victim.stopRiding();
		if (victim.isSleeping()) victim.stopSleeping();
		Vec3 from = shooter.position(), to = victim.position();
		// First away with the one, so that nobody is pushed out of the other.
		move(victim, from);
		move(shooter, to);
		trail(level, from.add(0, 1, 0), to.add(0, 1, 0));
		for (Vec3 at : new Vec3[]{from, to}) {
			farParticles(level, ParticleTypes.PORTAL, at.add(0, 1, 0), 50, 0.4, 0.5);
			sound(level, at, SoundEvents.PLAYER_TELEPORT, 1, 1.2F);
		}
		say(shooter, "swapped", victim.getDisplayName());
		if (victim instanceof ServerPlayer other) say(other, "swapped", shooter.getDisplayName());
		return true;
	}

	private void move(LivingEntity who, Vec3 to) {
		if (who instanceof ServerPlayer player) {
			player.teleportTo(to.x, to.y, to.z);
			softLanding(player, 120);
			show(player, "blink", new CompoundTag());
		} else {
			who.teleportTo(to.x, to.y, to.z);
			who.setDeltaMovement(Vec3.ZERO);
		}
		who.resetFallDistance();
	}

	private static void trail(ServerLevel level, Vec3 from, Vec3 to) {
		int n = (int) Math.clamp(from.distanceTo(to) * 2, 4, 80);
		for (int i = 0; i <= n; i++) farParticles(level, ParticleTypes.REVERSE_PORTAL, from.lerp(to, i / (double) n), 2, 0.06, 0.01);
	}

	@Override
	protected void start() {
		live = this;
	}

	@Override
	protected void join(ServerPlayer player) {
		if (!given.add(player.getUUID())) return;
		MagicBow.lend(player, Marks.SWAPPING, "swap_bow", 0x6FF0D8, "Swap Arrows", "Trade places with", "whoever you hit.");
		sound(player, SoundEvents.PLAYER_TELEPORT, 0.6F, 1.6F);
		particles(player.level(), ParticleTypes.REVERSE_PORTAL, player.position().add(0, 1, 0), 40, 0.4, 0.05);
	}

	@Override
	protected void stop() {
		if (live == this) live = null;
		for (ServerPlayer p : match.online()) if (calm(p)) say(p, "over");
	}

	static boolean calm(ServerPlayer player) {
		return MagicBow.calm(player, Marks.SWAPPING);
	}

	static boolean over() {
		return live == null;
	}
}
