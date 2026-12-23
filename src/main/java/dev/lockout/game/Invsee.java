package dev.lockout.game;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.core.RewardDef;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A look into the pockets of an opponent. The client only gets a copy, so nothing can be taken out. */
final class Invsee {
	static final String ID = "invsee";
	private static final int REFRESH = 5;
	/** Shulker boxes full of odd things should not blow up the connection. */
	private static final int MOST_BYTES = 200_000;
	private static final List<EquipmentSlot> WORN = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND);

	private static final class View {
		final UUID target;
		final int until;
		CompoundTag sent;

		View(UUID target, int until) {
			this.target = target;
			this.until = until;
		}
	}

	private final Match match;
	private final Abilities abilities;
	private final Map<UUID, View> views = new HashMap<>();

	Invsee(Match match, Abilities abilities) {
		this.match = match;
		this.abilities = abilities;
	}

	private List<ServerPlayer> opponents(ServerPlayer player) {
		int team = match.data(player).team;
		return match.playing().stream().filter(p -> match.data(p).team != team).toList();
	}

	/** First step: whom? This costs nothing yet. */
	void ask(ServerPlayer player, RewardDef def) {
		if (!abilities.available(player, def)) return;
		List<ServerPlayer> opponents = opponents(player);
		if (opponents.isEmpty()) {
			match.deny(player, "lockout.error.no_opponent");
			return;
		}
		ListTag list = new ListTag();
		for (ServerPlayer p : opponents) {
			CompoundTag entry = new CompoundTag();
			entry.putString("id", p.getStringUUID());
			entry.putString("name", match.data(p).name);
			entry.putInt("team", match.data(p).team);
			list.add(entry);
		}
		CompoundTag tag = new CompoundTag();
		tag.put("players", list);
		match.effect(player, "invsee_pick", tag);
	}

	/** Second step: the chosen player. Only now the ability is used. */
	void open(ServerPlayer player, String id) {
		RewardDef def = Lockout.data().rewards.get(ID);
		if (!abilities.available(player, def)) {
			refuse(player);
			return;
		}
		ServerPlayer target = opponents(player).stream().filter(p -> p.getStringUUID().equals(id)).findFirst().orElse(null);
		if (target == null) {
			match.deny(player, "lockout.error.invsee_gone");
			refuse(player);
			return;
		}
		abilities.spend(player, def);
		View view = new View(target.getUUID(), match.runningTicks() + (int) def.param("duration", 20) * 20);
		views.put(player.getUUID(), view);
		match.sound(player, Sounds.ABILITY, 0.5F, 1);
		send(player, target, view);
	}

	/** Closes the question on the client, which otherwise waits for an answer. */
	void refuse(ServerPlayer player) {
		match.effect(player, "invsee_end", new CompoundTag());
	}

	void close(ServerPlayer player) {
		views.remove(player.getUUID());
	}

	void clear() {
		views.clear();
	}

	void tick() {
		if (views.isEmpty() || match.runningTicks() % REFRESH != 0) return;
		views.entrySet().removeIf(e -> {
			ServerPlayer player = match.server.getPlayerList().getPlayer(e.getKey());
			if (player == null) return true;
			View view = e.getValue();
			ServerPlayer target = match.server.getPlayerList().getPlayer(view.target);
			boolean over = match.runningTicks() >= view.until;
			if (over || !match.isPlaying(player) || !player.isAlive() || target == null || !match.isPlaying(target)) {
				CompoundTag tag = new CompoundTag();
				tag.putBoolean("gone", !over);
				match.effect(player, "invsee_end", tag);
				return true;
			}
			send(player, target, view);
			return false;
		});
	}

	/** Sends the pockets again whenever something in them has changed. */
	private void send(ServerPlayer player, ServerPlayer target, View view) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", target.getStringUUID());
		tag.putString("name", match.data(target).name);
		tag.putInt("team", match.data(target).team);
		tag.putInt("until", view.until);
		tag.putInt("selected", target.getInventory().getSelectedSlot());
		pockets(tag, target, false);
		if (tag.sizeInBytes() > MOST_BYTES) pockets(tag, target, true);
		if (tag.equals(view.sent)) return;
		view.sent = tag;
		match.effect(player, "invsee", tag);
	}

	private static void pockets(CompoundTag tag, ServerPlayer target, boolean plain) {
		NonNullList<ItemStack> items = target.getInventory().getNonEquipmentItems();
		ListTag list = new ListTag();
		for (int slot = 0; slot < items.size(); slot++) add(list, target, slot, items.get(slot), plain);
		for (int i = 0; i < WORN.size(); i++) add(list, target, 100 + i, target.getItemBySlot(WORN.get(i)), plain);
		tag.put("items", list);
	}

	private static void add(ListTag list, ServerPlayer target, int slot, ItemStack stack, boolean plain) {
		if (stack.isEmpty()) return;
		ItemStack copy = plain ? new ItemStack(stack.getItem(), stack.getCount()) : stack.copy();
		// Nobody reads a whole book here, and it can be huge.
		copy.remove(DataComponents.WRITTEN_BOOK_CONTENT);
		copy.remove(DataComponents.WRITABLE_BOOK_CONTENT);
		CompoundTag entry = new CompoundTag();
		entry.putInt("slot", slot);
		entry.store("item", ItemStack.CODEC, target.registryAccess().createSerializationContext(NbtOps.INSTANCE), copy);
		list.add(entry);
	}
}
