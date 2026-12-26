package dev.lockout.client.events;

import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.events.Catalog;
import dev.lockout.events.EventDef;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The announced and running events as the client knows them. */
public final class EventView {
	/** @param begin tick in which the event starts, until then it is only announced */
	public record Live(EventDef def, int begin, int end, CompoundTag data) {
		public String id() {
			return def.id();
		}

		public boolean started() {
			return ClientMatch.running >= begin;
		}

		public int left() {
			return end - ClientMatch.running;
		}

		public Vec3 spot() {
			return point(data.getCompoundOrEmpty("spot"));
		}
	}

	/** Bar values that arrive between two snapshots. */
	private static final Map<String, int[]> GAUGES = new HashMap<>();
	private static CompoundTag last;
	private static List<Live> live = List.of();

	private EventView() {
	}

	public static List<Live> live() {
		if (!ClientMatch.isEvents() || !ClientMatch.state.isPlaying()) return List.of();
		if (last != ClientMatch.raw) {
			last = ClientMatch.raw;
			List<Live> list = new ArrayList<>();
			ListTag tags = ClientMatch.raw.getCompoundOrEmpty("events").getListOrEmpty("active");
			for (var entry : tags) {
				CompoundTag t = (CompoundTag) entry;
				EventDef def = Catalog.ALL.get(t.getStringOr("id", ""));
				if (def != null) list.add(new Live(def, t.getIntOr("begin", 0), t.getIntOr("end", 0), t.getCompoundOrEmpty("data")));
			}
			GAUGES.keySet().removeIf(id -> list.stream().noneMatch(l -> l.id().equals(id)));
			live = list;
		}
		return live;
	}

	public static Live get(String id) {
		for (Live l : live()) if (l.id().equals(id)) return l;
		return null;
	}

	/** True while this player is in one of the rooms outside of the world. */
	public static boolean room() {
		var client = Minecraft.getInstance();
		return client.level != null && client.player != null && client.level.dimension() == dev.lockout.Lockout.STAGE && dev.lockout.events.Rooms.inside(client.player.position());
	}

	/** True while the event runs for a player who takes part. */
	public static boolean active(String id) {
		Live l = get(id);
		return l != null && l.started() && l.left() > 0 && ClientMatch.team >= 0;
	}

	/** 0 to 1: grows with the start and fades towards the end. */
	public static float strength(String id, float fadeIn, float fadeOut) {
		Live l = get(id);
		if (l == null || ClientMatch.team < 0) return 0;
		float now = now();
		float in = Style.easeInOut((now - l.begin) / fadeIn);
		return Math.min(in, Style.easeInOut((l.end - now) / fadeOut));
	}

	public static float now() {
		return ClientMatch.halted ? ClientMatch.running : ClientMatch.running + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	public static boolean calm() {
		return ClientOptions.get().reducedMotion;
	}

	public static void gauge(String id, int value, int max) {
		GAUGES.put(id, new int[]{value, max});
	}

	public static int[] gauge(String id) {
		return GAUGES.get(id);
	}

	public static Vec3 point(CompoundTag tag) {
		return tag.contains("x") ? new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 0), tag.getDoubleOr("z", 0)) : null;
	}

	public static void clear() {
		GAUGES.clear();
		last = null;
		live = List.of();
	}
}
