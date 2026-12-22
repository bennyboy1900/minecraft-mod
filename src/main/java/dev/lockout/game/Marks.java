package dev.lockout.game;

import com.mojang.serialization.Codec;
import dev.lockout.Lockout;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Marks on item stacks. They travel with the stack through chests, drops and hands. */
public final class Marks {
	/** Won in an auction: usable like any other item, but it never completes a task. */
	public static final DataComponentType<Boolean> AUCTIONED = register("auctioned");
	/** Only exists for the length of a random event and vanishes afterwards. */
	public static final DataComponentType<Boolean> BORROWED = register("borrowed");
	/** Fills an inventory slot that a handicap locks. */
	public static final Item LOCKED_SLOT = item("locked_slot");

	private Marks() {
	}

	private static DataComponentType<Boolean> register(String name) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Lockout.id(name),
				DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
	}

	private static Item item(String name) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1)));
	}

	public static void init() {
	}

	public static boolean auctioned(ItemStack stack) {
		return stack.has(AUCTIONED);
	}

	public static boolean borrowed(ItemStack stack) {
		return stack.has(BORROWED);
	}

	public static boolean locked(ItemStack stack) {
		return stack.is(LOCKED_SLOT);
	}

	/** True for items that may complete tasks. */
	public static boolean earned(ItemStack stack) {
		return !stack.isEmpty() && !auctioned(stack) && !borrowed(stack) && !locked(stack);
	}
}
