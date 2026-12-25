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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What a vape tastes of. Every flavour has a colour of its own and four effects, one more with every puff in a row. Only the rainbow has a dozen. */
public enum Flavour {
	BLUEBERRY_ICE(0x2F6BFF, MobEffects.SPEED, MobEffects.NIGHT_VISION, MobEffects.HASTE, MobEffects.DOLPHINS_GRACE),
	STRAWBERRY_PEACH(0xFF7A6B, MobEffects.REGENERATION, MobEffects.ABSORPTION, MobEffects.SPEED, MobEffects.HEALTH_BOOST),
	WATERMELON_BUBBLEGUM(0xFF4FA3, MobEffects.JUMP_BOOST, MobEffects.SLOW_FALLING, MobEffects.SPEED, MobEffects.REGENERATION),
	DOUBLE_APPLE(0x3EDC74, MobEffects.ABSORPTION, MobEffects.REGENERATION, MobEffects.RESISTANCE, MobEffects.HEALTH_BOOST),
	MANGO_ICE(0xFFB02E, MobEffects.HASTE, MobEffects.SPEED, MobEffects.FIRE_RESISTANCE, MobEffects.REGENERATION),
	GRAPE_ICE(0xA45CFF, MobEffects.INVISIBILITY, MobEffects.SPEED, MobEffects.NIGHT_VISION, MobEffects.JUMP_BOOST),
	ARCTIC_MINT(0x27D9E5, MobEffects.FIRE_RESISTANCE, MobEffects.WATER_BREATHING, MobEffects.SPEED, MobEffects.RESISTANCE),
	CHERRY_COLA(0xB3122B, MobEffects.HASTE, MobEffects.JUMP_BOOST, MobEffects.SPEED, MobEffects.STRENGTH),
	COTTON_CANDY(0xFFB3E6, MobEffects.SLOW_FALLING, MobEffects.JUMP_BOOST, MobEffects.REGENERATION, MobEffects.LUCK),
	DRAGON_FRUIT(0xE0189A, MobEffects.STRENGTH, MobEffects.FIRE_RESISTANCE, MobEffects.SPEED, MobEffects.RESISTANCE),
	HAIRY_TOENAILS(0xC9B458, MobEffects.JUMP_BOOST, MobEffects.SPEED, MobEffects.STRENGTH, MobEffects.RESISTANCE),
	CREEPER_FART(0x4E8F2F, MobEffects.RESISTANCE, MobEffects.SPEED, MobEffects.STRENGTH, MobEffects.ABSORPTION),
	KEBAB(0xB5651D, MobEffects.SATURATION, MobEffects.STRENGTH, MobEffects.HEALTH_BOOST, MobEffects.REGENERATION),
	GRANDMAS_COUCH(0x8C6E8F, MobEffects.RESISTANCE, MobEffects.REGENERATION, MobEffects.ABSORPTION, MobEffects.SLOW_FALLING),
	WET_DOG(0x7A8794, MobEffects.WATER_BREATHING, MobEffects.DOLPHINS_GRACE, MobEffects.SPEED, MobEffects.STRENGTH),
	BATTERY_ACID(0xD7FF1E, MobEffects.HASTE, MobEffects.SPEED, MobEffects.NIGHT_VISION, MobEffects.STRENGTH),
	/** Everything at once, and nobody can overlook it. */
	RAINBOW(0xFFFFFF, MobEffects.SPEED, MobEffects.REGENERATION, MobEffects.STRENGTH, MobEffects.RESISTANCE, MobEffects.JUMP_BOOST, MobEffects.HASTE,
			MobEffects.ABSORPTION, MobEffects.FIRE_RESISTANCE, MobEffects.NIGHT_VISION, MobEffects.WATER_BREATHING, MobEffects.HEALTH_BOOST, MobEffects.LUCK);

	/** The fifth one in a row is too much. */
	public static final int KNOCKOUT = 5;

	public final String id = name().toLowerCase(Locale.ROOT);
	public final int colour;
	public final List<Holder<MobEffect>> effects;

	@SafeVarargs
	Flavour(int colour, Holder<MobEffect>... effects) {
		this.colour = colour;
		this.effects = List.of(effects);
	}

	public MutableComponent title() {
		if (this != RAINBOW) return Component.translatable("lockout.flavour." + id);
		MutableComponent all = Component.empty();
		String text = "Rainbow";
		for (int i = 0; i < text.length(); i++) all.append(Component.literal(text.substring(i, i + 1)).withColor(rainbow(i / (float) text.length())));
		return all;
	}

	/** Once around the circle from 0 to 1, bright and a little soft. */
	public static int rainbow(float at) {
		return java.awt.Color.HSBtoRGB(at, 0.72F, 1) & 0xFFFFFF;
	}

	/** How many effects are there after so many puffs. */
	private int many(int puff) {
		return Math.min(effects.size(), this != RAINBOW ? puff : puff == 0 ? 0 : 4 + 2 * puff);
	}

	/** Puts the taste into a vape. The colour comes along for the picture. */
	ItemStack fill(ItemStack vape) {
		vape.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(id), List.of(colour)));
		List<Component> lines = new ArrayList<>();
		for (int puff = 1; puff < KNOCKOUT; puff++) {
			MutableComponent what = Component.empty();
			for (int i = many(puff - 1); i < many(puff); i++) {
				// The first puff of the rainbow brings too many for one line.
				if (this == RAINBOW && puff == 1) {
					what = Component.translatable("lockout.flavour.many", many(1));
					break;
				}
				if (i > many(puff - 1)) what.append(", ");
				what.append(effects.get(i).value().getDisplayName());
			}
			lines.add(line(puff, what, ChatFormatting.GRAY));
		}
		lines.add(line(KNOCKOUT, Component.translatable("lockout.flavour.knockout"), ChatFormatting.RED));
		vape.set(DataComponents.LORE, new ItemLore(lines));
		return vape;
	}

	private static Component line(int puff, Component what, ChatFormatting colour) {
		return Component.translatable("lockout.flavour.line", puff, what).withStyle(s -> s.withItalic(false).withColor(colour));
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

	/** Every puff adds an effect, makes all of them last longer and the ones from two puffs ago stronger. */
	void work(ServerPlayer player, int puff) {
		int many = many(puff);
		for (int i = 0; i < many; i++) {
			player.addEffect(new MobEffectInstance(effects.get(i), 300 + 100 * puff, (this == RAINBOW ? puff >= 3 && i < 6 : many - i >= 3) ? 1 : 0, false, false, true));
		}
	}
}
