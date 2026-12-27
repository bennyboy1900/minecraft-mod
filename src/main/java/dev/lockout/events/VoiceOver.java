package dev.lockout.events;

import dev.lockout.core.Clip;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everybody gets a sound of the game and dubs it with their own voice. From then on that is how it sounds, until the run is over. */
final class VoiceOver extends Parlour {
	private static final int SECONDS = 60;
	/** Before the first voice is heard, and between two of them. */
	private static final int OPENING = 24, PAUSE = 18, LEAST = 36;

	private record Take(CompoundTag who, String sound, byte[] clip) {
	}

	private final Map<UUID, String> parts = new HashMap<>();
	private final Map<UUID, Take> takes = new LinkedHashMap<>();
	private final ListTag acts = new ListTag();
	private int shown;

	@Override
	protected void start() {
		each(this::part);
		open(SECONDS);
	}

	/** Nobody gets the sound of somebody else, and what has been dubbed before only comes again when nothing else is left. */
	private String part(ServerPlayer player) {
		return parts.computeIfAbsent(player.getUUID(), id -> {
			Set<String> before = mode.dubs().sounds();
			List<String> free = new ArrayList<>(DubSounds.ALL.keySet());
			free.removeAll(parts.values());
			List<String> fresh = free.stream().filter(s -> !before.contains(s)).toList();
			return choose(!fresh.isEmpty() ? fresh : !free.isEmpty() ? free : List.copyOf(DubSounds.ALL.keySet()));
		});
	}

	/** Somebody comes in while the others are still recording. */
	@Override
	protected void join(ServerPlayer player) {
		if (!asking() || parts.containsKey(player.getUUID())) return;
		part(player);
		match.markDirty();
	}

	void record(ServerPlayer player, byte[] clip) {
		if (!asking() || isDone(player) || !player.isAlive() || !Clip.valid(clip)) return;
		String sound = part(player);
		takes.put(player.getUUID(), new Take(person(player), sound, clip));
		mode.dubs().add(sound, player.getGameProfile().name(), clip);
		sound(player, SoundEvents.UI_BUTTON_CLICK, 0.6F, 1.4F);
		done(player, true);
	}

	/** Without a microphone there is nothing to dub. */
	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (what.equals("dub_pass") && asking() && player.isAlive()) done(player, true);
	}

	/** One voice after the other, so that everybody knows whom to thank. */
	@Override
	protected int decide() {
		int at = OPENING;
		for (Take take : takes.values()) {
			CompoundTag t = take.who.copy();
			t.putString("sound", take.sound);
			t.putInt("at", at);
			acts.add(t);
			at += Math.max(LEAST, Math.round(Clip.seconds(take.clip) * 20) + PAUSE);
		}
		shown = acts.isEmpty() ? 50 : at;
		return shown;
	}

	@Override
	protected void closed() {
		endNow();
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		CompoundTag menu = menu();
		if (menu == null) return;
		String sound = parts.get(viewer.getUUID());
		if (sound != null) menu.putString("sound", sound);
		if (isDone(viewer)) menu.putBoolean("done", true);
		if (menu.getBooleanOr("show", false)) {
			menu.putInt("total", shown);
			menu.put("acts", acts.copy());
		}
		tag.put("menu", menu);
	}
}
