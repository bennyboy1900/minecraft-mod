package dev.lockout.game;

import com.mojang.serialization.Codec;
import dev.lockout.Lockout;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Marks on item stacks. They travel with the stack through chests, drops and hands. */
public final class Marks {
	/** Won in an auction: usable like any other item, but it never completes a task. */
	public static final DataComponentType<Boolean> AUCTIONED = register("auctioned");
	/** Only exists for the length of a random event and vanishes afterwards. */
	public static final DataComponentType<Boolean> BORROWED = register("borrowed");
	/** Enchanted without rules: whatever is on it works in the slot where it is worn or held. */
	public static final DataComponentType<Boolean> WILD_MAGIC = register("wild_magic");
	/** A pickaxe with an oven in it: ores drop finished ingots. */
	public static final DataComponentType<Boolean> SMELTING = register("smelting");
	/** An axe that brings down the whole tree. */
	public static final DataComponentType<Boolean> FELLING = register("felling");
	/** A sword that flies and comes back. */
	public static final DataComponentType<Boolean> BOOMERANG = register("boomerang");
	/** A water bucket that catches every deep fall on its own. */
	public static final DataComponentType<Boolean> AUTO_MLG = register("auto_mlg");
	/** A shield that slides down hills with its owner on top. */
	public static final DataComponentType<Boolean> SURF = register("surf");
	/** Became food for the length of an event and turns back afterwards. */
	public static final DataComponentType<Boolean> EDIBLE = register("edible");
	/** A potion that a witch holds in the off hand for as long as the event lasts. */
	public static final DataComponentType<Boolean> BREW = register("brew");
	/** A bow whose arrows hunt, for the length of an event. */
	public static final DataComponentType<Boolean> HOMING = register("homing");
	/** Points to whoever runs, and vanishes when it is thrown away because there is a new one a moment later. */
	public static final DataComponentType<Boolean> TRACKER = register("tracker");
	public static final DataComponentType<Boolean> SWAPPING = register("swapping");
	/** A bow that carries its owner away on the arrow. */
	public static final DataComponentType<Boolean> RIDING = register("riding");
	/** A bow that shoots on its own as long as the key is held, for the length of an event. */
	public static final DataComponentType<Boolean> GATLING = register("gatling");
	/** Lies in a hotbar that belongs to everybody: whose it is and in which slot it was. */
	public static final DataComponentType<String> OWNED = text("owned");
	/** An enchantment on level 255 for the length of an event: which one, and the level it had before. */
	public static final DataComponentType<String> SURGED = text("surged");
	/** Fills an inventory slot that a handicap locks. */
	public static final Item LOCKED_SLOT = item("locked_slot");

	public static final Item PORTAL_GUN = item("portal_gun");
	public static final Item SHRINK_RAY = item("shrink_ray");
	/** Sits on the wrist and turns the speed of the world. */
	public static final Item TEMPO_WATCH = item("tempo_watch");
	/** Five sliders for the rules of the world. */
	public static final Item MIXER = item("mixer");
	/** Two shots that throw their owner through the air. */
	public static final Item SHOTGUN = item("shotgun");
	/** Five shots, a bolt and a scope. */
	public static final Item SNIPER = item("sniper");
	/** Tells a station in space where to shoot. */
	public static final Item RAILGUN = item("railgun");
	/** A laser that bounces. */
	public static final Item PRISM = item("prism");
	/** How many shots are left in a Glock. */
	public static final DataComponentType<Integer> ROUNDS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Lockout.id("rounds"),
			DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	/** A pistol that nobody can load. It stays with whoever has picked it up. */
	public static final Item GLOCK = glock();
	/** Held for as long as the bubble may grow, and nobody gets slower by chewing. */
	public static final Item BUBBLEGUM = gum();

	private Marks() {
	}

	/** True if every enchantment of this stack counts in the given slot. */
	public static boolean wild(ItemStack stack, EquipmentSlot slot) {
		if (!stack.has(WILD_MAGIC)) return false;
		var equippable = stack.get(DataComponents.EQUIPPABLE);
		return equippable != null ? equippable.slot() == slot : slot == EquipmentSlot.MAINHAND;
	}

	private static DataComponentType<Boolean> register(String name) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Lockout.id(name),
				DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
	}

	private static DataComponentType<String> text(String name) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Lockout.id(name),
				DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build());
	}

	private static Item gum() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id("bubblegum"));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1).component(DataComponents.USE_EFFECTS, new net.minecraft.world.item.component.UseEffects(true, true, 1))) {
			@Override
			public net.minecraft.world.InteractionResult use(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
				player.startUsingItem(hand);
				return net.minecraft.world.InteractionResult.CONSUME;
			}

			@Override
			public int getUseDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
				return 72000;
			}
		});
	}

	private static Item glock() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id("glock"));
		int full = dev.lockout.events.Glock.ROUNDS;
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1).component(ROUNDS, full)) {
			@Override
			public net.minecraft.network.chat.Component getName(ItemStack stack) {
				return dev.lockout.events.Glock.rounds(stack) > 0 ? super.getName(stack) : net.minecraft.network.chat.Component.translatable("item.lockout.glock.empty");
			}

			@Override
			public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<net.minecraft.network.chat.Component> out, net.minecraft.world.item.TooltipFlag flag) {
				out.accept(net.minecraft.network.chat.Component.translatable("item.lockout.glock.rounds", dev.lockout.events.Glock.rounds(stack), full).withColor(0xA0A0A8));
			}

			@Override
			public boolean isBarVisible(ItemStack stack) {
				return dev.lockout.events.Glock.rounds(stack) < full;
			}

			@Override
			public int getBarWidth(ItemStack stack) {
				return Math.round(MAX_BAR_WIDTH * (float) dev.lockout.events.Glock.rounds(stack) / full);
			}

			@Override
			public int getBarColor(ItemStack stack) {
				return 0xE9BC55;
			}
		});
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

	/** Stays where it is: cannot be thrown away, moved or put into a chest. */
	public static boolean fixed(ItemStack stack) {
		return locked(stack) || lent(stack);
	}

	/** Belongs to an event for everybody and stays with its player. */
	public static boolean lent(ItemStack stack) {
		return stack.is(TEMPO_WATCH) || stack.is(MIXER) || stack.is(SHOTGUN) || stack.is(SNIPER) || stack.is(RAILGUN) || stack.is(PRISM);
	}

	/** Has to find its way back when an event ends, so it stays in the pockets: no chest, no anvil, no grid. */
	public static boolean homebound(ItemStack stack) {
		return stack.has(OWNED) || stack.has(SURGED);
	}

	/** True for items that may complete tasks. */
	public static boolean earned(ItemStack stack) {
		return !stack.isEmpty() && !auctioned(stack) && !borrowed(stack) && !locked(stack);
	}
}
