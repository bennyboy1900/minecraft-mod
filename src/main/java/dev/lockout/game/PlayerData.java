package dev.lockout.game;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything the match remembers about a player, independent of whether they are online. */
public final class PlayerData {
	public static final int SPECTATOR = -1;

	public final UUID id;
	public String name = "";
	public int team = SPECTATOR;
	public boolean ready;
	public boolean online;
	/** Set once the player stands at their survival spawn. Someone who missed the start is placed on rejoin. */
	public boolean placed;
	public int offlineTicks;
	/** Match time in ticks at which this player may start. Later than 0 with a start delay handicap. */
	public int startsAt;
	/** Seconds a dead player still has to wait because of the death penalty handicap. */
	public int respawnWait;
	public final Map<String, Integer> stats = new HashMap<>();
	public final Set<String> biomes = new HashSet<>();

	public PlayerData(UUID id) {
		this.id = id;
	}

	public void count(String stat, int amount) {
		stats.merge(stat, amount, Integer::sum);
	}

	public int stat(String stat) {
		return stats.getOrDefault(stat, 0);
	}

	public void resetForMatch() {
		placed = false;
		offlineTicks = 0;
		startsAt = 0;
		respawnWait = 0;
		stats.clear();
		biomes.clear();
	}

	CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putIntArray("id", UUIDUtil.uuidToIntArray(id));
		tag.putString("name", name);
		tag.putInt("team", team);
		tag.putBoolean("placed", placed);
		tag.putInt("offline", offlineTicks);
		tag.putInt("startsAt", startsAt);
		tag.putInt("respawnWait", respawnWait);
		CompoundTag statsTag = new CompoundTag();
		stats.forEach(statsTag::putInt);
		tag.put("stats", statsTag);
		ListTag biomeList = new ListTag();
		biomes.forEach(b -> biomeList.add(StringTag.valueOf(b)));
		tag.put("biomes", biomeList);
		return tag;
	}

	static PlayerData load(CompoundTag tag) {
		PlayerData data = new PlayerData(UUIDUtil.uuidFromIntArray(tag.getIntArray("id").orElseThrow()));
		data.name = tag.getStringOr("name", "");
		data.team = tag.getIntOr("team", SPECTATOR);
		data.placed = tag.getBooleanOr("placed", false);
		data.offlineTicks = tag.getIntOr("offline", 0);
		data.startsAt = tag.getIntOr("startsAt", 0);
		data.respawnWait = tag.getIntOr("respawnWait", 0);
		CompoundTag statsTag = tag.getCompoundOrEmpty("stats");
		statsTag.keySet().forEach(k -> data.stats.put(k, statsTag.getIntOr(k, 0)));
		tag.getListOrEmpty("biomes").forEach(b -> b.asString().ifPresent(data.biomes::add));
		return data;
	}
}
