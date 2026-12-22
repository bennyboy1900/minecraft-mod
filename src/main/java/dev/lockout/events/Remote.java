package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Somebody else holds the controls. Clients send what their hands do, the server passes it on to the next in the ring. */
final class Remote extends Run {
	private final boolean body;
	private List<ServerPlayer> ring = List.of();

	/** @param body true for everything, false for the mouse only */
	Remote(boolean body) {
		this.body = body;
	}

	@Override
	protected void warn(int left) {
		if (left % 20 == 0) each(p -> sound(p, SoundEvents.BEACON_POWER_SELECT, 0.8F, 1.6F - left / 200F));
	}

	@Override
	protected void start() {
		ring = new ArrayList<>(players());
		Collections.shuffle(ring, new Random(random.nextLong()));
		if (ring.size() < 2) endNow();
	}

	@Override
	protected void tick() {
		// Who dies, leaves or goes through a portal breaks the ring. The rest closes it again.
		if (ring.removeIf(p -> !p.isAlive() || p.hasDisconnected() || body && p.level() != ring.getFirst().level())) {
			match.markDirty();
			if (ring.size() < 2) endNow();
		}
	}

	private ServerPlayer next(ServerPlayer player) {
		int i = ring.indexOf(player);
		return i < 0 || ring.size() < 2 ? null : ring.get((i + 1) % ring.size());
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ServerPlayer target = next(viewer);
		if (target == null) return;
		tag.putInt("drive", target.getId());
		tag.putString("holder", target.getGameProfile().name());
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.startsWith("hands ")) return;
		ServerPlayer target = next(player);
		String[] parts = what.split(" ");
		if (target == null || parts.length != 3) return;
		try {
			CompoundTag tag = new CompoundTag();
			tag.putFloat("yaw", Math.clamp(Float.parseFloat(parts[1]), -1.0E6F, 1.0E6F));
			tag.putFloat("pitch", Math.clamp(Float.parseFloat(parts[2]), -1.0E4F, 1.0E4F));
			tag.putInt("keys", value & 0x1FF);
			show(target, body ? "drive" : "turn", tag);
		} catch (NumberFormatException ignored) {
			// Not from our client.
		}
	}

	@Override
	protected float damageTaken(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source, float amount) {
		return amount * 0.5F;
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) show(p, "released", new CompoundTag());
	}
}
