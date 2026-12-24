package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Marks;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Everybody gets a bow whose arrows hunt by themselves. The magic goes with the event, bow and arrows stay. */
public final class HomingBow extends Run {
	private static final int ARROWS = 16;
	private static HomingBow live;

	private final Set<UUID> given = new HashSet<>();

	/** The event that gives this arrow its will, or null once it is over. */
	static HomingBow running(ServerLevel level, Entity shooter) {
		return live != null && shooter instanceof ServerPlayer p && live.match.online().contains(p) ? live : null;
	}

	/** Called for every bow that is shot. Null for all that are none of ours. */
	public static HomingArrow shoot(net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity shooter, ItemStack bow, ItemStack ammo, boolean crit) {
		if (!bow.has(Marks.HOMING) || !(level instanceof ServerLevel server)) return null;
		if (running(server, shooter) != null) {
			sound(shooter, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 1.5F);
			sound(shooter, SoundEvents.BREEZE_SHOOT, 0.5F, 1.8F);
			return HomingArrow.shot(level, shooter, ammo, bow, crit);
		}
		fade(bow);
		return null;
	}

	@Override
	protected void start() {
		live = this;
	}

	@Override
	protected void join(ServerPlayer player) {
		if (!given.add(player.getUUID())) return;
		ItemStack bow = new ItemStack(Items.BOW);
		bow.set(Marks.HOMING, true);
		bow.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		bow.set(DataComponents.ITEM_MODEL, Lockout.id("homing_bow"));
		// Reads like an enchantment. English on purpose, whatever language the game is in.
		bow.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("Homing Arrows").withStyle(s -> s.withColor(0xF0A8FF).withItalic(false)),
				Component.literal("Arrows hunt down enemies").withStyle(s -> s.withColor(0xB9B4C4).withItalic(false)),
				Component.literal("and fly from one to the next.").withStyle(s -> s.withColor(0xB9B4C4).withItalic(false)))));
		Inventory inv = player.getInventory();
		int slot = inv.getSelectedSlot();
		ItemStack before = inv.getItem(slot);
		inv.setItem(slot, bow);
		if (!before.isEmpty()) Gifts.hand(player, before);
		Gifts.hand(player, new ItemStack(Items.ARROW, ARROWS));
		sound(player, SoundEvents.AMETHYST_BLOCK_RESONATE, 1, 1.4F);
		particles(player.level(), ParticleTypes.END_ROD, player.position().add(0, 1, 0), 30, 0.4, 0.08);
	}

	@Override
	protected void stop() {
		if (live == this) live = null;
		for (ServerPlayer p : match.online()) {
			if (!calm(p)) continue;
			sound(p, named("block.amethyst_block.break"), 0.8F, 0.7F);
			say(p, "over");
		}
	}

	/** Takes the magic off everything a player carries. True if there was some. */
	static boolean calm(ServerPlayer player) {
		boolean any = false;
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) any |= fade(inv.getItem(i));
		return any | fade(player.containerMenu.getCarried());
	}

	static boolean over() {
		return live == null;
	}

	/** What is left is a bow like any other, with every enchantment and scratch it got in the meantime. */
	private static boolean fade(ItemStack bow) {
		if (!bow.has(Marks.HOMING)) return false;
		bow.remove(Marks.HOMING);
		plain(bow, DataComponents.ITEM_MODEL);
		plain(bow, DataComponents.LORE);
		bow.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		return true;
	}

	private static <T> void plain(ItemStack stack, DataComponentType<T> type) {
		stack.set(type, stack.getItem().components().get(type));
	}

	/** Where the arrow has been in this tick, corners included. */
	void trail(HomingArrow arrow, List<Vec3> path) {
		CompoundTag tag = new CompoundTag();
		ListTag points = new ListTag();
		for (Vec3 p : path) {
			points.add(DoubleTag.valueOf(p.x));
			points.add(DoubleTag.valueOf(p.y));
			points.add(DoubleTag.valueOf(p.z));
		}
		tag.put("path", points);
		near((ServerLevel) arrow.level(), arrow.position(), "homing_trail", tag);
	}

	void struck(ServerLevel level, Vec3 at, Entity shooter, int count, Vec3 dir) {
		near(level, at, "homing_hit", at(at));
		farParticles(level, ParticleTypes.CRIT, at, 14, 0.25, 0.5);
		farParticles(level, ParticleTypes.END_ROD, at, 8, 0.1, 0.16);
		// Every hit in a row sounds a bit higher, also for a shooter who stands far away.
		float pitch = Math.min(2, 0.7F + 0.12F * count);
		sound(level, at, SoundEvents.TRIDENT_HIT, 0.8F, 1.3F);
		sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, pitch);
		if (shooter instanceof ServerPlayer p) sound(p, SoundEvents.ARROW_HIT_PLAYER, 0.35F, pitch);
	}

	private void near(ServerLevel level, Vec3 at, String what, CompoundTag tag) {
		for (ServerPlayer p : match.online()) if (p.level() == level && p.position().distanceToSqr(at) < 160 * 160) show(p, what, tag);
	}
}
