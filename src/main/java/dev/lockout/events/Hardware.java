package dev.lockout.events;

import com.mojang.serialization.Codec;
import dev.lockout.Lockout;
import dev.lockout.game.Abilities;
import dev.lockout.game.Hooks;
import dev.lockout.game.Match;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Big things that are given out by an event and help until they are used up: e-scooter, fire extinguisher and jackhammer.
 * Once is good, more is better, and five times in a row is too much.
 */
public final class Hardware {
	public static final int NORMAL = 0, GOLD = 1, RAINBOW = 2;
	/** Which of the three looks it has. The rare ones are stronger as well. */
	public static final DataComponentType<Integer> EDITION = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Lockout.id("edition"),
			DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

	public static final Item SCOOTER = register("scooter", ScooterItem::new, new Item.Properties().durability(900));
	/** One tick with the lever pressed is one point of pressure. */
	public static final Item EXTINGUISHER = register("extinguisher", p -> new Machine("extinguisher", p), new Item.Properties().durability(700).component(DataComponents.USE_EFFECTS, new UseEffects(true, true, 0.75F)));
	public static final Item JACKHAMMER = register("jackhammer", p -> new Machine("jackhammer", p), new Item.Properties().durability(3000).component(DataComponents.USE_EFFECTS, new UseEffects(false, true, 0.55F)));

	private Hardware() {
	}

	public static void init() {
		Scooter.init();
	}

	private static Item register(String name, java.util.function.Function<Item.Properties, Item> make, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, make.apply(properties.setId(key)));
	}

	public static int edition(ItemStack stack) {
		return stack.getOrDefault(EDITION, NORMAL);
	}

	/** A new one, and with some luck a rare one. */
	static ItemStack fresh(Item item, RandomSource random) {
		float luck = random.nextFloat();
		return make(item, luck < 0.06F ? RAINBOW : luck < 0.2F ? GOLD : NORMAL);
	}

	public static ItemStack make(Item item, int edition) {
		ItemStack stack = new ItemStack(item);
		String id = BuiltInRegistries.ITEM.getKey(item).getPath();
		if (edition != NORMAL) {
			stack.set(EDITION, edition);
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			stack.set(DataComponents.MAX_DAMAGE, stack.getMaxDamage() * (edition == GOLD ? 3 : 4) / 2);
			stack.set(DataComponents.ITEM_NAME, Component.translatable("item.lockout.edition." + (edition == GOLD ? "gold" : "rainbow"), Component.translatable("item.lockout." + id)).withColor(edition == GOLD ? 0xFFD24A : 0xFF8AE2));
		}
		stack.set(DataComponents.LORE, new ItemLore(List.of(line(id, 0), line(id, 1))));
		if (item == JACKHAMMER) stack.set(DataComponents.TOOL, new Tool(List.of(Tool.Rule.minesAndDrops(BuiltInRegistries.BLOCK.getOrThrow(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE), 9), Tool.Rule.minesAndDrops(BuiltInRegistries.BLOCK.getOrThrow(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL), 9)), 4, 1, true));
		return stack;
	}

	private static Component line(String id, int n) {
		return Component.translatable("item.lockout." + id + ".tip" + n).withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false));
	}

	/** Puts it right into the hand. What was there before goes into the pockets. */
	static void take(ServerPlayer player, ItemStack stack) {
		Inventory inv = player.getInventory();
		int slot = inv.getSelectedSlot();
		ItemStack before = inv.getItem(slot);
		inv.setItem(slot, stack);
		if (!before.isEmpty()) Gifts.hand(player, before);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1, 0.7F);
		if (edition(stack) == NORMAL) return;
		player.level().sendParticles(edition(stack) == GOLD ? ParticleTypes.WAX_ON : ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1, player.getZ(), 40, 0.5, 0.7, 0.5, 0.3);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6F, 1.3F);
	}

	static void sound(LivingEntity at, String id, float volume, float pitch) {
		var sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(id));
		if (sound != null) at.level().playSound(null, at.getX(), at.getEyeY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	static Work work(ServerPlayer player) {
		return Hooks.ask(player, m -> m instanceof EventsMode e ? e.hardware() : null, null);
	}

	/** Runs as long as the button is held. What it looks and sounds like is up to the client. */
	public static final class Machine extends Item {
		private static final int LONG = 72000;
		public final String kind;

		Machine(String kind, Properties properties) {
			super(properties);
			this.kind = kind;
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (hand == InteractionHand.OFF_HAND) return InteractionResult.PASS;
			player.startUsingItem(hand);
			if (player instanceof ServerPlayer p) {
				Work work = work(p);
				if (work != null) work.begins(p);
			}
			return InteractionResult.CONSUME;
		}

		@Override
		public ItemUseAnimation getUseAnimation(ItemStack stack) {
			return ItemUseAnimation.NONE;
		}

		@Override
		public int getUseDuration(ItemStack stack, LivingEntity user) {
			return LONG;
		}

		@Override
		public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
			if (!(user instanceof ServerPlayer player)) return;
			Work work = work(player);
			if (work == null) return;
			if (this == EXTINGUISHER) work.foam.spray(player, stack, LONG - left);
			else work.hammer.dig(player, stack, LONG - left);
		}

		@Override
		public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
			if (user instanceof ServerPlayer player) {
				Work work = work(player);
				if (work != null) work.ends(player, stack, LONG - left);
			}
			return false;
		}
	}

	/** Stands on its wheels as soon as it is used. */
	static final class ScooterItem extends Item {
		ScooterItem(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (player.isPassenger()) return InteractionResult.PASS;
			if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
			ItemStack stack = p.getItemInHand(hand);
			Scooter scooter = Scooter.put(p.level(), p.position(), p.getYRot(), stack.copyWithCount(1));
			if (scooter == null) return InteractionResult.FAIL;
			stack.shrink(1);
			p.startRiding(scooter);
			return InteractionResult.SUCCESS_SERVER;
		}
	}

	/** Everything that goes on after a machine was used, whether its event is still running or not. */
	static final class Work {
		/** Fingers that cannot leave the button alone. */
		private static final class Streak {
			int count, since, until = -1000;
		}

		/** A break this long and nothing has happened. */
		private static final int PAUSE = 22, SHORT = 30, TOO_MUCH = 5;
		final Match match;
		final Extinguisher foam;
		final Jackhammer hammer;
		private final Map<UUID, Streak> streaks = new HashMap<>();

		Work(Match match) {
			this.match = match;
			foam = new Extinguisher(this);
			hammer = new Jackhammer(this);
		}

		int now() {
			return match.runningTicks();
		}

		void tick() {
			foam.tick();
			hammer.tick();
		}

		/** @return true if that was meant for one of these */
		boolean action(ServerPlayer player, String what, int value) {
			if (what.startsWith("car_")) {
				if (player.getVehicle() instanceof Corsa car && car.getControllingPassenger() == player) car.told(player, what.substring(4), value);
				return true;
			}
			// Drifts are counted by the event.
			if (what.startsWith("racer_") && !what.equals("racer_points")) {
				if (player.getVehicle() instanceof Racer racer && racer.getControllingPassenger() == player) racer.told(player, what.substring(6), value);
				return true;
			}
			if (!what.startsWith("scooter_")) return false;
			if (player.getVehicle() instanceof Scooter scooter && scooter.getControllingPassenger() == player) scooter.told(player, what.substring(8), value);
			return true;
		}

		void begins(ServerPlayer player) {
			Streak s = streaks.computeIfAbsent(player.getUUID(), id -> new Streak());
			if (now() - s.until > PAUSE) s.count = 0;
			s.since = now();
		}

		void ends(ServerPlayer player, ItemStack stack, int ticks) {
			Streak s = streaks.computeIfAbsent(player.getUUID(), id -> new Streak());
			s.count = ticks < SHORT ? s.count + 1 : 0;
			s.until = now();
			if (s.count < TOO_MUCH) return;
			s.count = 0;
			player.getCooldowns().addCooldown(stack, 70);
			if (stack.is(EXTINGUISHER)) foam.wild(player, stack);
			else hammer.jam(player);
		}

		/** Something short that everybody can see. */
		void show(String what, CompoundTag tag) {
			tag.putString("id", "hardware");
			tag.putString("what", what);
			match.effect("event", tag);
		}

		void tumble(ServerPlayer player, double force) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", player.getId());
			tag.putDouble("force", force);
			show("hardware_tumble", tag);
		}

		/** Off your feet and through the air. */
		void throwOff(ServerPlayer player, Vec3 motion, double damage) {
			player.stopRiding();
			player.stopUsingItem();
			Abilities.push(player, motion);
			((EventsMode) match.mode()).featherLanding(player, 60);
			player.hurtServer(player.level(), player.damageSources().flyIntoWall(), (float) Math.min(damage, Math.max(0, player.getHealth() + player.getAbsorptionAmount() - 1)));
			tumble(player, 1);
		}

		void say(ServerPlayer player, String key, Object... args) {
			player.sendOverlayMessage(Component.translatable("event.lockout.hardware." + key, args).withColor(0xFFC83D));
		}
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("e_scooter", "lockout:scooter", "good", 2, 90, 1.2, "", s -> s.players().stream().noneMatch(p -> p.isPassenger() || p.isInWater()), Scooter.Gift::new);
		g.add("fire_drill", "lockout:extinguisher", "mixed", 3, 60, 1.2, "card", s -> s.grounded() && !s.end(), FireDrill::new);
		g.add("jackhammer", "lockout:jackhammer", "good", 2, 8, 1.2, "", s -> true, Jackhammer.Gift::new);
		return g.list;
	}
}
