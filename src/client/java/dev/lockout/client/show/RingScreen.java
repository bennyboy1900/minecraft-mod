package dev.lockout.client.show;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Table;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** A wheel around the middle of the screen: point somewhere, click, done. */
public final class RingScreen extends BaseScreen {
	/** What a wheel is made of. The color is 0 for things that have none of their own, the text in the middle may be empty. */
	record Wheel(Component title, List<String> options, String now, Function<String, Component> label, Function<String, Component> text, Function<String, String> icon, ToIntFunction<String> color, Consumer<String> choose) {
	}

	private final Wheel wheel;
	private final List<String> options;
	private int aimed = -1;

	RingScreen(int slot) {
		this(tool(slot));
	}

	RingScreen(Wheel wheel) {
		super(wheel.title);
		this.wheel = wheel;
		options = wheel.options;
	}

	private static Wheel tool(int slot) {
		String kind = ShowView.TOOLS.get(slot).id();
		return new Wheel(ShowView.t("tool." + kind), ShowView.TOOLS.get(slot).options(), kind.equals("time") ? Integer.toString(ShowView.data().getIntOr("pace", 3)) : ShowView.chosen[slot], id -> ShowView.label(slot, id),
				id -> kind.equals("event") ? ShowView.t("event." + id + ".desc") : kind.equals("wrath") || kind.equals("spell") ? ShowView.t("tool." + id + ".desc") : Component.empty(), id -> icon(kind, id), id -> kind.equals("event") ? ShowView.color(id) : 0, id -> {
			if (kind.equals("event")) ClientMatch.send("show_tool", "event:" + id, 0);
			else if (kind.equals("time")) ClientMatch.send("show_time", "", Integer.parseInt(id));
			else ShowView.chosen[slot] = id;
		});
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		// The fight goes on behind it.
		graphics.fill(0, 0, width, height, Style.alpha(0x9006101A, Style.easeOut(age * 6)));
	}

	@Override
	protected void draw() {
		int n = options.size();
		float cx = width / 2F, cy = height / 2F, in = Style.easeBack(Math.min(1, age / 0.18F));
		float size = n > 8 ? 34 : 42, radius = Math.min(Math.max(62, n * (size + 3) / 6.2832F), height / 2F - size / 2 - 8) * (0.6F + 0.4F * in);
		float mx = d.g.mouseX() - cx, my = d.g.mouseY() - cy;
		int before = aimed;
		aimed = Math.hypot(mx, my) < 18 ? -1 : Math.floorMod(Math.round((float) ((Math.atan2(my, mx) + Math.PI / 2) / (2 * Math.PI) * n)), n);
		if (aimed >= 0) widget("ring" + aimed, 0, 0, width, height, b -> choose(aimed));
		else if (before >= 0) aimed = -1;
		for (int i = 0; i < n; i++) {
			double a = i * 2 * Math.PI / n - Math.PI / 2;
			boolean on = i == aimed, now = options.get(i).equals(wheel.now);
			float s = size + (on ? 6 : 0), x = cx + (float) Math.cos(a) * radius * wide() - s / 2, y = cy + (float) Math.sin(a) * radius - s / 2;
			int color = color(options.get(i));
			if (on) d.round(x - 2, y - 2, s + 4, s + 4, 4, Style.alpha(color, 0.35F));
			d.round(x, y, s, s, 3, on ? Style.mix(Table.HOT, color, 0.22F) : Table.BOARD);
			d.rect(x + 3, y + s - 2, s - 6, 2, on ? color : now ? Table.GREEN : Table.EDGE);
			d.item(wheel.icon.apply(options.get(i)), x + s / 2, y + s / 2 - 3, on ? 20 : 16);
			d.fittedCentered(wheel.label.apply(options.get(i)), x + s / 2, y + s - 9.5F, 0.65F, s - 3, on ? 0xFFFFFFFF : Table.GREY);
		}
		if (n > 4) d.round(cx - radius * 0.72F, cy - 24, radius * 1.44F, 48, 4, 0xB00C1720);
		if (aimed < 0) {
			d.fittedCentered(title, cx, cy - 5, 1, 90, Table.GOLD);
			return;
		}
		String id = options.get(aimed);
		d.fittedCentered(wheel.label.apply(id), cx, cy - 16, 1.2F, radius * 1.35F, color(id));
		d.wrapped(wheel.text.apply(id), cx, cy - 1, 0.75F, radius * 1.3F, Table.TEXT, true);
	}

	private int color(String id) {
		int own = wheel.color.applyAsInt(id);
		return own == 0 ? Table.GOLD : own;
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
		wheel.choose.accept(options.get(i));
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
