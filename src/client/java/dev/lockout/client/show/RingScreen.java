package dev.lockout.client.show;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** A wheel around the middle of the screen: point somewhere, click, done. */
public final class RingScreen extends BaseScreen {
	private final int slot;
	private final List<String> options;
	private int aimed = -1;

	RingScreen(int slot) {
		super(ShowView.t("tool." + ShowView.TOOLS.get(slot).id()));
		this.slot = slot;
		options = ShowView.TOOLS.get(slot).options();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		// The fight goes on behind it.
		graphics.fill(0, 0, width, height, Style.alpha(0x780B0C0F, Style.easeOut(age * 6)));
	}

	@Override
	protected void draw() {
		int n = options.size();
		String kind = ShowView.TOOLS.get(slot).id();
		float cx = width / 2F, cy = height / 2F, in = Style.easeBack(Math.min(1, age / 0.18F));
		float size = n > 8 ? 34 : 42, radius = Math.min(Math.max(62, n * (size + 3) / 6.2832F), height / 2F - size / 2 - 8) * (0.6F + 0.4F * in);
		float mx = d.g.mouseX() - cx, my = d.g.mouseY() - cy;
		int before = aimed;
		aimed = Math.hypot(mx, my) < 18 ? -1 : Math.floorMod(Math.round((float) ((Math.atan2(my, mx) + Math.PI / 2) / (2 * Math.PI) * n)), n);
		if (aimed >= 0) widget("ring" + aimed, 0, 0, width, height, b -> choose(aimed));
		else if (before >= 0) aimed = -1;
		for (int i = 0; i < n; i++) {
			double a = i * 2 * Math.PI / n - Math.PI / 2;
			boolean on = i == aimed, now = options.get(i).equals(kind.equals("time") ? Integer.toString(ShowView.data().getIntOr("pace", 3)) : ShowView.chosen[slot]);
			float s = size + (on ? 6 : 0), x = cx + (float) Math.cos(a) * radius * wide() - s / 2, y = cy + (float) Math.sin(a) * radius - s / 2;
			int color = kind.equals("event") ? ShowView.color(options.get(i)) : Style.GOLD;
			d.rect(x, y, s, s, on ? Style.mix(Style.CARD_HOVER, color, 0.3F) : Style.PANEL);
			d.frame(x, y, s, s, on ? color : now ? Style.GOOD : Style.LINE);
			d.item(icon(kind, options.get(i)), x + s / 2, y + s / 2 - 3, on ? 20 : 16);
			d.fittedCentered(ShowView.label(slot, options.get(i)), x + s / 2, y + s - 8.5F, 0.6F, s - 3, on ? 0xFFFFFFFF : Style.WARM);
		}
		if (aimed < 0) {
			d.fittedCentered(title, cx, cy - 5, 1, 90, Style.GOLD);
			return;
		}
		String id = options.get(aimed);
		d.fittedCentered(ShowView.label(slot, id), cx, cy - 16, 1.2F, radius * 1.35F, kind.equals("event") ? ShowView.color(id) : Style.GOLD);
		Component more = kind.equals("event") ? ShowView.t("event." + id + ".desc") : kind.equals("wrath") || kind.equals("spell") ? ShowView.t("tool." + id + ".desc") : Component.empty();
		d.wrapped(more, cx, cy - 1, 0.75F, radius * 1.3F, Style.WARM, true);
	}

	/** On wide screens the wheel is an egg, so that the names in the middle have room. */
	private float wide() {
		return Math.min(1.35F, (width - 60F) / height);
	}

	private static String icon(String kind, String id) {
		return switch (kind) {
			case "event" -> ShowView.eventIcon(id);
			case "mob" -> id + "_spawn_egg";
			case "spell" -> id.equals("bless") ? "golden_apple" : "fermented_spider_eye";
			case "time" -> switch (id) {
				case "0" -> "barrier";
				case "1", "2" -> "turtle_scute";
				case "3" -> "clock";
				default -> "sugar";
			};
			default -> switch (id) {
				case "tnt" -> "tnt";
				case "anvil" -> "anvil";
				case "meteor" -> "fire_charge";
				default -> "lightning_rod";
			};
		};
	}

	private void choose(int i) {
		if (i < 0 || i >= options.size()) return;
		String id = options.get(i), kind = ShowView.TOOLS.get(slot).id();
		if (kind.equals("event")) ClientMatch.send("show_tool", "event:" + id, 0);
		else if (kind.equals("time")) ClientMatch.send("show_time", "", Integer.parseInt(id));
		else ShowView.chosen[slot] = id;
		UiSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.3F, 0.4F);
		onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ShowView.watching()) onClose();
	}
}
