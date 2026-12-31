package dev.lockout.client.ui;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.core.Settings;
import dev.lockout.game.SettingText;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Settings with a lot of options that have a picture: all of them at once instead of one after the other. */
public final class PickScreen extends BaseScreen {
	private static final float WIDE = 66, HIGH = 40;
	private final Settings.Def def;
	private final Screen parent;
	private float scroll;

	public PickScreen(Settings.Def def, Screen parent) {
		super(SettingText.name(def));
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
	protected void draw() {
		List<String> all = def.options();
		int columns = Math.clamp((int) ((width - 40) / WIDE), 3, 9), rows = (all.size() + columns - 1) / columns;
		float view = Math.min(rows * HIGH, height - 66), x = width / 2F - columns * WIDE / 2, y = Math.max(34, (height - view) / 2);
		scroll = Math.clamp(scroll, 0, Math.max(0, rows * HIGH - view));
		d.rect(x - 5, y - 27, columns * WIDE + 10, view + 32, Style.INK);
		d.centered(title, width / 2F, y - 20, 1.3F, Style.GOLD);
		d.g.enableScissor((int) x, (int) y, (int) (x + columns * WIDE), (int) (y + view));
		for (int i = 0; i < all.size(); i++) {
			String option = all.get(i);
			float cx = x + i % columns * WIDE, cy = y + i / columns * HIGH - scroll;
			if (cy + HIGH <= y || cy >= y + view) continue;
			boolean on = ClientMatch.planned.get(def.id()).equals(option), inside = d.g.mouseY() >= y && d.g.mouseY() < y + view;
			float o = !inside ? 0 : widget("pick_" + option, cx + 1, cy + 1, WIDE - 2, HIGH - 2, b -> {
				UiSounds.click();
				ClientMatch.send("option", def.id(), def.options().indexOf(option));
				onClose();
			});
			d.rect(cx + 1, cy + 1, WIDE - 2, HIGH - 2, on ? 0xFF3B3219 : Style.mix(Style.CARD, Style.CARD_HOVER, o));
			d.frame(cx + 1, cy + 1, WIDE - 2, HIGH - 2, on ? Style.GOLD : Style.mix(Style.LINE, Style.WARM, o));
			d.item(icon(def, option), cx + WIDE / 2, cy + 15, 16 + 3 * o);
			d.fittedCentered(SettingText.value(def, option, ""), cx + WIDE / 2, cy + HIGH - 13, 0.8F, WIDE - 8, on ? Style.GOLD : Style.WARM);
		}
		d.g.disableScissor();
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * HIGH;
		return true;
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
