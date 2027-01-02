package dev.lockout.client.ui.gamble;

import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.events.Microphone;
import dev.lockout.client.events.VoiceView;
import dev.lockout.client.speech.Listener;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/** Asks for the right microphone and checks that it really hears something. Does not say what for. */
public final class MicScreen extends BaseScreen {
	private static final int BACK = 0xFF2A2433, HOLE = 0xFF17131E, EDGE = 0xFF5B4E70, TEXT = 0xFFF7F4FB, GREY = 0xFFB3A8C4, VIOLET = 0xFFB57BFF, RED = 0xFFFF6B66, GREEN = 0xFF7BDC86;
	private static final float W = 300, H = 236, X = 12, INNER = W - 24, ROW = 15;
	private static final int ROWS = 5, BARS = 46;
	/** So long after a voice one may go on, even if nothing was understood. */
	private static final int PATIENCE = 6000;

	private float scale = 1, left, top;
	private List<String> devices = List.of();
	private int scroll;
	private final float[] wave = new float[BARS];
	private long lastBar, voiceSince, heardAt;
	private String heard = "";
	private boolean sent;
	private int lastSecond = -1;

	private MicScreen() {
		super(Component.translatable("event.lockout.say_gone.t0"));
	}

	public static void tick(Minecraft client) {
		if (VoiceView.menu() == null || client.player == null || !client.player.isAlive() || client.gui.screen() instanceof MicScreen) return;
		client.gui.setScreen(new MicScreen());
		UiSounds.play(Sounds.GAMBLE_UNLOCK, 0.7F, 0.8F);
	}

	private static MutableComponent word(String key, Object... args) {
		return Component.translatable("event.lockout.say_gone." + key, args);
	}

	/** Some events say what they are for. */
	private static Component secret() {
		String own = "event.lockout." + VoiceView.asking() + ".mic";
		return net.minecraft.locale.Language.getInstance().has(own) ? Component.translatable(own) : word("mic.secret");
	}

	@Override
	protected void init() {
		super.init();
		if (!devices.isEmpty()) return;
		devices = new ArrayList<>();
		devices.add("");
		devices.addAll(Microphone.devices());
		int chosen = devices.indexOf(ClientOptions.get().microphone);
		// Unplugged since the last time.
		if (chosen < 0) ClientOptions.get().microphone = "";
		scroll = Math.clamp(chosen - 2, 0, Math.max(0, devices.size() - ROWS));
	}

	@Override
	public void tick() {
		CompoundTag menu = VoiceView.menu();
		if (menu == null || minecraft.player == null || !minecraft.player.isAlive()) {
			onClose();
			return;
		}
		Listener ear = Listener.current();
		if (ear == null) return;
		for (Listener.Utterance u; (u = ear.next()) != null; ) if (!u.text().isEmpty()) {
			heard = u.text();
			heardAt = Util.getMillis();
			if (!sent) UiSounds.play(Sounds.GAMBLE_PLING, 1.2F, 0.6F);
		}
		if (ear.voice() && voiceSince == 0) voiceSince = Util.getMillis();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return VoiceView.menu() == null;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return VoiceView.menu() != null || super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, devices.size() - ROWS));
		return true;
	}

	private void choose(String device) {
		if (sent || device.equals(ClientOptions.get().microphone)) return;
		UiSounds.click();
		ClientOptions.get().microphone = device;
		ClientOptions.get().save();
		heard = "";
		voiceSince = 0;
		VoiceView.listen();
	}

	/** It has to have heard a voice, and understood something as far as it can. */
	private boolean fine() {
		if (!heard.isEmpty()) return true;
		if (voiceSince == 0) return false;
		return Listener.files() == Listener.Files.FAILED || Util.getMillis() - voiceSince > PATIENCE && Listener.files() == Listener.Files.READY;
	}

	private void finish(boolean with) {
		if (sent) return;
		sent = true;
		VoiceView.mute(!with);
		ClientMatch.send("event", with ? "mic_ready" : "mic_pass", 0);
		UiSounds.play(with ? Sounds.GAMBLE_INSERT : Sounds.GAMBLE_MEH, 1, 0.7F);
	}

	// ------------------------------------------------------------------ picture

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0xD0080610, Style.easeOut(age * 4)));
	}

	@Override
	protected void draw() {
		CompoundTag menu = VoiceView.menu();
		if (menu == null) return;
		scale = Math.min(Math.min(width / (W + 8), height / (H + 8)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		boolean show = menu.getBooleanOr("show", false);
		float in = EventView.calm() ? 1 : Style.easeBack(age / 0.3F);
		d.at(width / 2F, height / 2F, Math.max(0.05F, in), () -> d.at(-W * scale / 2, -H * scale / 2, scale, () -> {
			d.round(-3, -3, W + 6, H + 6, 4, 0xFF0A080E);
			d.round(-2, -2, W + 4, H + 4, 4, EDGE);
			d.round(0, 0, W, H, 3, BACK);
			if (show) ready(menu);
			else studio(menu);
			seats(menu, show);
		}));
	}

	private float area(String id, float x, float y, float w, float h, Panel.Click action, Component... lines) {
		return widget(id, left + x * scale, top + y * scale, w * scale, h * scale, action, lines);
	}

	private void studio(CompoundTag menu) {
		int seconds = MenuClock.seconds(menu);
		if (seconds != lastSecond && seconds <= 5 && lastSecond > 0 && !sent) UiSounds.play(Sounds.TICK, 1 + (5 - seconds) * 0.1F, 0.5F);
		lastSecond = seconds;
		d.item("ender_eye", 21, 17, 18 + (EventView.calm() ? 0 : Mth.sin(age * 2.5F)));
		d.text(word("mic.title"), 36, 8, 1.25F, TEXT);
		d.fitted(secret(), 36, 21, 0.8F, W - 88, GREY);
		d.right(Component.literal(Style.time(seconds * 20)), W - 12, 9, 1, seconds <= 10 ? RED : GREY);
		d.rect(0, 33, W, 1, EDGE);

		d.text(word("mic.choose"), X + 1, 39, 0.85F, GREY);
		if (devices.size() > ROWS) d.right(Component.literal(scroll + 1 + "-" + Math.min(devices.size(), scroll + ROWS) + " / " + devices.size()), W - X - 1, 39, 0.8F, GREY);
		float y = 49;
		for (int i = scroll; i < Math.min(devices.size(), scroll + ROWS); i++, y += ROW) {
			String device = devices.get(i);
			boolean on = device.equals(ClientOptions.get().microphone);
			float hot = sent ? 0 : area("device" + i, X, y, INNER, ROW - 1, b -> choose(device));
			d.rect(X, y, INNER, ROW - 1, Style.mix(on ? 0xFF56417A : HOLE, 0xFF6A5A86, hot * (on ? 0.3F : 0.6F)));
			if (on) d.rect(X, y, 2, ROW - 1, VIOLET);
			d.round(X + 7, y + 4, 6, 6, 2, on ? VIOLET : EDGE);
			d.fitted(device.isEmpty() ? word("mic.default") : Component.literal(device.replaceFirst("^OpenAL Soft on ", "")), X + 18, y + 3.5F, 0.9F, INNER - 24, on ? TEXT : GREY);
		}
		meter(128);
		buttons(menu);
	}

	/** What it hears, and what it makes of it. */
	private void meter(float y) {
		Listener ear = Listener.current();
		boolean broken = ear == null || ear.broken();
		long now = Util.getMillis();
		if (now - lastBar > 45) {
			lastBar = now;
			System.arraycopy(wave, 1, wave, 0, BARS - 1);
			wave[BARS - 1] = broken ? 0 : ear.level();
		}
		boolean speaking = !broken && ear.speaking();
		d.rect(X, y, INNER, 40, speaking ? VIOLET : EDGE);
		d.rect(X + 1, y + 1, INNER - 2, 38, HOLE);
		for (int i = 0; i < BARS; i++) {
			float high = 1 + wave[i] * 11.5F;
			d.rect(X + 6 + i * 5.75F, y + 15 - high, 4, high * 2, Style.mix(0xFF4B3E60, wave[i] > 0.45F ? GREEN : VIOLET, Math.min(1, wave[i] * 2.2F)));
		}
		Component line;
		int color = GREY;
		if (broken) {
			line = word("mic.broken");
			color = RED;
		} else if (!heard.isEmpty()) {
			line = word("mic.heard", heard);
			color = GREEN;
		} else line = word(voiceSince != 0 ? "mic.again" : "mic.say");
		float pop = heard.isEmpty() || EventView.calm() ? 1 : 1 + 0.12F * Math.max(0, 1 - (now - heardAt) / 250F);
		int tone = color;
		d.at(W / 2, y + 34, pop, () -> d.fittedCentered(line, 0, -4, 0.95F, INNER - 10, tone));
	}

	private void buttons(CompoundTag menu) {
		float y = 185;
		Listener.Files files = Listener.files();
		boolean failed = files == Listener.Files.FAILED, loading = files == Listener.Files.LOADING || files == Listener.Files.MISSING;
		if (sent) {
			int missing = (int) menu.getListOrEmpty("seats").stream().filter(s -> !((CompoundTag) s).getBooleanOr("done", false)).count();
			d.fittedCentered(word("mic.waiting", missing), W / 2, y + 4, 1, INNER, GREY);
		} else {
			boolean fine = fine();
			button("ready", word(fine ? "mic.ready" : "mic.first"), X, y, INNER - 96, fine ? GREEN : 0xFF544A64, fine, () -> finish(true));
			button("pass", word("mic.pass"), W - X - 90, y, 90, 0xFF7B6D90, true, () -> finish(false));
		}
		// Below: where the voice goes, or what is still missing.
		if (loading) {
			d.fittedCentered(word("mic.loading", Math.round(Listener.progress() * 100)), W / 2, 173, 0.8F, INNER, GREY);
			d.bar(X, 181.5F, INNER, 1.5F, Listener.progress(), VIOLET);
		} else if (failed) {
			float w = Math.min(INNER, d.font.width(word("mic.failed")) * 0.8F + 6), hot = area("retry", W / 2 - w / 2, 171, w, 10, b -> Listener.prepare(true));
			d.fittedCentered(word("mic.failed"), W / 2, 173, 0.8F, INNER, Style.mix(RED, TEXT, hot));
		} else d.fittedCentered(word("mic.private"), W / 2, 173, 0.8F, INNER, GREY);
	}

	private void button(String id, Component label, float x, float y, float w, int color, boolean on, Runnable action) {
		float o = on ? area(id, x, y, w, 17, b -> action.run()) : 0;
		if (on) d.round(x - 1.5F, y - 1.5F, w + 3, 20, 3, Style.alpha(color, 0.25F + 0.3F * o));
		int face = Style.mix(color, 0xFFFFFFFF, 0.3F * o);
		d.round(x, y, w, 17, 3, face);
		d.fittedCentered(label, x + w / 2, y + 4.5F, 1, w - 10, color == GREEN ? 0xFF15201A : on ? 0xFFFFFFFF : GREY);
	}

	private void ready(CompoundTag menu) {
		float t = Math.max(0, 1 - MenuClock.ticks(menu) / 50F);
		d.at(W / 2, 92, (EventView.calm() ? 1 : 1 + 0.6F * t) * 1, () -> d.item("ender_eye", EventView.calm() ? 0 : Mth.sin(t * 60) * 2 * t, 0, 48));
		d.fittedCentered(word("mic.all"), W / 2, 136, 1.4F, INNER, TEXT);
		d.fittedCentered(word("mic.soon"), W / 2, 154, 0.95F, INNER, VIOLET);
	}

	private void seats(CompoundTag menu, boolean show) {
		ListTag seats = menu.getListOrEmpty("seats");
		float step = Math.min(24, INNER / Math.max(1, seats.size())), x = W / 2 - seats.size() * step / 2;
		for (var entry : seats) {
			CompoundTag s = (CompoundTag) entry;
			boolean on = show || s.getBooleanOr("done", false);
			float cx = x + step / 2;
			if (on) d.rect(cx - 8, 210, 16, 16, GREEN);
			d.face(s.getStringOr("id", ""), cx - 7, 211, 14);
			if (!on) d.rect(cx - 7, 211, 14, 14, Style.alpha(BACK, 0.5F));
			x += step;
		}
	}
}
