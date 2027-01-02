package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Everything of our own that can be held in the hand during random events, for the menu of the review. */
public final class ReviewItems {
	/**
	 * @param group which heading it stands under
	 * @param event the event that brings it, for things that do nothing without it; empty for everything that works on its own
	 */
	public record Offer(String id, String group, String event, Supplier<ItemStack> stack) {
	}

	public static final List<Offer> ALL = new ArrayList<>();
	/** The one that is not an item but everything somebody needs to survive. */
	public static final String OUTFIT = "outfit";

	static {
		add(OUTFIT, "gear", () -> new ItemStack(Items.IRON_CHESTPLATE));
		add("boomerang", "gear", () -> GearEvents.mark(new ItemStack(Items.IRON_SWORD), Marks.BOOMERANG, "boomerang"));
		add("oven_pickaxe", "gear", () -> GearEvents.mark(new ItemStack(Items.DIAMOND_PICKAXE), Marks.SMELTING, "oven_pickaxe"));
		add("lumberjack", "gear", () -> GearEvents.mark(new ItemStack(Items.DIAMOND_AXE), Marks.FELLING, "lumberjack"));
		add("auto_mlg", "gear", () -> GearEvents.mark(new ItemStack(Items.WATER_BUCKET), Marks.AUTO_MLG, "auto_mlg"));
		add("surf_shield", "gear", ShieldSurf::shield);

		for (Item item : List.of(Hardware.SCOOTER, Hardware.EXTINGUISHER, Hardware.JACKHAMMER)) {
			for (int edition : new int[]{Hardware.NORMAL, Hardware.GOLD, Hardware.RAINBOW}) add(name(item) + "_" + edition, "machines", () -> Hardware.make(item, edition));
		}

		for (int i = 0; i < Flavour.values().length; i++) {
			int flavour = i;
			add("vape_" + i, "vapes", () -> Stuff.vape(flavour));
		}

		for (Stuff.Treat treat : Stuff.ALL) if (treat != Stuff.VAPE) add(treat.kind, "stuff", () -> new ItemStack(treat));
		int everything = (1 << Doener.EXTRAS.size()) - 1;
		for (int i = 0; i < Doener.MEATS.size(); i++) {
			int meat = i;
			add("doener_" + i, "stuff", () -> Doener.make(meat, everything, ""));
		}
		add("doener_gold", "stuff", () -> Doener.make(0, everything, Doener.GOLD));
		add("doener_rainbow", "stuff", () -> Doener.make(0, everything, Doener.RAINBOW));

		for (Boeller.Kind kind : Boeller.Kind.values()) add(kind.id, "boeller", () -> Boeller.make(kind, 8, ""));

		add("glock", "gear", () -> new ItemStack(Marks.GLOCK));

		bound("railgun", "railgun", () -> new ItemStack(Marks.RAILGUN));
		bound("prism", "prism", () -> new ItemStack(Marks.PRISM));
		bound("sniper", "sniper", () -> new ItemStack(Marks.SNIPER));
		bound("shotgun", "shotgun", () -> new ItemStack(Marks.SHOTGUN));
		bound("portal_gun", "portal_gun", () -> new ItemStack(Marks.PORTAL_GUN));
		bound("shrink_ray", "shrink_ray", () -> new ItemStack(Marks.SHRINK_RAY));
		bound("tempo_watch", "tickspeed", () -> new ItemStack(Marks.TEMPO_WATCH));
		bound("mixer", "mixer", () -> new ItemStack(Marks.MIXER));
		bound("bubblegum", "bubblegum", () -> new ItemStack(Marks.BUBBLEGUM));
		bound("super_rod", "super_rod", () -> new ItemStack(Items.FISHING_ROD));
		bound("homing_bow", "homing_bow", () -> bow(Marks.HOMING));
		bound("gatling_bow", "gatling_bow", () -> bow(Marks.GATLING));
		bound("swap_bow", "swap_bow", () -> bow(Marks.SWAPPING));
		bound("rider_bow", "arrow_rider", () -> bow(Marks.RIDING));
		bound("growing_tools", "growing_tools", () -> new ItemStack(Items.NETHERITE_PICKAXE));
	}

	private ReviewItems() {
	}

	private static String name(Item item) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
	}

	private static ItemStack bow(net.minecraft.core.component.DataComponentType<Boolean> mark) {
		ItemStack bow = new ItemStack(Items.BOW);
		bow.set(mark, true);
		return bow;
	}

	private static void add(String id, String group, Supplier<ItemStack> stack) {
		ALL.add(new Offer(id, group, "", stack));
	}

	private static void bound(String id, String event, Supplier<ItemStack> stack) {
		ALL.add(new Offer(id, "events", event, stack));
	}

	static Offer find(String id) {
		return ALL.stream().filter(o -> o.id.equals(id)).findFirst().orElse(null);
	}

	static void give(ServerPlayer player, Offer offer) {
		if (offer.id.equals(OUTFIT)) outfit(player);
		else Gifts.hand(player, offer.stack.get());
		player.inventoryMenu.broadcastChanges();
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
	}

	/** Enough to fight, dig, build and eat, and whatever events like to take away. What somebody already wears stays on. */
	static void outfit(ServerPlayer player) {
		List<Item> armour = List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
		List<EquipmentSlot> slots = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
		for (int i = 0; i < 4; i++) if (player.getItemBySlot(slots.get(i)).isEmpty()) player.setItemSlot(slots.get(i), new ItemStack(armour.get(i)));
		for (ItemStack stack : List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.BOW), new ItemStack(Items.WATER_BUCKET),
				new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COOKED_BEEF, 32), new ItemStack(Items.ARROW, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.TORCH, 32),
				new ItemStack(Items.IRON_INGOT, 16), new ItemStack(Items.EMERALD, 16))) {
			if (player.getInventory().countItem(stack.getItem()) == 0) Gifts.hand(player, stack);
		}
		player.inventoryMenu.broadcastChanges();
	}
}
