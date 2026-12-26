package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hits do not hurt any more, they add up. The higher the number over a head, the further the next hit throws. From 300 on it is
 * the last one: straight through everything and out of the picture. Friends only throw each other around.
 */
final class Percent extends Run {
	static final int OUT = 300;
	private static final int MOST = 999;
	private static final int SAFE = 10;
	/** A hit that takes the whole health of somebody counts this much. */
	private static final double WHOLE = 160;
	static final ResourceKey<DamageType> KNOCKOUT = ResourceKey.create(Registries.DAMAGE_TYPE, Lockout.id("knockout"));

	private static final class Score {
		double percent;
		int safe = -1;
		double last;
	}

	private record Throw(LivingEntity who, Vec3 motion, boolean friend) {
	}

	private final Map<UUID, Score> scores = new HashMap<>();
	private final Map<UUID, LivingEntity> bodies = new HashMap<>();
	private final List<Throw> throwing = new ArrayList<>();
	private final List<Flight> flights = new ArrayList<>();
	/** Our own last blow must count. */
	private boolean busy;

	// ------------------------------------------------------------------ hits

	private static boolean counts(LivingEntity e) {
		return !(e instanceof EnderDragon) && !(e instanceof WitherBoss) && !(e instanceof ArmorStand);
	}

	/** What is still allowed to hurt. */
	private static boolean real(DamageSource source) {
		return source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.LAVA) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(KNOCKOUT);
	}

	@Override
	protected float harm(LivingEntity victim, DamageSource source, float amount) {
		if (busy || !counts(victim) || real(source)) return amount;
		if (flying(victim)) return 0;
		boolean friend = victim instanceof ServerPlayer && source.getEntity() instanceof ServerPlayer;
		// The fist of a friend is counted where it is thrown, because without PvP it never gets here.
		if (friend && source.getDirectEntity() == source.getEntity()) return 0;
		double after = source.is(DamageTypeTags.BYPASSES_ARMOR) ? amount
				: CombatRules.getDamageAfterAbsorb(victim, amount, source, victim.getArmorValue(), (float) victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
		Vec3 from = source.getSourcePosition();
		if (from != null && victim.isBlocking() && from.subtract(victim.position()).normalize().dot(victim.getLookAngle()) > 0) after *= 0.2;
		hit(victim, from, after, friend, source.getEntity() instanceof ServerPlayer p ? p : null);
		return 0;
	}

	@Override
	protected double knockback(LivingEntity victim, DamageSource source, double strength) {
		return counts(victim) ? 0 : strength;
	}

	@Override
	protected void punch(ServerPlayer p) {
		ServerPlayer o = CrewEvents.seen(p, players(), 3.6, 0.1);
		if (o == null || flying(o)) return;
		double amount = Math.clamp(p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1, 12) * 0.6;
		if (!hit(o, p.position(), amount, true, p)) return;
		o.level().broadcastDamageEvent(o, p.damageSources().playerAttack(p));
		sound(o, SoundEvents.PLAYER_ATTACK_STRONG, 1, 1);
		sound(o, SoundEvents.PLAYER_HURT, 0.8F, 1);
	}

	/** @return false if the victim is still safe from the hit before */
	private boolean hit(LivingEntity victim, Vec3 from, double amount, boolean friend, ServerPlayer by) {
		Score s = scores.computeIfAbsent(victim.getUUID(), k -> new Score());
		bodies.put(victim.getUUID(), victim);
		if (amount <= 0 || time < s.safe && amount <= s.last) return false;
		double counted = time < s.safe ? amount - s.last : amount;
		s.last = amount;
		if (time >= s.safe) s.safe = time + SAFE;
		double whole = victim instanceof Player ? 20 : Math.max(1, victim.getMaxHealth());
		s.percent = Math.min(MOST, s.percent + Math.max(1, counted / whole * WHOLE));
		tell(victim, s, true);
		if (from == null) return true;
		Vec3 way = victim.position().subtract(from).multiply(1, 0, 1);
		way = way.lengthSqr() < 1e-4 ? new Vec3(random.nextGaussian(), 0, random.nextGaussian()).normalize() : way.normalize();
		boolean calm = match.settings.get("event_intensity").equals("calm");
		if (s.percent >= OUT && !friend && !(victim instanceof ServerPlayer && calm)) {
			knockout(victim, way, by);
			return true;
		}
		double heavy = 1 - 0.6 * Math.min(1, victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)), much = Math.min(s.percent, 400) / 100;
		double strength = (0.38 + much * 0.62) * Math.clamp(0.55 + amount / 10, 0.6, 1.2) * heavy;
		throwing.add(new Throw(victim, way.scale(strength).add(0, Math.min(1.7, 0.3 + strength * 0.42), 0), friend));
		if (much > 1) sound(victim, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 1.3F - (float) much * 0.15F);
		return true;
	}

	private void tell(LivingEntity e, Score s, boolean hit) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", e.getId());
		tag.putInt("percent", (int) Math.round(s.percent));
		tag.putBoolean("hit", hit);
		showAll("percent", tag);
	}

	// ------------------------------------------------------------------ flights

	private final class Flight {
		final LivingEntity who;
		final ServerPlayer by;
		final Vec3 way, from;
		final ServerLevel level;
		int age, broken;

		Flight(LivingEntity who, Vec3 way, ServerPlayer by) {
			this.who = who;
			this.way = way;
			this.by = by;
			from = who.position();
			level = (ServerLevel) who.level();
		}

		boolean person() {
			return who instanceof ServerPlayer;
		}

		boolean tick() {
			if (!who.isAlive() || who.isRemoved() || who.level() != level) {
				release();
				return true;
			}
			age++;
			// Players go up, everything else goes to the horizon.
			boolean person = person();
			Vec3 motion = person ? way.scale(0.35).add(0, 2.1, 0) : way.scale(2.5).add(0, 1.15, 0);
			clear(motion);
			if (person) launch((ServerPlayer) who, motion);
			else {
				who.setDeltaMovement(motion);
				who.needsSync = true;
			}
			who.resetFallDistance();
			Vec3 middle = who.position().add(0, who.getBbHeight() / 2, 0);
			farParticles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, middle, 3, 0.2, 0.01);
			farParticles(level, ParticleTypes.FLAME, middle, 4, 0.2, 0.03);
			boolean sky = level.canSeeSky(who.blockPosition()) || who.getY() > level.getMaxY();
			boolean end = age > (person ? 28 : 36) && (sky || age > 80);
			if (!end && !person && level.isPositionEntityTicking(BlockPos.containing(who.position().add(motion.scale(4))))) return false;
			if (!end && person) return false;
			gone();
			return true;
		}

		/** The walls go with it, but chests, beds and portals stay. */
		private void clear(Vec3 motion) {
			if (broken > 220) return;
			AABB box = who.getBoundingBox().expandTowards(motion.scale(person() ? 2.5 : 1.2)).inflate(0.15);
			int before = broken;
			for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY + 0.2, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || state.getCollisionShape(level, pos).isEmpty() || !breaks(level, pos, state)) continue;
				if (broken++ - before < 6) level.destroyBlock(pos.immutable(), false);
				else level.setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(), 3);
			}
			if (broken == before) return;
			sound(level, who.position(), SoundEvents.GENERIC_EXPLODE, 0.8F, 1.3F);
			farParticles(level, ParticleTypes.EXPLOSION, who.position().add(0, 1, 0), 2, 0.5, 0);
		}

		private boolean breaks(ServerLevel level, BlockPos pos, BlockState state) {
			return state.getDestroySpeed(level, pos) >= 0 && !state.hasBlockEntity() && !state.is(BlockTags.BEDS) && !state.is(Blocks.OBSIDIAN) && !state.is(Blocks.CRYING_OBSIDIAN)
					&& !state.is(Blocks.REINFORCED_DEEPSLATE) && !match.temp.contains(level, pos);
		}

		/** A star far away, and that was it. */
		void gone() {
			CompoundTag tag = at(who.position().add(0, 1, 0));
			showAll("percent_star", tag);
			each(p -> {
				if (p.level() == level) sound(p, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, 1, 1.4F);
			});
			release();
			busy = true;
			try {
				if (who instanceof ServerPlayer p) {
					featherLanding(p, 400);
					mode.punish(p, 10000, KNOCKOUT);
				} else {
					// What it drops lies where the fight was, nobody walks to the horizon for a bone.
					who.setPos(from);
					who.setInvulnerableTime(0);
					who.setHealth(Math.min(who.getHealth(), 1));
					who.hurtServer(level, by != null && !by.hasDisconnected() ? level.damageSources().playerAttack(by) : level.damageSources().generic(), 10000);
					if (!who.isAlive()) who.discard();
				}
			} finally {
				busy = false;
			}
		}

		void release() {
			who.noPhysics = false;
			if (who instanceof ServerPlayer p) {
				Phase.ghost(p, 0);
				CompoundTag tag = new CompoundTag();
				tag.putBoolean("on", false);
				show(p, "percent_ghost", tag);
			}
		}
	}

	private boolean flying(LivingEntity e) {
		return flights.stream().anyMatch(f -> f.who == e);
	}

	private void knockout(LivingEntity victim, Vec3 way, ServerPlayer by) {
		victim.stopRiding();
		victim.ejectPassengers();
		if (victim instanceof ServerPlayer p) {
			Phase.ghost(p, 2);
			CompoundTag tag = new CompoundTag();
			tag.putBoolean("on", true);
			show(p, "percent_ghost", tag);
		} else victim.noPhysics = true;
		flights.add(new Flight(victim, way, by));
		CompoundTag tag = at(victim.position().add(0, victim.getBbHeight() / 2, 0));
		tag.putInt("entity", victim.getId());
		showAll("percent_out", tag);
		sound(victim, SoundEvents.TRIDENT_THUNDER, 1.2F, 1.5F);
		sound(victim, SoundEvents.GENERIC_EXPLODE, 1.5F, 0.8F);
		farParticles((ServerLevel) victim.level(), ParticleTypes.EXPLOSION_EMITTER, victim.position().add(0, 1, 0), 1, 0, 0);
	}

	// ------------------------------------------------------------------ course

	@Override
	protected void tick() {
		for (Throw t : List.copyOf(throwing)) {
			if (t.who.isRemoved() || !t.who.isAlive() || flying(t.who)) continue;
			if (t.who instanceof ServerPlayer p) {
				launch(p, t.motion);
				// Friends throw each other, but not to death.
				if (t.friend) featherLanding(p, 200);
				else hardLanding(p);
			} else {
				t.who.setDeltaMovement(t.motion);
				t.who.needsSync = true;
			}
			if (t.motion.lengthSqr() > 1.4) farParticles((ServerLevel) t.who.level(), ParticleTypes.GUST, t.who.position().add(0, t.who.getBbHeight() / 2, 0), 1, 0, 0);
		}
		throwing.clear();
		flights.removeIf(Flight::tick);
		if (every(100)) bodies.values().removeIf(e -> {
			if (e.isAlive() && !e.isRemoved()) return false;
			scores.remove(e.getUUID());
			return true;
		});
	}

	@Override
	protected void join(ServerPlayer player) {
		match.markDirty();
		// After a death it starts at zero again.
		LivingEntity before = bodies.put(player.getUUID(), player);
		if (before != null && before != player) scores.remove(player.getUUID());
		if (!scores.containsKey(player.getUUID())) {
			CompoundTag zero = new CompoundTag();
			zero.putInt("entity", player.getId());
			zero.putInt("percent", 0);
			showAll("percent", zero);
		}
		bodies.forEach((id, e) -> {
			Score s = scores.get(id);
			if (s == null) return;
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", e.getId());
			tag.putInt("percent", (int) Math.round(s.percent));
			show(player, "percent", tag);
		});
	}

	@Override
	protected void leave(ServerPlayer player) {
		Phase.ghost(player, 0);
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ListTag list = new ListTag();
		for (ServerPlayer p : match.playing().stream().sorted(java.util.Comparator.comparing(p -> p.getGameProfile().name())).toList()) {
			CompoundTag t = new CompoundTag();
			t.putInt("entity", p.getId());
			t.putString("uuid", p.getUUID().toString());
			t.putString("name", p.getGameProfile().name());
			list.add(t);
		}
		tag.put("fighters", list);
	}

	@Override
	protected void stop() {
		for (Flight f : flights) {
			// Whoever is still in the air when it ends was lucky, if it is a player.
			if (f.who instanceof ServerPlayer p) {
				f.release();
				featherLanding(p, 400);
			} else if (f.who.isAlive() && !f.who.isRemoved()) f.gone();
		}
		flights.clear();
		each(p -> softLanding(p, 60));
	}
}
