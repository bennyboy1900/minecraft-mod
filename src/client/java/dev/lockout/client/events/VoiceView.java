package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.speech.Listener;
import dev.lockout.client.speech.Vocabulary;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.gamble.MenuClock;
import dev.lockout.client.ui.gamble.MicScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Everything that listens to the players: one microphone, asked for in the same way, and for each event its own words. */
public final class VoiceView {
	/** @param said what to do with something that was said while the event runs */
	private record Voice(String id, Supplier<Vocabulary> words, Consumer<Listener.Utterance> said) {
	}

	/** All of them. Their server side is a VoiceEvent. */
	private static final List<Voice> ALL = List.of(
			new Voice(SayView.ID, SayView::words, SayView::said),
			new Voice(SpellView.ID, SpellView::words, SpellView::said),
			new Voice(ForbiddenView.ID, () -> ForbiddenView.WORDS, ForbiddenView::said),
			new Voice(MobCallView.ID, MobCallView::words, MobCallView::said));
	private static boolean mute;

	private VoiceView() {
	}

	/** Without a microphone one only watches. */
	public static void mute(boolean on) {
		mute = on;
		if (on) Listener.stop();
	}

	static boolean muted() {
		return mute;
	}

	/** The event that asks for a microphone right now, null if none does. */
	public static String asking() {
		for (Voice v : ALL) if (MenuClock.menu(v.id) != null) return v.id;
		return null;
	}

	public static CompoundTag menu() {
		String id = asking();
		return id == null ? null : MenuClock.menu(id);
	}

	/** Starts to listen for the event that asks, or goes on with another microphone. */
	public static void listen() {
		for (Voice v : ALL) if (v.id.equals(asking())) Listener.start(ClientOptions.get().microphone, v.words.get());
	}

	/** Not yet revealed: another name and another picture. */
	static boolean veiled(EventView.Live l) {
		return l.data().contains("variant") && ALL.stream().anyMatch(v -> v.id.equals(l.id()));
	}

	public static void tick(Minecraft client) {
		boolean plays = ClientMatch.isEvents() && ClientMatch.state.isPlaying() && ClientMatch.team >= 0;
		// Fetched at the beginning of the round, so that nobody has to wait for it later.
		if (plays) Listener.prepare(false);
		Voice voice = null;
		EventView.Live live = null;
		if (plays) for (Voice v : ALL) {
			EventView.Live l = EventView.get(v.id);
			if (l == null || !l.started()) continue;
			voice = v;
			live = l;
			break;
		}
		if (voice == null) {
			mute = false;
			Listener.stop();
			return;
		}
		MicScreen.tick(client);
		// The answer from an earlier event still counts.
		if (!live.data().contains("menu")) mute = live.data().getBooleanOr("mute", false);
		if (mute) {
			Listener.stop();
			return;
		}
		Listener.start(ClientOptions.get().microphone, voice.words.get());
		if (live.data().contains("menu") || veiled(live) || live.left() <= 0) return;
		for (Listener.Utterance u; (u = Listener.current().next()) != null; ) if (client.player.isAlive()) voice.said.accept(u);
	}

	static void clear() {
		mute = false;
		Listener.stop();
	}

	/** Only when it does not work. Otherwise nobody would find out. */
	static void draw(Draw d) {
		if (mute || ClientMatch.team < 0) return;
		Listener ear = Listener.current();
		if (ear == null || !ear.broken() && Listener.files() != Listener.Files.FAILED) return;
		for (Voice v : ALL) {
			EventView.Live l = EventView.get(v.id);
			if (l == null || !l.started() || l.data().contains("menu") || veiled(l)) continue;
			d.centeredShadowed(Component.translatable("event.lockout.say_gone." + (ear.broken() ? "mic.broken" : "deaf")), d.width() / 2F, d.height() - 78, 0.8F, Style.BAD);
			return;
		}
	}
}
