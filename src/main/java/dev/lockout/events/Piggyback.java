package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** The one below walks and sees nothing. The one on the back sees everything and can only point. */
final class Piggyback extends Run {
	/** First the one who walks, then everybody on top. */
	private final List<List<ServerPlayer>> towers = new ArrayList<>();

	@Override
	protected void start() {
		List<ServerPlayer> all = new ArrayList<>(players());
		Collections.shuffle(all, new Random(random.nextLong()));
		while (all.size() > 1) {
			int n = all.size() == 3 ? 3 : 2;
			towers.add(new ArrayList<>(all.subList(0, n)));
			all.subList(0, n).clear();
		}
		if (towers.isEmpty()) {
			endNow();
			return;
		}
		for (List<ServerPlayer> t : towers) for (ServerPlayer p : t) {
			if (p == t.getFirst()) continue;
			p.stopRiding();
			p.closeContainer();
			fetch(p, t.getFirst());
			sound(p, SoundEvents.ARMOR_EQUIP_LEATHER, 1, 0.8F);
		}
		match.markDirty();
	}

	private static void fetch(ServerPlayer rider, ServerPlayer walker) {
		rider.teleportTo((ServerLevel) walker.level(), walker.getX(), walker.getY() + 0.7, walker.getZ(), Set.of(), walker.getYRot(), 10, true);
	}

	private List<ServerPlayer> tower(ServerPlayer p) {
		for (List<ServerPlayer> t : towers) if (t.contains(p)) return t;
		return null;
	}

	private boolean rides(ServerPlayer p) {
		List<ServerPlayer> t = tower(p);
		return t != null && t.getFirst() != p;
	}

	@Override
	protected void tick() {
		boolean changed = false;
		for (List<ServerPlayer> t : towers) {
			if (!t.getFirst().isAlive() || t.getFirst().hasDisconnected()) {
				t.forEach(this::free);
				t.clear();
				changed = true;
				continue;
			}
			for (ServerPlayer p : List.copyOf(t)) if (!p.isAlive() || p.hasDisconnected()) {
				free(p);
				t.remove(p);
				changed = true;
			}
		}
		for (List<ServerPlayer> t : towers) if (t.size() == 1) free(t.getFirst());
		if (towers.removeIf(t -> t.size() < 2) || changed) match.markDirty();
		if (towers.isEmpty()) {
			endNow();
			return;
		}
		for (List<ServerPlayer> t : towers) {
			ServerPlayer walker = t.getFirst();
			for (ServerPlayer p : t) {
				if (p != walker) {
					Phase.ghost(p, 2);
					p.resetFallDistance();
					// Through a portal both go together.
					if (p.level() != walker.level() || every(20) && p.distanceTo(walker) > 6) fetch(p, walker);
				}
				if (time < 120 && every(5)) p.sendOverlayMessage(Component.translatable("event.lockout.piggyback." + (p == walker ? "walker" : "guide"), (p == walker ? t.get(1) : walker).getDisplayName()).withColor(0xFFC83D));
			}
		}
	}

	/** The guide hits the air: that is the direction to go. */
	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.equals("point") || !rides(player) || number(player) > time) return;
		number(player, time + 3);
		Vec3 look = player.getLookAngle();
		CompoundTag tag = new CompoundTag();
		tag.putDouble("x", look.x);
		tag.putDouble("y", look.y);
		tag.putDouble("z", look.z);
		tag.putInt("entity", tower(player).getFirst().getId());
		tag.putInt("by", player.getId());
		showAll("point", tag);
		sound(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8F, 1.3F);
	}

	private void free(ServerPlayer p) {
		boolean rode = Phase.ghosts(p);
		Phase.ghost(p, 0);
		if (!rode || !p.isAlive() || p.hasDisconnected()) return;
		softLanding(p, 60);
		// Not into the wall that was no obstacle up there.
		List<ServerPlayer> t = tower(p);
		if (t != null && !p.level().noCollision(p) && t.getFirst().level() == p.level()) p.teleportTo(t.getFirst().getX(), t.getFirst().getY(), t.getFirst().getZ());
		particles(p.level(), ParticleTypes.POOF, p.position().add(0, 0.5, 0), 10, 0.3, 0.04);
	}

	@Override
	protected void leave(ServerPlayer player) {
		Phase.ghost(player, 0);
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ListTag list = new ListTag();
		for (List<ServerPlayer> t : towers) {
			CompoundTag one = new CompoundTag();
			one.putIntArray("ids", t.stream().mapToInt(ServerPlayer::getId).toArray());
			list.add(one);
		}
		tag.put("towers", list);
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return rides(p) ? 0 : amount;
	}

	@Override
	protected double visibility(ServerPlayer p) {
		return rides(p) ? 0 : 1;
	}

	@Override
	protected boolean allowUse(ServerPlayer player, net.minecraft.world.item.ItemStack stack) {
		return !rides(player);
	}

	@Override
	protected void stop() {
		for (List<ServerPlayer> t : towers) t.forEach(this::free);
	}
}
