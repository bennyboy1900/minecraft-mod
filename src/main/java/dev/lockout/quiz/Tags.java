package dev.lockout.quiz;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Short way to write down what a client should show. */
public final class Tags {
	private Tags() {
	}

	/** Names and values in turn. */
	public static CompoundTag of(Object... pairs) {
		CompoundTag tag = new CompoundTag();
		for (int i = 0; i < pairs.length; i += 2) put(tag, (String) pairs[i], pairs[i + 1]);
		return tag;
	}

	public static CompoundTag put(CompoundTag tag, String key, Object value) {
		switch (value) {
			case null -> tag.remove(key);
			case Integer i -> tag.putInt(key, i);
			case Long l -> tag.putLong(key, l);
			case Boolean b -> tag.putBoolean(key, b);
			case Double d -> tag.putDouble(key, d);
			case Float f -> tag.putFloat(key, f);
			case String s -> tag.putString(key, s);
			case int[] a -> tag.putIntArray(key, a);
			case Vec3 v -> {
				tag.putDouble(key + "x", v.x);
				tag.putDouble(key + "y", v.y);
				tag.putDouble(key + "z", v.z);
			}
			case List<?> l -> tag.put(key, list(l));
			case Tag t -> tag.put(key, t);
			default -> throw new IllegalArgumentException("Cannot send " + value.getClass());
		}
		return tag;
	}

	private static ListTag list(List<?> values) {
		ListTag list = new ListTag();
		for (Object value : values) {
			list.add(switch (value) {
				case Tag t -> t;
				case int[] a -> new IntArrayTag(a);
				default -> StringTag.valueOf(value.toString());
			});
		}
		return list;
	}

	public static Vec3 vec(CompoundTag tag, String key) {
		return new Vec3(tag.getDoubleOr(key + "x", 0), tag.getDoubleOr(key + "y", 0), tag.getDoubleOr(key + "z", 0));
	}

	public static List<String> strings(CompoundTag tag, String key) {
		return tag.getListOrEmpty(key).stream().map(t -> t.asString().orElse("")).toList();
	}

	public static List<CompoundTag> compounds(CompoundTag tag, String key) {
		return tag.getListOrEmpty(key).stream().map(t -> (CompoundTag) t).toList();
	}

	public static int[] ints(CompoundTag tag, String key) {
		return tag.getIntArray(key).orElse(new int[0]);
	}
}
