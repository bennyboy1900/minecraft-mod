package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Somebody else holds the controls. Clients send what their hands do, the server passes it on to the next in the ring. */
final class Remote extends Run {
	enum Part {
		/** Everything, with a look through the other eyes. */
		BODY,
		MOUSE,
		/** Only the walking keys. Looking, jumping and hitting stays at home. */
		LEGS,
		/** Which item is in the hand. */
		HOTBAR
	}

	private final Part part;
	private List<ServerPlayer> ring = List.of();
	private int seen;
	/** What was picked for somebody and when. Their own game needs a moment to follow. */
	private final java.util.Map<java.util.UUID, int[]> picked = new java.util.HashMap<>();

	Remote(Part part) {
		this.part = part;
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
		if (ring.removeIf(p -> !p.isAlive() || p.hasDisconnected() || part == Part.BODY && p.level() != ring.getFirst().level())) {
			match.markDirty();
			if (ring.size() < 2) endNow();
		}
		if (part == Part.HOTBAR && every(4)) {
			int hash = 1;
			for (ServerPlayer p : ring) {
				hash = hash * 31 + slot(p);
				for (int i = 0; i < 9; i++) hash = hash * 31 + ItemStack.hashItemAndComponents(p.getInventory().getItem(i)) + p.getInventory().getItem(i).getCount();
			}
			if (hash != seen) match.markDirty();
			seen = hash;
		}
	}

	private int slot(ServerPlayer player) {
		int[] pick = picked.get(player.getUUID());
		return pick != null && time - pick[1] < 20 ? pick[0] : player.getInventory().getSelectedSlot();
	}

	private ServerPlayer next(ServerPlayer player) {
		int i = ring.indexOf(player);
		return i < 0 || ring.size() < 2 ? null : ring.get((i + 1) % ring.size());
	}

	private ServerPlayer previous(ServerPlayer player) {
		int i = ring.indexOf(player);
		return i < 0 || ring.size() < 2 ? null : ring.get((i + ring.size() - 1) % ring.size());
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		ServerPlayer target = next(viewer);
		if (target == null) return;
		tag.putInt("drive", target.getId());
		tag.putString("holder", target.getGameProfile().name());
		tag.putString("boss", previous(viewer).getGameProfile().name());
		if (part != Part.HOTBAR) return;
		ListTag items = new ListTag();
		var ops = match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		for (int i = 0; i < 9; i++) {
			CompoundTag entry = new CompoundTag();
			ItemStack stack = target.getInventory().getItem(i);
			if (!stack.isEmpty()) entry.store("item", ItemStack.CODEC, ops, stack);
			items.add(entry);
		}
		tag.put("bar", items);
		tag.putInt("slot", slot(target));
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		ServerPlayer target = next(player);
		if (target == null) return;
		CompoundTag tag = new CompoundTag();
		if (part == Part.LEGS && what.equals("legs")) {
			tag.putInt("keys", value & 15);
			show(target, "legs", tag);
			return;
		}
		if (part == Part.HOTBAR && what.equals("slot")) {
			int slot = Math.floorMod(value, 9);
			picked.put(target.getUUID(), new int[]{slot, time});
			tag.putInt("slot", slot);
			show(target, "slot", tag);
			sound(target, SoundEvents.UI_BUTTON_CLICK, 0.4F, 1.7F);
			return;
		}
		String[] parts = what.split(" ");
		if (part != Part.BODY && part != Part.MOUSE || !what.startsWith("hands ") || parts.length != 3) return;
		try {
			tag.putFloat("yaw", Math.clamp(Float.parseFloat(parts[1]), -1.0E6F, 1.0E6F));
			tag.putFloat("pitch", Math.clamp(Float.parseFloat(parts[2]), -1.0E4F, 1.0E4F));
			tag.putInt("keys", value & 0x1FF);
			show(target, part == Part.BODY ? "drive" : "turn", tag);
		} catch (NumberFormatException ignored) {
			// Not from our client.
		}
	}

	@Override
	protected float damageTaken(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source, float amount) {
		return part == Part.HOTBAR ? amount : amount * 0.5F;
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) show(p, "released", new CompoundTag());
	}
}
