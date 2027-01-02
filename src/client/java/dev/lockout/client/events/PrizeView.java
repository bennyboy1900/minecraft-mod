package dev.lockout.client.events;

import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The reel of the event "Fully Enchanted" and the list of enchantments that grows below it. */
final class PrizeView {
	private static final int CELL = 34, PURPLE = 0xFFB98CFF;

	private static final List<ItemStack> REEL = new ArrayList<>();
	private static final List<Component> NAMES = new ArrayList<>();
	private static float began;
	private static int stop, step, passed;

	private PrizeView() {
	}

	static void clear() {
		REEL.clear();
		NAMES.clear();
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		if (!what.equals("full_enchant")) return false;
		clear();
		for (var e : tag.getListOrEmpty("reel")) {
			ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(e.asString().orElse("stick"))));
			REEL.add(stack);
		}
		int[] levels = tag.getIntArray("levels").orElse(new int[0]);
		for (var e : tag.getListOrEmpty("names")) {
			int level = NAMES.size() < levels.length ? levels[NAMES.size()] : 1;
			MutableComponent name = Component.translatable("enchantment.minecraft." + e.asString().orElse(""));
			if (level > 1) name.append(" ").append(Component.translatable("enchantment.level." + level));
			NAMES.add(name);
		}
		began = now;
		stop = Math.max(1, tag.getIntOr("stop", 60));
		step = Math.max(1, tag.getIntOr("step", 7));
		passed = 0;
		return true;
	}

	/** Which picture is in the middle. Ends exactly on the prize. */
	private static float turned(float age) {
		float left = 1 - Math.clamp(age / stop, 0F, 1F);
		return (REEL.size() - 3) * (1 - left * left * left);
	}

	static void tick(float now) {
		if (REEL.isEmpty()) return;
		if (EventView.get("full_enchant") == null) {
			clear();
			return;
		}
		int at = Math.round(turned(now - began));
		if (at != passed) UiSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.18F);
		passed = at;
	}

	static boolean draw(Draw d, EventView.Live l) {
		if (!l.id().equals("full_enchant")) return false;
		if (REEL.isEmpty()) return true;
		float age = EventView.now() - began, end = stop + step * (NAMES.size() + 1) + 34;
		float in = Math.min(Style.easeBack(age / 8F), Style.easeInOut((end - age) / 8F));
		if (in <= 0.02F) return true;
		d.at(d.width() / 2F, d.height() * 0.3F, in, () -> {
			if (age < stop + 4) reel(d, age);
			else prize(d, age - stop - 4);
		});
		return true;
	}

	private static void reel(Draw d, float age) {
		float w = CELL * 5, h = CELL + 4;
		d.rect(-w / 2 - 2, -h / 2 - 2, w + 4, h + 4, PURPLE);
		d.rect(-w / 2, -h / 2, w, h, 0xFF1B1226);
		float middle = turned(age);
		d.g.enableScissor((int) (-w / 2), (int) (-h / 2), (int) (w / 2), (int) (h / 2));
		for (int i = Math.max(0, Mth.floor(middle) - 3); i < Math.min(REEL.size(), Mth.floor(middle) + 5); i++) {
			float off = i - middle;
			d.item(REEL.get(i), off * CELL, 0, 27 - 5 * Math.min(1, Math.abs(off)));
		}
		d.g.disableScissor();
		d.rect(-w / 2, -h / 2, CELL, h, 0x80120A1C);
		d.rect(w / 2 - CELL, -h / 2, CELL, h, 0x80120A1C);
		d.frame(-CELL / 2F, -h / 2, CELL, h, Style.GOLD);
	}

	private static void prize(Draw d, float age) {
		int shown = Math.clamp((int) ((age + 4) / step), 0, NAMES.size());
		ItemStack stack = REEL.get(REEL.size() - 3);
		if (shown > 0) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		float beat = Math.max(0, 1 - (age + 4) % step / step);
		float pop = age < 6 ? 1 + 0.4F * (1 - age / 6F) : shown > 0 && shown <= NAMES.size() && age + 4 < step * (NAMES.size() + 1) ? 1 + 0.12F * beat : 1;
		d.plate(-25, -25, 50, 50, 1);
		d.frame(-25, -25, 50, 50, shown == NAMES.size() ? Style.GOLD : PURPLE);
		d.item(stack, 0, 0, 36 * pop);
		if (shown > 0) {
			float w = 0;
			for (Component name : NAMES) w = Math.max(w, d.font.width(name) * 0.95F);
			d.plate(-w / 2 - 7, 27, w + 14, shown * 11 + 6, 0.9F);
		}
		for (int i = 0; i < shown; i++) {
			float since = age + 4 - step * (i + 1);
			float size = 0.95F * Math.min(1, Style.easeBack((since + 1) / 5F));
			if (size > 0.05F) d.centeredShadowed(NAMES.get(i), 0, 31 + i * 11, size, Style.mix(0xFFFFFFFF, PURPLE, Math.clamp(since / 10F, 0F, 1F)));
		}
	}
}
