package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;

import java.util.List;

/** What everything tastes like, in groups: all wood does the same, all gold does the same. */
final class Menu {
	/** @param special what happens on top: "boom", "hot", "teeth", "prick", "far" or nothing */
	record Dish(String group, int food, float full, Holder<MobEffect> effect, int seconds, int level, String special) {
	}

	private Menu() {
	}

	private static Dish dish(String group, int food, Holder<MobEffect> effect, int seconds, int level) {
		return new Dish(group, food, food * 0.5F, effect, seconds, level, "");
	}

	private static Dish dish(String group, int food, Holder<MobEffect> effect, int seconds, int level, String special) {
		return new Dish(group, food, food * 0.5F, effect, seconds, level, special);
	}

	private static boolean any(String name, String... parts) {
		for (String part : parts) if (name.contains(part)) return true;
		return false;
	}

	static Dish of(ItemStack stack) {
		String n = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (any(n, "tnt", "gunpowder", "end_crystal", "firework")) return dish("tnt", 1, MobEffects.STRENGTH, 20, 1, "boom");
		if (any(n, "lava", "magma", "blaze", "fire_charge", "campfire", "torch")) return dish("fire", 1, MobEffects.FIRE_RESISTANCE, 60, 0, "hot");
		if (any(n, "obsidian", "ancient_debris", "netherite")) return dish("obsidian", 1, MobEffects.RESISTANCE, 40, 1, "teeth");
		if (any(n, "coal", "redstone", "sugar", "rail", "piston", "repeater", "comparator")) return dish("coal", 1, MobEffects.SPEED, 30, 1);
		if (any(n, "gold", "bell")) return dish("gold", 2, MobEffects.ABSORPTION, 60, 1);
		if (any(n, "iron", "anvil", "chain", "bucket", "shears", "hopper", "cauldron")) return dish("iron", 2, MobEffects.RESISTANCE, 40, 0);
		if (any(n, "diamond")) return dish("diamond", 4, MobEffects.STRENGTH, 45, 1);
		if (any(n, "emerald")) return dish("emerald", 3, MobEffects.HERO_OF_THE_VILLAGE, 90, 0);
		if (any(n, "lapis", "amethyst", "prismarine", "sponge", "coral", "kelp", "seagrass", "turtle")) return dish("sea", 2, MobEffects.WATER_BREATHING, 60, 0);
		if (any(n, "copper", "lightning")) return dish("copper", 2, MobEffects.HASTE, 45, 0);
		if (any(n, "glow", "lantern", "shroomlight", "candle", "froglight")) return dish("light", 1, MobEffects.NIGHT_VISION, 90, 0);
		if (any(n, "ender", "end_", "chorus", "purpur", "shulker")) return dish("end", 2, MobEffects.SLOW_FALLING, 10, 0, "far");
		if (any(n, "cactus", "sweet_berry_bush", "dripstone", "arrow", "bush")) return dish("cactus", 2, null, 0, 0, "prick");
		if (any(n, "slime", "honey", "spring", "rabbit")) return dish("slime", 3, MobEffects.JUMP_BOOST, 40, 2);
		if (any(n, "ice", "snow")) return dish("ice", 1, MobEffects.FIRE_RESISTANCE, 30, 0);
		if (any(n, "glass")) return dish("glass", 0, MobEffects.INVISIBILITY, 30, 0, "prick");
		if (any(n, "wool", "carpet", "bed", "feather", "banner", "cobweb", "string", "phantom")) return dish("wool", 1, MobEffects.SLOW_FALLING, 40, 0);
		if (any(n, "soul", "sculk", "skull", "head", "bone", "wither")) return dish("soul", 1, MobEffects.DARKNESS, 6, 0);
		if (any(n, "mushroom", "nylium", "wart", "fungus", "mycelium")) return dish("mushroom", 4, MobEffects.NAUSEA, 8, 0);
		if (any(n, "leaves", "flower", "tulip", "poppy", "dandelion", "grass", "vine", "sapling", "moss", "azalea", "seeds", "fern", "hay", "orchid", "bluet", "daisy", "peony", "lilac", "rose", "petals", "cactus_flower")
				&& !n.equals("grass_block")) return dish("plants", 2, MobEffects.REGENERATION, 6, 0);
		if (any(n, "log", "planks", "wood", "stick", "bamboo", "stem", "hyphae", "chest", "barrel", "crafting", "ladder", "door", "fence", "boat", "sign", "book", "bow", "paper", "shelf", "oak", "birch", "spruce", "acacia", "jungle", "cherry", "mangrove"))
			return dish("wood", 3, null, 0, 0);
		if (any(n, "dirt", "grass_block", "mud", "podzol", "clay", "farmland")) return dish("dirt", 2, MobEffects.HUNGER, 5, 0);
		if (any(n, "sand", "gravel", "flint", "powder")) return dish("sand", 1, MobEffects.SLOWNESS, 8, 0);
		if (any(n, "leather", "armor", "saddle", "helmet", "chestplate", "leggings", "boots")) return dish("leather", 3, MobEffects.RESISTANCE, 15, 0);
		if (stack.getItem() instanceof BlockItem item && item.getBlock().defaultBlockState().getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 1) return dish("stone", 1, MobEffects.HASTE, 25, 0);
		List<Dish> rest = List.of(dish("odd", 2, MobEffects.SPEED, 15, 0), dish("odd", 2, MobEffects.JUMP_BOOST, 20, 0), dish("odd", 2, MobEffects.LUCK, 60, 1), dish("odd", 3, MobEffects.REGENERATION, 5, 0));
		return rest.get(Math.floorMod(n.hashCode(), rest.size()));
	}
}
