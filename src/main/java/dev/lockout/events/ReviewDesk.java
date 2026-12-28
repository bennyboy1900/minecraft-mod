package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.core.GameState;
import dev.lockout.core.Notebook;
import dev.lockout.core.Settings;
import dev.lockout.game.Match;
import dev.lockout.net.ActionPayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The way into the review of all events, and the notes that come out of it. The round itself is a {@link Review}. */
public final class ReviewDesk {
	private static final String PASSWORD = "passwort123";
	private final Match match;
	private final Notebook book = new Notebook(folder());
	/** Who has given the password since the world was opened. */
	private final Set<UUID> trusted = new HashSet<>();
	private int ticks;

	public ReviewDesk(Match match) {
		this.match = match;
		try {
			book.load();
		} catch (IOException e) {
			Lockout.LOGGER.error("The notes of the review could not be read", e);
		}
	}

	/** Next to the worlds, so that every world adds to the same notes. */
	public static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("rambazamba-review");
	}

	Notebook book() {
		return book;
	}

	/** The rules for a round in which events are looked at, whatever the host has chosen for real ones. */
	public static void prepare(Settings settings) {
		Map.of("mode", "events", "event_intensity", "normal", "event_goal", "endless", "event_lives", "endless", "event_death_ends", "off",
				"keep_inventory", "on", "world_border", "off", "nether", "on", "start_time", "day", "weather", "clear").forEach(settings::set);
	}

	public void onAction(ServerPlayer player, ActionPayload action) {
		boolean host = match.isHost(player);
		if (match.mode() instanceof EventsMode mode && mode.review() != null) {
			mode.review().onAction(player, host, action);
			return;
		}
		if (!host || match.state() != GameState.LOBBY) {
			match.deny(player, host ? "lockout.review.lobby_only" : "lockout.error.host_only");
			return;
		}
		boolean known = trusted.contains(player.getUUID());
		switch (action.action()) {
			case "review_ask" -> {
				if (!known && !action.target().isEmpty()) {
					known = action.target().equals(PASSWORD);
					if (known) trusted.add(player.getUUID());
					else answer(player, "wrong");
				}
				if (known) {
					sendAll(player);
					answer(player, "welcome");
				} else if (action.target().isEmpty()) answer(player, "password");
			}
			case "review_start" -> {
				if (known) match.startReview(player);
			}
			case "review_forget" -> {
				if (!known) return;
				book.forget();
				sendAll(player);
			}
			default -> {
			}
		}
	}

	private void answer(ServerPlayer player, String what) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", what);
		match.effect(player, "review", tag);
	}

	/** Somebody has typed. Only those who take part in a review may write. */
	public void note(ServerPlayer player, String event, String text) {
		if (!(match.mode() instanceof EventsMode mode) || mode.review() == null || !Catalog.ALL.containsKey(event)) return;
		String id = player.getUUID().toString();
		// The clock of a computer may have been set back since the last note.
		Notebook.Note before = book.all().getOrDefault(event, Map.of()).get(id);
		long now = Math.max(System.currentTimeMillis(), before == null ? 0 : before.when() + 1);
		if (!book.write(event, id, new Notebook.Note(player.getGameProfile().name(), text, now))) return;
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "note");
		tag.put("notes", entry(event, id, book.all().get(event).get(id)));
		match.effect("review", tag);
	}

	private static CompoundTag entry(String event, String id, Notebook.Note note) {
		CompoundTag n = new CompoundTag(), players = new CompoundTag(), all = new CompoundTag();
		n.putString("player", note.player());
		n.putString("text", note.text());
		n.putLong("when", note.when());
		players.put(id, n);
		all.put(event, players);
		return all;
	}

	/** All notes and what has been looked at. */
	void sendAll(ServerPlayer player) {
		CompoundTag tag = new CompoundTag(), all = new CompoundTag();
		book.all().forEach((event, list) -> {
			CompoundTag of = new CompoundTag();
			list.forEach((id, n) -> of.put(id, entry(event, id, n).getCompoundOrEmpty(event).getCompoundOrEmpty(id)));
			all.put(event, of);
		});
		tag.putString("what", "all");
		tag.put("notes", all);
		ListTag seen = new ListTag();
		book.seen().forEach(id -> seen.add(StringTag.valueOf(id)));
		tag.put("seen", seen);
		match.effect(player, "review", tag);
	}

	void see(String event) {
		if (!Catalog.ALL.containsKey(event) || book.seen(event)) return;
		book.see(event);
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "seen");
		tag.putString("id", event);
		match.effect("review", tag);
	}

	/** How many of the events that exist today have been looked at. */
	int looked() {
		return (int) Catalog.ALL.keySet().stream().filter(book::seen).count();
	}

	/** At most a second of writing can get lost. */
	public void tick() {
		if (++ticks % 20 == 0) save();
	}

	public void save() {
		try {
			book.save(id -> Language.getInstance().getOrDefault("event.lockout." + id), Catalog.ALL.size());
		} catch (IOException e) {
			Lockout.LOGGER.error("The notes of the review could not be written", e);
		}
	}
}
