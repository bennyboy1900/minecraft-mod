package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** With every hit both swap everything they wear. Whom to hit depends on what hangs on them. */
final class ArmorSwap extends Swaps {
	static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** Only those whose armour can be seen. */
	private static final Set<EntityType<?>> WEARERS = Set.of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.DROWNED, EntityTypes.ZOMBIE_VILLAGER, EntityTypes.ZOMBIFIED_PIGLIN,
			EntityTypes.SKELETON, EntityTypes.STRAY, EntityTypes.BOGGED, EntityTypes.PARCHED, EntityTypes.WITHER_SKELETON, EntityTypes.PIGLIN, EntityTypes.PIGLIN_BRUTE);
	private static final Item[][] SETS = {
			{Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
			{Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS},
			{Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
			{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
			{Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS}};
	private static final int[] CHANCE = {40, 18, 14, 21, 7};
	/** On everything the event has dressed somebody in. */
	private static final String MARK = "lockout_swap";
	/** Further away than this nobody carries off somebody's armour. */
	private static final double FAR = 48;

	/** Pieces of players on monsters, and whose they are. */
	private final Map<Mob, Map<EquipmentSlot, UUID>> carried = new LinkedHashMap<>();
	private final Set<UUID> dressed = new HashSet<>();
	/** They may pick things up again afterwards. */
	private final Set<Mob> collectors = new HashSet<>();

	@Override
	boolean able(LivingEntity e) {
		return plays(e) || e instanceof Mob mob && WEARERS.contains(mob.getType()) && !mob.isBaby();
	}

	@Override
	protected void tick(ServerPlayer p) {
		ServerLevel level = p.level();
		if (time % 100 == 10 && left() > 120) {
			int there = (int) monsters(level, p.position(), 28).stream().filter(this::able).count();
			reinforce(p, 7 - there, time < 20 ? 5 : 3, level.dimension() == Level.NETHER ? List.of(EntityTypes.WITHER_SKELETON, EntityTypes.SKELETON, EntityTypes.WITHER_SKELETON)
					: List.of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.SKELETON, EntityTypes.HUSK));
		}
		if (time % 10 == 1) for (Mob mob : monsters(level, p.position(), 32)) if (able(mob) && dressed.add(mob.getUUID())) dress(mob);
	}

	/** One set for each, sometimes with a hole in it. */
	private void dress(Mob mob) {
		int roll = random.nextInt(100), kind = 0;
		while (roll >= CHANCE[kind]) roll -= CHANCE[kind++];
		for (int i = 0; i < 4; i++) {
			ItemStack worn = mob.getItemBySlot(SLOTS[i]);
			// What it has found itself stays on.
			if (!worn.isEmpty() && !(i == 0 && worn.is(Items.LEATHER_HELMET))) continue;
			if (i != 1 && random.nextInt(6) == 0) continue;
			ItemStack stack = new ItemStack(SETS[kind][i]);
			CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putBoolean(MARK, true));
			mob.setItemSlot(SLOTS[i], stack);
			mob.setDropChance(SLOTS[i], 0);
		}
		keepOff(mob);
	}

	private void keepOff(Mob mob) {
		if (!mob.canPickUpLoot()) return;
		collectors.add(mob);
		mob.setCanPickUpLoot(false);
	}

	private static boolean marked(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().getBooleanOr(MARK, false);
	}

	private static void unmark(ItemStack stack) {
		if (marked(stack)) CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.remove(MARK));
	}

	private static boolean stays(ItemStack stack) {
		return Marks.fixed(stack) || Marks.borrowed(stack) || Marks.homebound(stack);
	}

	@Override
	void swap(LivingEntity from, LivingEntity to) {
		var ops = match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		CompoundTag tag = new CompoundTag();
		ListTag a = new ListTag(), b = new ListTag();
		boolean any = false;
		for (EquipmentSlot slot : SLOTS) {
			ItemStack x = from.getItemBySlot(slot).copy(), y = to.getItemBySlot(slot).copy();
			boolean moves = !(x.isEmpty() && y.isEmpty()) && !stays(x) && !stays(y);
			for (int i = 0; i < 2; i++) {
				CompoundTag piece = new CompoundTag();
				ItemStack stack = i == 0 ? x : y;
				if (moves && !stack.isEmpty()) piece.store("item", ItemStack.CODEC, ops, stack);
				piece.putBoolean("stays", !moves);
				(i == 0 ? a : b).add(piece);
			}
			if (!moves) continue;
			any = true;
			UUID ownerX = owner(from, slot, x), ownerY = owner(to, slot, y);
			wear(from, slot, y, ownerY);
			wear(to, slot, x, ownerX);
		}
		if (!any) return;
		tag.putInt("from", from.getId());
		tag.putInt("to", to.getId());
		tag.put("a", a);
		tag.put("b", b);
		showAll("swap_armor", tag);
		sound((ServerLevel) to.level(), to.position(), SoundEvents.ARMOR_EQUIP_CHAIN, 1.2F, 0.8F);
		sound((ServerLevel) to.level(), to.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.5F);
	}

	/** Whom this piece belongs to, or null if the event or the monster has brought it. */
	private UUID owner(LivingEntity e, EquipmentSlot slot, ItemStack stack) {
		if (stack.isEmpty() || marked(stack)) return null;
		return e instanceof ServerPlayer p ? p.getUUID() : carried.getOrDefault(e, Map.of()).get(slot);
	}

	private void wear(LivingEntity e, EquipmentSlot slot, ItemStack stack, UUID owner) {
		e.setItemSlot(slot, stack);
		if (!(e instanceof Mob mob)) return;
		dressed.add(mob.getUUID());
		keepOff(mob);
		if (owner == null) {
			Map<EquipmentSlot, UUID> pieces = carried.get(mob);
			if (pieces != null) pieces.remove(slot);
			mob.setDropChance(slot, 0);
		} else {
			carried.computeIfAbsent(mob, m -> new EnumMap<>(EquipmentSlot.class)).put(slot, owner);
			mob.setGuaranteedDrop(slot);
			mob.setPersistenceRequired();
		}
	}

	@Override
	protected void tick() {
		super.tick();
		if (!every(10)) return;
		for (Mob mob : new ArrayList<>(carried.keySet())) {
			if (mob.isDeadOrDying()) {
				carried.remove(mob);
				continue;
			}
			// Before the ground under it is unloaded, or somebody goes through a portal.
			Set<UUID> gone = new HashSet<>();
			for (UUID id : carried.get(mob).values()) {
				ServerPlayer p = online(id);
				if (p != null && p.isAlive() && (mob.isRemoved() || p.level() != mob.level() || p.distanceTo(mob) > FAR)) gone.add(id);
			}
			gone.forEach(id -> fetch(mob, online(id)));
		}
	}

	private ServerPlayer online(UUID id) {
		return match.online().stream().filter(p -> p.getUUID().equals(id)).findFirst().orElse(null);
	}

	/** Everything of this player goes from the monster back into the pockets. */
	private void fetch(Mob mob, ServerPlayer p) {
		Map<EquipmentSlot, UUID> pieces = carried.get(mob);
		if (pieces == null) return;
		for (EquipmentSlot slot : SLOTS) {
			if (!p.getUUID().equals(pieces.get(slot))) continue;
			pieces.remove(slot);
			ItemStack stack = mob.getItemBySlot(slot).copy();
			mob.setItemSlot(slot, ItemStack.EMPTY);
			if (stack.isEmpty()) continue;
			if (p.getItemBySlot(slot).isEmpty() && p.isAlive()) p.setItemSlot(slot, stack);
			else if (!p.getInventory().add(stack)) drop(p.level(), p.position().add(0, 0.5, 0), stack);
		}
		if (pieces.isEmpty()) carried.remove(mob);
	}

	@Override
	protected void leave(ServerPlayer p) {
		for (Mob mob : new ArrayList<>(carried.keySet())) fetch(mob, p);
	}

	/** What you wear is yours, and what still hangs on a monster comes back. */
	@Override
	protected void stop() {
		for (Mob mob : new ArrayList<>(carried.keySet())) {
			if (mob.isDeadOrDying()) continue;
			for (UUID id : new HashSet<>(carried.get(mob).values())) {
				ServerPlayer p = online(id);
				if (p != null) fetch(mob, p);
			}
		}
		carried.clear();
		collectors.forEach(m -> m.setCanPickUpLoot(true));
		for (ServerPlayer p : match.online()) {
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) unmark(p.getInventory().getItem(i));
			for (Mob mob : monsters(p.level(), p.position(), 64)) {
				if (dressed.contains(mob.getUUID())) for (EquipmentSlot slot : SLOTS) if (marked(mob.getItemBySlot(slot))) mob.setItemSlot(slot, ItemStack.EMPTY);
			}
		}
	}
}
