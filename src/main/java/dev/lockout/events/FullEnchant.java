package dev.lockout.events;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A reel of gear stops on one piece, and then every good enchantment lands on it, one after the other. Everybody gets a piece of their own. */
final class FullEnchant extends Run {
	/** Ticks until the reel stands still, and between two enchantments. */
	static final int STOP = 60, STEP = 7;
	private static final int PICTURES = 34;

	private record Prize(String kind, ItemStack stack) {
	}

	private final Map<UUID, Prize> prizes = new HashMap<>();

	@Override
	protected void start() {
		each(this::roll);
	}

	private void roll(ServerPlayer p) {
		String kind = BestEnchants.kind(random.nextDouble());
		ItemStack stack = Gifts.parse(BestEnchants.item(kind, random.nextDouble()));
		CompoundTag tag = new CompoundTag();
		ListTag names = new ListTag(), reel = new ListTag();
		int[] levels = new int[BestEnchants.KINDS.get(kind).enchantments().size()];
		var all = p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		for (String name : BestEnchants.KINDS.get(kind).enchantments()) {
			var enchantment = all.getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(name)));
			levels[names.size()] = enchantment.value().getMaxLevel();
			stack.enchant(enchantment, enchantment.value().getMaxLevel());
			names.add(StringTag.valueOf(name));
		}
		// The prize is the last but two, so that the reel does not end at an empty place.
		for (int i = 0; i < PICTURES; i++) reel.add(StringTag.valueOf(BestEnchants.item(BestEnchants.kind(random.nextDouble()), random.nextDouble())));
		reel.set(PICTURES - 3, StringTag.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()));
		prizes.put(p.getUUID(), new Prize(kind, stack));
		tag.put("reel", reel);
		tag.put("names", names);
		tag.putIntArray("levels", levels);
		tag.putInt("stop", STOP);
		tag.putInt("step", STEP);
		show(p, "full_enchant", tag);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Prize prize = prizes.get(p.getUUID());
		if (prize == null || time < STOP) return;
		int step = time - STOP, count = BestEnchants.KINDS.get(prize.kind).enchantments().size();
		if (step == 0) {
			sound(p, SoundEvents.ANVIL_LAND, 0.5F, 1.3F);
			return;
		}
		if (step % STEP == 0 && step / STEP <= count) {
			particles(p.level(), ParticleTypes.ENCHANT, p.position().add(0, 1.6, 0), 24, 0.5, 0.6);
			sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.7F + step / STEP * 0.12F);
			sound(p, SoundEvents.ENCHANTMENT_TABLE_USE, 0.5F, 0.9F + step / STEP * 0.08F);
		}
		if (step >= STEP * (count + 1)) give(p);
	}

	private void give(ServerPlayer p) {
		Prize prize = prizes.remove(p.getUUID());
		if (prize == null) return;
		Gifts.hand(p, prize.stack);
		String extra = BestEnchants.KINDS.get(prize.kind).extra();
		if (!extra.isEmpty()) Gifts.hand(p, Gifts.parse(extra));
		p.inventoryMenu.broadcastChanges();
		say(p, "done", prize.stack.getHoverName());
		particles(p.level(), ParticleTypes.TOTEM_OF_UNDYING, p.position().add(0, 1.2, 0), 60, 0.4, 0.4);
		sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 0.8F, 1.1F);
	}

	/** Skipped or dead while the reel was turning: the prize still counts. */
	@Override
	protected void stop() {
		each(this::give);
	}
}
