package dev.lockout.events;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.Locale;

/** What a vape tastes of. Every flavour does one thing that fits its name, with every single puff, and it is always something good. The rainbow does nearly everything at once. */
public enum Flavour {
	/** Freezes the monsters around, and one slides on the ice. */
	BLUEBERRY_ICE(0x2F6BFF, 1, MobEffects.SPEED),
	/** Sweet and healthy. */
	STRAWBERRY_PEACH(0xFF7A6B, 1, MobEffects.REGENERATION),
	/** Bounces like bubblegum. */
	WATERMELON_BUBBLEGUM(0xFF4FA3, 3, MobEffects.JUMP_BOOST),
	/** Two apples, golden ones. */
	DOUBLE_APPLE(0x3EDC74, 1, MobEffects.ABSORPTION),
	MANGO_ICE(0xFFB02E, 2, MobEffects.SPEED),
	/** Gone in a purple cloud. */
	GRAPE_ICE(0xA45CFF, 0, MobEffects.INVISIBILITY),
	/** So cold that no fire burns. */
	ARCTIC_MINT(0x27D9E5, 0, MobEffects.FIRE_RESISTANCE),
	/** A sugar rush. */
	CHERRY_COLA(0xB3122B, 2, MobEffects.HASTE),
	/** Light as a cloud, and the first bit goes up. */
	COTTON_CANDY(0xFFB3E6, 0, MobEffects.SLOW_FALLING),
	/** Breathes fire. */
	DRAGON_FRUIT(0xE0189A, 0, MobEffects.STRENGTH, MobEffects.FIRE_RESISTANCE),
	/** Everybody else runs away. */
	HAIRY_TOENAILS(0xC9B458, 0, MobEffects.STRENGTH),
	/** Goes off, but only for the others. */
	CREEPER_FART(0x4E8F2F, 1, MobEffects.RESISTANCE),
	/** Fills the stomach. */
	KEBAB(0xB5651D, 0, MobEffects.SATURATION),
	/** Nothing in the world is safer. */
	GRANDMAS_COUCH(0x8C6E8F, 2, MobEffects.RESISTANCE),
	/** Brings the dog along. */
	WET_DOG(0x7A8794, 0, MobEffects.WATER_BREATHING),
	/** Every monster close by gets an electric shock. */
	BATTERY_ACID(0xD7FF1E, 1, MobEffects.HASTE),
	/** Everything at once, and nobody can overlook it. */
	RAINBOW(0xFFFFFF, 1, MobEffects.SPEED, MobEffects.REGENERATION, MobEffects.STRENGTH, MobEffects.RESISTANCE, MobEffects.JUMP_BOOST, MobEffects.HASTE,
			MobEffects.ABSORPTION, MobEffects.FIRE_RESISTANCE);

	/** The fifth one in a row is too much. */
	public static final int KNOCKOUT = 5;

	public final String id = name().toLowerCase(Locale.ROOT);
	public final int colour;
	/** How strong its effects are, 0 is the ordinary strength. */
	public final int power;
	public final List<Holder<MobEffect>> effects;

	@SafeVarargs
	Flavour(int colour, int power, Holder<MobEffect>... effects) {
		this.colour = colour;
		this.power = power;
		this.effects = List.of(effects);
	}

	public MutableComponent title() {
		if (this != RAINBOW) return Component.translatable("lockout.flavour." + id);
		MutableComponent all = Component.empty();
		String text = "Rainbow";
		for (int i = 0; i < text.length(); i++) all.append(Component.literal(text.substring(i, i + 1)).withColor(rainbow(i / (float) text.length())));
		return all;
	}

	/** What every puff does, in a few words. */
	public MutableComponent does() {
		return Component.translatable("lockout.flavour." + id + ".does");
	}

	/** Once around the circle from 0 to 1, bright and a little soft. */
	public static int rainbow(float at) {
		return java.awt.Color.HSBtoRGB(at, 0.72F, 1) & 0xFFFFFF;
	}

	/** Puts the taste into a vape. The colour comes along for the picture. */
	ItemStack fill(ItemStack vape) {
		vape.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(id), List.of(colour)));
		vape.set(DataComponents.LORE, new ItemLore(List.of(line("every", does(), ChatFormatting.GREEN), line("row", KNOCKOUT, ChatFormatting.RED))));
		return vape;
	}

	private static Component line(String key, Object what, ChatFormatting colour) {
		return Component.translatable("lockout.flavour." + key, what).withStyle(s -> s.withItalic(false).withColor(colour));
	}

	/** Null if nobody has filled it. */
	public static Flavour in(ItemStack vape) {
		CustomModelData data = vape.get(DataComponents.CUSTOM_MODEL_DATA);
		if (data == null) return null;
		for (Flavour f : values()) if (data.strings().contains(f.id)) return f;
		// Vapes from before there were flavours only know their colour.
		for (Flavour f : values()) if (data.colors().contains(f.colour)) return f;
		return null;
	}

	public static Flavour of(ItemStack vape) {
		Flavour f = in(vape);
		return f == null ? BLUEBERRY_ICE : f;
	}

	/** Always the same good thing. More puffs in a row make it last longer. */
	void work(ServerPlayer player, int puff) {
		for (Holder<MobEffect> effect : effects) player.addEffect(new MobEffectInstance(effect, effect == MobEffects.SATURATION ? 20 : 300 + 100 * puff, power, false, false, true));
	}
}
