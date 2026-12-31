package dev.lockout.events;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/** What can be in a döner. The order of the names is the one the item model counts in, see tools/make_doener.py. */
public final class Doener {
	public static final List<String> MEATS = List.of("beef", "chicken", "falafel");
	public static final List<String> EXTRAS = List.of("salad", "tomato", "onion", "cucumber", "cabbage", "feta", "herb", "garlic", "hot");
	/** The first of the sauces. */
	public static final int SAUCES = 6;
	/** So many go in, one has to choose. Hot does not count, it always goes in. */
	public static final int ROOM = 3;
	public static final int HERB = 1 << 6, GARLIC = 1 << 7, HOT = 1 << 8;
	public static final String GOLD = "gold", RAINBOW = "rainbow";
	/** When somebody bites, in ticks since the first one. The last bite is the end. */
	public static final int[] BITES = {13, 26, 39, 52, 65};
	/** Seconds for all ingredients together, and the most for one of them. */
	private static final int TIME = 480, MOST = 120;

	private Doener() {
	}

	/** How many of the places are taken. */
	public static int count(int extras) {
		return Integer.bitCount(extras & ~HOT & (1 << EXTRAS.size()) - 1);
	}

	/** Leaves out whatever is too much. */
	static int fit(int extras) {
		int bits = extras & (1 << EXTRAS.size()) - 1;
		while (count(bits) > ROOM) bits &= ~Integer.highestOneBit(bits & ~HOT);
		return bits | HOT;
	}

	/** @param extras one bit for each of {@link #EXTRAS} */
	public static ItemStack make(int meat, int extras, String rare) {
		ItemStack stack = new ItemStack(Stuff.DOENER);
		List<Boolean> flags = new ArrayList<>();
		for (int i = 0; i < EXTRAS.size(); i++) flags.add((extras & 1 << i) != 0);
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), flags, List.of(rare.isEmpty() ? "normal" : rare, MEATS.get(Math.floorMod(meat, MEATS.size()))), List.of()));
		stack.set(DataComponents.LORE, new ItemLore(List.of(line(names(stack)).withStyle(s -> s.withColor(0xB8AFA2).withItalic(false)))));
		if (!rare.isEmpty()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	/** Every tenth is golden, and one in twenty has all colours. */
	static String luck(RandomSource random) {
		int n = random.nextInt(100);
		return n < 5 ? RAINBOW : n < 15 ? GOLD : "";
	}

	private static MutableComponent line(List<Component> parts) {
		MutableComponent text = Component.empty();
		for (int i = 0; i < parts.size(); i++) text.append(i == 0 ? "" : ", ").append(parts.get(i));
		return text;
	}

	private static List<Component> names(ItemStack stack) {
		List<Component> list = new ArrayList<>();
		list.add(name(MEATS.get(meat(stack))));
		for (int i = 0; i < EXTRAS.size(); i++) if ((extras(stack) & 1 << i) != 0) list.add(name(EXTRAS.get(i)));
		return list;
	}

	public static Component name(String part) {
		return Component.translatable("lockout.doener." + part);
	}

	public static int meat(ItemStack stack) {
		CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		return data == null || data.strings().size() < 2 ? 0 : Math.max(0, MEATS.indexOf(data.strings().get(1)));
	}

	public static int extras(ItemStack stack) {
		CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		int bits = 0;
		if (data != null) for (int i = 0; i < Math.min(EXTRAS.size(), data.flags().size()); i++) if (data.flags().get(i)) bits |= 1 << i;
		return bits;
	}

	/** Empty for an ordinary one. */
	public static String rare(ItemStack stack) {
		CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		String rare = data == null || data.strings().isEmpty() ? "" : data.strings().getFirst();
		return rare.equals(GOLD) || rare.equals(RAINBOW) ? rare : "";
	}

	static Component title(ItemStack stack) {
		String rare = rare(stack);
		return Component.translatable("item.lockout.doener" + (rare.isEmpty() ? "" : "." + rare)).withStyle(rare.isEmpty() ? ChatFormatting.WHITE : rare.equals(GOLD) ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE);
	}

	/** Nobody gets everything for as long as only one thing: how many seconds each ingredient works. */
	public static int seconds(int extras) {
		return Math.min(MOST, TIME / (1 + Integer.bitCount(extras)));
	}

	/** Null for the garlic, which is no potion but simply garlic. */
	static Holder<MobEffect> effect(String part) {
		return switch (part) {
			case "beef" -> MobEffects.STRENGTH;
			case "chicken" -> MobEffects.SPEED;
			case "falafel" -> MobEffects.SATURATION;
			case "salad" -> MobEffects.JUMP_BOOST;
			case "tomato" -> MobEffects.ABSORPTION;
			case "onion" -> MobEffects.NIGHT_VISION;
			case "cucumber" -> MobEffects.WATER_BREATHING;
			case "cabbage" -> MobEffects.HASTE;
			case "feta" -> MobEffects.RESISTANCE;
			case "herb" -> MobEffects.REGENERATION;
			case "hot" -> MobEffects.FIRE_RESISTANCE;
			default -> null;
		};
	}
}
