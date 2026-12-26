package dev.lockout.client.events;

import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Panel;
import dev.lockout.game.Marks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Small signs for the events that change one rule: who holds the slot, which recipe makes what, and what is on 255. */
final class TwistHud {
	private record Swap(String from, String to, float since) {
	}

	private static final List<Swap> SWAPS = new ArrayList<>();
	private static int[] holders = {};

	private TwistHud() {
	}

	static void clear() {
		SWAPS.clear();
		holders = new int[0];
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		switch (what) {
			case "bar_held" -> holders = tag.getIntArray("holders").orElse(new int[0]);
			case "recipe_found" -> SWAPS.addFirst(new Swap(tag.getStringOr("from", ""), tag.getStringOr("to", ""), now));
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick() {
		if (EventView.get("mixed_recipes") == null) SWAPS.clear();
		if (EventView.get("one_hotbar") == null) holders = new int[0];
	}

	/** @return true if the event has its sign here */
	static boolean draw(Draw d, EventView.Live l) {
		if (CameraRig.onStage()) return false;
		switch (l.id()) {
			case "percent" -> PercentView.draw(d, l);
			case "one_hotbar" -> bar(d);
			case "mixed_recipes" -> recipes(d);
			case "one_enchant" -> enchantment(d, l);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** The face of whoever has the thing lies in the empty slot. */
	private static void bar(Draw d) {
		var client = Minecraft.getInstance();
		for (int i = 0; i < holders.length && i < 9; i++) {
			if (holders[i] < 0 || holders[i] == client.player.getId()) continue;
			float x = d.width() / 2F - 88 + i * 20, y = d.height() - 19;
			d.rect(x, y, 16, 16, 0xC0101217);
			if (client.level.getEntity(holders[i]) instanceof AbstractClientPlayer p) PlayerFaceExtractor.extractRenderState(d.g, p.getSkin(), Math.round(x) + 2, Math.round(y) + 2, 12);
			else d.item("player_head", x + 8, y + 8, 12);
			d.frame(x, y, 16, 16, 0xFF48E0C8);
		}
	}

	/** Only what somebody has found out alone. The others have to be asked. */
	private static void recipes(Draw d) {
		if (SWAPS.isEmpty()) return;
		int n = Math.min(6, SWAPS.size());
		float w = 122, x = d.width() - w - 5, y = d.height() * 0.3F;
		d.rect(x, y, w, 14 + n * 18, Style.PANEL);
		d.rect(x, y, w, 1, 0xFFB8C0D0);
		d.fitted(Component.translatable("event.lockout.mixed_recipes.found", SWAPS.size()), x + 5, y + 4, 0.8F, w - 10, Style.MUTED);
		for (int i = 0; i < n; i++) {
			Swap s = SWAPS.get(i);
			float row = y + 13 + i * 18, fresh = 1 - Math.clamp((EventView.now() - s.since) / 24, 0, 1);
			if (fresh > 0) d.rect(x, row, w, 17, Style.alpha(Style.GOLD, fresh * 0.35F));
			d.item(plain(s.from), x + 13, row + 8.5F, 14);
			for (int k = 0; k < 3; k++) d.rect(x + 27 + k, row + 6 + k, 1, 5 - 2 * k, Style.GOLD);
			d.item(plain(s.to), x + 41, row + 8.5F, 15);
			d.fitted(Panel.stack(plain(s.to)).getHoverName(), x + 52, row + 5, 0.8F, w - 56, Style.WARM);
		}
	}

	private static String plain(String id) {
		return id.replace("minecraft:", "");
	}

	private static void enchantment(Draw d, EventView.Live l) {
		// What is really in the pockets counts. Things change hands.
		ItemStack found = ItemStack.EMPTY;
		var inventory = Minecraft.getInstance().player.getInventory();
		for (int i = 0; i < inventory.getContainerSize() && found.isEmpty(); i++) if (inventory.getItem(i).has(Marks.SURGED)) found = inventory.getItem(i);
		if (found.isEmpty()) return;
		var key = ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(found.get(Marks.SURGED).split("=")[0]));
		var enchantment = Minecraft.getInstance().level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
		if (enchantment.isEmpty()) return;
		ItemStack stack = found.copy();
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		Component name = enchantment.get().value().description().copy().append(" 255");
		float age = EventView.now() - l.begin(), in = EventView.calm() ? 1 : Style.easeBack(Math.clamp(age / 9, 0, 1)), w = Math.max(d.font.width(name) * 1.3F, d.font.width(stack.getHoverName()) * 0.8F) + 40;
		// Large at first, then out of the way.
		float small = Style.easeInOut((age - 60) / 12);
		d.at(d.width() / 2F, Mth.lerp(small, d.height() * 0.46F, 24), Math.max(0.01F, in * Mth.lerp(small, 1.5F, 0.85F)), () -> {
			d.rect(-w / 2, -13, w, 26, 0xE0181024);
			d.frame(-w / 2, -13, w, 26, Style.mix(0xFF8A4DFF, 0xFFE0B8FF, 0.5F + 0.5F * Mth.sin(EventView.now() * 0.15F)));
			d.item(stack, -w / 2 + 16, 0, 20);
			d.text(name, -w / 2 + 32, -9, 1.3F, 0xFFE0B8FF);
			d.text(stack.getHoverName(), -w / 2 + 32, 4, 0.8F, Style.MUTED);
		});
	}
}
