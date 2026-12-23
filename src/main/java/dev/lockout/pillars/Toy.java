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
	private static final Map<Item, Toy> BY_ITEM = new HashMap<>();

	static {
		add("bridge_blaster", Tier.RARE, 1, 0);
		add("rewind_clock", Tier.RARE, 1, 0);
		add("fake_floor", Tier.COMMON, 1, 0);
		add("portable_pillar", Tier.COMMON, 1, 0);
		add("bounce_pad", Tier.COMMON, 1, 0);
		add("mirror_shield", Tier.RARE, 1, 0);
		passive("emergency_parachute", Tier.COMMON);
		passive("second_chance", Tier.LEGENDARY);
		add("banana_peel", Tier.COMMON, 1, 0);
		add("cloud_bottle", Tier.COMMON, 1, 0);
		add("shrink_ray", Tier.RARE, 1, 0);
		add("giant_mushroom", Tier.RARE, 1, 0);
		add("glue_gun", Tier.COMMON, 3, 20);
		add("snow_globe", Tier.RARE, 1, 0);
		add("boxing_glove", Tier.RARE, 2, 60);
		add("lucky_block", Tier.COMMON, 1, 0);
		add("hot_potato", Tier.COMMON, 1, 0);
		add("boombox", Tier.RARE, 1, 0);
		add("leaf_blower", Tier.RARE, 40, 2);
		add("pinata", Tier.COMMON, 1, 0);
		add("trap_gift", Tier.COMMON, 1, 0);
		add("rubber_band", Tier.COMMON, 1, 0);
		add("magic_beans", Tier.COMMON, 1, 0);
		add("rope_ladder", Tier.COMMON, 1, 0);
		add("soap_bubble", Tier.COMMON, 2, 40);
		add("duplicator", Tier.RARE, 1, 0);
		add("rescue_net", Tier.COMMON, 1, 0);
		add("smoke_bomb", Tier.COMMON, 1, 0);
		add("pumpkin_bomb", Tier.COMMON, 1, 0);
		add("lunchbox", Tier.COMMON, 3, 60);
		add("spring_boots", Tier.RARE, 0, 0);
		add("firecracker", Tier.COMMON, 1, 0);
		add("bee_jar", Tier.RARE, 1, 0);
		add("ram_horn", Tier.RARE, 2, 80);
		add("block_printer", Tier.RARE, 1, 0);
		add("snowman", Tier.RARE, 1, 0);
		add("water_balloon", Tier.COMMON, 2, 10);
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
		if (id.equals("spring_boots")) {
			properties.durability(24).component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.FEET)
					.setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, Lockout.id("spring"))).build());
		}
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new Item(properties) {
			@Override
			public InteractionResult use(Level level, Player player, InteractionHand hand) {
				if (id.equals("spring_boots")) return super.use(level, player, hand);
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
