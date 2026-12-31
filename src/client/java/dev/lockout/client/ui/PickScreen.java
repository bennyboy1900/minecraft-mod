package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.core.Settings;
import dev.lockout.game.SettingText;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Settings with a lot of options that have a picture: all of them at once instead of one after the other. */
public final class PickScreen extends Table {
	private final Settings.Def def;
	private final Screen parent;

	public PickScreen(Settings.Def def, Screen parent) {
		super(SettingText.name(def), def.icon());
		this.def = def;
		this.parent = parent;
	}

	public static boolean picks(Settings.Def def) {
		return def.id().matches("bt_[rb]_(beast\\d|weapon)");
	}

	public static String icon(Settings.Def def, String option) {
		if (option.equals("none")) return "barrier";
		if (option.equals("standard")) return "chest";
		if (!def.id().contains("beast")) return option;
		return option.equals("giant") ? "zombie_head" : option + "_spawn_egg";
	}

	@Override
	protected void table() {
		String text = query.strip().toLowerCase(java.util.Locale.ROOT);
		List<String> all = def.options().stream().filter(o -> SettingText.value(def, o, "").getString().toLowerCase(java.util.Locale.ROOT).contains(text)).toList();
		search(LEFT, TOP, 130);
		d.fitted(SettingText.about(def), LEFT + 138, TOP + 5, 0.9F, W - 2 * LEFT - 138, GREY);
		int columns = 7;
		float y = TOP + 22, h = H - y - 10, wide = (W - 2 * LEFT - 14) / columns, high = 45;
		board(LEFT, y, W - 2 * LEFT, h);
		if (all.isEmpty()) d.centered(Component.translatable("lockout.codex.nothing"), W / 2, y + h / 2 - 4, 1, GREY);
		float from = view(LEFT + 4, y + 4, W - 2 * LEFT - 6, h - 8, (all.size() + columns - 1) / columns * high);
		boolean inside = over(LEFT + 4, y + 4, columns * wide, h - 8);
		for (int i = 0; i < all.size(); i++) {
			String option = all.get(i);
			float cx = LEFT + 4 + i % columns * wide, cy = y + 4 + i / columns * high - from;
			if (cy + high < y || cy > y + h) continue;
			boolean on = ClientMatch.planned.get(def.id()).equals(option);
			float o = !inside ? 0 : widget("pick_" + option, cx + 1, cy + 1, wide - 2, high - 2, b -> {
				UiSounds.click();
				ClientMatch.send("option", def.id(), def.options().indexOf(option));
				onClose();
			});
			hole(cx + 1, cy + 1, wide - 2, high - 2, o, on ? GREEN : 0);
			d.item(icon(def, option), cx + wide / 2, cy + 17, 18 + 4 * o);
			d.fittedCentered(SettingText.value(def, option, ""), cx + wide / 2, cy + high - 14, 0.85F, wide - 8, on ? GREEN : TEXT);
		}
		d.g.disableScissor();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void tick() {
		if (!ClientMatch.present) minecraft.gui.setScreen(null);
	}
}
