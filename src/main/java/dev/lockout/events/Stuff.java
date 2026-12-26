package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.Level;

import java.util.List;

/** What the dealer has under his coat. */
public final class Stuff {
	public static final Treat VAPE = register("vape", 18, new Item.Properties().durability(20));
	public static final Treat JOINT = register("joint", 20, new Item.Properties().stacksTo(1));
	public static final Treat BEER = register("beer", 48, new Item.Properties().stacksTo(1));
	public static final Treat BLOTTER = register("blotter", 34, new Item.Properties().stacksTo(1));
	public static final Treat SHROOMS = register("shrooms", 54, new Item.Properties().stacksTo(1));
	public static final Treat WHITE_MONSTER = register("white_monster", 58, new Item.Properties().stacksTo(1));
	/** Not from under the coat but from the stand, see {@link Doener}. */
	public static final Treat DOENER = register("doener", 74, new Item.Properties().stacksTo(16));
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
		return item == VAPE ? Flavour.values()[random.nextInt(Flavour.values().length)].fill(stack) : stack;
	}

	/** For the screen, which only knows the number of the flavour. */
	public static ItemStack vape(int flavour) {
		return Flavour.values()[Math.floorMod(flavour, Flavour.values().length)].fill(new ItemStack(VAPE));
	}

	/** The colour of the clouds. */
	public static int flavour(ItemStack stack) {
		Flavour flavour = Flavour.of(stack);
		return flavour == Flavour.RAINBOW ? Drugs.RAINBOW : flavour.colour;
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
		public Component getName(ItemStack stack) {
			if (this == DOENER) return Doener.title(stack);
			Flavour flavour = this == VAPE ? Flavour.in(stack) : null;
			return flavour == null ? super.getName(stack) : Component.translatable("item.lockout.vape.flavour", flavour.title()).withColor(flavour.colour);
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
					if (t == 3) sound(user, "block.stone_button.click_on", 0.4F, 1.9F);
					if (t == 4) sound(user, "entity.breeze.inhale", 0.35F, 1.7F);
				}
				case "joint" -> {
					if (t == 9) sound(user, "item.flintandsteel.use", 0.7F, 1.1F);
					if (t == 12) sound(user, "item.firecharge.use", 0.2F, 1.8F);
					if (t == 17) sound(user, "block.campfire.crackle", 1, 1.4F);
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
				case "doener" -> {
					for (int bite : Doener.BITES) {
						if (t == bite) sound(user, "entity.generic.eat", 0.8F, 0.75F + level.getRandom().nextFloat() * 0.2F);
						if (t == bite + 1) sound(user, "lockout:doener.paper", 0.5F, 0.9F + level.getRandom().nextFloat() * 0.3F);
						if (t == bite + 5 || t == bite + 8) sound(user, "entity.generic.eat", 0.35F, 1.05F + level.getRandom().nextFloat() * 0.2F);
					}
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
				case "beer" -> sound(user, "entity.player.burp", 0.7F, 0.85F);
				case "white_monster" -> sound(user, "entity.player.burp", 0.6F, 1.35F);
				case "doener" -> sound(user, "entity.player.burp", 0.7F, 0.7F);
				default -> {
				}
			}
			Flavour flavour = Flavour.of(stack);
			Hooks.run(player, m -> {
				if (!(m instanceof EventsMode events)) return;
				// It stays in the mouth and burns down by itself.
				if (this == JOINT) events.drugs().smoke(player);
				else if (this == DOENER) events.feast().eat(player, stack);
				else if (this == VAPE) events.drugs().vape(player, flavour);
				else events.drugs().take(player, kind, 0xFFFFFF);
			});
			if (this == VAPE) stack.hurtAndBreak(1, player, user.getUsedItemHand());
			else stack.consume(1, player);
			return stack;
		}

		private static void sound(LivingEntity at, String id, float volume, float pitch) {
			var sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(id));
			if (sound != null) at.level().playSound(null, at.getX(), at.getEyeY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
		}
	}
}
