package dev.lockout.events;

import dev.lockout.core.Casino;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Rewards. They help on the way to the dragon, but never replace a whole step of the journey. */
public final class Gifts {
	private static final List<List<String>> TIERS = List.of(
			List.of("bread 6", "cooked_beef 4", "iron_ingot 3", "coal 12", "arrow 12", "torch 16", "oak_log 16", "gold_ingot 3", "apple 5", "string 4", "leather 4", "experience_bottle 4", "baked_potato 8", "white_wool 4", "copper_ingot 12"),
			List.of("iron_ingot 7", "golden_apple 1", "diamond 1", "ender_pearl 1", "gold_ingot 8", "experience_bottle 12", "lapis_lazuli 12", "obsidian 4", "shield 1", "bow 1", "golden_carrot 6", "blaze_powder 1", "bucket 2", "redstone 16"),
			List.of("diamond 3", "ender_pearl 3", "golden_apple 3", "blaze_rod 2", "totem_of_undying 1", "iron_block 2", "diamond_pickaxe 1", "obsidian 10", "enchanted_golden_apple 1", "experience_bottle 32", "netherite_scrap 1", "ender_eye 2"));

	private Gifts() {
	}

	/** @param thing an item or an entry like "ender_pearl 3" */
	static boolean scarce(Object thing) {
		String name = thing instanceof Item item ? BuiltInRegistries.ITEM.getKey(item).getPath() : thing instanceof String s ? s : "";
		return Casino.SCARCE.contains(name.indexOf(' ') < 0 ? name : name.substring(0, name.indexOf(' ')));
	}

	/** One of these at random. What is scarce is drawn again every other time. */
	static <T> T pick(List<T> list, RandomSource random) {
		T got = list.get(random.nextInt(list.size()));
		if (!scarce(got) || random.nextBoolean()) return got;
		List<T> rest = list.stream().filter(t -> !scarce(t)).toList();
		return rest.isEmpty() ? got : rest.get(random.nextInt(rest.size()));
	}

	public static ItemStack parse(String entry) {
		String[] parts = entry.split(" ");
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(parts[0])), parts.length > 1 ? Integer.parseInt(parts[1]) : 1);
	}

	/** @param tier 1 small, 2 good, 3 great */
	public static ItemStack roll(int tier, RandomSource random) {
		List<String> list = TIERS.get(Math.clamp(tier, 1, 3) - 1);
		return parse(pick(list, random));
	}

	public static void give(ServerPlayer player, int tier, RandomSource random) {
		for (int i = 0; i < (tier == 1 ? 2 : tier); i++) hand(player, roll(Math.max(1, tier - i), random));
		player.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1, player.getZ(), 24, 0.6, 0.8, 0.6, 0);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.2F);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VAULT_EJECT_ITEM, SoundSource.PLAYERS, 0.8F, 1.1F);
	}

	public static void hand(ServerPlayer player, ItemStack given) {
		// Pockets empty the stack they take, and the caller may still want to show it.
		ItemStack stack = given.copy();
		if (!player.getInventory().add(stack) || !stack.isEmpty()) player.drop(stack, false, Prediction.SERVER_ONLY);
	}
}
