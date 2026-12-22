package dev.lockout.game;

import com.mojang.serialization.Codec;
import dev.lockout.Lockout;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Keeps a running match in the world save, so that it survives closing the world. */
public final class MatchStore extends SavedData {
	private static final Codec<MatchStore> CODEC = CompoundTag.CODEC.xmap(MatchStore::new, s -> s.tag);
	public static final SavedDataType<MatchStore> TYPE = new SavedDataType<>(Lockout.id("match"), MatchStore::new, CODEC,
			DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private CompoundTag tag;

	public MatchStore() {
		this(new CompoundTag());
	}

	private MatchStore(CompoundTag tag) {
		this.tag = tag;
	}

	public CompoundTag get() {
		return tag;
	}

	public void put(CompoundTag tag) {
		this.tag = tag;
		setDirty();
	}
}
