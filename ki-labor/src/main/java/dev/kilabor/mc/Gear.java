package dev.kilabor.mc;

import dev.kilabor.sim.Arena;
import dev.kilabor.sim.Kit;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** The real things behind a {@link Kit}, for bots and players alike. */
final class Gear {
	private static final Item[] SWORDS = {Items.AIR, Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD};
	private static final Item[] AXES = {Items.AIR, Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE};
	private static final Item[][] ARMOR = {
			{Items.AIR, Items.AIR, Items.AIR, Items.AIR}, {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
			{Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
			{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS}, {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS},
			{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}};

	private Gear() {
	}

	/** What it looks and sounds like when something bursts. */
	static void burst(ServerLevel level, double x, double y, double z, Arena.Burst kind) {
		level.sendParticles(kind == Arena.Burst.TNT ? ParticleTypes.EXPLOSION_EMITTER : kind == Arena.Burst.WIND ? ParticleTypes.GUST_EMITTER_SMALL : ParticleTypes.POOF, x, y + 0.3, z, kind == Arena.Burst.SMASH ? 25 : 1, kind == Arena.Burst.SMASH ? 1 : 0, 0.1, kind == Arena.Burst.SMASH ? 1 : 0, 0.1);
		level.playSound(null, x, y, z, kind == Arena.Burst.TNT ? SoundEvents.GENERIC_EXPLODE : kind == Arena.Burst.WIND ? SoundEvents.WIND_CHARGE_BURST : Holder.direct(SoundEvents.MACE_SMASH_GROUND), SoundSource.PLAYERS, kind == Arena.Burst.TNT ? 2 : 1, 1);
	}

	private static ItemStack with(ServerLevel level, Item item, boolean magic, ResourceKey<Enchantment> what, int power) {
		ItemStack s = new ItemStack(item);
		if (magic && !s.isEmpty()) s.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(what), power);
		return s;
	}

	static ItemStack sword(ServerLevel level, Kit k) {
		return with(level, SWORDS[k.sword()], k.arms().enchanted(), Enchantments.SHARPNESS, 5);
	}

	static ItemStack axe(ServerLevel level, Kit k) {
		return with(level, AXES[k.axe()], k.arms().enchanted(), Enchantments.SHARPNESS, 5);
	}

	static ItemStack armor(ServerLevel level, Kit k, int part) {
		return with(level, ARMOR[k.armor()][part], k.arms().enchanted(), Enchantments.PROTECTION, 4);
	}

	static ItemStack spear(ServerLevel level) {
		ItemStack s = with(level, Items.NETHERITE_SPEAR, true, Enchantments.SHARPNESS, 5);
		s.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LUNGE), 3);
		return s;
	}

	static ItemStack mace(ServerLevel level, Kit k) {
		ItemStack s = with(level, Items.MACE, true, Enchantments.DENSITY, 5);
		if (k.arms().burst() > 0) s.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.WIND_BURST), k.arms().burst());
		return s;
	}

	static ItemStack bow(ServerLevel level, Kit k) {
		ItemStack s = with(level, Items.BOW, k.arms().enchanted(), Enchantments.FLAME, 1);
		if (k.arms().enchanted()) s.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.POWER), 5);
		return s;
	}

	/** What a fighter has on him besides his armor. */
	static java.util.List<ItemStack> pockets(ServerLevel level, dev.kilabor.sim.Fighter f) {
		java.util.List<ItemStack> all = new java.util.ArrayList<>();
		Kit k = f.kit;
		if (k.sword() > 0) all.add(sword(level, k));
		if (k.axe() > 0) all.add(axe(level, k));
		if (k.arms().spear()) all.add(spear(level));
		if (k.arms().mace()) all.add(mace(level, k));
		if (k.bow()) all.add(bow(level, k));
		if (k.bucket()) all.add(new ItemStack(f.bucket ? Items.WATER_BUCKET : Items.BUCKET));
		Bag.put(all, Items.ARROW, f.arrows);
		Bag.put(all, Items.COBBLESTONE, f.blocks);
		Bag.put(all, Items.GOLDEN_APPLE, f.apples);
		Bag.put(all, Items.WIND_CHARGE, f.wind);
		Bag.put(all, Items.TNT_MINECART, f.carts);
		Bag.put(all, Items.TOTEM_OF_UNDYING, Math.max(0, f.totems - (k.shield() ? 0 : 1)));
		return all;
	}
}
