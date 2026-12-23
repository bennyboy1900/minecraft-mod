package dev.lockout.pillars;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An item that only exists on the pillars. Here it is only declared; what it does lives in {@link Toys}.
 *
 * @param charges  how often it can be used
 * @param cooldown pause between two uses in ticks
 * @param passive  works by being carried, there is nothing to press
 */
public record Toy(String id, Tier tier, int charges, int cooldown, boolean passive, Item item) {
	public enum Tier {
		COMMON, RARE, LEGENDARY
	}

	public static final List<Toy> ALL = new ArrayList<>();
	/** Things that are never held, only drawn: parts of tasks and events. */
	public static final List<String> SCENERY = List.of("supply_crate", "energy_cell", "sky_crown", "quest_switch", "quest_target", "sealed_chest", "quest_altar", "quest_lamp");
	private static final Map<Item, Toy> BY_ITEM = new HashMap<>();

	static {
		add("gravity_orb", Tier.RARE, 1, 0);
		add("swap_pearl", Tier.COMMON, 2, 20);
		add("bridge_blaster", Tier.COMMON, 3, 30);
		add("rewind_clock", Tier.RARE, 1, 0);
		add("pocket_black_hole", Tier.LEGENDARY, 1, 0);
		add("fake_floor", Tier.COMMON, 2, 10);
		add("rocket_boots", Tier.RARE, 0, 0);
		add("magnet_glove", Tier.COMMON, 4, 50);
		add("portable_pillar", Tier.COMMON, 2, 20);
		add("inventory_grenade", Tier.COMMON, 1, 0);
		add("bounce_pad", Tier.COMMON, 2, 5);
		add("mirror_shield", Tier.RARE, 2, 100);
		add("block_eater", Tier.RARE, 1, 0);
		passive("emergency_parachute", Tier.COMMON);
		add("dimension_door", Tier.RARE, 1, 0);
		add("midas_touch", Tier.LEGENDARY, 6, 12);
		add("tnt_delivery", Tier.RARE, 1, 0);
		passive("second_chance", Tier.LEGENDARY);
		add("chicken_taxi", Tier.RARE, 1, 0);
		add("banana_peel", Tier.COMMON, 3, 10);
		add("harpoon", Tier.RARE, 3, 50);
		add("cloud_bottle", Tier.COMMON, 2, 10);
		add("shrink_ray", Tier.RARE, 2, 60);
		add("giant_mushroom", Tier.RARE, 1, 0);
		add("glue_gun", Tier.COMMON, 6, 12);
		add("snow_globe", Tier.RARE, 1, 0);
		add("boxing_glove", Tier.COMMON, 4, 30);
		add("long_fingers", Tier.RARE, 2, 60);
		add("lucky_block", Tier.COMMON, 1, 0);
		add("piano_remote", Tier.LEGENDARY, 1, 0);
		add("voodoo_doll", Tier.LEGENDARY, 1, 0);
		add("pillar_saw", Tier.LEGENDARY, 1, 0);
		add("hot_potato", Tier.COMMON, 1, 0);
		add("boombox", Tier.RARE, 1, 0);
		add("leaf_blower", Tier.COMMON, 40, 2);
		add("lasso", Tier.RARE, 2, 80);
		add("pinata", Tier.COMMON, 1, 0);
		add("storm_cloud", Tier.RARE, 1, 0);
		add("trap_gift", Tier.COMMON, 2, 10);
		add("rubber_band", Tier.COMMON, 2, 100);
		add("magic_beans", Tier.COMMON, 2, 20);
		add("vanishing_ink", Tier.RARE, 2, 20);
		add("reverse_card", Tier.LEGENDARY, 1, 0);
		for (String id : SCENERY) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(id));
			Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)));
		}
	}

	private static void add(String id, Tier tier, int charges, int cooldown) {
		register(id, tier, charges, cooldown, false);
	}

	private static void passive(String id, Tier tier) {
		register(id, tier, 1, 0, true);
	}

	private static void register(String id, Tier tier, int charges, int cooldown, boolean passive) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(id));
		Rarity rarity = switch (tier) {
			case COMMON -> Rarity.UNCOMMON;
			case RARE -> Rarity.RARE;
			case LEGENDARY -> Rarity.EPIC;
		};
		Item.Properties properties = new Item.Properties().setId(key).stacksTo(1).rarity(rarity)
				.component(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.lockout." + id + ".hint").withStyle(s -> s.withColor(0xB9BDC6).withItalic(false)))));
		if (charges > 1) properties.durability(charges);
		if (id.equals("rocket_boots")) {
			properties.durability(30).component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.FEET)
					.setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, Lockout.id("rocket"))).build());
		}
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new Item(properties) {
			@Override
			public InteractionResult use(Level level, Player player, InteractionHand hand) {
				if (id.equals("rocket_boots")) return super.use(level, player, hand);
				if (passive) return InteractionResult.PASS;
				if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
				return Hooks.ask(p, m -> m instanceof PillarsMode mode && mode.use(p, p.getItemInHand(hand), hand), false) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
			}
		});
		Toy toy = new Toy(id, tier, charges, cooldown, passive, item);
		ALL.add(toy);
		BY_ITEM.put(item, toy);
	}

	public static void init() {
		Lockout.LOGGER.debug("Registered {} toys", ALL.size());
	}

	public static Toy of(ItemStack stack) {
		return stack.isEmpty() ? null : BY_ITEM.get(stack.getItem());
	}

	public static Toy of(String id) {
		return ALL.stream().filter(t -> t.id.equals(id)).findFirst().orElseThrow();
	}

	public ItemStack stack() {
		return new ItemStack(item);
	}

}
