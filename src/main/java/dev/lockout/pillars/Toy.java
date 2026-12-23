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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An item that only exists on the pillars. Here it is only declared; what it does lives in {@link Toys}.
 *
 * @param charges  how often it can be used
 * @param cooldown pause between two uses in ticks
 */
public record Toy(String id, int charges, int cooldown, Item item) {
	public static final List<Toy> ALL = new ArrayList<>();
	private static final Map<Item, Toy> BY_ITEM = new HashMap<>();

	static {
		add("grappling_hook", 3, 30);
		add("giant_mushroom", 1, 0);
		add("magic_beans", 1, 0);
		add("cannon", 1, 0);
		add("balloons", 1, 0);
	}

	private static void add(String id, int charges, int cooldown) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(id));
		Item.Properties properties = new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.RARE)
				.component(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.lockout." + id + ".hint").withStyle(s -> s.withColor(0xB9BDC6).withItalic(false)))));
		if (charges > 1) properties.durability(charges);
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new Item(properties) {
			@Override
			public InteractionResult use(Level level, Player player, InteractionHand hand) {
				if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
				return Hooks.ask(p, m -> m instanceof PillarsMode mode && mode.use(p, p.getItemInHand(hand), hand), false) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
			}
		});
		Toy toy = new Toy(id, charges, cooldown, item);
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
