package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

import java.util.List;

/** What the dealer has under his coat. */
public final class Stuff {
	/** Colours of the clouds. Every vape has its own, the ring on it shows which one. */
	private static final int[] FLAVOURS = {0x2F6BFF, 0xFF4FA3, 0x3EDC74, 0xFFB02E, 0xA45CFF, 0x27D9E5, 0xFF5A3C, 0xF4F4F4};

	public static final Treat VAPE = register("vape", 36, new Item.Properties().durability(20));
	public static final Treat JOINT = register("joint", 66, new Item.Properties().stacksTo(1));
	public static final Treat BEER = register("beer", 48, new Item.Properties().stacksTo(1));
	public static final Treat BLOTTER = register("blotter", 34, new Item.Properties().stacksTo(1));
	public static final Treat SHROOMS = register("shrooms", 54, new Item.Properties().stacksTo(1));
	public static final Treat WHITE_MONSTER = register("white_monster", 58, new Item.Properties().stacksTo(1));
	/** Only for the hands of the wooden runner. */
	public static final Item BAT = register("bat");

	public static final List<Treat> ALL = List.of(VAPE, JOINT, BEER, BLOTTER, SHROOMS, WHITE_MONSTER);

	private Stuff() {
	}

	public static void init() {
	}

	private static Treat register(String name, int ticks, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Treat(name, ticks, properties.setId(key)));
	}

	private static Item register(String name) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1)));
	}

	public static ItemStack fresh(Item item, RandomSource random) {
		ItemStack stack = new ItemStack(item);
		if (item == VAPE) stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(FLAVOURS[random.nextInt(FLAVOURS.length)])));
		return stack;
	}

	public static int flavour(ItemStack stack) {
		CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		return data == null || data.colors().isEmpty() ? FLAVOURS[0] : data.colors().getFirst();
	}

	/** Raised to the mouth and used there. How that looks is up to the client, this class makes the noises. */
	public static final class Treat extends Item {
		public final String kind;
		public final int ticks;

		private Treat(String kind, int ticks, Properties properties) {
			super(properties);
			this.kind = kind;
			this.ticks = ticks;
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			player.startUsingItem(hand);
			return InteractionResult.CONSUME;
		}

		@Override
		public ItemUseAnimation getUseAnimation(ItemStack stack) {
			return ItemUseAnimation.TOOT_HORN;
		}

		@Override
		public int getUseDuration(ItemStack stack, LivingEntity user) {
			return ticks;
		}

		@Override
		public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
			if (!(level instanceof ServerLevel)) return;
			int t = ticks - left;
			switch (kind) {
				case "vape" -> {
					if (t == 7) sound(user, "block.stone_button.click_on", 0.4F, 1.9F);
					if (t == 9) sound(user, "entity.breeze.inhale", 0.35F, 1.5F);
				}
				case "joint" -> {
					if (t == 9) sound(user, "item.flintandsteel.use", 0.7F, 1.1F);
					if (t == 12) sound(user, "item.firecharge.use", 0.2F, 1.8F);
					if (t == 22 || t == 40) sound(user, "block.campfire.crackle", 1, 1.4F);
					if (t == 32 || t == 52) sound(user, "entity.player.breath", 0.6F, 0.7F);
				}
				case "beer" -> {
					if (t == 9) {
						sound(user, "entity.item.pickup", 0.9F, 0.55F);
						sound(user, "block.bubble_column.bubble_pop", 1, 1.3F);
					}
					if (t >= 18 && t % 6 == 0 && t < 44) sound(user, "entity.generic.drink", 0.6F, 0.8F + level.getRandom().nextFloat() * 0.1F);
				}
				case "blotter" -> {
					if (t == 2) sound(user, "item.book.page_turn", 0.7F, 1.6F);
					if (t == 22) sound(user, "entity.frog.tongue", 0.4F, 1.4F);
				}
				case "shrooms" -> {
					if (t == 13 || t == 26 || t == 39 || t == 50) sound(user, "entity.generic.eat", 0.7F, 0.9F + level.getRandom().nextFloat() * 0.2F);
				}
				case "white_monster" -> {
					if (t == 9) sound(user, "block.iron_trapdoor.open", 0.5F, 1.9F);
					if (t == 12) sound(user, "block.fire.extinguish", 0.4F, 2);
					if (t >= 24 && t % 6 == 0 && t < 54) sound(user, "entity.generic.drink", 0.6F, 1 + level.getRandom().nextFloat() * 0.1F);
				}
				default -> {
				}
			}
		}

		@Override
		public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
			if (!(user instanceof ServerPlayer player)) return stack;
			switch (kind) {
				case "vape" -> sound(user, "entity.player.breath", 0.8F, 0.6F);
				case "joint" -> sound(user, "entity.player.breath", 0.8F, 0.5F);
				case "beer" -> sound(user, "entity.player.burp", 0.7F, 0.85F);
				case "white_monster" -> sound(user, "entity.player.burp", 0.6F, 1.35F);
				default -> {
				}
			}
			int colour = this == VAPE ? flavour(stack) : 0xFFFFFF;
			Hooks.run(player, m -> {
				if (m instanceof EventsMode events) events.drugs().take(player, kind, colour);
			});
			if (this == VAPE) stack.hurtAndBreak(1, player, user.getUsedItemHand());
			else stack.consume(1, player);
			return stack;
		}

		private static void sound(LivingEntity at, String id, float volume, float pitch) {
			var sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(id));
			if (sound != null) at.level().playSound(null, at.getX(), at.getEyeY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
		}
	}
}
