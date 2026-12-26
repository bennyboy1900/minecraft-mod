package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Simple rules that only work because there are friends around. */
final class FriendEvents {
	private FriendEvents() {
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("multiplayer");
		g.add("look_at_me", "ender_eye", "mixed", 5, 45, 1.2, "input push", s -> s.close(40) && s.players().stream().allMatch(p -> LookAtMe.visible(p, s.players())), LookAtMe::new);
		g.add("take_that", "shield", "mixed", 5, 60, 1.2, "health", s -> s.group() && s.sameLevel(), TakeThat::new);
		g.add("swap_bow", "bow", "mixed", 3, 60, 1.2, "bow", s -> s.group() && s.sameLevel(), SwapBow::new);
		return g.list;
	}

	// ------------------------------------------------------------------ look at me

	/** The opposite of the statues: only a look sets you free. The clients take the walking keys away. */
	private static final class LookAtMe extends Run {
		/** So wide counts as looking at somebody, in degrees around the cross. */
		private static final double CONE = Math.cos(Math.toRadians(14));
		private static final double REACH = 96;
		/** A look that slips off for a moment does not count. */
		private static final int GRACE = 5;
		/** After so long behind a wall from everybody the rule rests, otherwise two in different corners would never get away. */
		private static final int LOST = 80;

		private final Set<UUID> stuck = new HashSet<>();
		private final Map<UUID, Integer> looked = new HashMap<>(), hidden = new HashMap<>();

		static boolean visible(ServerPlayer p, List<ServerPlayer> all) {
			return all.stream().anyMatch(o -> o != p && o.level() == p.level() && o.isAlive() && o.distanceToSqr(p) < REACH * REACH && o.hasLineOfSight(p));
		}

		private static boolean looks(ServerPlayer o, ServerPlayer p) {
			if (o == p || o.level() != p.level() || o.distanceToSqr(p) > REACH * REACH) return false;
			Vec3 way = p.getBoundingBox().getCenter().subtract(o.getEyePosition());
			// Who stands inside of the other cannot aim any more.
			return (way.lengthSqr() < 2 || way.normalize().dot(o.getLookAngle()) > CONE) && o.hasLineOfSight(p);
		}

		@Override
		protected void tick() {
			List<ServerPlayer> all = players();
			boolean changed = stuck.removeIf(id -> all.stream().noneMatch(p -> p.getUUID().equals(id)));
			for (ServerPlayer p : all) {
				UUID id = p.getUUID();
				ServerPlayer by = null;
				for (ServerPlayer o : all) if (by == null && looks(o, p)) by = o;
				if (by != null) looked.put(id, time);
				int alone = visible(p, all) ? 0 : hidden.getOrDefault(id, 0) + 1;
				hidden.put(id, alone);
				boolean free = time - looked.getOrDefault(id, 0) <= GRACE || alone > LOST;
				if (free ? stuck.remove(id) : stuck.add(id)) {
					changed = true;
					sound(p, free ? SoundEvents.NOTE_BLOCK_CHIME.value() : SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, free ? 1.5F : 0.7F);
					if (free) particles(p.level(), ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 1, 0), 8, 0.4, 0);
				}
				if (every(4)) {
					Component text = !free ? Component.translatable("event.lockout.look_at_me.stuck").withColor(0xFF7A66)
							: by != null ? Component.translatable("event.lockout.look_at_me.by", by.getDisplayName()).withColor(0x8CF0A0)
							: alone > LOST ? Component.translatable("event.lockout.look_at_me.lost").withColor(0xFFC83D) : null;
					if (text != null) p.sendOverlayMessage(text);
				}
			}
			if (changed) match.markDirty();
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			tag.putIntArray("stuck", players().stream().filter(p -> stuck.contains(p.getUUID())).mapToInt(ServerPlayer::getId).toArray());
		}
	}

	// ------------------------------------------------------------------ take that

	/** Nobody is hurt himself, the one who stands closest is. Everybody sees who has cost how many hearts. */
	private static final class TakeThat extends Run {
		private record Hit(int time, float amount) {
		}

		/** The game asks before it looks whether somebody is still safe after the last hit, so that is counted here. */
		private static final int SAFE = 10;
		private final Map<UUID, Hit> last = new HashMap<>();
		/** Who was hurt, by whom, how much. */
		private final Map<UUID, Map<UUID, Float>> bills = new HashMap<>();
		private final Map<UUID, String> names = new HashMap<>();

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			// Nobody can be saved from the void, he would fall forever.
			if (amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
			ServerPlayer friend = players().stream().filter(o -> o != player && o.level() == player.level() && !o.isCreative()).min(Comparator.comparingDouble(o -> o.distanceToSqr(player))).orElse(null);
			if (friend == null) return amount;
			if (source.is(DamageTypeTags.IS_FIRE) && player.hasEffect(MobEffects.FIRE_RESISTANCE)) return 0;
			amount -= player.applyItemBlocking(player.level(), source, amount).orElse(0F);
			Hit before = last.get(player.getUUID());
			float real = amount;
			if (before != null && time - before.time < SAFE && !source.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
				real = amount - before.amount;
				if (real > 0) last.put(player.getUUID(), new Hit(before.time, amount));
			} else if (amount > 0) last.put(player.getUUID(), new Hit(time, amount));
			if (real > 0) pass(player, friend, source, real);
			return 0;
		}

		private void pass(ServerPlayer from, ServerPlayer to, DamageSource source, float amount) {
			// The difficulty has already been counted once.
			if (source.scalesWithDifficulty()) amount = switch (to.level().getDifficulty()) {
				case Difficulty.HARD -> amount / 1.5F;
				case Difficulty.EASY -> amount <= 2 ? amount : (amount - 1) * 2;
				default -> amount;
			};
			// Where players can't hurt each other it still has to arrive.
			if (source.getEntity() instanceof Player attacker && (attacker == to || !to.canHarmPlayer(attacker))) source = new DamageSource(source.typeHolder(), from.position());
			float before = to.getHealth() + to.getAbsorptionAmount();
			hurtBy(to, source, amount);
			float lost = before - Math.max(0, to.getHealth()) - to.getAbsorptionAmount();
			if (lost <= 0) return;
			bills.computeIfAbsent(to.getUUID(), id -> new LinkedHashMap<>()).merge(from.getUUID(), lost, Float::sum);
			names.put(from.getUUID(), from.getGameProfile().name());
			Vec3 a = from.position().add(0, 1, 0), b = to.position().add(0, 1, 0);
			int n = (int) Math.clamp(a.distanceTo(b) * 2, 3, 40);
			for (int i = 0; i <= n; i++) particles(to.level(), ParticleTypes.CRIT, a.lerp(b, i / (double) n), 1, 0.03, 0);
			particles(to.level(), ParticleTypes.DAMAGE_INDICATOR, b, 5, 0.2, 0.1);
			match.markDirty();
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			ListTag list = new ListTag();
			bills.getOrDefault(viewer.getUUID(), Map.of()).entrySet().stream().sorted(Map.Entry.<UUID, Float>comparingByValue().reversed()).limit(6).forEach(e -> {
				CompoundTag row = new CompoundTag();
				row.putString("id", e.getKey().toString());
				row.putString("name", names.getOrDefault(e.getKey(), "?"));
				row.putFloat("damage", e.getValue());
				list.add(row);
			});
			tag.put("bill", list);
		}
	}
}
