package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Hooks;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Firecrackers. The button lights them, letting go throws them, and whoever does not let go should have. */
public final class Boeller extends Item {
	public enum Kind {
		/** Ticks until it goes off, how far it reaches, damage in the middle, push, radius of the hole, damage in the hand, how fast it flies. */
		LIL_POP("lil_pop", 56, 3.5, 4, 0.9, 0, 3, 1.15),
		NOISE_COMPLAINT("noise_complaint", 64, 5.5, 11, 1, 1.7F, 6, 1.1),
		SCREAMER("screamer", 88, 7, 17, 1.2, 2.3F, 9, 1.15),
		NO_WARRANTY("no_warranty", 76, 9, 28, 2.6, 3.2F, 14, 0.95),
		UNINSTALLER("uninstaller", 96, 15, 50, 3, 6.6F, 19, 0.85);

		public final String id;
		public final int fuse;
		final double reach, damage, push, inHand, speed;
		final float hole;

		Kind(String id, int fuse, double reach, double damage, double push, float hole, double inHand, double speed) {
			this.id = id;
			this.fuse = fuse;
			this.reach = reach;
			this.damage = damage;
			this.push = push;
			this.hole = hole;
			this.inHand = inHand;
			this.speed = speed;
		}

		public int stars() {
			return ordinal() + 1;
		}
	}

	/** How often a fuse gets shorter until nothing is left of it. */
	public static final int STEPS = 7;
	private static final int FOREVER = 72000;
	/** With sauce on the fingers it burns faster. */
	private static final double GREASY = 1.7;
	public static final List<Boeller> ALL = java.util.Arrays.stream(Kind.values()).map(Boeller::register).toList();

	public final Kind kind;

	private Boeller(Kind kind, Properties properties) {
		super(properties);
		this.kind = kind;
	}

	private static Boeller register(Kind kind) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Lockout.id(kind.id));
		// Whoever has one of these in the hand should be able to run.
		Properties properties = new Properties().setId(key).stacksTo(16).component(DataComponents.USE_EFFECTS, new UseEffects(true, true, 0.9F));
		return Registry.register(BuiltInRegistries.ITEM, key, new Boeller(kind, properties));
	}

	public static void init() {
	}

	static ItemStack make(Kind kind, int count, String rare) {
		ItemStack stack = new ItemStack(ALL.get(kind.ordinal()), count);
		if (!rare.isEmpty()) {
			stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(rare), List.of()));
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("★".repeat(kind.stars()) + "☆".repeat(5 - kind.stars())).withStyle(s -> s.withColor(0xFFC83D).withItalic(false)),
				Component.translatable("item.lockout." + kind.id + ".about").withStyle(s -> s.withColor(0xB8AFA2).withItalic(false)))));
		return stack;
	}

	static String rare(ItemStack stack) {
		CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		return data == null || data.strings().isEmpty() ? "" : data.strings().getFirst();
	}

	@Override
	public Component getName(ItemStack stack) {
		String rare = rare(stack);
		MutableComponent name = Component.translatable("item.lockout." + kind.id);
		return rare.isEmpty() ? name : Component.translatable("lockout.boeller." + rare, name).withColor(rare.equals(Doener.GOLD) ? 0xFFC83D : 0xFF8AF0);
	}

	/** Ticks it has in the hand of this one. */
	public static int fuse(Kind kind, boolean greasy) {
		return greasy ? (int) (kind.fuse / GREASY) : kind.fuse;
	}

	private static EventsMode events(Entity user) {
		EventsMode[] found = {null};
		if (user instanceof ServerPlayer player) Hooks.run(player, m -> found[0] = m instanceof EventsMode e ? e : null);
		return found[0];
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		if (!level.isClientSide()) sound(player, "lockout:boeller.light", 0.9F, 1);
		return InteractionResult.CONSUME;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return FOREVER;
	}

	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
		if (!(level instanceof ServerLevel server)) return;
		EventsMode events = events(user);
		int t = FOREVER - left, fuse = fuse(kind, events != null && events.feast().stained(user));
		burn(user, kind, t, fuse);
		if (t < fuse) return;
		ItemStack one = stack.copyWithCount(1);
		user.stopUsingItem();
		stack.consume(1, user);
		// Nobody lights the next one right away with those fingers.
		if (user instanceof Player player) player.getCooldowns().addCooldown(one, 24);
		if (events != null) events.bangs().blow(server, user.getEyePosition().add(user.getLookAngle().scale(0.6)).add(0, -0.3, 0), one, (ServerPlayer) user, true, events.feast().stains(user));
	}

	/** The noise of a fuse, in the hand and on the floor. */
	static void burn(Entity at, Kind kind, int t, int fuse) {
		if (t % 7 == 0) sound(at, "lockout:boeller.fuse", 0.55F, 0.95F + 0.5F * t / fuse);
		if (kind != Kind.SCREAMER || t < 12 || t % 3 != 0) return;
		// Higher and louder until it cannot be missed.
		float k = Math.min(1, (t - 12F) / (fuse - 12));
		sound(at, "lockout:boeller.whistle", 0.25F + 2.2F * k * k, 0.7F + 1.1F * k);
	}

	@Override
	public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
		if (!(level instanceof ServerLevel server) || !(user instanceof ServerPlayer player)) return true;
		EventsMode events = events(user);
		int t = FOREVER - left, fuse = fuse(kind, events != null && events.feast().stained(user));
		Vec3 look = user.getLookAngle();
		boolean lays = user.isShiftKeyDown();
		Vec3 speed = lays ? look.multiply(0.18, 0, 0.18) : look.scale(kind.speed).add(0, 0.12, 0).add(user.getDeltaMovement().multiply(1, 0, 1));
		// Whoever has visited the dealer does not hit much.
		if (events != null && events.drugs().high(user)) {
			var random = level.getRandom();
			speed = speed.xRot((random.nextFloat() - 0.5F) * 0.9F).yRot((random.nextFloat() - 0.5F) * 1.3F);
		}
		Cracker.launch(server, player, stack.copyWithCount(1), user.getEyePosition().add(look.scale(0.4)).add(0, lays ? -0.7 : -0.15, 0), speed, t, fuse, events == null ? 0 : events.feast().stains(user));
		sound(user, "lockout:boeller.throw", 0.7F, lays ? 0.7F : 1);
		stack.consume(1, user);
		player.getCooldowns().addCooldown(new ItemStack(this), 4);
		return true;
	}

	static void sound(Entity at, String id, float volume, float pitch) {
		var sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(id));
		if (sound != null) at.level().playSound(null, at.getX(), at.getY() + at.getBbHeight() * 0.7, at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
