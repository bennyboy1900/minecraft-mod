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

/** Everybody gets three sounds of the game, one after the other, and dubs them with their own voice. From then on that is how they sound, until the run is over. */
final class VoiceOver extends Parlour {
	private static final int SECONDS = 150;
	/** So many sounds for each player. */
	private static final int EACH = 3;
	/** Before the first voice is heard, between two players and between two sounds of the same one. */
	private static final int OPENING = 24, PAUSE = 18, BREATH = 10, LEAST = 30;

	private record Take(String sound, byte[] clip) {
	}

	private record Work(CompoundTag who, List<Take> takes) {
	}

	private final Map<UUID, List<String>> parts = new HashMap<>();
	private final Map<UUID, Work> works = new LinkedHashMap<>();
	private final ListTag acts = new ListTag();
	private int shown;

	@Override
	protected void start() {
		each(this::parts);
		open(SECONDS);
	}

	/** Nobody gets the sound of somebody else, and what has been dubbed before only comes again when nothing else is left. */
	private List<String> parts(ServerPlayer player) {
		return parts.computeIfAbsent(player.getUUID(), id -> {
			Set<String> before = mode.dubs().sounds();
			List<String> free = new ArrayList<>(DubSounds.ALL.keySet()), mine = new ArrayList<>();
			parts.values().forEach(free::removeAll);
			while (mine.size() < EACH) {
				List<String> fresh = free.stream().filter(s -> !before.contains(s)).toList();
				String next = choose(!fresh.isEmpty() ? fresh : !free.isEmpty() ? free : List.copyOf(DubSounds.ALL.keySet()));
				free.remove(next);
				mine.add(next);
			}
			return mine;
		});
	}

	/** How many of their sounds somebody has dubbed. */
	private int through(UUID player) {
		Work work = works.get(player);
		return work == null ? 0 : work.takes.size();
	}

	/** Somebody comes in while the others are still recording. */
	@Override
	protected void join(ServerPlayer player) {
		if (!asking() || parts.containsKey(player.getUUID())) return;
		parts(player);
		match.markDirty();
	}

	void record(ServerPlayer player, byte[] clip) {
		if (!asking() || isDone(player) || !player.isAlive() || !Clip.valid(clip)) return;
		String sound = parts(player).get(through(player.getUUID()));
		works.computeIfAbsent(player.getUUID(), id -> new Work(person(player), new ArrayList<>())).takes.add(new Take(sound, clip));
		mode.dubs().add(sound, player.getGameProfile().name(), clip);
		sound(player, SoundEvents.UI_BUTTON_CLICK, 0.6F, 1.4F);
		if (through(player.getUUID()) >= EACH) done(player, true);
		else match.markDirty();
	}

	/** Without a microphone there is nothing to dub. What is already in stays. */
	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (what.equals("dub_pass") && asking() && player.isAlive()) done(player, true);
	}

	/** One voice after the other, so that everybody knows whom to thank. */
	@Override
	protected int decide() {
		int at = OPENING;
		for (Work work : works.values()) {
			for (Take take : work.takes) {
				CompoundTag t = work.who.copy();
				t.putString("sound", take.sound);
				t.putInt("at", at);
				acts.add(t);
				at += Math.max(LEAST, Math.round(Clip.seconds(take.clip) * 20) + BREATH);
			}
			at += PAUSE - BREATH;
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
		List<String> mine = parts.get(viewer.getUUID());
		if (mine != null) {
			int step = Math.min(through(viewer.getUUID()), EACH - 1);
			menu.putString("sound", mine.get(step));
			menu.putInt("step", step);
		}
		menu.putInt("each", EACH);
		for (var entry : menu.getListOrEmpty("seats")) {
			CompoundTag seat = (CompoundTag) entry;
			seat.putInt("through", through(UUID.fromString(seat.getStringOr("id", ""))));
		}
		if (isDone(viewer)) menu.putBoolean("done", true);
		if (menu.getBooleanOr("show", false)) {
			menu.putInt("total", shown);
			menu.put("acts", acts.copy());
		}
		tag.put("menu", menu);
	}
}
