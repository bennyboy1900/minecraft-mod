package dev.lockout.client.ui;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.ui.gamble.Exhibit;
import dev.lockout.events.Doener;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** The menu of the döner stand: everything that can go in, a look at how it turns out, and at the end the one question. */
public final class DoenerScreen extends BaseScreen {
	private static final float W = 392, H = 250;
	private static final int PAPER = 0xFFF6F1E4, EDGE = 0xFFC62A2C, INK = 0xFF2C2320, SOFT = 0xFF8A7B6C, LINE = 0xFFE0D6C2, GREEN = 0xFF3F9A45;
	/** Each with the colour it has in the bread. */
	private static final int[] MEATS = {0xFF7D4A26, 0xFFC99A5E, 0xFF8A6A2E}, EXTRAS = {0xFF5F9E36, 0xFFD5342A, 0xFFD9B4DC, 0xFF9CCB6A, 0xFF7A3A80, 0xFFEDE8D8, 0xFFC9D98E, 0xFFF3E9C4, 0xFFDB3E1C};
	/** What one liked last time. */
	private static int meat, extras = 0b110000011;

	private final ItemStack price;
	/** Runs away from the mouse when the question is asked. */
	private boolean asked;
	private float askedAt, noX, noY, fullAt = -10;
	private int fled;
	private float scale = 1, left, top;

	private DoenerScreen(ItemStack price) {
		super(Component.translatable("event.lockout.doener_stand"));
		this.price = price;
	}

	public static void open(CompoundTag tag) {
		String item = tag.getStringOr("item", "");
		ItemStack price = item.isEmpty() ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item)), tag.getIntOr("count", 1));
		Minecraft.getInstance().gui.setScreen(new DoenerScreen(price));
		UiSounds.play(Sounds.CHANGE, 0.9F, 0.8F);
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("lockout.doener." + key, args);
	}

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isAlive() || !EventView.active("doener_stand")) onClose();
	}

	@Override
	public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0x90100A08, Style.easeOut(age * 5)));
	}

	@Override
	protected float widget(String id, float x, float y, float w, float h, Panel.Click action, Component... lines) {
		return super.widget(id, left + x * scale, top + y * scale, w * scale, h * scale, action, lines);
	}

	@Override
	protected void draw() {
		scale = Math.min(Math.min(width / (W + 12), height / (H + 10)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		float in = EventView.calm() ? 1 : Style.easeBack(age / 0.28F);
		d.at(width / 2F, height / 2F, Math.max(0.05F, in), () -> d.at(-W * scale / 2, -H * scale / 2, scale, this::content));
	}

	private void content() {
		d.rect(-3, -3, W + 6, H + 6, 0xFF3A1212);
		d.rect(0, 0, W, H, PAPER);
		// An awning over the whole width.
		for (int i = 0; i < 14; i++) d.rect(i * W / 14, 0, W / 14, 15, i % 2 == 0 ? EDGE : 0xFFFFFFFF);
		for (int i = 0; i < 14; i++) d.rect(i * W / 14 + 2, 15, W / 14 - 4, 3, i % 2 == 0 ? EDGE : 0xFFFFFFFF);
		d.centered(text("title"), 72, 26, 1.5F, EDGE);
		d.fittedCentered(text("motto"), 72, 41, 0.8F, 132, SOFT);
		// The thing itself.
		float turn = age * 38;
		d.rect(10, 54, 124, 124, 0xFFEADFC8);
		d.rect(10, 176, 124, 2, LINE);
		Exhibit.item(d.g, Doener.make(meat, extras, ""), 72, 116, 122, 180 + 32 * Mth.sin(turn * 0.026F), 0);
		int seconds = Doener.seconds(extras);
		d.fittedCentered(text("lasts", seconds), 72, 184, 0.85F, 126, INK);
		d.fittedCentered(text("heals"), 72, 195, 0.75F, 126, GREEN);
		float x = 144, y = 24, w = 240;
		y = head(text("meat"), x, y, w);
		for (int i = 0; i < 3; i++) {
			int n = i;
			row(Doener.MEATS.get(i), MEATS[i], x + i * (w / 3), y, w / 3 - 4, meat == i, true, () -> meat = n, false);
		}
		y = head(text("extras"), x, y + 29, w, Doener.count(extras) + "/" + Doener.ROOM);
		for (int i = 0; i < 6; i++) toggle(i, x + i % 3 * (w / 3), y + i / 3 * 29, w / 3 - 4);
		y = head(text("sauces"), x, y + 58, w);
		for (int i = 0; i < 3; i++) toggle(Doener.SAUCES + i, x + i * (w / 3), y, w / 3 - 4);
		// Till
		boolean free = price.isEmpty(), enough = free || minecraft.player.getInventory().countItem(price.getItem()) >= price.getCount();
		d.rect(10, 212, W - 20, 1, LINE);
		if (free) d.text(text("free"), 14, 224, 1.1F, GREEN);
		else {
			d.text(text("price"), 14, 224, 1, INK);
			float at = 18 + d.font.width(text("price"));
			d.item(price, at + 9, 227.5F, 16);
			d.text(Component.literal(price.getCount() + "× ").append(price.getHoverName()), at + 21, 224, 1, enough ? INK : EDGE);
		}
		float o = widget("order", W - 126, 217, 116, 23, b -> {
			if (asked) return;
			if (!enough) {
				UiSounds.play(Sounds.DENY, 1, 0.7F);
				return;
			}
			UiSounds.click();
			asked = true;
			askedAt = age;
			noX = 236;
			noY = 150;
			ClientMatch.send("event", "doener_ask", 0);
		});
		d.rect(W - 126, 217, 116, 23, enough ? Style.mix(EDGE, 0xFFFF6A50, o * 0.6F) : 0xFFB9AEA0);
		d.fittedCentered(text(enough ? "order" : "poor"), W - 68, 224, 1.1F, 108, 0xFFFFFFFF);
		if (asked) question();
	}

	private float head(Component title, float x, float y, float w) {
		return head(title, x, y, w, "");
	}

	private float head(Component title, float x, float y, float w, String count) {
		d.text(title, x, y, 1, EDGE);
		float from = x + d.font.width(title) + 5, to = x + w - 4;
		if (!count.isEmpty()) {
			boolean full = Doener.count(extras) >= Doener.ROOM;
			float shake = age - fullAt < 0.4F ? 2 * Mth.sin((age - fullAt) * 60) : 0;
			to -= d.font.width(count) + 4;
			d.text(Component.literal(count), to + 4 + shake, y, 1, age - fullAt < 0.4F ? EDGE : full ? GREEN : SOFT);
		}
		d.rect(from, y + 4, to - from, 1, LINE);
		return y + 12;
	}

	private void toggle(int i, float x, float y, float w) {
		row(Doener.EXTRAS.get(i), EXTRAS[i], x, y, w, (extras & 1 << i) != 0, false, () -> extras ^= 1 << i, (extras & 1 << i) == 0 && 1 << i != Doener.HOT && Doener.count(extras) >= Doener.ROOM);
	}

	private void row(String part, int colour, float x, float y, float w, boolean on, boolean round, Runnable action, boolean full) {
		float o = widget(part, x, y, w, 26, b -> {
			if (asked) return;
			if (full) {
				// Nothing more fits. The number at the top says why.
				fullAt = age;
				UiSounds.play(Sounds.DENY, 1, 0.7F);
				return;
			}
			UiSounds.play(Sounds.CHANGE, on ? 0.8F : 1.1F, 0.7F);
			action.run();
		});
		d.rect(x, y, w, 26, on ? 0xFFFFFFFF : full ? 0xFFE4DBC8 : Style.mix(0xFFEDE5D3, 0xFFFFFFFF, o * 0.6F));
		d.frame(x, y, w, 26, on ? GREEN : Style.mix(LINE, SOFT, o));
		d.rect(x, y, 4, 26, on ? colour : Style.mix(colour, 0xFFEDE5D3, 0.6F));
		d.fitted(text(part), x + 8, y + 4, 0.95F, w - 20, on ? INK : full ? 0xFFB5A998 : SOFT);
		d.fitted(text(part + ".does"), x + 8, y + 15, 0.75F, w - 11, on ? GREEN : full ? 0xFFB5A998 : SOFT);
		if (on) d.text(Component.literal("✔"), x + w - 11, y + 4, 0.9F, GREEN);
	}

	/** He has asked this a thousand times, and nobody has ever said no. */
	private void question() {
		float in = Style.easeBack((age - askedAt) / 0.25F);
		d.rect(0, 0, W, H, Style.alpha(0xFF1A0C08, 0.72F * Math.min(1, (age - askedAt) * 6)));
		d.at(W / 2, 108, Math.max(0.05F, in), () -> {
			d.rect(-112, -34, 224, 62, 0xFF23252B);
			d.rect(-110, -32, 220, 58, 0xFFFDFBF5);
			d.centered(text("hot.question"), 0, -20, 2.4F, EDGE);
			d.fittedCentered(text("hot.hint" + Math.min(3, fled)), 0, 10, 0.9F, 206, SOFT);
		});
		float o = widget("yes", 72, 150, 112, 30, b -> {
			UiSounds.click();
			extras |= Doener.HOT;
			ClientMatch.send("event", "doener", meat | extras << 2);
			onClose();
		});
		float pulse = 0.5F + 0.5F * Mth.sin(age * 5);
		d.rect(72 - 2 * pulse, 150 - 2 * pulse, 112 + 4 * pulse, 30 + 4 * pulse, Style.alpha(0xFFFF8A4D, 0.5F));
		d.rect(72, 150, 112, 30, Style.mix(EDGE, 0xFFFF6A50, o));
		d.centered(text("yes"), 128, 160, 1.4F, 0xFFFFFFFF);
		if (fled >= 4) {
			// It has given up.
			widget("no", noX, noY, 84, 30, b -> UiSounds.play(Sounds.DENY, 1, 0.7F));
			d.rect(noX, noY, 84, 30, 0xFF6A625A);
			d.centered(text("no.gone"), noX + 42, noY + 10, 1.2F, 0xFFB9AEA0);
			return;
		}
		float over = widget("no", noX - 6, noY - 6, 96, 42, b -> flee());
		if (over > 0.35F) flee();
		d.rect(noX, noY, 84, 30, 0xFF8A7B6C);
		d.centered(text("no"), noX + 42, noY + 10, 1.2F, 0xFFFFFFFF);
	}

	private void flee() {
		fled++;
		UiSounds.play(Sounds.DENY, 1 + 0.12F * fled, 0.7F);
		ClientMatch.send("event", "doener_no", 0);
		float mx = (d.g.mouseX() - left) / scale, my = (d.g.mouseY() - top) / scale;
		float[][] places = {{10, 30}, {298, 30}, {298, 196}, {10, 196}, {154, 200}};
		int n = fled % places.length;
		for (int i = 0; i < places.length; i++) {
			float[] p = places[(n + i) % places.length];
			if (Math.hypot(p[0] + 42 - mx, p[1] + 15 - my) < 90) continue;
			noX = p[0];
			noY = p[1];
			return;
		}
	}
}
