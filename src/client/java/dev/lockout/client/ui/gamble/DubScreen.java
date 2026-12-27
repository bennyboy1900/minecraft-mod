package dev.lockout.client.ui.gamble;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.events.DubView;
import dev.lockout.client.events.EventView;
import dev.lockout.client.events.Microphone;
import dev.lockout.client.ui.BaseScreen;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Clip;
import dev.lockout.core.Likeness;
import dev.lockout.events.DubSounds;
import dev.lockout.net.DubPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** A small studio in grey: above the original, below the own voice, and that three times in a row. In the end everybody hears what the others have made of it. */
public final class DubScreen extends BaseScreen {
	private static final String EVENT = "voice_over";
	private static final int BACK = 0xFF3A3C42, BOARD = 0xFF4B4E56, HOLE = 0xFF25262A, EDGE = 0xFF6C707A, TEXT = 0xFFF6F7F8, GREY = 0xFFB9BCC4, LIGHT = 0xFFD9DBE0, BLUE = 0xFF8FD3F4, AMBER = 0xFFF4C464, RED = 0xFFFF5B57, GREEN = 0xFF7BDC86;
	private static final float W = 320, H = 250, WAVE_X = 10, WAVE_W = W - 20, WAVE_H = 50;
	private static final int BARS = 98;
	/** So many ticks before the end whatever there is gets sent by itself. */
	private static final int LAST_CALL = 30;

	private float scale = 1, left, top;
	private String sound = "";
	private DubView.Original original;
	private boolean heard;
	private Microphone mic;
	/** What the others would hear. */
	private DubView.Voice take;
	private byte[] packed;
	/** From 0 to 1, how close it is to the original. */
	private CompletableFuture<Float> likeness;
	/** The verdict only comes when one has heard oneself. */
	private long verdictAt;
	private boolean told;
	private boolean sent;
	/** Which of the sounds it is, and how close the earlier ones were, below 0 if nobody knows. */
	private int step;
	private final Map<Integer, Float> results = new HashMap<>();
	private String trouble = "";
	private List<String> devices = List.of();
	private SoundInstance playing;
	private long playedAt;
	/** 1 for the original, 2 for the own one. */
	private int plays;
	private float playLength;
	private int act = -1;
	private int lastSecond = -1;

	private DubScreen() {
		super(Component.translatable("event.lockout." + EVENT));
	}

	/** Opens itself and stays until everybody is through. */
	public static void tick(Minecraft client) {
		if (MenuClock.menu(EVENT) == null || client.player == null || !client.player.isAlive() || client.gui.screen() instanceof DubScreen) return;
		client.gui.setScreen(new DubScreen());
		UiSounds.play(Sounds.GAMBLE_UNLOCK, 0.9F, 0.8F);
	}

	private static MutableComponent word(String key, Object... args) {
		return Component.translatable("event.lockout." + EVENT + "." + key, args);
	}

	private static Component name(String sound) {
		return word("s." + sound);
	}

	@Override
	protected void init() {
		super.init();
		if (devices.isEmpty()) devices = Microphone.devices();
	}

	@Override
	public void tick() {
		CompoundTag menu = MenuClock.menu(EVENT);
		if (menu == null || minecraft.player == null || !minecraft.player.isAlive()) {
			onClose();
			return;
		}
		String mine = menu.getStringOr("sound", "");
		if (!mine.equals(sound)) {
			// The next one, from the top.
			if (mic != null) mic.stop();
			mic = null;
			silence();
			drop();
			trouble = "";
			sent = heard = false;
			step = menu.getIntOr("step", 0);
			sound = mine;
			original = DubView.original(mine);
		}
		// Once by itself, so that everybody knows what it is about.
		if (!heard && original != null && original.pcm().isDone() && mic == null && take == null && asking(menu)) {
			heard = true;
			listen(1);
		}
		if (mic != null && mic.over()) finished();
		if (!told && accuracy() >= 0) {
			told = true;
			if (!sent) UiSounds.play(accuracy() >= 0.6F ? Sounds.GAMBLE_WIN : Sounds.GAMBLE_MEH, 1, 0.5F);
		}
		if (menu.getBooleanOr("show", false)) {
			if (mic != null) mic.stop();
			show(menu);
		} else if (!sent && !menu.getBooleanOr("done", false) && MenuClock.ticks(menu) < LAST_CALL) {
			if (mic != null) mic.stop();
			else if (packed != null) send();
		}
	}

	@Override
	public void removed() {
		if (mic != null) mic.stop();
		mic = null;
		silence();
		drop();
		super.removed();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return MenuClock.menu(EVENT) == null;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		CompoundTag menu = MenuClock.menu(EVENT);
		if (menu == null) return super.keyPressed(event);
		if (!asking(menu)) return true;
		if (event.key() == InputConstants.KEY_SPACE) toggle();
		else if (event.key() == InputConstants.KEY_RETURN && packed != null && mic == null) send();
		return true;
	}

	// ------------------------------------------------------------------ recording

	private boolean asking(CompoundTag menu) {
		return !sent && !menu.getBooleanOr("done", false) && !menu.getBooleanOr("show", false) && !sound.isEmpty();
	}

	private void toggle() {
		if (mic != null) {
			mic.stop();
			return;
		}
		// Otherwise the speakers would be on the recording.
		silence();
		drop();
		trouble = "";
		mic = Microphone.record(ClientOptions.get().microphone);
	}

	private void drop() {
		if (take != null) DubView.forget(take);
		take = null;
		packed = null;
		likeness = null;
		told = false;
	}

	private void finished() {
		boolean failed = mic.state() == Microphone.State.FAILED;
		short[] voice = failed ? null : Clip.polish(mic.result());
		mic = null;
		if (voice == null) {
			trouble = failed ? "no_mic" : "silent";
			UiSounds.play(Sounds.DENY, 1, 0.6F);
			return;
		}
		packed = Clip.pack(voice);
		// Through the same squeezing as for everybody else, no surprises later.
		take = DubView.voice(Clip.unpack(packed));
		listen(2);
		verdictAt = Util.getMillis() + (long) (take.seconds() * 1000) + 150;
		if (original != null) {
			short[] mine = take.pcm;
			likeness = original.pcm().thenApplyAsync(theirs -> theirs.length == 0 ? -1F : Likeness.of(theirs, mine), Util.backgroundExecutor());
		}
	}

	private void send() {
		if (packed == null || !ClientPlayNetworking.canSend(DubPayload.TYPE)) return;
		sent = true;
		if (likeness != null && likeness.isDone() && !likeness.isCompletedExceptionally()) results.put(step, likeness.join());
		silence();
		ClientPlayNetworking.send(new DubPayload("", "", packed));
		UiSounds.play(Sounds.GAMBLE_INSERT, 1.1F, 0.8F);
	}

	private void listen(int which) {
		if (mic != null) return;
		silence();
		if (which == 1 && original != null) {
			playing = DubView.play(original);
			playLength = original.pcm().getNow(new short[0]).length / (float) Clip.RATE;
		} else if (which == 2 && take != null) {
			playing = DubView.play(take);
			playLength = take.seconds();
		} else return;
		plays = which;
		playedAt = Util.getMillis();
	}

	private void silence() {
		if (playing != null) minecraft.getSoundManager().stop(playing);
		playing = null;
		plays = 0;
	}

	/** Seconds into what is being played, below 0 if it is not. */
	private float position(int which) {
		float at = (Util.getMillis() - playedAt) / 1000F;
		return plays == which && at <= playLength ? at : -1;
	}

	private void microphone() {
		if (mic != null || devices.isEmpty()) return;
		UiSounds.click();
		int next = devices.indexOf(ClientOptions.get().microphone) + 1;
		ClientOptions.get().microphone = next >= devices.size() ? "" : devices.get(next);
		ClientOptions.get().save();
	}

	// ------------------------------------------------------------------ picture

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0xA00C0D0F, Style.easeOut(age * 5)));
	}

	@Override
	protected void draw() {
		CompoundTag menu = MenuClock.menu(EVENT);
		if (menu == null) return;
		scale = Math.min(Math.min(width / (W + 8), height / (H + 8)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		float in = EventView.calm() ? 1 : Style.easeBack(age / 0.3F);
		d.at(width / 2F, height / 2F, Math.max(0.05F, in), () -> d.at(-W * scale / 2, -H * scale / 2, scale, () -> content(menu)));
	}

	private float area(String id, float x, float y, float w, float h, Panel.Click action, Component... lines) {
		return widget(id, left + x * scale, top + y * scale, w * scale, h * scale, action, lines);
	}

	private void content(CompoundTag menu) {
		boolean show = menu.getBooleanOr("show", false);
		d.round(-3, -3, W + 6, H + 6, 4, 0xFF0C0D0F);
		d.round(-2, -2, W + 4, H + 4, 4, EDGE);
		d.round(0, 0, W, H, 3, BACK);
		float tab = d.font.width(title) * 1.2F;
		d.round(7, 4, 34 + tab, 22, 2, BOARD);
		d.item("note_block", 20, 15, 16);
		d.text(title, 33, 10.5F, 1.2F, TEXT);
		d.rect(10, 25, 28 + tab, 2, LIGHT);
		d.rect(0, 28, W, 1, EDGE);
		if (show) acts(menu);
		else {
			int seconds = MenuClock.seconds(menu);
			// Not while the microphone could hear it.
			if (seconds != lastSecond && seconds <= 5 && lastSecond > 0 && mic == null) UiSounds.play(Sounds.TICK, 1 + (5 - seconds) * 0.1F, 0.6F);
			lastSecond = seconds;
			d.item("clock", W - 42, 15, 12);
			d.text(Component.literal(Style.time(seconds * 20)), W - 32, 11, 1, seconds <= 10 ? RED : GREY);
			steps(menu);
			studio(menu);
		}
		seats(menu, show);
	}

	/** One box for each sound. What is through shows how close it was. */
	private void steps(CompoundTag menu) {
		int each = menu.getIntOr("each", 1);
		float w = 25, x = W - 52 - each * (w + 3);
		for (int i = 0; i < each; i++, x += w + 3) {
			boolean through = i < step || i == step && sent, now = i == step && !through;
			float result = through ? results.getOrDefault(i, -1F) : -1;
			d.round(x, 8, w, 14, 2, now ? LIGHT : BOARD);
			Component text = Component.literal(result >= 0 ? Math.round(result * 100) + "%" : String.valueOf(i + 1));
			d.fittedCentered(text, x + w / 2, 11.5F, 0.9F, w - 3, now ? 0xFF1B1C1F : result >= 0 ? verdict(result) : through ? GREEN : GREY);
		}
	}

	private void heading(String sound, Component text, float y) {
		DubSounds.Sound def = DubSounds.ALL.get(sound);
		float s = d.fit(text, 1.35F, W - 60), w = d.font.width(text) * s;
		if (def != null) d.item(def.icon(), W / 2 - w / 2 - 6, y + 5, 16);
		d.text(text, W / 2 - w / 2 + 7, y + (1.35F - s) * 4, s, TEXT);
	}

	private static Component seconds(float value) {
		return Component.literal(String.format(Locale.ROOT, "%.1fs", value));
	}

	private void studio(CompoundTag menu) {
		if (sound.isEmpty()) return;
		heading(sound, name(sound), 34);
		short[] theirs = original == null ? new short[0] : original.pcm().getNow(new short[0]);
		boolean live = mic != null, asking = asking(menu);
		short[] mine = live ? mic.samples() : take == null ? new short[0] : take.pcm;
		int length = live ? mic.length() : mine.length;
		// Both have the same scale, so that one can see what is too long.
		float longest = Clip.LONGEST / (float) Clip.RATE, room = Math.clamp(theirs.length * 1.3F / Clip.RATE, 1, longest);
		room = Math.clamp(Math.max(room, length / (float) Clip.RATE), 1, longest);

		label("original", seconds(theirs.length / (float) Clip.RATE), 51);
		float hot = area("original", WAVE_X, 61, WAVE_W, WAVE_H, b -> listen(1));
		wave(theirs, theirs.length, room, WAVE_X, 61, WAVE_W, WAVE_H, BLUE, hot, position(1), false);
		if (!live) arrow(WAVE_X + WAVE_W - 13, 65, Style.mix(BLUE, 0xFFFFFFFF, hot));
		label("yours", seconds(length / (float) Clip.RATE), 116);
		hot = take != null && !live ? area("yours", WAVE_X, 126, WAVE_W, WAVE_H, b -> listen(2)) : 0;
		wave(mine, length, room, WAVE_X, 126, WAVE_W, WAVE_H, AMBER, hot, position(2), live);
		if (!live && take != null) arrow(WAVE_X + WAVE_W - 13, 130, Style.mix(AMBER, 0xFFFFFFFF, hot));

		boolean rolling = live && mic.state() == Microphone.State.RECORDING;
		Component hint;
		int color = GREY;
		boolean last = step >= menu.getIntOr("each", 1) - 1;
		if (!asking && !last && sent) hint = Component.empty();
		else if (!asking) hint = word(sent || packed != null ? "hint.waiting" : "hint.passed", missing(menu));
		else if (live) {
			hint = word(rolling ? "hint.recording" : "hint.opening");
			color = rolling ? AMBER : GREY;
		} else if (!trouble.isEmpty()) {
			hint = word("hint." + trouble);
			color = RED;
		} else hint = word(take != null ? "hint.take" : "hint.start");
		if (accuracy() >= 0) {
			// Counts up, and the colour goes along.
			float t = EventView.calm() ? 1 : Style.easeOut((Util.getMillis() - verdictAt) / 900F), now = accuracy() * t;
			float pop = EventView.calm() ? 1 : 1 + 0.18F * (1 - Style.easeInOut((Util.getMillis() - verdictAt - 700) / 300F));
			d.at(W / 2, 184, pop, () -> d.centeredShadowed(word("accurate", Math.round(now * 100)), 0, -5, 1.3F, verdict(now)));
			if (!asking) d.fittedCentered(hint, W / 2, 199, 1, WAVE_W, color);
		} else d.fittedCentered(hint, W / 2, 181, 1, WAVE_W, color);
		if (asking) {
			float y = 193;
			if (live) button("stop", word("stop"), WAVE_X, y, WAVE_W, RED, this::toggle);
			else if (take != null) {
				button("again", word("again"), WAVE_X, y, 96, 0xFF7C808B, this::toggle);
				button("send", word(last ? "send" : "next"), WAVE_X + 102, y, WAVE_W - 102, GREEN, this::send);
			} else if (trouble.isEmpty()) button("record", word("record"), WAVE_X, y, WAVE_W, LIGHT, this::toggle);
			else {
				button("record", word("record"), WAVE_X, y, WAVE_W - 102, LIGHT, this::toggle);
				button("pass", word("pass"), WAVE_X + WAVE_W - 96, y, 96, 0xFF7C808B, () -> {
					UiSounds.click();
					ClientMatch.send("event", "dub_pass", 0);
				});
			}
		}
		if (asking && !live) {
			String device = ClientOptions.get().microphone;
			Component text = word("mic", device.isEmpty() ? word("mic.default") : Component.literal(device.replaceFirst("^OpenAL Soft on ", "")));
			float s = d.fit(text, 0.75F, WAVE_W), w = d.font.width(text) * s;
			float over = devices.isEmpty() ? 0 : area("mic", W / 2 - w / 2 - 3, 239, w + 6, 9, b -> microphone(), word("mic.change"));
			d.text(text, W / 2 - w / 2, 240.5F, s, Style.mix(GREY, TEXT, over));
		}
	}

	/** The usual sign for: this can be played. */
	private void arrow(float x, float y, int color) {
		for (int i = 0; i < 5; i++) d.rect(x + i * 1.5F, y + i, 1.5F, 9 - 2 * i, color);
	}

	/** @return below 0 as long as there is nothing to say */
	private float accuracy() {
		return take == null || likeness == null || !likeness.isDone() || likeness.isCompletedExceptionally() || Util.getMillis() < verdictAt ? -1 : likeness.join();
	}

	/** From red over orange and yellow to green. */
	private static int verdict(float value) {
		int[] fade = {0xFFFF4A45, 0xFFFF9A3D, 0xFFFFE04A, 0xFF5BE36B};
		float at = Math.clamp(value / 0.85F, 0, 1) * (fade.length - 1);
		int i = Math.min((int) at, fade.length - 2);
		return Style.mix(fade[i], fade[i + 1], at - i);
	}

	private static int missing(CompoundTag menu) {
		return (int) menu.getListOrEmpty("seats").stream().filter(s -> !((CompoundTag) s).getBooleanOr("done", false)).count();
	}

	private void label(String key, Component right, float y) {
		d.text(word(key), WAVE_X + 1, y, 0.95F, GREY);
		d.right(right, WAVE_X + WAVE_W - 1, y, 0.95F, GREY);
	}

	private void button(String id, Component label, float x, float y, float w, int color, Runnable action) {
		float h = 18, o = area(id, x, y, w, h, b -> action.run());
		d.round(x - 1.5F, y - 1.5F, w + 3, h + 3, 3, Style.alpha(color, 0.25F + 0.3F * o));
		int face = Style.mix(color, 0xFFFFFFFF, 0.3F * o);
		d.round(x, y, w, h, 3, face);
		d.rect(x + 3, y + h - 2, w - 6, 2, Style.mix(face, 0xFF000000, 0.25F));
		boolean dark = color == LIGHT || color == GREEN;
		float mid = x + w / 2, wide = d.font.width(label) * 1.1F;
		if (id.equals("record")) d.round(mid - wide / 2 - 11, y + 5.5F, 7, 7, 2, 0xFFD23B38);
		if (id.equals("stop")) d.rect(mid - wide / 2 - 11, y + 5.5F, 7, 7, 0xFFFFFFFF);
		d.fittedCentered(label, mid, y + 4.5F, 1.1F, w - 26, dark ? 0xFF1B1C1F : 0xFFFFFFFF);
	}

	/** @param at seconds into it while it is played, else below 0 */
	private void wave(short[] pcm, int length, float room, float x, float y, float w, float h, int color, float hot, float at, boolean live) {
		d.rect(x, y, w, h, Style.mix(EDGE, color, 0.5F * hot));
		d.rect(x + 1, y + 1, w - 2, h - 2, Style.mix(HOLE, 0xFF33353A, hot));
		float mid = y + h / 2, start = x + 4;
		d.rect(x + 1, mid - 0.5F, w - 2, 1, 0xFF50535B);
		// While recording nobody knows yet how loud it will be, so it shows how loud it really is.
		int loudest = live ? 9000 : 1;
		for (int i = 0; i < length; i += live ? 4 : 1) loudest = Math.max(loudest, Math.abs(pcm[i]));
		float each = room * Clip.RATE / BARS;
		int done = at < 0 ? -1 : (int) (at * Clip.RATE / each);
		for (int b = 0; b < BARS && b * each < length; b++) {
			int most = 0;
			for (int i = (int) (b * each); i < Math.min(length, (int) ((b + 1) * each)); i += 2) most = Math.max(most, Math.abs(pcm[i]));
			float high = Math.max(1, most / (float) loudest * (h / 2 - 4));
			d.rect(start + b * 3, mid - high, 2, 2 * high, b <= done ? Style.mix(color, 0xFFFFFFFF, 0.6F) : at >= 0 ? Style.alpha(color, 0.6F) : color);
		}
		float head = live ? length / each : at >= 0 ? at * Clip.RATE / each : -1;
		if (head >= 0 && head <= BARS) d.rect(start + head * 3, y + 3, 1, h - 6, live ? RED : 0xFFFFFFFF);
	}

	/** Who still has to make up their mind, later who is on stage. */
	private void seats(CompoundTag menu, boolean show) {
		ListTag seats = menu.getListOrEmpty("seats");
		String stage = act >= 0 && show ? ((CompoundTag) menu.getListOrEmpty("acts").get(act)).getStringOr("id", "") : "";
		float step = Math.min(24, WAVE_W / Math.max(1, seats.size())), x = W / 2 - seats.size() * step / 2;
		for (var entry : seats) {
			CompoundTag s = (CompoundTag) entry;
			boolean on = show ? s.getStringOr("id", "").equals(stage) : s.getBooleanOr("done", false);
			float cx = x + step / 2;
			if (on) d.rect(cx - 8, 218, 16, 16, show ? AMBER : GREEN);
			d.face(s.getStringOr("id", ""), cx - 7, 219, 14);
			if (!on) d.rect(cx - 7, 219, 14, 14, Style.alpha(BACK, 0.45F));
			int each = menu.getIntOr("each", 1);
			for (int i = 0; i < each && !show; i++) d.rect(cx - each * 2.5F + i * 5 + 0.5F, 235.5F, 4, 1.5F, i < s.getIntOr("through", 0) ? GREEN : EDGE);
			x += step;
		}
	}

	// ------------------------------------------------------------------ everybody's work

	private static float elapsed(CompoundTag menu) {
		return menu.getIntOr("total", 0) - MenuClock.ticks(menu);
	}

	private void show(CompoundTag menu) {
		ListTag acts = menu.getListOrEmpty("acts");
		float now = elapsed(menu);
		int next = act + 1;
		if (next >= acts.size() || now < ((CompoundTag) acts.get(next)).getIntOr("at", 0)) return;
		act = next;
		silence();
		DubView.Voice voice = DubView.dubbed(((CompoundTag) acts.get(next)).getStringOr("sound", ""));
		if (voice == null) return;
		playing = DubView.play(voice);
		playLength = voice.seconds();
		plays = 3;
		playedAt = Util.getMillis();
	}

	private void acts(CompoundTag menu) {
		ListTag acts = menu.getListOrEmpty("acts");
		if (acts.isEmpty()) {
			d.wrapped(word("nobody"), W / 2, 110, 1.2F, WAVE_W - 20, TEXT, true);
			return;
		}
		d.fittedCentered(word("stays"), W / 2, 199, 1, WAVE_W, GREY);
		if (act < 0 || act >= acts.size()) {
			d.fittedCentered(word("now"), W / 2, 104, 1.5F, WAVE_W, TEXT);
			return;
		}
		CompoundTag t = (CompoundTag) acts.get(act);
		String what = t.getStringOr("sound", "");
		float in = EventView.calm() ? 1 : Style.easeBack((Util.getMillis() - playedAt) / 220F);
		boolean beat = position(3) >= 0 && !EventView.calm();
		d.at(W / 2, 62, Math.max(0.05F, in) * (beat ? 1 + 0.05F * Mth.sin(age * 22) : 1), () -> {
			d.rect(-19, -19, 38, 38, AMBER);
			d.face(t.getStringOr("id", ""), -17, -17, 34);
		});
		d.fittedCentered(Component.literal(t.getStringOr("name", "")), W / 2, 87, 1.1F, WAVE_W, AMBER);
		heading(what, name(what), 102);
		DubView.Voice voice = DubView.dubbed(what);
		if (voice != null) wave(voice.pcm, voice.pcm.length, Math.max(0.6F, voice.seconds()), WAVE_X, 124, WAVE_W, 66, AMBER, 0, position(3), false);
	}
}
