package dev.lockout.client.events;

import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Keys;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which key does what, for events that give more than one power. Sits where the abilities of the other modes sit. */
final class EventKeys {
	record Power(String id, String icon, KeyMapping key, String name) {
		Power(String id, String icon, KeyMapping key) {
			this(id, icon, key, id);
		}
	}

	private record Wait(float from, int ticks) {
	}

	private static final Map<String, Wait> WAITS = new HashMap<>();

	private EventKeys() {
	}

	static void clear() {
		WAITS.clear();
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		if (!what.equals("cooldown")) return false;
		WAITS.put(tag.getStringOr("power", ""), new Wait(now, Math.max(1, tag.getIntOr("ticks", 20))));
		return true;
	}

	/** @return how much of the wait for this power is left, from 1 to 0; below 0 for a moment after it is over, down to -1 */
	static float waiting(String id, float now) {
		Wait wait = WAITS.get(id);
		if (wait == null) return -1;
		float age = now - wait.from;
		return age < wait.ticks ? Math.clamp(1 - age / wait.ticks, 0, 1) : Math.max(-1, (wait.ticks - age) / 7);
	}

	private static List<Power> powers() {
		List<Power> list = new ArrayList<>();
		var options = Minecraft.getInstance().options;
		if ("enderman".equals(Morphs.kind(Minecraft.getInstance().player))) {
			list.add(new Power("teleport", "ender_pearl", Keys.SKILL));
			list.add(new Power("lift", "grass_block", options.keyShift));
		}
		if (EventView.active("ice_slide")) list.add(new Power("slide", "packed_ice", options.keyShift));
		for (EventView.Live l : EventView.live()) if (l.id().startsWith("gamble_") && EventView.active(l.id())) list.add(new Power("gamble", l.def().icon(), options.keyShift));
		Bending.powers(list);
		ScooterView.powers(list);
		SurfView.powers(list);
		CarView.powers(list);
		return list;
	}

	static void draw(Draw d) {
		if (CameraRig.onStage() || Minecraft.getInstance().player == null || !ClientMatch.state.isPlaying()) return;
		float y = d.height() - 26, now = EventView.now();
		float room = d.width() / 2F - 91 - 26 - 34; // up to the off hand, next to the hotbar
		List<Power> powers = powers();
		// More than one reaches up into the chat. On the other side is nothing.
		boolean right = powers.size() > 1;
		float x = right ? d.width() - 26 : 5;
		for (Power power : powers) {
			Component name = Component.translatable("lockout.events.power." + power.name);
			Wait wait = WAITS.get(power.id);
			float part = wait == null ? 0 : Math.clamp(1 - (now - wait.from) / wait.ticks, 0, 1);
			d.rect(x, y, 21, 21, Style.PANEL);
			d.frame(x, y, 21, 21, part > 0 ? Style.LINE : Style.GOLD);
			d.item(power.icon, x + 10.5F, y + 10.5F, 16);
			if (part > 0) d.rect(x + 1, y + 20 - 19 * part, 19, 19 * part, 0xB0101114);
			Component key = Component.translatable("lockout.hud.key", power.key.getTranslatedKeyMessage());
			float size = d.fit(name, 0.8F, room), from = right ? x - 4 - d.font.width(name) * size : 30, below = right ? x - 4 - d.font.width(key) * 0.7F : 30;
			d.shadowed(name, from, y + 2, size, part > 0 ? Style.MUTED : Style.WARM);
			d.shadowed(key, below, y + 12, 0.7F, Style.MUTED);
			y -= 24;
		}
		SurfView.draw(d);
		ScooterView.display(d, 5, right ? d.height() - 5 : y + 21);
		CarView.display(d, 5, right ? d.height() - 5 : y + 21);
	}
}
