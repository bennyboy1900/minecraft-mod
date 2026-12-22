package dev.lockout.game;

import dev.lockout.Lockout;
import dev.lockout.core.RewardDef;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a team won and what it paid. Applies to every member. */
public final class Loadout {
	public final List<String> rewards = new ArrayList<>();
	/** Handicap id to its summed up value. */
	public final Map<String, Double> handicaps = new LinkedHashMap<>();
	public int wins;

	public boolean has(String reward) {
		return rewards.contains(reward);
	}

	public double handicap(String id) {
		return handicaps.getOrDefault(id, 0.0);
	}

	public List<RewardDef> defs() {
		return rewards.stream().map(Lockout.data().rewards::get).filter(java.util.Objects::nonNull).toList();
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		ListTag list = new ListTag();
		rewards.forEach(r -> list.add(StringTag.valueOf(r)));
		tag.put("rewards", list);
		CompoundTag costs = new CompoundTag();
		handicaps.forEach(costs::putDouble);
		tag.put("handicaps", costs);
		tag.putInt("wins", wins);
		return tag;
	}

	public static Loadout load(CompoundTag tag) {
		Loadout loadout = new Loadout();
		tag.getListOrEmpty("rewards").forEach(r -> r.asString().ifPresent(loadout.rewards::add));
		CompoundTag costs = tag.getCompoundOrEmpty("handicaps");
		costs.keySet().forEach(k -> loadout.handicaps.put(k, costs.getDoubleOr(k, 0)));
		loadout.wins = tag.getIntOr("wins", 0);
		return loadout;
	}
}
