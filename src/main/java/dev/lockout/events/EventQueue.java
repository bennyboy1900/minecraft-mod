package dev.lockout.events;

import dev.lockout.core.GameState;
import dev.lockout.game.Match;
import dev.lockout.net.ActionPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Events the host has lined up in secret. They take the place of the random ones and look exactly like them.
 * The queue is only ever sent to a host who has the menu open, never with the snapshot for everybody.
 */
public final class EventQueue {
	private final Match match;
	private final List<String> ids = new ArrayList<>();

	public EventQueue(Match match) {
		this.match = match;
	}

	/** Before a round the queue is filled for the next one. */
	public boolean usable() {
		return match.mode() instanceof EventsMode || match.mode() == null && (match.state() == GameState.LOBBY || match.state() == GameState.TUTORIAL);
	}

	public void open(ServerPlayer player) {
		send(player, true);
	}

	/** The caller has checked that this is a host. */
	public void onAction(ServerPlayer player, ActionPayload action) {
		String id = action.target();
		int at = ids.indexOf(id);
		switch (action.action()) {
			case "queue_toggle" -> {
				if (at >= 0) ids.remove(at);
				else if (Catalog.ALL.containsKey(id)) ids.add(id);
			}
			case "queue_up" -> {
				if (at > 0) ids.add(at - 1, ids.remove(at));
			}
			case "queue_clear" -> ids.clear();
			default -> {
				// "queue_look": the open menu asks how things stand.
			}
		}
		send(player, false);
	}

	private void send(ServerPlayer player, boolean open) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("open", open);
		tag.put("ids", save());
		ListTag waiting = new ListTag();
		if (match.mode() instanceof EventsMode mode && match.state().isPlaying()) {
			ids.stream().filter(id -> !mode.possible(Catalog.ALL.get(id))).forEach(id -> waiting.add(StringTag.valueOf(id)));
		}
		tag.put("waiting", waiting);
		match.effect(player, "event_queue", tag);
	}

	List<String> ids() {
		return List.copyOf(ids);
	}

	void remove(String id) {
		ids.remove(id);
	}

	void clear() {
		ids.clear();
	}

	public ListTag save() {
		ListTag list = new ListTag();
		ids.forEach(id -> list.add(StringTag.valueOf(id)));
		return list;
	}

	public void load(ListTag list) {
		list.forEach(t -> t.asString().filter(Catalog.ALL::containsKey).ifPresent(ids::add));
	}
}
