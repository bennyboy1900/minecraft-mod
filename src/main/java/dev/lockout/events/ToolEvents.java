package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** Events that change what players own, for good. */
final class ToolEvents {
	/** Worst to best. Gold is fast but weak, its way leads to iron. */
	private static final List<String> TIERS = List.of("wooden", "stone", "copper", "iron", "diamond", "netherite");
	private static final List<String> TOOLS = List.of("sword", "pickaxe", "axe", "shovel", "hoe", "spear");

	private ToolEvents() {
	}

	private static boolean own(ItemStack stack) {
		return !stack.isEmpty() && !Marks.locked(stack) && !Marks.borrowed(stack);
	}

	static boolean anybody(Scene s, Predicate<ItemStack> test) {
		return s.players().stream().anyMatch(p -> {
			Inventory inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) if (own(inv.getItem(i)) && test.test(inv.getItem(i))) return true;
			return false;
		});
	}

	static boolean equipped(Scene s) {
		return s.players().stream().allMatch(p -> EquipmentSlot.VALUES.stream().anyMatch(slot -> p.getItemBySlot(slot).has(DataComponents.ENCHANTABLE)));
	}

	/** Tools, weapons and armour, everything that wears out. */
	static boolean wears(ItemStack stack) {
		return stack.isDamageableItem();
	}

	static boolean tool(ItemStack stack) {
		return stack.isDamageableItem() && !stack.has(DataComponents.EQUIPPABLE);
	}

	/** The same tool, one material better, or null. */
	static Item better(ItemStack stack) {
		String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		int cut = name.indexOf('_');
		if (cut < 0 || !TOOLS.contains(name.substring(cut + 1))) return null;
		String material = name.substring(0, cut);
		int tier = TIERS.indexOf(material);
		String next = material.equals("golden") ? "iron" : tier >= 0 && tier < TIERS.size() - 1 ? TIERS.get(tier + 1) : null;
		if (next == null) return null;
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(next + name.substring(cut)));
		return item == Items.AIR ? null : item;
	}

	/** Nothing is better than netherite, so from there on magic helps. */
	static boolean best(ItemStack stack) {
		String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return name.startsWith("netherite_") && TOOLS.contains(name.substring("netherite_".length()));
	}

	/** Efficiency does nothing for a blade. */
	private static ResourceKey<Enchantment> magic(ItemStack stack) {
		String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return name.endsWith("_sword") || name.endsWith("_spear") ? Enchantments.SHARPNESS : Enchantments.EFFICIENCY;
	}

	/** The same thing with one level more, also past what the game itself knows. */
	static ItemStack raised(ServerPlayer player, ItemStack stack, ResourceKey<Enchantment> enchantment) {
		ItemStack result = stack.copy();
		Holder<Enchantment> holder = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment);
		EnchantmentHelper.updateEnchantments(result, list -> list.set(holder, Math.min(Enchantment.MAX_LEVEL, list.getLevel(holder) + 1)));
		return result;
	}

	/** Shared show: the event happens after a second of glitter, item by item. */
	private abstract static class Change extends Run {
		abstract boolean change(ServerPlayer player);

		@Override
		protected void tick() {
			if (time < 20) {
				if (every(4)) each(p -> {
					particles(p.level(), ParticleTypes.ENCHANT, p.position().add(0, 1.2, 0), 30, 0.7, 0.6);
					sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.7F + time * 0.05F);
				});
				return;
			}
			if (time != 20) return;
			each(p -> {
				boolean something = change(p);
				sound(p, something ? SoundEvents.ENCHANTMENT_TABLE_USE : SoundEvents.FIRE_EXTINGUISH, 1, 1);
				particles(p.level(), something ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.SMOKE, p.position().add(0, 1, 0), 40, 0.5, 0.3);
				say(p, something ? "done" : "nothing");
				p.inventoryMenu.broadcastChanges();
			});
		}

		static boolean replaceAll(ServerPlayer player, Predicate<ItemStack> test, UnaryOperator<ItemStack> change) {
			Inventory inv = player.getInventory();
			boolean any = false;
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack stack = inv.getItem(i);
				if (!own(stack) || !test.test(stack)) continue;
				inv.setItem(i, change.apply(stack));
				any = true;
			}
			return any;
		}
	}

	/** Any enchantment on anything that can hold one. The mark on the stack makes it work there as well. */
	static final class Enchant extends Change {
		@Override
		boolean change(ServerPlayer player) {
			List<Holder<Enchantment>> all = new ArrayList<>(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
					.filter(e -> !e.is(EnchantmentTags.CURSE)).toList());
			boolean any = false;
			Inventory inv = player.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack stack = inv.getItem(i);
				if (!own(stack) || !stack.has(DataComponents.ENCHANTABLE)) continue;
				Collections.shuffle(all, new Random(random.nextLong()));
				int amount = 2 + random.nextInt(3);
				EnchantmentHelper.updateEnchantments(stack, list -> {
					for (Holder<Enchantment> e : all.subList(0, amount)) list.upgrade(e, 1 + random.nextInt(e.value().getMaxLevel()));
				});
				stack.set(Marks.WILD_MAGIC, true);
				any = true;
			}
			return any;
		}
	}

	static final class Upgrade extends Change {
		@Override
		boolean change(ServerPlayer player) {
			return replaceAll(player, s -> better(s) != null || best(s), s -> {
				if (best(s)) return raised(player, s, magic(s));
				double worn = s.getDamageValue() / (double) Math.max(1, s.getMaxDamage());
				ItemStack result = s.transmuteCopy(better(s));
				result.setDamageValue((int) (worn * result.getMaxDamage()));
				return result;
			});
		}
	}

	/** Between one last use and as good as new. */
	static final class Durability extends Change {
		@Override
		boolean change(ServerPlayer player) {
			return replaceAll(player, ToolEvents::wears, s -> {
				s.setDamageValue(s.getMaxDamage() - 1 - random.nextInt(s.getMaxDamage()));
				return s;
			});
		}
	}

	/** Complete inventories move on to the next player and stay there. */
	static final class InventorySwap extends Run {
		@Override
		protected void warn(int left) {
			if (left % 20 == 0) each(p -> sound(p, SoundEvents.BUNDLE_REMOVE_ONE, 1, 0.6F + (80 - left) / 100F));
		}

		@Override
		protected void start() {
			List<ServerPlayer> all = players();
			if (all.size() < 2) return;
			all.forEach(ServerPlayer::closeContainer);
			List<List<ItemStack>> bags = all.stream().map(p -> {
				List<ItemStack> bag = new ArrayList<>();
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) bag.add(p.getInventory().getItem(i).copy());
				return bag;
			}).toList();
			for (int i = 0; i < all.size(); i++) {
				ServerPlayer p = all.get(i);
				int from = (i + 1) % all.size();
				for (int slot = 0; slot < bags.get(from).size(); slot++) p.getInventory().setItem(slot, bags.get(from).get(slot));
				// Everything at once: what lay in the crafting grid a moment ago would stay visible as a ghost.
				p.inventoryMenu.sendAllDataToRemote();
				say(p, "from", all.get(from).getGameProfile().name());
				sound(p, SoundEvents.PLAYER_TELEPORT, 1, 1.4F);
				particles(p.level(), ParticleTypes.PORTAL, p.position().add(0, 1, 0), 60, 0.5, 0.5);
				show(p, "blink", new CompoundTag());
			}
		}
	}
}
