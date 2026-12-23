package dev.lockout.game;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.ArrayList;
import java.util.List;

/**
 * Result of a round in a form every mode can fill: a table of players, a course of events and awards. The client draws
 * it without knowing the mode.
 */
public final class Report {
	/**
	 * One line of the course.
	 *
	 * @param args words for the text; one that starts with @ is a translation key itself
	 */
	public record Entry(int time, int team, String icon, String key, List<String> args) {
		public CompoundTag save() {
			CompoundTag tag = new CompoundTag();
			tag.putInt("time", time);
			tag.putInt("team", team);
			tag.putString("icon", icon);
			tag.putString("key", key);
			ListTag list = new ListTag();
			args.forEach(a -> list.add(StringTag.valueOf(a)));
			tag.put("args", list);
			return tag;
		}

		static Entry load(CompoundTag tag) {
			List<String> args = new ArrayList<>();
			tag.getListOrEmpty("args").forEach(a -> a.asString().ifPresent(args::add));
			return new Entry(tag.getIntOr("time", 0), tag.getIntOr("team", -1), tag.getStringOr("icon", "paper"), tag.getStringOr("key", ""), args);
		}
	}

	private static final int MOST = 300;
	private final List<Entry> course = new ArrayList<>();

	public void log(int time, int team, String icon, String key, String... args) {
		if (course.size() < MOST) course.add(new Entry(time, team, icon, key, List.of(args)));
	}

	public List<Entry> course() {
		return course;
	}

	public ListTag save() {
		ListTag list = new ListTag();
		course.forEach(e -> list.add(e.save()));
		return list;
	}

	public void load(ListTag list) {
		list.forEach(t -> course.add(Entry.load((CompoundTag) t)));
	}

	/** @param columns "stat:icon", the first one is highlighted; the players come in the order of their rank */
	public CompoundTag write(List<String> columns, List<PlayerData> ranking, ListTag awards) {
		CompoundTag tag = new CompoundTag();
		ListTag heads = new ListTag();
		columns.forEach(c -> heads.add(StringTag.valueOf(c)));
		tag.put("columns", heads);
		ListTag people = new ListTag();
		for (PlayerData data : ranking) {
			CompoundTag p = new CompoundTag();
			p.putString("name", data.name);
			p.putInt("team", data.team);
			for (String column : columns) {
				String stat = column.substring(0, column.indexOf(':'));
				p.putInt(stat, data.stat(stat));
			}
			people.add(p);
		}
		tag.put("players", people);
		tag.put("course", save());
		tag.put("awards", awards);
		return tag;
	}

	/** Adds an award for the best value, if anybody reached the minimum. */
	public static void award(ListTag list, String id, List<PlayerData> all, String stat, int atLeast) {
		all.stream().max(java.util.Comparator.comparingInt(p -> p.stat(stat))).filter(p -> p.stat(stat) >= atLeast).ifPresent(p -> award(list, id, p, p.stat(stat)));
	}

	public static void award(ListTag list, String id, PlayerData winner, int value) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		tag.putString("name", winner.name);
		tag.putInt("team", winner.team);
		tag.putInt("value", value);
		list.add(tag);
	}
}
